package br.edu.ifpe.loanhouse.domain

import br.edu.ifpe.loanhouse.data.model.Casa
import br.edu.ifpe.loanhouse.data.model.Inquilino

/**
 * Busca das abas Casas e Inquilinos. Ignora acentos e maiúsculas ("joao" acha "João")
 * e, quando a pessoa digita números, compara só os dígitos do telefone ("9999" acha "(81) 99999-0000").
 */
object Busca {

    private fun casa(texto: String?, termo: String) = normalizarBusca(texto).contains(termo)

    private fun digitosBatem(texto: String?, termo: String): Boolean {
        val digitos = termo.filter { it.isDigit() }
        return digitos.length >= 3 && texto.orEmpty().filter { it.isDigit() }.contains(digitos)
    }

    /** Casa pelo código, rua, número, bairro, cidade ou nome do morador. */
    fun casas(lista: List<Casa>, busca: String): List<Casa> {
        val termo = normalizarBusca(busca)
        if (termo.isEmpty()) return lista
        return lista.filter { c ->
            listOf(c.codigo, c.rua, "${c.rua} ${c.numero}", c.bairro, c.cidade, c.inquilinoNome).any { casa(it, termo) } ||
                digitosBatem(c.inquilinoTelefone, termo)
        }
    }

    /** Inquilino pelo nome, telefone ou código da casa onde mora. */
    fun inquilinos(lista: List<Inquilino>, casaDe: Map<String, String>, busca: String): List<Inquilino> {
        val termo = normalizarBusca(busca)
        if (termo.isEmpty()) return lista
        return lista.filter { i ->
            casa(i.nomeCompleto, termo) || casa(casaDe[i.id], termo) || digitosBatem(i.telefone, termo)
        }
    }
}
