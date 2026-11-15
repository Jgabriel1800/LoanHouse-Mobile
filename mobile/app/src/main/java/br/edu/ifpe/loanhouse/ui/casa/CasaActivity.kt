package br.edu.ifpe.loanhouse.ui.casa

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import br.edu.ifpe.loanhouse.R
import br.edu.ifpe.loanhouse.data.model.Casa
import br.edu.ifpe.loanhouse.data.remote.EnderecoViaCep
import br.edu.ifpe.loanhouse.data.remote.ViaCep
import br.edu.ifpe.loanhouse.data.repository.CasaRepository
import br.edu.ifpe.loanhouse.databinding.ActivityCasaBinding
import br.edu.ifpe.loanhouse.databinding.ItemCampoBinding
import br.edu.ifpe.loanhouse.domain.CampoCasa
import br.edu.ifpe.loanhouse.domain.CodigoCasa
import br.edu.ifpe.loanhouse.domain.DadosCasa
import br.edu.ifpe.loanhouse.domain.ErroCasa
import br.edu.ifpe.loanhouse.domain.Formatos
import br.edu.ifpe.loanhouse.domain.Pendencias
import br.edu.ifpe.loanhouse.domain.ValidacaoCasa
import br.edu.ifpe.loanhouse.ui.comum.mostrarBadge
import br.edu.ifpe.loanhouse.ui.comum.mostrarPendencias
import br.edu.ifpe.loanhouse.ui.comum.pintar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import retrofit2.Call
import java.util.Calendar
import java.util.Locale

/**
 * "Detalhes da casa" do Figma, com três modos:
 *  - VER: mostra os dados e as pendências, com Editar e Excluir;
 *  - EDITAR: formulário preenchido com a casa aberta (o código não muda);
 *  - CADASTRAR: formulário vazio, aberto pelo botão "Cadastrar Casa" da aba Casas.
 * No formulário, o CEP é buscado no ViaCEP e o código (BOA-123) é gerado pelo bairro + número.
 */
class CasaActivity : AppCompatActivity() {

    private enum class Modo { VER, EDITAR, CADASTRAR }

    private lateinit var binding: ActivityCasaBinding
    private val repositorio = CasaRepository()
    private var escuta: ListenerRegistration? = null
    private var chamadaCep: Call<EnderecoViaCep>? = null
    private var ultimoCepBuscado: String? = null

    private var codigo: String = ""
    private var casaAtual: Casa? = null
    private var modo = Modo.VER
    private var salvando = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        codigo = intent.getStringExtra(EXTRA_CODIGO).orEmpty()
        binding = ActivityCasaBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.setNavigationOnClickListener { voltar() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = voltar()
        })

        binding.botaoEditar.setOnClickListener { casaAtual?.let { abrirFormulario(Modo.EDITAR, it) } }
        binding.botaoExcluir.setOnClickListener { confirmarExclusao() }
        prepararFormulario()

        if (codigo.isBlank()) {
            abrirFormulario(Modo.CADASTRAR, null)
        } else {
            binding.progressoCasa.visibility = View.VISIBLE
            escutar()
        }
    }

    // ---------- Modo VER ----------

    private fun escutar() {
        escuta?.remove()
        escuta = repositorio.escutarCasa(
            codigo,
            aoReceber = { casa ->
                binding.progressoCasa.visibility = View.GONE
                when {
                    casa == null -> fecharSemCasa()
                    else -> {
                        casaAtual = casa
                        if (modo == Modo.VER) mostrar(casa)
                    }
                }
            },
            aoFalhar = { fecharSemCasa() },
        )
    }

    private fun mostrar(casa: Casa) {
        binding.toolbar.setTitle(R.string.detalhe_titulo)
        binding.secaoFormulario.visibility = View.GONE
        binding.secaoDetalhes.visibility = View.VISIBLE

        val estado = Pendencias.estado(casa)
        binding.textoCodigo.text = casa.codigo
        binding.iconeCasa.pintar(estado)
        binding.badgeSituacao.mostrarBadge(estado)

        val pendencias = Pendencias.listar(casa)
        binding.grupoBadges.mostrarPendencias(pendencias, alugada = casa.situacao != "vaga")

        // Remove os campos antigos (mantém só o título "Dados do imóvel") e recria
        binding.listaCampos.removeViews(1, binding.listaCampos.childCount - 1)
        campo(R.string.campo_rua, casa.rua)
        campo(R.string.campo_numero, casa.numero)
        campo(R.string.campo_bairro, casa.bairro)
        campo(R.string.campo_cep, casa.cep)
        campo(R.string.campo_valor, Formatos.moeda(casa.valorExibido))
        if (casa.situacao != "vaga") campo(R.string.campo_inquilino, casa.inquilinoNome.orEmpty())
        binding.textoCidade.text = "${casa.cidade.ifBlank { "Belo Jardim" }}/${casa.uf.ifBlank { "PE" }}"
    }

    private fun campo(rotulo: Int, valor: String) {
        val item = ItemCampoBinding.inflate(LayoutInflater.from(this), binding.listaCampos, false)
        item.rotulo.setText(rotulo)
        item.valor.text = valor.ifBlank { "—" }
        binding.listaCampos.addView(item.root)
    }

    private fun confirmarExclusao() {
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.excluir_titulo, codigo))
            .setMessage(R.string.excluir_mensagem)
            .setNegativeButton(R.string.cancelar, null)
            .setPositiveButton(R.string.excluir_confirmar) { _, _ ->
                escuta?.remove() // evita o aviso de "casa não encontrada" logo depois de excluir
                repositorio.excluir(codigo)
                    .addOnSuccessListener { finish() }
                    .addOnFailureListener {
                        Toast.makeText(this, R.string.erro_excluir, Toast.LENGTH_LONG).show()
                        escutar()
                    }
            }
            .show()
    }

    // ---------- Formulário (CADASTRAR e EDITAR) ----------

    private fun prepararFormulario() = with(binding) {
        botaoBuscarCep.setOnClickListener { buscarCep(forcar = true) }
        entradaCep.doAfterTextChanged {
            campoCep.error = null
            // Busca sozinho quando completar os 8 números
            if (ViaCep.somenteNumeros(it.toString()) != null) buscarCep(forcar = false)
        }
        entradaBairro.doAfterTextChanged { campoBairro.error = null; atualizarPrevia() }
        entradaNumero.doAfterTextChanged { campoNumero.error = null; atualizarPrevia() }
        entradaRua.doAfterTextChanged { campoRua.error = null }
        entradaCidade.doAfterTextChanged { campoCidade.error = null }
        entradaUf.doAfterTextChanged { campoUf.error = null }
        entradaValor.doAfterTextChanged { campoValor.error = null }

        grupoSituacao.addOnButtonCheckedListener { _, _, _ -> atualizarSituacao() }
        botaoSalvar.setOnClickListener { salvar() }
        botaoCancelar.setOnClickListener { voltar() }
    }

    private fun abrirFormulario(novoModo: Modo, casa: Casa?) = with(binding) {
        modo = novoModo
        secaoDetalhes.visibility = View.GONE
        secaoFormulario.visibility = View.VISIBLE
        textoErro.visibility = View.GONE
        textoCep.visibility = View.GONE
        listOf(campoCep, campoRua, campoNumero, campoBairro, campoCidade, campoUf, campoValor).forEach { it.error = null }

        toolbar.setTitle(if (novoModo == Modo.CADASTRAR) R.string.cadastro_titulo else R.string.editar_titulo)
        textoFormulario.setText(if (novoModo == Modo.CADASTRAR) R.string.form_texto_novo else R.string.form_texto_editar)
        botaoSalvar.setText(if (novoModo == Modo.CADASTRAR) R.string.form_cadastrar else R.string.form_salvar)

        // Ao preencher os campos com a casa salva, não precisa buscar o CEP de novo
        ultimoCepBuscado = casa?.cep?.let { ViaCep.somenteNumeros(it) }
        entradaCep.setText(casa?.cep.orEmpty())
        entradaRua.setText(casa?.rua.orEmpty())
        entradaNumero.setText(casa?.numero.orEmpty())
        entradaBairro.setText(casa?.bairro.orEmpty())
        entradaCidade.setText(casa?.cidade?.ifBlank { null } ?: "Belo Jardim")
        entradaUf.setText(casa?.uf?.ifBlank { null } ?: "PE")
        entradaValor.setText(casa?.valorExibido?.takeIf { it > 0 }?.let { String.format(Locale.US, "%.2f", it) }.orEmpty())
        entradaInquilino.setText(casa?.inquilinoNome.orEmpty())

        val alugada = casa != null && casa.situacao != "vaga"
        grupoSituacao.check(if (alugada) R.id.opcaoAlugada else R.id.opcaoVaga)
        switchAluguelPago.isChecked = !(casa?.situacao == "atrasada" || casa?.aluguelAtrasado == true)
        switchIptuPago.isChecked = casa == null || casa.iptuPago != false
        switchAguaPendente.isChecked = casa?.aguaPendente == true
        switchLuzPendente.isChecked = casa?.luzPendente == true

        atualizarSituacao()
        atualizarPrevia()
        if (novoModo == Modo.CADASTRAR) entradaCep.requestFocus()
    }

    /** Casa vaga não tem inquilino nem aluguel para pagar. */
    private fun atualizarSituacao() = with(binding) {
        val alugada = grupoSituacao.checkedButtonId == R.id.opcaoAlugada
        secaoInquilino.visibility = if (alugada) View.VISIBLE else View.GONE
        switchAluguelPago.isEnabled = alugada
        if (!alugada) switchAluguelPago.isChecked = true
    }

    private fun atualizarPrevia() = with(binding) {
        textoCodigoGerado.text = if (modo == Modo.EDITAR) {
            getString(R.string.codigo_fixo, codigo)
        } else {
            CodigoCasa.previa(entradaBairro.text.toString(), entradaNumero.text.toString())
                ?.let { getString(R.string.codigo_previa, it) }
                ?: getString(R.string.codigo_previa_vazio)
        }
    }

    private fun buscarCep(forcar: Boolean) {
        val cep = binding.entradaCep.text.toString()
        val numeros = ViaCep.somenteNumeros(cep)
        if (numeros == null) {
            binding.campoCep.error = getString(R.string.cep_invalido)
            return
        }
        if (!forcar && numeros == ultimoCepBuscado) return
        ultimoCepBuscado = numeros

        chamadaCep?.cancel()
        binding.progressoCep.visibility = View.VISIBLE
        binding.botaoBuscarCep.isEnabled = false
        chamadaCep = ViaCep.buscar(
            numeros,
            aoReceber = { endereco ->
                fimDaBuscaCep()
                if (endereco == null) {
                    binding.campoCep.error = getString(R.string.cep_nao_encontrado)
                } else {
                    preencherEndereco(endereco)
                }
            },
            aoFalhar = {
                fimDaBuscaCep()
                ultimoCepBuscado = null // deixa tentar de novo
                avisoCep(getString(R.string.cep_sem_internet))
            },
        )
    }

    private fun fimDaBuscaCep() {
        binding.progressoCep.visibility = View.GONE
        binding.botaoBuscarCep.isEnabled = true
    }

    /** Só sobrescreve o que o ViaCEP trouxe. CEP geral de cidade (ex.: 55150-000) vem sem rua e bairro. */
    private fun preencherEndereco(e: EnderecoViaCep) = with(binding) {
        entradaCep.setText(ValidacaoCasa.formatarCep(e.cep ?: entradaCep.text.toString()))
        entradaCep.setSelection(entradaCep.text?.length ?: 0)
        e.logradouro?.takeIf { it.isNotBlank() }?.let { entradaRua.setText(it) }
        e.bairro?.takeIf { it.isNotBlank() }?.let { entradaBairro.setText(it) }
        e.localidade?.takeIf { it.isNotBlank() }?.let { entradaCidade.setText(it) }
        e.uf?.takeIf { it.isNotBlank() }?.let { entradaUf.setText(it) }
        val completo = !e.logradouro.isNullOrBlank() && !e.bairro.isNullOrBlank()
        avisoCep(getString(if (completo) R.string.cep_encontrado else R.string.cep_geral))
        if (completo) entradaNumero.requestFocus() else entradaRua.requestFocus()
    }

    private fun avisoCep(texto: String) {
        binding.textoCep.text = texto
        binding.textoCep.visibility = View.VISIBLE
    }

    private fun lerFormulario() = with(binding) {
        DadosCasa(
            cep = entradaCep.text.toString(),
            rua = entradaRua.text.toString(),
            numero = entradaNumero.text.toString(),
            bairro = entradaBairro.text.toString(),
            cidade = entradaCidade.text.toString(),
            uf = entradaUf.text.toString(),
            valorAluguel = entradaValor.text.toString(),
            inquilinoNome = entradaInquilino.text.toString(),
            alugada = grupoSituacao.checkedButtonId == R.id.opcaoAlugada,
            aluguelPago = switchAluguelPago.isChecked,
            iptuPago = switchIptuPago.isChecked,
            aguaPendente = switchAguaPendente.isChecked,
            luzPendente = switchLuzPendente.isChecked,
        )
    }

    private fun salvar() {
        if (salvando) return
        binding.textoErro.visibility = View.GONE
        val dados = try {
            ValidacaoCasa.paraFirestore(lerFormulario(), Calendar.getInstance().get(Calendar.YEAR))
        } catch (e: ErroCasa) {
            mostrarErroCampo(e)
            return
        }

        definirSalvando(true)
        if (modo == Modo.CADASTRAR) {
            val base = CodigoCasa.gerar(dados["bairro"] as String, dados["numero"] as String)
            repositorio.criar(dados)
                .addOnSuccessListener { novo ->
                    definirSalvando(false)
                    val msg = if (novo == base) getString(R.string.casa_cadastrada, novo) else getString(R.string.casa_cadastrada_repetida, base, novo)
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                    codigo = novo
                    modo = Modo.VER
                    binding.secaoFormulario.visibility = View.GONE
                    binding.progressoCasa.visibility = View.VISIBLE
                    escutar()
                }
                .addOnFailureListener { falhaAoSalvar(it) }
        } else {
            repositorio.atualizar(codigo, dados)
                .addOnSuccessListener {
                    definirSalvando(false)
                    Toast.makeText(this, R.string.casa_atualizada, Toast.LENGTH_SHORT).show()
                    modo = Modo.VER
                    casaAtual?.let { mostrar(it) } // o listener traz a versão nova logo em seguida
                }
                .addOnFailureListener { falhaAoSalvar(it) }
        }
    }

    private fun mostrarErroCampo(e: ErroCasa) = with(binding) {
        val campo: TextInputLayout = when (e.campo) {
            CampoCasa.CEP -> campoCep
            CampoCasa.RUA -> campoRua
            CampoCasa.NUMERO -> campoNumero
            CampoCasa.BAIRRO -> campoBairro
            CampoCasa.CIDADE -> campoCidade
            CampoCasa.UF -> campoUf
            CampoCasa.VALOR -> campoValor
        }
        campo.error = e.message
        campo.requestFocus()
    }

    private fun falhaAoSalvar(erro: Exception) {
        definirSalvando(false)
        val semPermissao = (erro as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
            (erro.cause as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        binding.textoErro.setText(if (semPermissao) R.string.erro_salvar_permissao else R.string.erro_salvar)
        binding.textoErro.visibility = View.VISIBLE
    }

    private fun definirSalvando(ativo: Boolean) {
        salvando = ativo
        binding.botaoSalvar.isEnabled = !ativo
        binding.botaoCancelar.isEnabled = !ativo
        binding.botaoSalvar.setText(
            when {
                ativo -> R.string.form_salvando
                modo == Modo.CADASTRAR -> R.string.form_cadastrar
                else -> R.string.form_salvar
            },
        )
    }

    // ---------- Navegação ----------

    /** Na edição, voltar descarta as mudanças e mostra a casa de novo. Nos outros modos fecha a tela. */
    private fun voltar() {
        if (modo == Modo.EDITAR && !salvando) {
            modo = Modo.VER
            casaAtual?.let { mostrar(it) } ?: finish()
        } else {
            finish()
        }
    }

    private fun fecharSemCasa() {
        Toast.makeText(this, R.string.casa_nao_encontrada, Toast.LENGTH_SHORT).show()
        finish()
    }

    override fun onDestroy() {
        escuta?.remove()
        chamadaCep?.cancel()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_CODIGO = "codigo"

        /** Abre os detalhes de uma casa. */
        fun intent(context: Context, codigo: String) =
            Intent(context, CasaActivity::class.java).putExtra(EXTRA_CODIGO, codigo)

        /** Abre o formulário vazio para cadastrar uma casa nova. */
        fun novaCasa(context: Context) = Intent(context, CasaActivity::class.java)
    }
}
