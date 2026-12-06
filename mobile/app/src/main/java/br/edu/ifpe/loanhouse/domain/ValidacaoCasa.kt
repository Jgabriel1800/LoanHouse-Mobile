package br.edu.ifpe.loanhouse.domain

/** Campo do formulário que tem o erro, para a tela destacar o lugar certo. */
enum class CampoCasa { CEP, RUA, NUMERO, BAIRRO, CIDADE, UF, VALOR, INQUILINO }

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

    /** Maior aluguel aceito: evita valores digitados por engano, como 99999999999. */
    const val VALOR_MAXIMO = 1_000_000.0

    /** As 27 unidades da federação. */
    val UFS = setOf(
        "AC", "AL", "AP", "AM", "BA", "CE", "DF", "ES", "GO", "MA", "MT", "MS", "MG", "PA",
        "PB", "PR", "PE", "PI", "RJ", "RN", "RS", "RO", "RR", "SC", "SP", "SE", "TO",
    )

    /**
     * Aceita "1.200,50", "1200,50", "1200.50" e "1.200". Vazio vira 0. Null se não for número.
     * Recusa "Infinity", "NaN" e notação científica ("1e5"), que o toDouble() do Kotlin aceitaria.
     */
    fun lerValor(texto: String): Double? {
        val t = texto.trim().replace("R$", "").replace(" ", "")
        if (t.isEmpty()) return 0.0
        val normal = when {
            t.contains(',') -> t.replace(".", "").replace(',', '.')
            Regex("^-?\\d{1,3}(\\.\\d{3})+$").matches(t) -> t.replace(".", "") // "1.200" = mil e duzentos
            else -> t
        }
        if (!Regex("^-?\\d+(\\.\\d+)?$").matches(normal)) return null
        return normal.toDouble().takeIf { it.isFinite() }
    }

    /** Lança ErroCasa no primeiro campo com problema. */
    fun validar(d: DadosCasa) {
        if (d.cep.filter { it.isDigit() }.length != 8) throw ErroCasa(CampoCasa.CEP, "Informe um CEP válido com 8 números.")
        if (d.bairro.isBlank()) throw ErroCasa(CampoCasa.BAIRRO, "Informe o bairro do imóvel.")
        if (Textos.limpar(d.bairro).length > 60) throw ErroCasa(CampoCasa.BAIRRO, "O bairro deve ter no máximo 60 caracteres.")
        if (runCatching { CodigoCasa.siglaDoBairro(d.bairro) }.isFailure) {
            throw ErroCasa(CampoCasa.BAIRRO, "Informe um nome de bairro válido (com letras).")
        }
        if (d.rua.isBlank()) throw ErroCasa(CampoCasa.RUA, "Informe a rua do imóvel.")
        if (!Textos.comLetras(d.rua, 120)) throw ErroCasa(CampoCasa.RUA, "Informe uma rua válida, com letras e até 120 caracteres.")
        if (d.numero.isBlank()) throw ErroCasa(CampoCasa.NUMERO, "Informe o número do imóvel.")
        if (runCatching { CodigoCasa.normalizarNumero(d.numero) }.isFailure) {
            throw ErroCasa(CampoCasa.NUMERO, "Informe um número válido (ex.: 123, 45A ou SN).")
        }
        if (d.cidade.isBlank()) throw ErroCasa(CampoCasa.CIDADE, "Informe a cidade.")
        if (!Textos.nomeDePessoa(d.cidade, 60)) throw ErroCasa(CampoCasa.CIDADE, "Informe uma cidade válida, só com letras.")
        if (!Regex("^[A-Za-z]{2}$").matches(d.uf.trim())) throw ErroCasa(CampoCasa.UF, "Informe a UF com 2 letras (ex.: PE).")
        if (d.uf.trim().uppercase() !in UFS) throw ErroCasa(CampoCasa.UF, "Essa UF não existe. Use a sigla do estado (ex.: PE).")
        val valor = lerValor(d.valorAluguel) ?: throw ErroCasa(CampoCasa.VALOR, "Informe um valor numérico válido para o aluguel.")
        if (valor < 0) throw ErroCasa(CampoCasa.VALOR, "O valor do aluguel não pode ser negativo.")
        if (valor > VALOR_MAXIMO) throw ErroCasa(CampoCasa.VALOR, "Confira o valor: o máximo aceito é R$ 1.000.000,00.")
        // O nome do morador só é digitado na casa sem contrato; com contrato ele vem do cadastro do inquilino
        if (d.alugada && d.inquilinoNome.isNotBlank() && !Textos.nomeDePessoa(d.inquilinoNome)) {
            throw ErroCasa(CampoCasa.INQUILINO, "O nome do morador deve ter só letras (pelo menos 2).")
        }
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
            "rua" to Textos.limpar(d.rua),
            "numero" to d.numero.trim(),
            "bairro" to Textos.limpar(d.bairro),
            "cep" to formatarCep(d.cep),
            "cidade" to Textos.limpar(d.cidade),
            "uf" to d.uf.trim().uppercase(),
            "valorAluguel" to lerValor(d.valorAluguel),
            "situacao" to situacao(d),
            "inquilinoNome" to if (d.alugada) Textos.limpar(d.inquilinoNome).ifBlank { null } else null,
            "aluguelAtrasado" to aluguelAtrasado,
            "iptuAno" to anoAtual,
            "iptuPago" to d.iptuPago,
            "aguaPendente" to d.aguaPendente,
            "luzPendente" to d.luzPendente,
        )
    }
}
