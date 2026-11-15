package br.edu.ifpe.loanhouse.domain

import br.edu.ifpe.loanhouse.data.model.Casa

/** Números do topo do Painel. */
data class ResumoPainel(
    val total: Int,
    val comPendencia: Int,
    val alugadas: Int,
    val vagas: Int,
    /** Soma dos aluguéis das casas ocupadas (com ou sem pendência). */
    val aluguelPrevisto: Double,
    /** Soma dos aluguéis das casas com o aluguel em atraso. */
    val aluguelEmAtraso: Double,
)

/**
 * Painel da aba Casas: separa as casas por situação, na mesma ordem do resto do app
 * (Com pendência, Alugadas em dia, Vagas). Sem Android aqui, para dar para testar.
 */
object Painel {

    fun resumo(casas: List<Casa>): ResumoPainel {
        val porEstado = casas.groupingBy { Pendencias.estado(it) }.eachCount()
        val ocupadas = casas.filter { it.situacao != "vaga" }
        return ResumoPainel(
            total = casas.size,
            comPendencia = porEstado[EstadoCasa.COM_PENDENCIA] ?: 0,
            alugadas = porEstado[EstadoCasa.ALUGADA] ?: 0,
            vagas = porEstado[EstadoCasa.VAGA] ?: 0,
            aluguelPrevisto = ocupadas.sumOf { it.valorExibido },
            aluguelEmAtraso = casas.filter { TipoPendencia.ALUGUEL in Pendencias.listar(it) }.sumOf { it.valorExibido },
        )
    }

    /**
     * Grupos na ordem do enum EstadoCasa, cada um em ordem de código.
     * Com filtro, devolve só aquele grupo (mesmo vazio, para a tela avisar).
     * Sem filtro, deixa de fora os grupos vazios.
     */
    fun agrupar(casas: List<Casa>, filtro: EstadoCasa? = null): List<Pair<EstadoCasa, List<Casa>>> {
        val ordenadas = Pendencias.ordenar(casas)
        val estados = if (filtro == null) EstadoCasa.entries else listOf(filtro)
        return estados
            .map { estado -> estado to ordenadas.filter { Pendencias.estado(it) == estado } }
            .filter { (_, lista) -> filtro != null || lista.isNotEmpty() }
    }
}
