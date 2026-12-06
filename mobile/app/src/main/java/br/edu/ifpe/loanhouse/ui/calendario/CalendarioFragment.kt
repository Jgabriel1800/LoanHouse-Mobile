package br.edu.ifpe.loanhouse.ui.calendario

import android.content.DialogInterface
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import br.edu.ifpe.loanhouse.R
import br.edu.ifpe.loanhouse.ui.comum.Gravacao
import br.edu.ifpe.loanhouse.data.model.Casa
import br.edu.ifpe.loanhouse.data.model.Contrato
import br.edu.ifpe.loanhouse.data.model.Evento
import br.edu.ifpe.loanhouse.data.model.Pagamento
import br.edu.ifpe.loanhouse.data.repository.CasaRepository
import br.edu.ifpe.loanhouse.data.repository.ContratoRepository
import br.edu.ifpe.loanhouse.data.repository.EventoRepository
import br.edu.ifpe.loanhouse.databinding.DialogEventoBinding
import br.edu.ifpe.loanhouse.databinding.FragmentCalendarioBinding
import br.edu.ifpe.loanhouse.databinding.ItemEventoDiaBinding
import br.edu.ifpe.loanhouse.domain.Calendario
import br.edu.ifpe.loanhouse.domain.CampoEvento
import br.edu.ifpe.loanhouse.domain.Datas
import br.edu.ifpe.loanhouse.domain.ErroEvento
import br.edu.ifpe.loanhouse.domain.Formatos
import br.edu.ifpe.loanhouse.domain.ItemDia
import br.edu.ifpe.loanhouse.domain.StatusMensalidade
import br.edu.ifpe.loanhouse.domain.ValidacaoEvento
import br.edu.ifpe.loanhouse.domain.VencimentoDia
import br.edu.ifpe.loanhouse.ui.casa.CasaActivity
import br.edu.ifpe.loanhouse.ui.comum.preencher
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.firestore.ListenerRegistration

/**
 * Aba Calendário (Sprint 5): o mês em grade com
 *  - os vencimentos de aluguel de cada contrato ativo (pago, atrasado ou a vencer), calculados
 *    dos contratos e pagamentos, como o site faz;
 *  - os eventos da coleção "eventos" (visitas e compromissos), que dá para criar, editar e excluir.
 * Tudo em tempo real: o que mudar no site aparece aqui sozinho.
 */
class CalendarioFragment : Fragment() {

    private var _binding: FragmentCalendarioBinding? = null
    private val binding get() = _binding!!

    private val contratosRepo = ContratoRepository()
    private val eventosRepo = EventoRepository()
    private val casasRepo = CasaRepository()

    private var escutaContratos: ListenerRegistration? = null
    private var escutaPagamentos: ListenerRegistration? = null
    private var escutaEventos: ListenerRegistration? = null
    private var escutaCasas: ListenerRegistration? = null

    private var contratos: List<Contrato> = emptyList()
    private var pagamentos: List<Pagamento> = emptyList()
    private var todosEventos: List<Evento> = emptyList()
    private var eventos: List<Evento> = emptyList()
    private var casas: List<Casa> = emptyList()
    private var vencimentos: List<VencimentoDia> = emptyList()

    private val hoje = Datas.hoje()
    private var ano = hoje.take(4).toInt()
    private var mes = hoje.substring(5, 7).toInt()
    private var selecionado = hoje

    private val adapter = DiaAdapter { data ->
        selecionado = data
        mostrar()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentCalendarioBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        savedInstanceState?.getString(ESTADO_DIA)?.takeIf { Datas.valida(it) }?.let {
            selecionado = it
            ano = it.take(4).toInt()
            mes = it.substring(5, 7).toInt()
        }
        binding.cabecalho.preencher(getString(R.string.nav_calendario))
        binding.gradeDias.layoutManager = GridLayoutManager(requireContext(), 7)
        binding.gradeDias.adapter = adapter
        binding.botaoMesAnterior.setOnClickListener { trocarMes(-1) }
        binding.botaoProximoMes.setOnClickListener { trocarMes(1) }
        binding.botaoNovoEvento.setOnClickListener { abrirEvento(null) }

        escutaContratos = contratosRepo.escutarContratosAtivos(
            aoReceber = { lista ->
                contratos = lista
                _binding?.let { mostrar() }
            },
            aoFalhar = { },
        )
        escutaCasas = casasRepo.escutarCasas(aoReceber = { casas = it }, aoFalhar = { })
        escutaEventos = eventosRepo.escutarTodos(
            aoReceber = { lista ->
                todosEventos = lista
                _binding?.let {
                    binding.progresso.visibility = View.GONE
                    mostrar()
                }
            },
            aoFalhar = { _binding?.let { binding.progresso.visibility = View.GONE } },
        )
        escutarMes()
    }

    private fun trocarMes(delta: Int) {
        val (a, m) = Calendario.somarMes(ano, mes, delta)
        ano = a
        mes = m
        // No mês de hoje, seleciona hoje; nos outros, o dia 1
        selecionado = if (Calendario.referencia(a, m) == hoje.take(7)) hoje else Calendario.data(a, m, 1)
        escutarMes()
    }

    /** Troca os listeners de pagamentos e eventos para o mês mostrado. */
    private fun escutarMes() {
        escutaPagamentos?.remove()
        pagamentos = emptyList()
        mostrar()
        escutaPagamentos = contratosRepo.escutarPagamentosDoMes(
            Calendario.referencia(ano, mes),
            aoReceber = { lista ->
                pagamentos = lista
                _binding?.let { mostrar() }
            },
            aoFalhar = { },
        )
    }

    private fun mostrar() {
        vencimentos = Calendario.vencimentosDoMes(contratos, pagamentos, ano, mes, hoje)
        eventos = Calendario.eventosDoMes(todosEventos, ano, mes)
        binding.textoMes.text = Calendario.nomeMes(ano, mes)
        val atrasados = vencimentos.count { it.status == StatusMensalidade.ATRASADO }
        binding.textoResumoMes.text = getString(
            R.string.calendario_resumo,
            Formatos.contagem(vencimentos.size, "vencimento", "vencimentos"),
            Formatos.contagem(atrasados, "atrasado", "atrasados"),
            Formatos.contagem(eventos.size, "evento", "eventos"),
        )

        adapter.submitList(
            Calendario.grade(ano, mes).mapIndexed { i, dia ->
                val data = dia?.let { Calendario.data(ano, mes, it) }
                CelulaDia(
                    posicao = i,
                    dia = dia,
                    data = data,
                    hoje = data == hoje,
                    selecionado = data == selecionado,
                    pontos = data?.let { pontosDo(it) }.orEmpty(),
                )
            },
        )
        mostrarDia()
    }

    private fun pontosDo(data: String): List<Int> =
        vencimentos.filter { it.data == data }.map { corDo(it.status) } +
            eventos.filter { it.dia == data }.map { R.color.texto }

    private fun corDo(status: StatusMensalidade) = when (status) {
        StatusMensalidade.PAGO -> R.color.verde
        StatusMensalidade.ATRASADO -> R.color.vermelho
        StatusMensalidade.PENDENTE -> R.color.azul
    }

    /** Lista do dia escolhido. */
    private fun mostrarDia() {
        binding.textoDia.text = getString(R.string.calendario_dia, Datas.paraBr(selecionado))
        binding.listaDia.removeAllViews()
        val itens = Calendario.itensDoDia(selecionado, vencimentos, eventos)
        if (itens.isEmpty()) {
            val vazio = android.widget.TextView(requireContext())
            vazio.setText(R.string.calendario_dia_vazio)
            vazio.setTextColor(ContextCompat.getColor(requireContext(), R.color.texto_suave))
            vazio.setPadding(0, 16, 0, 0)
            binding.listaDia.addView(vazio)
            return
        }
        itens.forEach { item ->
            when (item) {
                is ItemDia.Vencimento -> linhaVencimento(item.v)
                is ItemDia.Compromisso -> linhaEvento(item.e)
            }
        }
    }

    private fun linhaVencimento(v: VencimentoDia) {
        val b = ItemEventoDiaBinding.inflate(layoutInflater, binding.listaDia, false)
        val cor = ContextCompat.getColor(requireContext(), corDo(v.status))
        b.iconeItem.setImageResource(R.drawable.ic_casa)
        b.iconeItem.imageTintList = ColorStateList.valueOf(cor)
        b.textoTitulo.text = getString(R.string.calendario_vencimento, v.casaId)
        b.textoDetalhe.text = "${v.inquilino.ifBlank { "—" }} • ${Formatos.moeda(v.valor)}"
        b.textoStatus.setText(
            when (v.status) {
                StatusMensalidade.PAGO -> R.string.mensalidade_paga
                StatusMensalidade.ATRASADO -> R.string.mensalidade_atrasada
                StatusMensalidade.PENDENTE -> R.string.mensalidade_pendente
            },
        )
        selo(b, cor, if (v.status == StatusMensalidade.ATRASADO) R.color.vermelho_fundo else if (v.status == StatusMensalidade.PAGO) R.color.verde_fundo else R.color.azul_claro)
        b.cartaoItem.setOnClickListener { startActivity(CasaActivity.intent(requireContext(), v.casaId)) }
        binding.listaDia.addView(b.root)
    }

    private fun linhaEvento(e: Evento) {
        val b = ItemEventoDiaBinding.inflate(layoutInflater, binding.listaDia, false)
        val cor = ContextCompat.getColor(requireContext(), R.color.texto)
        b.iconeItem.setImageResource(if (e.tipo == "visita") R.drawable.ic_pessoa else if (e.tipo == "manutencao") R.drawable.ic_recursos else R.drawable.ic_calendario)
        b.iconeItem.imageTintList = ColorStateList.valueOf(cor)
        b.textoTitulo.text = e.titulo
        b.textoDetalhe.text = listOfNotNull(
            e.hora?.ifBlank { null },
            e.casaId?.ifBlank { null },
            e.descricao?.ifBlank { null },
        ).joinToString(" • ").ifBlank { getString(R.string.calendario_sem_detalhes) }
        b.textoStatus.setText(rotuloTipo(e.tipo))
        selo(b, cor, R.color.cinza_fundo)
        b.cartaoItem.setOnClickListener { abrirEvento(e) }
        binding.listaDia.addView(b.root)
    }

    private fun selo(b: ItemEventoDiaBinding, cor: Int, fundo: Int) {
        b.textoStatus.setTextColor(cor)
        b.textoStatus.background = GradientDrawable().apply {
            cornerRadius = resources.getDimension(R.dimen.raio_botao)
            setColor(ContextCompat.getColor(requireContext(), fundo))
        }
    }

    /** Criar (evento null) ou editar evento. Na edição aparece também o botão Excluir. */
    private fun abrirEvento(e: Evento?) {
        val d = DialogEventoBinding.inflate(layoutInflater)
        val opcoesCasa = listOf(getString(R.string.evento_sem_casa)) + casas.map { it.codigo }.sorted()
        d.entradaCasa.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, opcoesCasa))
        var casaEscolhida: String? = e?.casaId
        d.entradaCasa.setText(casaEscolhida ?: opcoesCasa.first(), false)
        d.entradaCasa.setOnItemClickListener { _, _, posicao, _ -> casaEscolhida = if (posicao == 0) null else opcoesCasa[posicao] }

        d.entradaTitulo.setText(e?.titulo.orEmpty())
        d.grupoTipo.check(chipDoTipo(e?.tipo))
        d.entradaData.setText(Datas.paraBr(e?.dia?.ifBlank { null } ?: selecionado))
        d.entradaHora.setText(e?.hora.orEmpty())
        d.entradaDescricao.setText(e?.descricao.orEmpty())

        val construtor = MaterialAlertDialogBuilder(requireContext())
            .setTitle(if (e == null) R.string.evento_novo_titulo else R.string.evento_editar_titulo)
            .setView(d.root)
            .setNegativeButton(R.string.cancelar, null)
            .setPositiveButton(R.string.evento_salvar, null)
        if (e != null) construtor.setNeutralButton(R.string.detalhe_excluir) { _, _ -> confirmarExclusao(e) }
        val dialogo = construtor.show()

        dialogo.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener { botao ->
            listOf(d.campoTitulo, d.campoData, d.campoHora).forEach { it.error = null }
            val dados = try {
                ValidacaoEvento.paraFirestore(
                    d.entradaTitulo.text.toString(),
                    tipoDoChip(d.grupoTipo.checkedChipId),
                    d.entradaData.text.toString(),
                    d.entradaHora.text.toString(),
                    casaEscolhida,
                    d.entradaDescricao.text.toString(),
                )
            } catch (erro: ErroEvento) {
                when (erro.campo) {
                    CampoEvento.TITULO -> d.campoTitulo
                    CampoEvento.DATA -> d.campoData
                    CampoEvento.HORA -> d.campoHora
                }.error = erro.message
                return@setOnClickListener
            }
            botao.isEnabled = false
            // Fecha a janela e pula para o dia do evento, para ele aparecer na lista
            val concluir = {
                dialogo.dismiss()
                val data = dados["data"] as String
                if (data.take(7) != Calendario.referencia(ano, mes)) {
                    ano = data.take(4).toInt()
                    mes = data.substring(5, 7).toInt()
                    selecionado = data
                    _binding?.let { escutarMes() }
                } else {
                    selecionado = data
                    _binding?.let { mostrar() }
                }
                Unit
            }
            Gravacao.acompanhar(
                requireContext(),
                eventosRepo.salvar(e?.id.orEmpty(), dados),
                aoGravar = {
                    concluir()
                    context?.let { Toast.makeText(it, R.string.evento_salvo, Toast.LENGTH_SHORT).show() }
                },
                semInternet = concluir,
                aoFalhar = {
                    botao.isEnabled = true
                    context?.let { Toast.makeText(it, R.string.erro_salvar, Toast.LENGTH_LONG).show() }
                },
            )
        }
    }

    private fun rotuloTipo(tipo: String) = when (tipo) {
        "vistoria" -> R.string.evento_vistoria
        "manutencao" -> R.string.evento_manutencao
        "reuniao" -> R.string.evento_reuniao
        "visita" -> R.string.evento_visita
        else -> R.string.evento_outro
    }

    private fun chipDoTipo(tipo: String?) = when (tipo) {
        "vistoria" -> R.id.tipoVistoria
        "manutencao" -> R.id.tipoManutencao
        "reuniao" -> R.id.tipoReuniao
        "outro", "compromisso" -> R.id.tipoOutro
        else -> R.id.tipoVisita
    }

    private fun tipoDoChip(id: Int) = when (id) {
        R.id.tipoVistoria -> "vistoria"
        R.id.tipoManutencao -> "manutencao"
        R.id.tipoReuniao -> "reuniao"
        R.id.tipoOutro -> "outro"
        else -> "visita"
    }

    private fun confirmarExclusao(e: Evento) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.evento_excluir_titulo, e.titulo))
            .setMessage(R.string.excluir_mensagem)
            .setNegativeButton(R.string.cancelar, null)
            .setPositiveButton(R.string.excluir_confirmar) { _, _ ->
                eventosRepo.excluir(e.id).addOnFailureListener {
                    context?.let { Toast.makeText(it, R.string.erro_excluir, Toast.LENGTH_LONG).show() }
                }
            }
            .show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(ESTADO_DIA, selecionado)
    }

    override fun onDestroyView() {
        listOf(escutaContratos, escutaPagamentos, escutaEventos, escutaCasas).forEach { it?.remove() }
        escutaContratos = null
        escutaPagamentos = null
        escutaEventos = null
        escutaCasas = null
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ESTADO_DIA = "dia"
    }
}
