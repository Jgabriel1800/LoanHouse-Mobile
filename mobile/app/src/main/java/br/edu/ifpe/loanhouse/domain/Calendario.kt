package br.edu.ifpe.loanhouse.domain

import br.edu.ifpe.loanhouse.data.model.Contrato
import br.edu.ifpe.loanhouse.data.model.Evento
import br.edu.ifpe.loanhouse.data.model.Pagamento
import java.util.Calendar
import java.util.Locale

/** Vencimento de aluguel num dia do calendário. */
data class VencimentoDia(
    val data: String,
    val casaId: String,
    val inquilino: String,
    val valor: Double,
    val status: StatusMensalidade,
)

/** O que aparece na lista de um dia: vencimentos primeiro, depois os eventos por hora. */
sealed class ItemDia {
    data class Vencimento(val v: VencimentoDia) : ItemDia()
    data class Compromisso(val e: Evento) : ItemDia()
}

/** Regras do calendário mensal. Sem Android aqui, para dar para testar. */
object Calendario {

    private val MESES = listOf(
        "Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho",
        "Julho", "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro",
    )

    fun nomeMes(ano: Int, mes: Int) = "${MESES[mes - 1]} de $ano"

    fun referencia(ano: Int, mes: Int) = "%04d-%02d".format(Locale.US, ano, mes)

    fun data(ano: Int, mes: Int, dia: Int) = "%04d-%02d-%02d".format(Locale.US, ano, mes, dia)

    /** (ano, mes) do mês seguinte ou anterior. */
    fun somarMes(ano: Int, mes: Int, delta: Int): Pair<Int, Int> {
        val total = ano * 12 + (mes - 1) + delta
        return total / 12 to total % 12 + 1
    }

    /**
     * Casas da grade, de domingo a sábado: null nos espaços antes do dia 1 e depois do último dia.
     * Sempre múltiplo de 7.
     */
    fun grade(ano: Int, mes: Int): List<Int?> {
        val primeiro = Calendar.getInstance().apply { clear(); set(ano, mes - 1, 1) }
        val vazios = primeiro.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
        val dias = Datas.diasNoMes(ano, mes)
        val lista = MutableList<Int?>(vazios) { null } + (1..dias).toList()
        val sobra = (7 - lista.size % 7) % 7
        return lista + List(sobra) { null }
    }

    /**
     * Vencimentos do mês para os contratos ativos (regras-de-negocio.md: dia do contrato,
     * ou último dia do mês). Só entra o mês que já faz parte do contrato.
     */
    fun vencimentosDoMes(
        contratos: List<Contrato>,
        pagamentos: List<Pagamento>,
        ano: Int,
        mes: Int,
        hoje: String,
    ): List<VencimentoDia> {
        val ref = referencia(ano, mes)
        val pagos = pagamentos.filter { it.status == StatusMensalidade.PAGO.valor }.map { it.contratoId to it.referencia }.toSet()
        return contratos.filter { it.status == "ativo" && Datas.valida(it.dataInicio) }.mapNotNull { c ->
            val dia = c.diaVencimento.toInt()
            val venc = Mensalidades.vencimento(ref, dia)
            if (venc < c.dataInicio) return@mapNotNull null
            if (Datas.valida(c.dataFim) && venc > c.dataFim!!) return@mapNotNull null
            VencimentoDia(
                data = venc,
                casaId = c.casaId,
                inquilino = c.inquilinoNome,
                valor = c.valorAluguel,
                status = Mensalidades.status((c.id to ref) in pagos, venc, hoje),
            )
        }.sortedBy { it.casaId }
    }

    /** Itens de um dia: vencimentos e depois eventos (os sem hora no fim). */
    fun itensDoDia(data: String, vencimentos: List<VencimentoDia>, eventos: List<Evento>): List<ItemDia> =
        vencimentos.filter { it.data == data }.map { ItemDia.Vencimento(it) } +
            eventos.filter { it.dia == data }.sortedBy { it.hora?.ifBlank { null } ?: "99:99" }.map { ItemDia.Compromisso(it) }

    /** Eventos de um mês (AAAA-MM). */
    fun eventosDoMes(eventos: List<Evento>, ano: Int, mes: Int): List<Evento> {
        val ref = referencia(ano, mes)
        return eventos.filter { it.dia.take(7) == ref }
    }
}

/** Campo do formulário de evento com erro. */
enum class CampoEvento { TITULO, DATA, HORA }

class ErroEvento(val campo: CampoEvento, mensagem: String) : IllegalArgumentException(mensagem)

object ValidacaoEvento {

    /** Mesmos tipos do site (TIPOS_EVENTO em validacao-evento.js). */
    val TIPOS = listOf("visita", "vistoria", "manutencao", "reuniao", "outro")
    private val HORA = Regex("^([01]?\\d|2[0-3]):([0-5]\\d)$")

    /** "9:30" vira "09:30". Vazio vira null. */
    fun normalizarHora(texto: String): String? {
        val t = texto.trim()
        if (t.isEmpty()) return null
        val m = HORA.matchEntire(t) ?: throw ErroEvento(CampoEvento.HORA, "Horário inválido. Use o formato HH:MM (00:00 a 23:59).")
        return "%02d:%s".format(Locale.US, m.groupValues[1].toInt(), m.groupValues[2])
    }

    /** Documento igual a normalizarDadosEvento() do site. */
    fun paraFirestore(titulo: String, tipo: String, dataBr: String, hora: String, casaId: String?, descricao: String): Map<String, Any?> {
        val t = titulo.trim()
        if (t.isEmpty()) throw ErroEvento(CampoEvento.TITULO, "Informe o título do compromisso.")
        if (t.length < 3) throw ErroEvento(CampoEvento.TITULO, "O título deve ter pelo menos 3 caracteres.")
        if (t.length > 140) throw ErroEvento(CampoEvento.TITULO, "O título deve ter no máximo 140 caracteres.")
        if (Textos.letras(t) < 2) throw ErroEvento(CampoEvento.TITULO, "O título deve ter letras, não só números ou símbolos.")
        if (descricao.trim().length > 500) throw ErroEvento(CampoEvento.TITULO, "A descrição deve ter no máximo 500 caracteres.")
        val data = Datas.deBr(dataBr) ?: throw ErroEvento(CampoEvento.DATA, "Informe a data no formato DD/MM/AAAA.")
        val anoHoje = Datas.anoAtual()
        if (!Datas.anoEntre(data, 2000, anoHoje + 5)) {
            throw ErroEvento(CampoEvento.DATA, "A data deve estar entre 2000 e ${anoHoje + 5}.")
        }
        return mapOf(
            "titulo" to t,
            "data" to data,
            "hora" to normalizarHora(hora),
            "tipo" to (tipo.trim().lowercase().takeIf { it in TIPOS } ?: "visita"),
            "casaId" to casaId?.trim()?.uppercase()?.ifBlank { null },
            "descricao" to descricao.trim().ifBlank { null },
        )
    }
}

/** Encerramento do contrato, igual a normalizarEncerramentoContrato() do site. */
object EncerramentoContrato {

    /** Sem comentário escrito, fica um texto padrão com a data (o site exige comentário). */
    fun paraFirestore(dataFimBr: String, dataInicio: String, alugariaNovamente: Boolean, comentario: String, hoje: String): Map<String, Any?> {
        val fim = if (dataFimBr.isBlank()) hoje else Datas.deBr(dataFimBr)
            ?: throw IllegalArgumentException("Informe a data de encerramento no formato DD/MM/AAAA.")
        if (Datas.valida(dataInicio) && fim < dataInicio) {
            throw IllegalArgumentException("A data de encerramento não pode ser anterior ao início do contrato.")
        }
        return mapOf(
            "dataFim" to fim,
            "alugariaNovamente" to alugariaNovamente,
            "comentarioFinal" to comentario.trim().ifBlank { "Contrato encerrado pelo app em ${Datas.paraBr(fim)}." },
            "status" to "encerrado",
        )
    }
}
