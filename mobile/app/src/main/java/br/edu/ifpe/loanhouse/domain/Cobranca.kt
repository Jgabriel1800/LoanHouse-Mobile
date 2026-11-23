package br.edu.ifpe.loanhouse.domain

/**
 * Contato com o inquilino: números para os Intents de WhatsApp e ligação
 * e a mensagem de cobrança de docs/regras-de-negocio.md (seção 4).
 */
object Cobranca {

    /** Número para o link wa.me: só dígitos, com 55 na frente quando não tem código do país. */
    fun numeroWhatsApp(telefone: String?): String? {
        val d = telefone.orEmpty().filter { it.isDigit() }
        return when {
            d.length < 10 -> null
            d.length <= 11 -> "55$d"
            else -> d
        }
    }

    /** Número para o discador (tel:). Null se não der para ligar. */
    fun numeroLigacao(telefone: String?): String? {
        var d = telefone.orEmpty().filter { it.isDigit() }
        if (d.length > 11 && d.startsWith("55")) d = d.drop(2)
        return d.takeIf { it.length >= 8 }
    }

    fun primeiroNome(nome: String?): String =
        nome.orEmpty().trim().split(Regex("\\s+")).firstOrNull()?.takeIf { it.isNotBlank() }.orEmpty()

    /**
     * "Olá, {primeiro nome}, tudo bem? Passando pra lembrar do aluguel da casa {código}, que venceu no dia {DD/MM}."
     * [vencimento] pode vir como DD/MM/AAAA ou AAAA-MM-DD. Sem vencimento, a frase termina no código.
     */
    fun mensagem(nome: String?, codigo: String, vencimento: String?): String {
        val dia = diaMes(vencimento)
        val nomeCurto = nome.orEmpty().trim().split(Regex("\\s+")).firstOrNull()?.takeIf { it.isNotBlank() }
        val saudacao = if (nomeCurto != null) "Olá, $nomeCurto, tudo bem?" else "Olá, tudo bem?"
        val fim = if (dia != null) ", que venceu no dia $dia." else "."
        return "$saudacao Passando pra lembrar do aluguel da casa $codigo$fim"
    }

    /** "05/10/2026" ou "2026-10-05" -> "05/10" */
    fun diaMes(vencimento: String?): String? {
        val v = vencimento?.trim().orEmpty()
        return when {
            Datas.valida(v) -> Datas.paraBr(v).take(5)
            Regex("^\\d{2}/\\d{2}(/\\d{4})?$").matches(v) -> v.take(5)
            else -> null
        }
    }
}
