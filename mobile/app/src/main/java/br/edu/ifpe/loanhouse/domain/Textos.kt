package br.edu.ifpe.loanhouse.domain

/**
 * Regras de texto usadas por todos os formulários, para recusar entradas absurdas
 * (nome "12345", rua "!!!", título com 500 letras).
 */
object Textos {

    /** Tira espaços das pontas e junta espaços repetidos. */
    fun limpar(texto: String): String = texto.trim().replace(Regex("\\s+"), " ")

    fun letras(texto: String): Int = texto.count { it.isLetter() }

    /** Nome de pessoa: só letras, espaço, apóstrofo, ponto e hífen, com pelo menos 2 letras. */
    fun nomeDePessoa(texto: String, maximo: Int = 120): Boolean {
        val n = limpar(texto)
        return n.length <= maximo && letras(n) >= 2 && n.all { it.isLetter() || it in " '.-" }
    }

    /** Texto livre com sentido: pelo menos [minimoLetras] letras e no máximo [maximo] caracteres. */
    fun comLetras(texto: String, maximo: Int, minimoLetras: Int = 2): Boolean {
        val n = limpar(texto)
        return n.length <= maximo && letras(n) >= minimoLetras
    }
}
