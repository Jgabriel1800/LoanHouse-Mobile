package br.edu.ifpe.loanhouse.ui.inquilino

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
import br.edu.ifpe.loanhouse.data.model.Contrato
import br.edu.ifpe.loanhouse.data.model.Inquilino
import br.edu.ifpe.loanhouse.data.repository.CasaRepository
import br.edu.ifpe.loanhouse.data.repository.ContratoRepository
import br.edu.ifpe.loanhouse.data.repository.InquilinoRepository
import br.edu.ifpe.loanhouse.databinding.ActivityInquilinoBinding
import br.edu.ifpe.loanhouse.databinding.ItemCampoBinding
import br.edu.ifpe.loanhouse.domain.CampoInquilino
import br.edu.ifpe.loanhouse.domain.Cobranca
import br.edu.ifpe.loanhouse.domain.Datas
import br.edu.ifpe.loanhouse.domain.DadosInquilino
import br.edu.ifpe.loanhouse.domain.ErroInquilino
import br.edu.ifpe.loanhouse.domain.Formatos
import br.edu.ifpe.loanhouse.domain.ValidacaoInquilino
import br.edu.ifpe.loanhouse.ui.casa.CasaActivity
import br.edu.ifpe.loanhouse.ui.comum.Gravacao
import br.edu.ifpe.loanhouse.ui.comum.abrirWhatsApp
import br.edu.ifpe.loanhouse.ui.comum.ligar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration

/**
 * Ficha do inquilino, com três modos (igual à CasaActivity):
 *  - VER: dados (CPF escondido, como no site), cônjuge, contratos e WhatsApp;
 *  - EDITAR: formulário preenchido;
 *  - CADASTRAR: formulário vazio, aberto pelo botão da aba Inquilinos.
 * Mesmos campos e validações de web/js/utils/validacao-inquilino.js.
 */
class InquilinoActivity : AppCompatActivity() {

    private enum class Modo { VER, EDITAR, CADASTRAR }

    private lateinit var binding: ActivityInquilinoBinding
    private val repositorio = InquilinoRepository()
    private val contratos = ContratoRepository()
    private var escuta: ListenerRegistration? = null
    private var escutaContratos: ListenerRegistration? = null

    private var id = ""
    private var atual: Inquilino? = null
    private var contratosDoInquilino: List<Contrato> = emptyList()
    private val casasDoInquilino = mutableMapOf<String, Casa>()
    private val casas = CasaRepository()
    private var escutaCasa: ListenerRegistration? = null
    private var modo = Modo.VER
    private var salvando = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        id = intent.getStringExtra(EXTRA_ID).orEmpty()
        binding = ActivityInquilinoBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.setNavigationOnClickListener { voltar() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = voltar()
        })
        binding.botaoEditar.setOnClickListener { atual?.let { abrirFormulario(Modo.EDITAR, it) } }
        binding.botaoExcluir.setOnClickListener { confirmarExclusao() }
        binding.botaoWhatsApp.setOnClickListener { atual?.let { abrirWhatsApp(this, it.telefone, mensagemParaInquilino(it)) } }
        binding.botaoLigar.setOnClickListener { atual?.let { ligar(this, it.telefone) } }
        prepararFormulario()

        if (id.isBlank()) {
            abrirFormulario(Modo.CADASTRAR, null)
        } else {
            binding.progresso.visibility = View.VISIBLE
            escutar()
        }
    }

    // ---------- Ficha ----------

    private fun escutar() {
        escuta?.remove()
        escutaContratos?.remove()
        escuta = repositorio.escutarInquilino(
            id,
            aoReceber = { inquilino ->
                binding.progresso.visibility = View.GONE
                if (inquilino == null) {
                    fechar(R.string.inquilino_nao_encontrado)
                } else {
                    atual = inquilino
                    if (modo == Modo.VER) mostrar(inquilino)
                }
            },
            aoFalhar = { fechar(R.string.inquilino_nao_encontrado) },
        )
        escutaContratos = contratos.escutarContratosDoInquilino(
            id,
            aoReceber = { lista ->
                contratosDoInquilino = lista
                acompanharCasaAtual()
                atual?.let { if (modo == Modo.VER) mostrar(it) }
            },
            aoFalhar = { },
        )
    }

    /** Escuta a casa do contrato ativo, para saber se o aluguel está atrasado. */
    private fun acompanharCasaAtual() {
        val codigo = contratosDoInquilino.firstOrNull { it.status == "ativo" }?.casaId ?: return
        if (casasDoInquilino.containsKey(codigo) || escutaCasa != null) return
        escutaCasa = casas.escutarCasa(codigo, aoReceber = { casa -> casa?.let { casasDoInquilino[codigo] = it } }, aoFalhar = { })
    }

    private fun mostrar(i: Inquilino) = with(binding) {
        toolbar.setTitle(R.string.inquilino_titulo)
        secaoFormulario.visibility = View.GONE
        secaoDetalhes.visibility = View.VISIBLE

        avatar.text = Formatos.iniciais(i.nomeCompleto)
        textoNome.text = i.nomeCompleto
        val ativo = contratosDoInquilino.firstOrNull { it.status == "ativo" }
        textoCasaAtual.text = ativo?.let { getString(R.string.inquilino_mora_em, it.casaId) } ?: getString(R.string.inquilino_sem_casa)
        botaoWhatsApp.isEnabled = ValidacaoInquilino.telefoneValido(i.telefone)
        botaoLigar.isEnabled = botaoWhatsApp.isEnabled

        listaCampos.removeViews(1, listaCampos.childCount - 1)
        campo(R.string.campo_telefone, i.telefone)
        campo(R.string.campo_cpf, ValidacaoInquilino.mascararCpf(i.cpf))
        campo(R.string.campo_rg, ValidacaoInquilino.mascararRg(i.rg))
        campo(R.string.campo_estado_civil, getString(rotuloEstadoCivil(i.estadoCivil)))
        if (i.estadoCivil == "casado") {
            campo(R.string.campo_conjuge_nome, i.conjuge?.nomeCompleto.orEmpty())
            campo(R.string.campo_conjuge_telefone, i.conjuge?.telefone.orEmpty())
        }

        listaContratos.removeViews(1, listaContratos.childCount - 1)
        if (contratosDoInquilino.isEmpty()) {
            linhaContrato(getString(R.string.inquilino_sem_contratos), null)
        } else {
            contratosDoInquilino.forEach { c ->
                val periodo = if (c.status == "ativo") {
                    getString(R.string.contrato_desde, Datas.paraBr(c.dataInicio))
                } else {
                    getString(R.string.contrato_periodo, Datas.paraBr(c.dataInicio), Datas.paraBr(c.dataFim))
                }
                val status = getString(if (c.status == "ativo") R.string.contrato_ativo else R.string.contrato_encerrado)
                linhaContrato("${c.casaId} • $status", "$periodo • ${Formatos.moeda(c.valorAluguel)}", c.casaId)
            }
        }
    }

    /** Se mora numa casa com aluguel atrasado, a mensagem já é a de cobrança. */
    private fun mensagemParaInquilino(i: Inquilino): String {
        val ativo = contratosDoInquilino.firstOrNull { it.status == "ativo" }
        val casa = ativo?.let { c -> casasDoInquilino[c.casaId] }
        return if (ativo != null && casa != null && (casa.situacao == "atrasada" || casa.aluguelAtrasado == true)) {
            Cobranca.mensagem(i.nomeCompleto, ativo.casaId, casa.vencimentoAtrasado)
        } else {
            getString(R.string.mensagem_inquilino, Cobranca.primeiroNome(i.nomeCompleto))
        }
    }

    private fun campo(rotulo: Int, valor: String) {
        val item = ItemCampoBinding.inflate(LayoutInflater.from(this), binding.listaCampos, false)
        item.rotulo.setText(rotulo)
        item.valor.text = valor.ifBlank { "—" }
        binding.listaCampos.addView(item.root)
    }

    /** Linha de contrato. Tocar abre a casa. */
    private fun linhaContrato(titulo: String, detalhe: String?, casaId: String? = null) {
        val item = ItemCampoBinding.inflate(LayoutInflater.from(this), binding.listaContratos, false)
        item.rotulo.text = titulo
        item.valor.text = detalhe ?: "—"
        if (casaId != null) item.root.setOnClickListener { startActivity(CasaActivity.intent(this, casaId)) }
        binding.listaContratos.addView(item.root)
    }

    private fun rotuloEstadoCivil(valor: String) = when (valor) {
        "casado" -> R.string.estado_casado
        "divorciado" -> R.string.estado_divorciado
        "viuvo" -> R.string.estado_viuvo
        else -> R.string.estado_solteiro
    }

    /** Não deixa apagar quem ainda está morando numa casa: primeiro encerra o contrato. */
    private fun confirmarExclusao() {
        val i = atual ?: return
        if (contratosDoInquilino.any { it.status == "ativo" }) {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.inquilino_excluir_bloqueado_titulo)
                .setMessage(R.string.inquilino_excluir_bloqueado)
                .setPositiveButton(R.string.ok, null)
                .show()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.inquilino_excluir_titulo, i.nomeCompleto))
            .setMessage(R.string.excluir_mensagem)
            .setNegativeButton(R.string.cancelar, null)
            .setPositiveButton(R.string.excluir_confirmar) { _, _ ->
                escuta?.remove()
                repositorio.excluir(id)
                    .addOnSuccessListener { finish() }
                    .addOnFailureListener {
                        Toast.makeText(this, R.string.erro_excluir, Toast.LENGTH_LONG).show()
                        escutar()
                    }
            }
            .show()
    }

    // ---------- Formulário ----------

    private fun prepararFormulario() = with(binding) {
        entradaNome.doAfterTextChanged { campoNome.error = null }
        entradaCpf.doAfterTextChanged { campoCpf.error = null }
        entradaTelefone.doAfterTextChanged { campoTelefone.error = null }
        entradaConjugeNome.doAfterTextChanged { campoConjugeNome.error = null }
        entradaConjugeCpf.doAfterTextChanged { campoConjugeCpf.error = null }
        entradaConjugeTelefone.doAfterTextChanged { campoConjugeTelefone.error = null }
        grupoEstadoCivil.setOnCheckedStateChangeListener { _, _ ->
            secaoConjuge.visibility = if (estadoCivilEscolhido() == "casado") View.VISIBLE else View.GONE
        }
        botaoSalvar.setOnClickListener { salvar() }
        botaoCancelar.setOnClickListener { voltar() }
    }

    private fun estadoCivilEscolhido() = when (binding.grupoEstadoCivil.checkedChipId) {
        R.id.estadoCasado -> "casado"
        R.id.estadoDivorciado -> "divorciado"
        R.id.estadoViuvo -> "viuvo"
        else -> "solteiro"
    }

    private fun abrirFormulario(novoModo: Modo, i: Inquilino?) = with(binding) {
        modo = novoModo
        secaoDetalhes.visibility = View.GONE
        secaoFormulario.visibility = View.VISIBLE
        textoErro.visibility = View.GONE
        todosOsCampos().forEach { it.error = null }
        toolbar.setTitle(if (novoModo == Modo.CADASTRAR) R.string.inquilino_cadastro_titulo else R.string.inquilino_editar_titulo)
        botaoSalvar.setText(if (novoModo == Modo.CADASTRAR) R.string.inquilinos_cadastrar else R.string.form_salvar)

        entradaNome.setText(i?.nomeCompleto.orEmpty())
        entradaCpf.setText(i?.cpf.orEmpty())
        entradaRg.setText(i?.rg.orEmpty())
        entradaTelefone.setText(i?.telefone.orEmpty())
        entradaConjugeNome.setText(i?.conjuge?.nomeCompleto.orEmpty())
        entradaConjugeCpf.setText(i?.conjuge?.cpf.orEmpty())
        entradaConjugeTelefone.setText(i?.conjuge?.telefone.orEmpty())
        grupoEstadoCivil.check(
            when (i?.estadoCivil) {
                "casado" -> R.id.estadoCasado
                "divorciado" -> R.id.estadoDivorciado
                "viuvo" -> R.id.estadoViuvo
                else -> R.id.estadoSolteiro
            },
        )
        secaoConjuge.visibility = if (i?.estadoCivil == "casado") View.VISIBLE else View.GONE
        if (novoModo == Modo.CADASTRAR) entradaNome.requestFocus()
    }

    private fun todosOsCampos(): List<TextInputLayout> = with(binding) {
        listOf(campoNome, campoCpf, campoRg, campoTelefone, campoConjugeNome, campoConjugeCpf, campoConjugeTelefone)
    }

    private fun lerFormulario() = with(binding) {
        DadosInquilino(
            nomeCompleto = entradaNome.text.toString(),
            cpf = entradaCpf.text.toString(),
            rg = entradaRg.text.toString(),
            telefone = entradaTelefone.text.toString(),
            estadoCivil = estadoCivilEscolhido(),
            conjugeNome = entradaConjugeNome.text.toString(),
            conjugeCpf = entradaConjugeCpf.text.toString(),
            conjugeTelefone = entradaConjugeTelefone.text.toString(),
        )
    }

    private fun salvar() {
        if (salvando) return
        binding.textoErro.visibility = View.GONE
        val dados = try {
            ValidacaoInquilino.paraFirestore(lerFormulario())
        } catch (e: ErroInquilino) {
            mostrarErroCampo(e)
            return
        }
        definirSalvando(true)
        if (modo == Modo.CADASTRAR) {
            Gravacao.acompanhar(
                this,
                repositorio.criar(dados),
                aoGravar = { novoId ->
                    definirSalvando(false)
                    Toast.makeText(this, R.string.inquilino_cadastrado, Toast.LENGTH_SHORT).show()
                    id = novoId
                    modo = Modo.VER
                    binding.secaoFormulario.visibility = View.GONE
                    binding.progresso.visibility = View.VISIBLE
                    escutar()
                },
                semInternet = { finish() }, // volta para a lista, onde o inquilino novo já aparece
                aoFalhar = { falhaAoSalvar(it) },
            )
        } else {
            val concluir = {
                definirSalvando(false)
                modo = Modo.VER
                atual?.let { mostrar(it) }
                Unit
            }
            Gravacao.acompanhar(
                this,
                repositorio.atualizar(id, dados),
                aoGravar = {
                    concluir()
                    Toast.makeText(this, R.string.casa_atualizada, Toast.LENGTH_SHORT).show()
                },
                semInternet = concluir,
                aoFalhar = { falhaAoSalvar(it) },
            )
        }
    }

    private fun mostrarErroCampo(e: ErroInquilino) = with(binding) {
        val campo = when (e.campo) {
            CampoInquilino.NOME -> campoNome
            CampoInquilino.CPF -> campoCpf
            CampoInquilino.TELEFONE -> campoTelefone
            CampoInquilino.CONJUGE_NOME -> campoConjugeNome
            CampoInquilino.CONJUGE_CPF -> campoConjugeCpf
            CampoInquilino.CONJUGE_TELEFONE -> campoConjugeTelefone
        }
        campo.error = e.message
        campo.requestFocus()
    }

    private fun falhaAoSalvar(erro: Exception) {
        definirSalvando(false)
        val semPermissao = (erro as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
            (erro.cause as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        binding.textoErro.setText(if (semPermissao) R.string.erro_salvar_permissao_geral else R.string.erro_salvar)
        binding.textoErro.visibility = View.VISIBLE
    }

    private fun definirSalvando(ativo: Boolean) {
        salvando = ativo
        binding.botaoSalvar.isEnabled = !ativo
        binding.botaoCancelar.isEnabled = !ativo
        binding.botaoSalvar.setText(
            when {
                ativo -> R.string.form_salvando
                modo == Modo.CADASTRAR -> R.string.inquilinos_cadastrar
                else -> R.string.form_salvar
            },
        )
    }

    // ---------- Navegação ----------

    private fun voltar() {
        if (modo == Modo.EDITAR && !salvando) {
            modo = Modo.VER
            atual?.let { mostrar(it) } ?: finish()
        } else {
            finish()
        }
    }

    private fun fechar(mensagem: Int) {
        Toast.makeText(this, mensagem, Toast.LENGTH_SHORT).show()
        finish()
    }

    override fun onDestroy() {
        escuta?.remove()
        escutaContratos?.remove()
        escutaCasa?.remove()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_ID = "inquilinoId"

        fun intent(context: Context, id: String) = Intent(context, InquilinoActivity::class.java).putExtra(EXTRA_ID, id)

        fun novo(context: Context) = Intent(context, InquilinoActivity::class.java)
    }
}
