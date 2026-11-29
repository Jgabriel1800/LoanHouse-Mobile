package br.edu.ifpe.loanhouse.domain

import br.edu.ifpe.loanhouse.data.model.Casa
import br.edu.ifpe.loanhouse.data.model.Contrato
import br.edu.ifpe.loanhouse.data.model.Pagamento

/** Totais do mês para a tela de Relatórios. */
data class ResumoMensal(
    val referencia: String,
    val previsto: Double,
    val recebido: Double,
    val emAtraso: Double,
    val aVencer: Double,
    val totalCasas: Int,
    val ocupadas: Int,
    val vencimentos: List<VencimentoDia>,
) {
    /** Ocupação em porcentagem inteira (0 a 100). */
    val ocupacao: Int get() = if (totalCasas == 0) 0 else (ocupadas * 100 + totalCasas / 2) / totalCasas
}

/** Relatório mensal: o que estava previsto, o que entrou e o que está em atraso. */
object Relatorio {

    fun resumo(casas: List<Casa>, contratos: List<Contrato>, pagamentos: List<Pagamento>, ano: Int, mes: Int, hoje: String): ResumoMensal {
        val venc = Calendario.vencimentosDoMes(contratos, pagamentos, ano, mes, hoje)
        fun soma(s: StatusMensalidade) = venc.filter { it.status == s }.sumOf { it.valor }
        return ResumoMensal(
            referencia = Calendario.referencia(ano, mes),
            previsto = venc.sumOf { it.valor },
            recebido = soma(StatusMensalidade.PAGO),
            emAtraso = soma(StatusMensalidade.ATRASADO),
            aVencer = soma(StatusMensalidade.PENDENTE),
            totalCasas = casas.size,
            ocupadas = casas.count { it.situacao != "vaga" },
            vencimentos = venc.sortedWith(compareBy({ it.status.ordinal }, { it.casaId })),
        )
    }

    /** Texto para compartilhar (WhatsApp, e-mail...). */
    fun texto(r: ResumoMensal, ano: Int, mes: Int): String {
        val linhas = r.vencimentos.joinToString("\n") { v ->
            val situacao = when (v.status) {
                StatusMensalidade.PAGO -> "pago"
                StatusMensalidade.ATRASADO -> "atrasado"
                StatusMensalidade.PENDENTE -> "a vencer"
            }
            "• ${v.casaId} (${v.inquilino.ifBlank { "sem nome" }}): ${Formatos.moeda(v.valor)}, $situacao"
        }
        return buildString {
            appendLine("LoanHouse • Relatório de ${Calendario.nomeMes(ano, mes)}")
            appendLine("Previsto: ${Formatos.moeda(r.previsto)}")
            appendLine("Recebido: ${Formatos.moeda(r.recebido)}")
            appendLine("Em atraso: ${Formatos.moeda(r.emAtraso)}")
            appendLine("A vencer: ${Formatos.moeda(r.aVencer)}")
            appendLine("Ocupação: ${r.ocupadas} de ${r.totalCasas} casas (${r.ocupacao}%)")
            if (linhas.isNotEmpty()) {
                appendLine()
                append(linhas)
            }
        }.trim()
    }
}
