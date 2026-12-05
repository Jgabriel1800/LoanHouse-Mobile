package br.edu.ifpe.loanhouse.domain

import br.edu.ifpe.loanhouse.data.model.Casa
import br.edu.ifpe.loanhouse.data.model.Inquilino
import org.junit.Assert.assertEquals
import org.junit.Test

class BuscaTest {

    private val casas = listOf(
        Casa(codigo = "SAO-123", rua = "Rua da Casa 1", numero = "123", bairro = "São Pedro", inquilinoNome = "João Carlos da Silva", inquilinoTelefone = "(81) 99999-1234"),
        Casa(codigo = "BOA-205", rua = "Rua da Casa 4", numero = "205", bairro = "Boa Vista", situacao = "vaga"),
    )

    @Test
    fun casaPorMoradorSemAcento() {
        assertEquals(listOf("SAO-123"), Busca.casas(casas, "joao").map { it.codigo })
    }

    @Test
    fun casaPorCodigoBairroERua() {
        assertEquals(listOf("BOA-205"), Busca.casas(casas, "boa-2").map { it.codigo })
        assertEquals(listOf("SAO-123"), Busca.casas(casas, "sao pedro").map { it.codigo })
        assertEquals(listOf("BOA-205"), Busca.casas(casas, "casa 4").map { it.codigo })
    }

    @Test
    fun buscaVaziaDevolveTudoENadaAchadoDevolveVazio() {
        assertEquals(2, Busca.casas(casas, "  ").size)
        assertEquals(0, Busca.casas(casas, "xyz").size)
    }

    @Test
    fun inquilinoPorNomeTelefoneOuCasa() {
        val lista = listOf(
            Inquilino(id = "1", nomeCompleto = "Antônio Pereira", telefone = "(81) 98888-0000"),
            Inquilino(id = "2", nomeCompleto = "Maria Souza", telefone = "(81) 97777-1111"),
        )
        val casaDe = mapOf("2" to "TAN-210")
        assertEquals(listOf("1"), Busca.inquilinos(lista, casaDe, "antonio").map { it.id })
        assertEquals(listOf("2"), Busca.inquilinos(lista, casaDe, "tan").map { it.id })
        assertEquals(listOf("2"), Busca.inquilinos(lista, casaDe, "7777").map { it.id })
        assertEquals(2, Busca.inquilinos(lista, casaDe, "").size)
    }
}
