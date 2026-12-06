package br.edu.ifpe.loanhouse.domain

import br.edu.ifpe.loanhouse.data.model.Contrato
import br.edu.ifpe.loanhouse.data.model.Pagamento
import java.util.Locale

enum class StatusMensalidade(val valor: String) { PAGO("pago"), PENDENTE("pendente"), ATRASADO("atrasado") }

/** Uma mensalidade do contrato, já com o status calculado para hoje. */
data class Mensalidade(
    val id: String,
    val referencia: String,
    val vencimento: String,
    val valor: Double,
    val status: StatusMensalidade,
)

/**
 * Mensalidades e situação da casa, seguindo docs/regras-de-negocio.md:
 *  - a mensalidade da referência AAAA-MM vence no diaVencimento do contrato;
 *    se o mês não tem esse dia (31 em fevereiro), vence no último dia do mês;
 *  - ID: {contratoId}_{AAAA-MM};
 *  - o dia do vencimento ainda conta como em dia; depois dele, não paga = atrasada;
 *  - casa com contrato ativo e alguma mensalidade atrasada = "atrasada", senão "alugada".
 * O app calcula os meses do contrato e só grava no Firestore o mês que for pago.
 */
object Mensalidades {

    fun idPagamento(contratoId: String, referencia: String) = "${contratoId}_$referencia"

    fun vencimento(referencia: String, diaVencimento: Int): String {
        val (a, m) = referencia.split("-").map { it.toInt() }
        val dia = diaVencimento.coerceIn(1, Datas.diasNoMes(a, m))
        return "%04d-%02d-%02d".format(Locale.US, a, m, dia)
    }

    private fun proximoMes(ref: String): String {
        val (a, m) = ref.split("-").map { it.toInt() }
        return if (m == 12) "%04d-01".format(Locale.US, a + 1) else "%04d-%02d".format(Locale.US, a, m + 1)
    }

    /**
     * Referências do contrato, da primeira até o mês de hoje (ou do fim do contrato).
     * O primeiro mês só entra se o vencimento dele não for antes do início do contrato.
     */
    fun referencias(dataInicio: String, diaVencimento: Int, hoje: String, dataFim: String? = null): List<String> {
        if (!Datas.valida(dataInicio) || !Datas.valida(hoje)) return emptyList()
        val limite = (if (Datas.valida(dataFim) && dataFim!! < hoje) dataFim else hoje).take(7)
        var ref = dataInicio.take(7)
        if (vencimento(ref, diaVencimento) < dataInicio) ref = proximoMes(ref)
        val lista = mutableListOf<String>()
        while (ref <= limite && lista.size < 240) {
            lista += ref
            ref = proximoMes(ref)
        }
        return lista
    }

    fun status(pago: Boolean, vencimento: String, hoje: String) = when {
        pago -> StatusMensalidade.PAGO
        vencimento < hoje -> StatusMensalidade.ATRASADO
        else -> StatusMensalidade.PENDENTE
    }

    /** Lista da mais recente para a mais antiga. */
    fun montar(contrato: Contrato, pagamentos: List<Pagamento>, hoje: String): List<Mensalidade> {
        val pagos = pagamentos.filter { it.status == StatusMensalidade.PAGO.valor }.map { it.referencia }.toSet()
        val dia = contrato.diaVencimento.toInt()
        return referencias(contrato.dataInicio, dia, hoje, contrato.dataFim).map { ref ->
            val venc = vencimento(ref, dia)
            Mensalidade(idPagamento(contrato.id, ref), ref, venc, contrato.valorAluguel, status(ref in pagos, venc, hoje))
        }.reversed()
    }

    /** "atrasada" se alguma mensalidade estiver atrasada, senão "alugada". */
    fun situacaoDaCasa(mensalidades: List<Mensalidade>): String =
        if (mensalidades.any { it.status == StatusMensalidade.ATRASADO }) "atrasada" else "alugada"

    /** Vencimento mais antigo em atraso, em DD/MM/AAAA (vai para a casa, para o alerta e a cobrança). */
    fun vencimentoAtrasado(mensalidades: List<Mensalidade>): String? =
        mensalidades.filter { it.status == StatusMensalidade.ATRASADO }.minByOrNull { it.vencimento }?.let { Datas.paraBr(it.vencimento) }
}

/** Dados do vínculo inquilino-casa digitados na tela. */
data class DadosContrato(val valorAluguel: String, val diaVencimento: String, val dataInicioBr: String)

enum class CampoContrato { INQUILINO, VALOR, DIA, DATA }

class ErroContrato(val campo: CampoContrato, mensagem: String) : IllegalArgumentException(mensagem)

/** Mesmas regras de normalizarDadosContrato() do site. */
object ValidacaoContrato {

    fun normalizar(casaId: String, inquilinoId: String?, d: DadosContrato): Map<String, Any?> {
        if (inquilinoId.isNullOrBlank()) throw ErroContrato(CampoContrato.INQUILINO, "Selecione o inquilino que vai ocupar o imóvel.")
        val valor = ValidacaoCasa.lerValor(d.valorAluguel)
        if (valor == null || valor <= 0) throw ErroContrato(CampoContrato.VALOR, "Informe um valor de aluguel maior que zero.")
        if (valor > ValidacaoCasa.VALOR_MAXIMO) throw ErroContrato(CampoContrato.VALOR, "Confira o valor: o máximo aceito é R$ 1.000.000,00.")
        val dia = d.diaVencimento.trim().toIntOrNull()
        if (dia == null || dia !in 1..31) throw ErroContrato(CampoContrato.DIA, "Informe um dia de vencimento entre 1 e 31.")
        val inicio = Datas.deBr(d.dataInicioBr) ?: throw ErroContrato(CampoContrato.DATA, "Informe a data de início no formato DD/MM/AAAA.")
        val ano = Datas.anoAtual()
        if (!Datas.anoEntre(inicio, 2000, ano + 1)) {
            throw ErroContrato(CampoContrato.DATA, "A data de início deve estar entre 2000 e ${ano + 1}.")
        }
        return mapOf(
            "casaId" to casaId.trim().uppercase(),
            "inquilinoId" to inquilinoId.trim(),
            "dataInicio" to inicio,
            "dataFim" to null,
            "valorAluguel" to Math.round(valor * 100) / 100.0,
            "diaVencimento" to dia,
            "status" to "ativo",
            "comentarioFinal" to "",
            "alugariaNovamente" to null,
            "contratoUrl" to null,
        )
    }
}
