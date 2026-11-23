package br.edu.ifpe.loanhouse.domain

/** Casa com aluguel atrasado encontrada na verificação diária. */
data class CasaAtrasada(
    val codigo: String,
    val inquilino: String?,
    /** Vencimento mais antigo em atraso, DD/MM/AAAA. */
    val vencimento: String?,
    val valor: Double,
)

/** Textos da notificação de atraso. Sem Android aqui, para dar para testar. */
object Atrasos {

    fun titulo(casas: List<CasaAtrasada>): String = when (casas.size) {
        0 -> "Nenhum aluguel atrasado"
        1 -> "Aluguel atrasado na casa ${casas[0].codigo}"
        else -> "${casas.size} casas com aluguel atrasado"
    }

    fun resumo(casas: List<CasaAtrasada>): String =
        if (casas.isEmpty()) {
            "Todas as casas estão em dia."
        } else {
            "Total em atraso: ${Formatos.moeda(casas.sumOf { it.valor })}. Toque para ver e cobrar."
        }

    /** Uma linha por casa: "COH-135 • Antonio • venceu 05/10" */
    fun linhas(casas: List<CasaAtrasada>): List<String> = casas.sortedBy { it.codigo }.map { c ->
        listOfNotNull(
            c.codigo,
            c.inquilino?.takeIf { it.isNotBlank() }?.let { Cobranca.primeiroNome(it) },
            Cobranca.diaMes(c.vencimento)?.let { "venceu $it" },
        ).joinToString(" • ")
    }
}
