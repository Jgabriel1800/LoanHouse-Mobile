package br.edu.ifpe.loanhouse.domain

import java.text.Normalizer

/**
 * Código da casa: 3 primeiras letras do bairro (sem acento, maiúsculas) + "-" + número.
 * Mesma regra de web/js/utils/codigo-casa.js e docs/regras-de-negocio.md.
 * Ex.: "Boa Viagem", "123" -> "BOA-123"
 */
object CodigoCasa {

    /** Mesmo formato exigido pelas regras do Firestore (firebase/firestore.rules). */
    val FORMATO = Regex("^[A-Z]{3}-[0-9A-Z]+(-[0-9]+)?$")

    fun siglaDoBairro(bairro: String): String {
        val letras = Normalizer.normalize(bairro, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
            .uppercase()
            .replace(Regex("[^A-Z]"), "")
        require(letras.isNotEmpty()) { "Bairro inválido para gerar o código" }
        return letras.take(3).padEnd(3, 'X')
    }

    fun normalizarNumero(numero: String): String {
        val n = numero.uppercase().replace(Regex("[^0-9A-Z]"), "")
        require(n.isNotEmpty()) { "Número inválido para gerar o código" }
        return n
    }

    fun gerar(bairro: String, numero: String): String = "${siglaDoBairro(bairro)}-${normalizarNumero(numero)}"

    /** Prévia mostrada enquanto o usuário digita. Null se ainda faltar bairro ou número. */
    fun previa(bairro: String, numero: String): String? = runCatching { gerar(bairro, numero) }.getOrNull()

    /**
     * Quando o código já existe (ex.: "Boa Vista 123" e "Boa Viagem 123"),
     * a primeira repetição vira BOA-123-2, depois BOA-123-3... Igual a codigoDisponivel() do site.
     */
    fun disponivel(codigoBase: String, existentes: Collection<String>): String {
        val usados = existentes.toSet()
        if (codigoBase !in usados) return codigoBase
        var i = 2
        while ("$codigoBase-$i" in usados) i++
        return "$codigoBase-$i"
    }
}
