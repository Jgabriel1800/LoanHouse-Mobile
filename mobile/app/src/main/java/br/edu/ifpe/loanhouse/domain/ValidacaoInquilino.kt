package br.edu.ifpe.loanhouse.domain

/** Campo do formulário do inquilino com erro, para a tela destacar. */
enum class CampoInquilino { NOME, CPF, TELEFONE, CONJUGE_NOME, CONJUGE_CPF, CONJUGE_TELEFONE }

class ErroInquilino(val campo: CampoInquilino, mensagem: String) : IllegalArgumentException(mensagem)

data class DadosInquilino(
    val nomeCompleto: String,
    val cpf: String,
    val rg: String,
    val telefone: String,
    val estadoCivil: String,
    val conjugeNome: String = "",
    val conjugeCpf: String = "",
    val conjugeRg: String = "",
    val conjugeTelefone: String = "",
)

/** Mesmas regras de web/js/utils/validacao-inquilino.js. */
object ValidacaoInquilino {

    val ESTADOS_CIVIS = listOf("solteiro", "casado", "divorciado", "viuvo")

    private fun digitos(v: String) = v.filter { it.isDigit() }

    fun formatarCpf(valor: String): String {
        val d = digitos(valor).take(11)
        return when {
            d.length <= 3 -> d
            d.length <= 6 -> "${d.take(3)}.${d.drop(3)}"
            d.length <= 9 -> "${d.take(3)}.${d.substring(3, 6)}.${d.drop(6)}"
            else -> "${d.take(3)}.${d.substring(3, 6)}.${d.substring(6, 9)}-${d.drop(9)}"
        }
    }

    /** Na ficha o CPF aparece escondido, igual ao site: •••.•••.•••-12 */
    fun mascararCpf(valor: String): String {
        val d = digitos(valor)
        return if (d.length < 2) "•••.•••.•••-••" else "•••.•••.•••-${d.takeLast(2)}"
    }

    /** RG escondido, igual ao mascararRg do site: ••.•••.456-PE */
    fun mascararRg(valor: String): String {
        val texto = valor.trim()
        if (texto.isEmpty()) return "Não informado"
        val d = digitos(texto)
        val uf = Regex("[A-Za-z]{2}$").find(texto)?.value?.let { "-${it.uppercase()}" }.orEmpty()
        return if (d.length >= 3) "••.•••.${d.takeLast(3)}$uf" else "••.•••.•••"
    }

    fun formatarTelefone(valor: String): String {
        var d = digitos(valor)
        if (d.length > 11 && d.startsWith("55")) d = d.drop(2)
        d = d.take(11)
        return when {
            d.isEmpty() -> ""
            d.length <= 2 -> "($d"
            d.length <= 6 -> "(${d.take(2)}) ${d.drop(2)}"
            d.length <= 10 -> "(${d.take(2)}) ${d.substring(2, 6)}-${d.drop(6)}"
            else -> "(${d.take(2)}) ${d.substring(2, 7)}-${d.drop(7)}"
        }
    }

    fun cpfValido(valor: String): Boolean {
        val d = digitos(valor)
        return d.length == 11 && !d.all { it == d[0] }
    }

    fun telefoneValido(valor: String): Boolean {
        var d = digitos(valor)
        if (d.length > 11 && d.startsWith("55")) d = d.drop(2)
        return d.length == 10 || d.length == 11
    }

    fun validar(d: DadosInquilino) {
        if (d.nomeCompleto.isBlank()) throw ErroInquilino(CampoInquilino.NOME, "Informe o nome completo do inquilino.")
        if (!cpfValido(d.cpf)) throw ErroInquilino(CampoInquilino.CPF, "Informe um CPF válido com 11 números.")
        if (!telefoneValido(d.telefone)) throw ErroInquilino(CampoInquilino.TELEFONE, "Informe um telefone válido com DDD.")
        if (d.estadoCivil == "casado") {
            if (d.conjugeNome.isBlank()) throw ErroInquilino(CampoInquilino.CONJUGE_NOME, "Informe o nome completo do cônjuge.")
            if (digitos(d.conjugeCpf).isNotEmpty() && !cpfValido(d.conjugeCpf)) {
                throw ErroInquilino(CampoInquilino.CONJUGE_CPF, "Informe um CPF válido com 11 números para o cônjuge.")
            }
            if (digitos(d.conjugeTelefone).isNotEmpty() && !telefoneValido(d.conjugeTelefone)) {
                throw ErroInquilino(CampoInquilino.CONJUGE_TELEFONE, "Informe um telefone válido com DDD para o cônjuge.")
            }
        }
    }

    /** Documento gravado no Firestore, igual a normalizarDadosInquilino() do site. */
    fun paraFirestore(d: DadosInquilino): Map<String, Any?> {
        validar(d)
        val estadoCivil = d.estadoCivil.takeIf { it in ESTADOS_CIVIS } ?: "solteiro"
        val conjuge = if (estadoCivil == "casado") {
            mapOf(
                "nomeCompleto" to d.conjugeNome.trim(),
                "cpf" to if (digitos(d.conjugeCpf).isEmpty()) "" else formatarCpf(d.conjugeCpf),
                "rg" to d.conjugeRg.trim(),
                "telefone" to if (digitos(d.conjugeTelefone).isEmpty()) "" else formatarTelefone(d.conjugeTelefone),
            )
        } else {
            null
        }
        return mapOf(
            "nomeCompleto" to d.nomeCompleto.trim(),
            "cpf" to formatarCpf(d.cpf),
            "rg" to d.rg.trim(),
            "telefone" to formatarTelefone(d.telefone),
            "estadoCivil" to estadoCivil,
            "conjuge" to conjuge,
        )
    }
}
