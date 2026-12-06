package br.edu.ifpe.loanhouse.ui.casa

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.TextViewCompat
import androidx.core.widget.doAfterTextChanged
import br.edu.ifpe.loanhouse.R
import br.edu.ifpe.loanhouse.data.model.Casa
import br.edu.ifpe.loanhouse.data.model.Contrato
import br.edu.ifpe.loanhouse.data.model.Inquilino
import br.edu.ifpe.loanhouse.data.model.Pagamento
import br.edu.ifpe.loanhouse.data.remote.EnderecoViaCep
import br.edu.ifpe.loanhouse.data.remote.ViaCep
import br.edu.ifpe.loanhouse.data.repository.CasaRepository
import br.edu.ifpe.loanhouse.data.repository.ContratoRepository
import br.edu.ifpe.loanhouse.data.repository.InquilinoRepository
import br.edu.ifpe.loanhouse.databinding.ActivityCasaBinding
import br.edu.ifpe.loanhouse.databinding.DialogEncerrarBinding
import br.edu.ifpe.loanhouse.databinding.DialogVincularBinding
import br.edu.ifpe.loanhouse.databinding.ItemCampoBinding
import br.edu.ifpe.loanhouse.databinding.ItemMensalidadeBinding
import br.edu.ifpe.loanhouse.domain.CampoContrato
import br.edu.ifpe.loanhouse.domain.Cobranca
import br.edu.ifpe.loanhouse.domain.CampoCasa
import br.edu.ifpe.loanhouse.domain.CodigoCasa
import br.edu.ifpe.loanhouse.domain.DadosCasa
import br.edu.ifpe.loanhouse.domain.DadosContrato
import br.edu.ifpe.loanhouse.domain.Datas
import br.edu.ifpe.loanhouse.domain.EncerramentoContrato
import br.edu.ifpe.loanhouse.domain.ErroCasa
import br.edu.ifpe.loanhouse.domain.ErroContrato
import br.edu.ifpe.loanhouse.domain.Formatos
import br.edu.ifpe.loanhouse.domain.Mensalidade
import br.edu.ifpe.loanhouse.domain.Mensalidades
import br.edu.ifpe.loanhouse.domain.Pendencias
import br.edu.ifpe.loanhouse.domain.StatusMensalidade
import br.edu.ifpe.loanhouse.domain.TipoPendencia
import br.edu.ifpe.loanhouse.domain.ValidacaoCasa
import br.edu.ifpe.loanhouse.domain.ValidacaoContrato
import br.edu.ifpe.loanhouse.ui.comum.Gravacao
import br.edu.ifpe.loanhouse.ui.comum.abrirWhatsApp
import br.edu.ifpe.loanhouse.ui.comum.ligar
import br.edu.ifpe.loanhouse.ui.comum.mostrarBadge
import br.edu.ifpe.loanhouse.ui.comum.mostrarPendencias
import br.edu.ifpe.loanhouse.ui.comum.pintar
import br.edu.ifpe.loanhouse.ui.inquilino.InquilinoActivity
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
 * No modo VER, o quadro "Inquilino e pagamentos" vincula um inquilino à casa (cria o contrato)
 * e registra o pagamento de cada mensalidade.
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
    private var temContrato = false

    // Contrato e pagamentos da casa
    private val contratos = ContratoRepository()
    private val inquilinos = InquilinoRepository()
    private var escutaContrato: ListenerRegistration? = null
    private var escutaPagamentos: ListenerRegistration? = null
    private var contratoEscutado: String? = null
    private var contrato: Contrato? = null
    private var pagamentos: List<Pagamento> = emptyList()
    private var pagamentosCarregados = false
    private var mensalidades: List<Mensalidade> = emptyList()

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
        binding.botaoVincular.setOnClickListener { abrirVincular() }
        binding.botaoWhatsAppCasa.setOnClickListener { casaAtual?.let { abrirWhatsApp(this, telefoneDoInquilino(it), mensagemDeContato(it)) } }
        binding.botaoLigarCasa.setOnClickListener { casaAtual?.let { ligar(this, telefoneDoInquilino(it)) } }
        binding.botaoEncerrar.setOnClickListener { abrirEncerrar() }
        binding.botaoVerInquilino.setOnClickListener {
            contrato?.let { startActivity(InquilinoActivity.intent(this, it.inquilinoId)) }
        }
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
        acompanharContrato(casa)
        mostrarContrato()
    }

    // ---------- Inquilino e pagamentos ----------

    /** Liga (ou troca) os listeners do contrato ativo e dos pagamentos dele. */
    private fun acompanharContrato(casa: Casa) {
        val id = casa.contratoAtivoId?.takeIf { it.isNotBlank() }
        if (id == contratoEscutado) return
        escutaContrato?.remove()
        escutaPagamentos?.remove()
        contratoEscutado = id
        contrato = null
        pagamentos = emptyList()
        pagamentosCarregados = false
        mensalidades = emptyList()
        if (id == null) return
        escutaContrato = contratos.escutarContrato(
            id,
            aoReceber = { c ->
                contrato = c
                recalcularMensalidades()
            },
            aoFalhar = { },
        )
        escutaPagamentos = contratos.escutarPagamentos(
            id,
            aoReceber = { lista ->
                pagamentos = lista
                pagamentosCarregados = true
                recalcularMensalidades()
            },
            aoFalhar = { },
        )
    }

    private fun recalcularMensalidades() {
        val c = contrato
        mensalidades = c?.let { Mensalidades.montar(it, pagamentos, Datas.hoje()) }.orEmpty()
        sincronizarSituacao(c)
        if (modo == Modo.VER) mostrarContrato()
    }

    /** Se venceu mensalidade sem pagamento (ou foi paga pelo site), deixa a casa com a situação certa. */
    private fun sincronizarSituacao(c: Contrato?) {
        val casa = casaAtual ?: return
        if (!pagamentosCarregados || c == null || c.status != "ativo" || c.id != casa.contratoAtivoId) return
        val situacao = Mensalidades.situacaoDaCasa(mensalidades)
        val atrasada = situacao == "atrasada"
        if (casa.situacao != situacao || (casa.aluguelAtrasado == true) != atrasada) {
            contratos.atualizarSituacaoDaCasa(casa.codigo, mensalidades)
        }
    }

    private fun mostrarContrato() = with(binding) {
        val casa = casaAtual ?: return@with
        val c = contrato
        listaMensalidades.removeAllViews()
        botaoVincular.visibility = View.GONE
        botaoVerInquilino.visibility = View.GONE
        botaoEncerrar.visibility = View.GONE
        linhaContato.visibility = if (casa.situacao != "vaga" && Cobranca.numeroLigacao(telefoneDoInquilino(casa)) != null) View.VISIBLE else View.GONE
        botaoWhatsAppCasa.setText(if (estaAtrasada(casa)) R.string.contato_cobrar else R.string.contato_whatsapp)
        tituloMensalidades.visibility = View.GONE

        when {
            casa.contratoAtivoId.isNullOrBlank() && casa.situacao == "vaga" -> {
                textoContrato.setText(R.string.contrato_vaga)
                botaoVincular.visibility = View.VISIBLE
            }
            casa.contratoAtivoId.isNullOrBlank() -> textoContrato.setText(R.string.contrato_sem_registro)
            c == null || !pagamentosCarregados -> textoContrato.setText(R.string.contrato_carregando)
            else -> {
                textoContrato.text = getString(
                    R.string.contrato_resumo,
                    c.inquilinoNome.ifBlank { casa.inquilinoNome.orEmpty() },
                    c.diaVencimento.toInt(),
                    Datas.paraBr(c.dataInicio),
                    Formatos.moeda(c.valorAluguel),
                )
                botaoVerInquilino.visibility = View.VISIBLE
                botaoEncerrar.visibility = View.VISIBLE
                tituloMensalidades.visibility = View.VISIBLE
                if (mensalidades.isEmpty()) {
                    val vazio = android.widget.TextView(this@CasaActivity)
                    vazio.setText(R.string.mensalidades_nenhuma)
                    vazio.setTextColor(ContextCompat.getColor(this@CasaActivity, R.color.texto_suave))
                    listaMensalidades.addView(vazio)
                }
                mensalidades.take(MESES_NA_TELA).forEach { linhaMensalidade(it) }
            }
        }
    }

    private fun telefoneDoInquilino(casa: Casa): String =
        contrato?.inquilinoTelefone?.takeIf { it.isNotBlank() } ?: casa.inquilinoTelefone.orEmpty()

    private fun estaAtrasada(casa: Casa): Boolean =
        mensalidades.any { it.status == StatusMensalidade.ATRASADO } || TipoPendencia.ALUGUEL in Pendencias.listar(casa)

    /** Com aluguel atrasado, a mensagem de cobrança das regras de negócio; senão, só um olá. */
    private fun mensagemDeContato(casa: Casa): String {
        val nome = contrato?.inquilinoNome?.takeIf { it.isNotBlank() } ?: casa.inquilinoNome
        return if (estaAtrasada(casa)) {
            Cobranca.mensagem(nome, casa.codigo, Mensalidades.vencimentoAtrasado(mensalidades) ?: casa.vencimentoAtrasado)
        } else {
            getString(R.string.mensagem_inquilino, Cobranca.primeiroNome(nome).ifBlank { "tudo bem" })
        }
    }

    private fun linhaMensalidade(m: Mensalidade) {
        val item = ItemMensalidadeBinding.inflate(LayoutInflater.from(this), binding.listaMensalidades, false)
        val (cor, fundo, rotulo, icone) = when (m.status) {
            StatusMensalidade.PAGO -> listOf(R.color.verde, R.color.verde_fundo, R.string.mensalidade_paga, R.drawable.ic_ok)
            StatusMensalidade.ATRASADO -> listOf(R.color.vermelho, R.color.vermelho_fundo, R.string.mensalidade_atrasada, R.drawable.ic_alerta)
            StatusMensalidade.PENDENTE -> listOf(R.color.cinza, R.color.cinza_fundo, R.string.mensalidade_pendente, R.drawable.ic_calendario)
        }
        val corInt = ContextCompat.getColor(this, cor)
        item.textoReferencia.text = Datas.referenciaBr(m.referencia)
        item.textoVencimento.text = getString(R.string.mensalidade_vence, Datas.paraBr(m.vencimento), Formatos.moeda(m.valor))
        item.textoStatus.setText(rotulo)
        item.textoStatus.setTextColor(corInt)
        item.textoStatus.background = GradientDrawable().apply {
            cornerRadius = resources.getDimension(R.dimen.raio_botao)
            setColor(ContextCompat.getColor(this@CasaActivity, fundo))
        }
        item.textoStatus.setCompoundDrawablesRelativeWithIntrinsicBounds(icone, 0, 0, 0)
        TextViewCompat.setCompoundDrawableTintList(item.textoStatus, ColorStateList.valueOf(corInt))
        item.cartaoMensalidade.strokeColor = ContextCompat.getColor(
            this,
            if (m.status == StatusMensalidade.ATRASADO) R.color.vermelho_borda else R.color.borda,
        )
        item.cartaoMensalidade.setCardBackgroundColor(
            ContextCompat.getColor(this, if (m.status == StatusMensalidade.ATRASADO) R.color.vermelho_fundo else R.color.fundo),
        )
        item.botaoPagar.visibility = if (m.status == StatusMensalidade.PAGO) View.GONE else View.VISIBLE
        item.botaoPagar.setOnClickListener { confirmarPagamento(m) }
        binding.listaMensalidades.addView(item.root)
    }

    private fun confirmarPagamento(m: Mensalidade) {
        val c = contrato ?: return
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.pagamento_titulo, Datas.referenciaBr(m.referencia)))
            .setMessage(getString(R.string.pagamento_mensagem, Formatos.moeda(m.valor), c.inquilinoNome, Datas.paraBr(m.vencimento)))
            .setNegativeButton(R.string.cancelar, null)
            .setPositiveButton(R.string.pagamento_confirmar) { _, _ ->
                contratos.registrarPagamento(c, m, mensalidades)
                    .addOnSuccessListener { Toast.makeText(this, R.string.pagamento_registrado, Toast.LENGTH_SHORT).show() }
                    .addOnFailureListener { Toast.makeText(this, R.string.erro_salvar, Toast.LENGTH_LONG).show() }
            }
            .show()
    }

    /** Janela de encerrar o contrato (saída do inquilino). A casa volta a ficar vaga. */
    private fun abrirEncerrar() {
        val c = contrato ?: return
        val casa = casaAtual
        val d = DialogEncerrarBinding.inflate(layoutInflater)
        d.textoEncerrar.text = getString(R.string.encerrar_texto, c.inquilinoNome, c.casaId, Datas.paraBr(c.dataInicio))
        d.entradaDataFim.setText(Datas.paraBr(Datas.hoje()))

        val dialogo = MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.encerrar_titulo, c.casaId))
            .setView(d.root)
            .setNegativeButton(R.string.cancelar, null)
            .setPositiveButton(R.string.encerrar_confirmar, null)
            .show()
        dialogo.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener { botao ->
            d.campoDataFim.error = null
            val dados = try {
                EncerramentoContrato.paraFirestore(
                    d.entradaDataFim.text.toString(),
                    c.dataInicio,
                    d.grupoAlugaria.checkedButtonId == R.id.opcaoSim,
                    d.entradaComentario.text.toString(),
                    Datas.hoje(),
                )
            } catch (e: IllegalArgumentException) {
                d.campoDataFim.error = e.message
                return@setOnClickListener
            }
            botao.isEnabled = false
            contratos.encerrar(c, casa, dados)
                .addOnSuccessListener {
                    dialogo.dismiss()
                    Toast.makeText(this, getString(R.string.encerrar_ok, c.casaId), Toast.LENGTH_LONG).show()
                }
                .addOnFailureListener {
                    botao.isEnabled = true
                    Toast.makeText(this, R.string.erro_salvar, Toast.LENGTH_LONG).show()
                }
        }
    }

    /** Janela de vincular: busca os inquilinos e abre o formulário do contrato. */
    private fun abrirVincular() {
        val casa = casaAtual ?: return
        binding.botaoVincular.isEnabled = false
        inquilinos.listar()
            .addOnSuccessListener { lista ->
                binding.botaoVincular.isEnabled = true
                if (lista.isEmpty()) {
                    MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.vincular_sem_inquilinos_titulo)
                        .setMessage(R.string.vincular_sem_inquilinos)
                        .setNegativeButton(R.string.cancelar, null)
                        .setPositiveButton(R.string.inquilinos_cadastrar) { _, _ -> startActivity(InquilinoActivity.novo(this)) }
                        .show()
                } else {
                    mostrarDialogoVincular(casa, lista)
                }
            }
            .addOnFailureListener {
                binding.botaoVincular.isEnabled = true
                Toast.makeText(this, R.string.inquilinos_erro, Toast.LENGTH_LONG).show()
            }
    }

    private fun mostrarDialogoVincular(casa: Casa, lista: List<Inquilino>) {
        val d = DialogVincularBinding.inflate(layoutInflater)
        var escolhido: Inquilino? = null
        d.entradaInquilino.setAdapter(ArrayAdapter(this, android.R.layout.simple_list_item_1, lista.map { it.nomeCompleto }))
        d.entradaInquilino.setOnItemClickListener { _, _, posicao, _ ->
            escolhido = lista[posicao]
            d.campoInquilino.error = null
        }
        d.entradaValor.setText(casa.valorExibido.takeIf { it > 0 }?.let { String.format(Locale.US, "%.2f", it) }.orEmpty())
        d.entradaDia.setText("5")
        d.entradaInicio.setText(Datas.paraBr(Datas.hoje()))

        val dialogo = MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.vincular_titulo, casa.codigo))
            .setView(d.root)
            .setNegativeButton(R.string.cancelar, null)
            .setPositiveButton(R.string.contrato_vincular, null)
            .show()
        // O botão só fecha a janela se os dados estiverem certos
        dialogo.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            listOf(d.campoInquilino, d.campoValor, d.campoDia, d.campoInicio).forEach { it.error = null }
            val inquilino = escolhido
            val dados = try {
                ValidacaoContrato.normalizar(
                    casa.codigo,
                    inquilino?.id,
                    DadosContrato(d.entradaValor.text.toString(), d.entradaDia.text.toString(), d.entradaInicio.text.toString()),
                )
            } catch (e: ErroContrato) {
                when (e.campo) {
                    CampoContrato.INQUILINO -> d.campoInquilino
                    CampoContrato.VALOR -> d.campoValor
                    CampoContrato.DIA -> d.campoDia
                    CampoContrato.DATA -> d.campoInicio
                }.error = e.message
                return@setOnClickListener
            }
            it.isEnabled = false
            contratos.vincular(casa, inquilino!!, dados)
                .addOnSuccessListener {
                    dialogo.dismiss()
                    Toast.makeText(this, getString(R.string.vincular_ok, inquilino.nomeCompleto, casa.codigo), Toast.LENGTH_LONG).show()
                }
                .addOnFailureListener {
                    it.printStackTrace()
                    dialogo.getButton(android.content.DialogInterface.BUTTON_POSITIVE).isEnabled = true
                    Toast.makeText(this, R.string.erro_salvar, Toast.LENGTH_LONG).show()
                }
        }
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
        temContrato = !casa?.contratoAtivoId.isNullOrBlank()
        grupoSituacao.check(if (alugada) R.id.opcaoAlugada else R.id.opcaoVaga)
        opcaoVaga.isEnabled = !temContrato
        opcaoAlugada.isEnabled = !temContrato
        entradaInquilino.isEnabled = !temContrato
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
        // Com contrato, o aluguel pago é marcado pelas mensalidades, no quadro "Inquilino e pagamentos"
        switchAluguelPago.isEnabled = alugada && !temContrato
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

    /** Só sobrescreve o que o ViaCEP trouxe. CEP geral de cidade pequena vem sem rua e bairro. */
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
            Gravacao.acompanhar(
                this,
                repositorio.criar(dados),
                aoGravar = { novo ->
                    definirSalvando(false)
                    val msg = if (novo == base) getString(R.string.casa_cadastrada, novo) else getString(R.string.casa_cadastrada_repetida, base, novo)
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                    codigo = novo
                    modo = Modo.VER
                    binding.secaoFormulario.visibility = View.GONE
                    binding.progressoCasa.visibility = View.VISIBLE
                    escutar()
                },
                semInternet = { finish() }, // volta para a lista, onde a casa nova já aparece
                aoFalhar = { falhaAoSalvar(it) },
            )
        } else {
            val concluir = {
                definirSalvando(false)
                modo = Modo.VER
                casaAtual?.let { mostrar(it) } // o listener traz a versão nova logo em seguida
                Unit
            }
            Gravacao.acompanhar(
                this,
                repositorio.atualizar(codigo, dados),
                aoGravar = {
                    concluir()
                    Toast.makeText(this, R.string.casa_atualizada, Toast.LENGTH_SHORT).show()
                },
                semInternet = concluir,
                aoFalhar = { falhaAoSalvar(it) },
            )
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
            CampoCasa.INQUILINO -> campoInquilino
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
        escutaContrato?.remove()
        escutaPagamentos?.remove()
        chamadaCep?.cancel()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_CODIGO = "codigo"
        private const val MESES_NA_TELA = 12

        /** Abre os detalhes de uma casa. */
        fun intent(context: Context, codigo: String) =
            Intent(context, CasaActivity::class.java).putExtra(EXTRA_CODIGO, codigo)

        /** Abre o formulário vazio para cadastrar uma casa nova. */
        fun novaCasa(context: Context) = Intent(context, CasaActivity::class.java)
    }
}
