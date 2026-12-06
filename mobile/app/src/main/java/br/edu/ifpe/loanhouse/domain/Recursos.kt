package br.edu.ifpe.loanhouse.domain

import br.edu.ifpe.loanhouse.data.model.ItemEstoque
import br.edu.ifpe.loanhouse.data.model.Parceiro
import java.text.Collator
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.Normalizer
import java.util.Locale
import kotlin.math.roundToLong

/** Campo com erro nos formulários de parceiro e de material. */
enum class CampoRecurso { NOME, SERVICO, TELEFONE, QUANTIDADE, UNIDADE }

class ErroRecurso(val campo: CampoRecurso, mensagem: String) : IllegalArgumentException(mensagem)

private val PT_BR = Locale("pt", "BR")
private val COMPARADOR: Collator = Collator.getInstance(PT_BR).apply { strength = Collator.PRIMARY }

/** Texto sem acento e em minúsculas, para busca e ordenação (igual ao site). */
fun normalizarBusca(texto: String?): String =
    Normalizer.normalize(texto.orEmpty(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase().trim()

/** Parceiros / prestadores de serviço. Mesmas regras de web/js/utils/validacao-parceiro.js. */
object ValidacaoParceiro {

    val SERVICOS = listOf(
        "Eletricista", "Encanador", "Pedreiro", "Pintor", "Chaveiro", "Marceneiro",
        "Serralheiro", "Gesseiro", "Vidraceiro", "Técnico de Ar-Condicionado", "Dedetização", "Limpeza",
    )

    fun paraFirestore(nome: String, servico: String, telefone: String, observacoes: String): Map<String, Any?> {
        val n = nome.trim().replace(Regex("\\s+"), " ")
        if (n.length < 2) throw ErroRecurso(CampoRecurso.NOME, "Informe o nome do prestador de serviço (pelo menos 2 caracteres).")
        if (!Textos.comLetras(n, 120)) throw ErroRecurso(CampoRecurso.NOME, "O nome deve ter letras (pelo menos 2) e até 120 caracteres.")
        val s = servico.trim().replace(Regex("\\s+"), " ")
        if (s.length < 2) throw ErroRecurso(CampoRecurso.SERVICO, "Informe o serviço ou especialidade do parceiro.")
        if (!Textos.comLetras(s, 80)) throw ErroRecurso(CampoRecurso.SERVICO, "O serviço deve ter letras e até 80 caracteres.")
        val digitos = telefone.filter { it.isDigit() }
        if (!ValidacaoInquilino.telefoneValido(digitos)) {
            throw ErroRecurso(CampoRecurso.TELEFONE, "Telefone inválido. Use DDD e número, ex.: (81) 99999-0000.")
        }
        if (observacoes.trim().length > 500) throw ErroRecurso(CampoRecurso.NOME, "As observações devem ter no máximo 500 caracteres.")
        return mapOf(
            "nome" to n,
            "servico" to s,
            "telefone" to ValidacaoInquilino.formatarTelefone(digitos),
            "observacoes" to observacoes.trim(),
        )
    }

    /** Por serviço e depois por nome, sem diferenciar acento e maiúscula. */
    fun ordenar(lista: List<Parceiro>): List<Parceiro> =
        lista.sortedWith { a, b ->
            val c = COMPARADOR.compare(a.servico, b.servico)
            if (c != 0) c else COMPARADOR.compare(a.nome, b.nome)
        }

    fun filtrar(lista: List<Parceiro>, busca: String): List<Parceiro> {
        val termo = normalizarBusca(busca)
        if (termo.isEmpty()) return ordenar(lista)
        val digitos = termo.filter { it.isDigit() }
        return ordenar(lista).filter { p ->
            normalizarBusca("${p.nome} ${p.servico} ${p.telefone} ${p.observacoes.orEmpty()}").contains(termo) ||
                (digitos.isNotEmpty() && p.telefone.filter { it.isDigit() }.contains(digitos))
        }
    }
}

/** Estoque de materiais. Mesmas regras de web/js/utils/validacao-estoque.js. */
object ValidacaoEstoque {

    val UNIDADES = listOf("unidade", "caixa", "saco", "lata", "galão", "litro", "kg", "metro", "m²", "rolo", "peça", "par")

    /** "2,5", "1.200,50", "10" -> número. Null se não for uma quantidade. */
    fun converterQuantidade(texto: String): Double? {
        var t = texto.trim()
        if (t.isEmpty()) return null
        if (t.contains(',')) t = t.replace(".", "").replace(',', '.')
        if (!Regex("^-?\\d+(\\.\\d+)?$").matches(t)) return null
        return t.toDouble()
    }

    private fun arredondar(n: Double) = (n * 1000).roundToLong() / 1000.0

    fun paraFirestore(nome: String, quantidade: String, unidade: String): Map<String, Any?> {
        val n = nome.trim().replace(Regex("\\s+"), " ")
        if (n.isEmpty()) throw ErroRecurso(CampoRecurso.NOME, "Informe o nome do material.")
        if (n.length < 2) throw ErroRecurso(CampoRecurso.NOME, "O nome deve ter pelo menos 2 caracteres.")
        if (n.length > 80) throw ErroRecurso(CampoRecurso.NOME, "O nome deve ter no máximo 80 caracteres.")
        val q = converterQuantidade(quantidade)
            ?: throw ErroRecurso(CampoRecurso.QUANTIDADE, "Informe uma quantidade válida (ex.: 10 ou 2,5).")
        if (q < 0) throw ErroRecurso(CampoRecurso.QUANTIDADE, "A quantidade não pode ser negativa.")
        val u = unidade.trim()
        if (u.isEmpty()) throw ErroRecurso(CampoRecurso.UNIDADE, "Informe a unidade (ex.: saco, lata, metro).")
        if (u.length > 20) throw ErroRecurso(CampoRecurso.UNIDADE, "A unidade deve ter no máximo 20 caracteres.")
        return mapOf(
            "nome" to n,
            "nomeBusca" to normalizarBusca(n),
            "quantidade" to arredondar(q),
            "unidade" to u.lowercase(),
        )
    }

    /** Soma ou tira e não deixa ficar abaixo de zero (calcularNovaQuantidade do site). */
    fun novaQuantidade(atual: Double, delta: Double): Double {
        val resultado = arredondar(atual + delta)
        if (resultado < 0) throw IllegalStateException("Não há quantidade suficiente no estoque para essa retirada.")
        return resultado
    }

    fun emFalta(item: ItemEstoque) = item.quantidade <= 0

    /** "12" ou "2,5" (até 3 casas, como o site). */
    fun formatarQuantidade(q: Double): String =
        DecimalFormat("#,##0.###", DecimalFormatSymbols(PT_BR)).format(q)

    fun ordenar(lista: List<ItemEstoque>): List<ItemEstoque> = lista.sortedWith { a, b -> COMPARADOR.compare(a.nome, b.nome) }

    fun filtrar(lista: List<ItemEstoque>, busca: String): List<ItemEstoque> {
        val termo = normalizarBusca(busca)
        return ordenar(lista).filter { termo.isEmpty() || normalizarBusca(it.nome).contains(termo) }
    }
}
