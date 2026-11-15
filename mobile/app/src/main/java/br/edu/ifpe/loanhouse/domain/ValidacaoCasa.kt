package br.edu.ifpe.loanhouse.domain

/** Campo do formulário que tem o erro, para a tela destacar o lugar certo. */
enum class CampoCasa { CEP, RUA, NUMERO, BAIRRO, CIDADE, UF, VALOR }

class ErroCasa(val campo: CampoCasa, mensagem: String) : IllegalArgumentException(mensagem)

/** O que o usuário digitou no formulário da casa. */
data class DadosCasa(
    val cep: String,
    val rua: String,
    val numero: String,
    val bairro: String,
    val cidade: String,
    val uf: String,
    val valorAluguel: String,
    val inquilinoNome: String,
    val alugada: Boolean,
    val aluguelPago: Boolean,
    val iptuPago: Boolean,
    val aguaPendente: Boolean,
    val luzPendente: Boolean,
)

/**
 * Mesmas validações de web/js/utils/validacao-casa.js e o mesmo jeito de montar
 * o documento que o site grava em web/js/pages/casa.js.
 */
object ValidacaoCasa {

    fun formatarCep(cep: String): String {
        val n = cep.filter { it.isDigit() }
        return if (n.length == 8) "${n.take(5)}-${n.drop(5)}" else cep.trim()
    }

    /** Aceita "1.200,50", "1200,50" e "1200.50". Vazio vira 0. Null se não for número. */
    fun lerValor(texto: String): Double? {
        val t = texto.trim().replace("R$", "").replace(" ", "")
        if (t.isEmpty()) return 0.0
        val normal = if (t.contains(',')) t.replace(".", "").replace(',', '.') else t
        return normal.toDoubleOrNull()
    }

    /** Lança ErroCasa no primeiro campo com problema. */
    fun validar(d: DadosCasa) {
        if (d.cep.filter { it.isDigit() }.length != 8) throw ErroCasa(CampoCasa.CEP, "Informe um CEP válido com 8 números.")
        if (d.bairro.isBlank()) throw ErroCasa(CampoCasa.BAIRRO, "Informe o bairro do imóvel.")
        if (runCatching { CodigoCasa.siglaDoBairro(d.bairro) }.isFailure) {
            throw ErroCasa(CampoCasa.BAIRRO, "Informe um nome de bairro válido (com letras).")
        }
        if (d.rua.isBlank()) throw ErroCasa(CampoCasa.RUA, "Informe a rua do imóvel.")
        if (d.numero.isBlank()) throw ErroCasa(CampoCasa.NUMERO, "Informe o número do imóvel.")
        if (runCatching { CodigoCasa.normalizarNumero(d.numero) }.isFailure) {
            throw ErroCasa(CampoCasa.NUMERO, "Informe um número válido (ex.: 123, 45A ou SN).")
        }
        if (d.cidade.isBlank()) throw ErroCasa(CampoCasa.CIDADE, "Informe a cidade.")
        if (!Regex("^[A-Za-z]{2}$").matches(d.uf.trim())) throw ErroCasa(CampoCasa.UF, "Informe a UF com 2 letras (ex.: PE).")
        val valor = lerValor(d.valorAluguel) ?: throw ErroCasa(CampoCasa.VALOR, "Informe um valor numérico válido para o aluguel.")
        if (valor < 0) throw ErroCasa(CampoCasa.VALOR, "O valor do aluguel não pode ser negativo.")
    }

    /** Situação gravada: aluguel não pago vira "atrasada", como no site. */
    fun situacao(d: DadosCasa): String = when {
        !d.alugada -> "vaga"
        !d.aluguelPago -> "atrasada"
        else -> "alugada"
    }

    /** Campos gravados no Firestore (o código e as datas são postos pelo repositório). */
    fun paraFirestore(d: DadosCasa, anoAtual: Int): Map<String, Any?> {
        validar(d)
        val aluguelAtrasado = d.alugada && !d.aluguelPago
        return mapOf(
            "rua" to d.rua.trim(),
            "numero" to d.numero.trim(),
            "bairro" to d.bairro.trim(),
            "cep" to formatarCep(d.cep),
            "cidade" to d.cidade.trim(),
            "uf" to d.uf.trim().uppercase(),
            "valorAluguel" to lerValor(d.valorAluguel),
            "situacao" to situacao(d),
            "inquilinoNome" to if (d.alugada) d.inquilinoNome.trim().ifBlank { null } else null,
            "aluguelAtrasado" to aluguelAtrasado,
            "iptuAno" to anoAtual,
            "iptuPago" to d.iptuPago,
            "aguaPendente" to d.aguaPendente,
            "luzPendente" to d.luzPendente,
        )
    }
}
