package br.edu.ifpe.loanhouse.domain

import br.edu.ifpe.loanhouse.data.model.Casa
import br.edu.ifpe.loanhouse.data.model.Contrato
import br.edu.ifpe.loanhouse.data.model.ItemEstoque
import br.edu.ifpe.loanhouse.data.model.Pagamento
import br.edu.ifpe.loanhouse.data.model.Parceiro
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Aba Recursos (parceiros e estoque) e relatório mensal. */
class RecursosERelatorioTest {

    @Test
    fun parceiroIgualAoSite() {
        val doc = ValidacaoParceiro.paraFirestore("  José   Silva ", "Eletricista", "81999990000", " Atende sábado ")
        assertEquals("José Silva", doc["nome"])
        assertEquals("(81) 99999-0000", doc["telefone"])
        assertEquals("Atende sábado", doc["observacoes"])
        fun campo(nome: String, servico: String, tel: String) = try {
            ValidacaoParceiro.paraFirestore(nome, servico, tel, ""); null
        } catch (e: ErroRecurso) {
            e.campo
        }
        assertEquals(CampoRecurso.NOME, campo("J", "Pintor", "81999990000"))
        assertEquals(CampoRecurso.SERVICO, campo("João", "", "81999990000"))
        assertEquals(CampoRecurso.TELEFONE, campo("João", "Pintor", "9999"))
    }

    @Test
    fun parceirosPorServicoENomeEBusca() {
        val lista = listOf(
            Parceiro(nome = "Zé", servico = "Pintor", telefone = "(81) 3333-0000"),
            Parceiro(nome = "Ana", servico = "Eletricista", telefone = "(81) 99999-1111"),
            Parceiro(nome = "Bruno", servico = "eletricista", telefone = "(87) 98888-2222", observacoes = "Faz instalação de chuveiro"),
        )
        assertEquals(listOf("Ana", "Bruno", "Zé"), ValidacaoParceiro.ordenar(lista).map { it.nome })
        assertEquals(listOf("Bruno"), ValidacaoParceiro.filtrar(lista, "CHUVEIRO").map { it.nome })
        assertEquals(listOf("Bruno"), ValidacaoParceiro.filtrar(lista, "98888").map { it.nome })
        assertEquals(listOf("Ana", "Bruno"), ValidacaoParceiro.filtrar(lista, "ELÉTRIC").map { it.nome })
    }

    @Test
    fun estoqueIgualAoSite() {
        assertEquals(1200.5, ValidacaoEstoque.converterQuantidade("1.200,50")!!, 0.0001)
        assertEquals(2.5, ValidacaoEstoque.converterQuantidade("2.5")!!, 0.0001)
        assertNull(ValidacaoEstoque.converterQuantidade("dez"))
        val doc = ValidacaoEstoque.paraFirestore("Cimento  CP-II", "10", "Saco")
        assertEquals("Cimento CP-II", doc["nome"])
        assertEquals("cimento cp-ii", doc["nomeBusca"])
        assertEquals(10.0, doc["quantidade"])
        assertEquals("saco", doc["unidade"])
        assertEquals("2,5", ValidacaoEstoque.formatarQuantidade(2.5))
        assertEquals("1.200", ValidacaoEstoque.formatarQuantidade(1200.0))
    }

    @Test
    fun quantidadeNaoFicaNegativa() {
        assertEquals(9.0, ValidacaoEstoque.novaQuantidade(10.0, -1.0), 0.0)
        assertEquals(0.3, ValidacaoEstoque.novaQuantidade(0.1, 0.2), 0.0)
        try {
            ValidacaoEstoque.novaQuantidade(0.0, -1.0)
            fail("Deveria impedir estoque negativo")
        } catch (e: IllegalStateException) {
            // ok
        }
        assertTrue(ValidacaoEstoque.emFalta(ItemEstoque(nome = "Tinta", quantidade = 0.0)))
        assertEquals(listOf("Areia", "Cimento", "Tinta"),
            ValidacaoEstoque.ordenar(listOf(ItemEstoque(nome = "Tinta"), ItemEstoque(nome = "areia"), ItemEstoque(nome = "Cimento"))).map { it.nome.replaceFirstChar { c -> c.uppercase() } })
    }

    @Test
    fun relatorioDoMes() {
        val casas = listOf(
            Casa(codigo = "COH-135", situacao = "vaga"),
            Casa(codigo = "SAO-123", situacao = "alugada"),
            Casa(codigo = "TAN-210", situacao = "atrasada"),
        )
        val contratos = listOf(
            Contrato(id = "c1", casaId = "SAO-123", inquilinoNome = "João", dataInicio = "2026-01-01", valorAluguel = 1200.0, diaVencimento = 10),
            Contrato(id = "c2", casaId = "TAN-210", inquilinoNome = "Carlos", dataInicio = "2026-01-01", valorAluguel = 1100.0, diaVencimento = 10),
            Contrato(id = "c3", casaId = "EDS-198", inquilinoNome = "Antonio", dataInicio = "2026-11-20", valorAluguel = 6000.0, diaVencimento = 30),
        )
        val pagos = listOf(Pagamento(contratoId = "c1", referencia = "2026-11", status = "pago"))
        val r = Relatorio.resumo(casas, contratos, pagos, 2026, 11, "2026-11-29")
        assertEquals(8300.0, r.previsto, 0.001)
        assertEquals(1200.0, r.recebido, 0.001)
        assertEquals(1100.0, r.emAtraso, 0.001)
        assertEquals(6000.0, r.aVencer, 0.001)
        assertEquals(67, r.ocupacao)
        // Ordem: pagos, a vencer, atrasados (ordem do enum), depois por casa
        assertEquals(listOf("SAO-123", "EDS-198", "TAN-210"), r.vencimentos.map { it.casaId })
        val texto = Relatorio.texto(r, 2026, 11)
        assertTrue(texto.startsWith("LoanHouse • Relatório de Novembro de 2026"))
        assertTrue(texto.contains("Ocupação: 2 de 3 casas (67%)"))
    }

    @Test
    fun contagemUsaSingularSoParaUm() {
        assertEquals("1 evento", Formatos.contagem(1, "evento", "eventos"))
        assertEquals("0 eventos", Formatos.contagem(0, "evento", "eventos"))
        assertEquals("3 materiais", Formatos.contagem(3, "material", "materiais"))
    }

    @Test
    fun unidadeVaiParaOPluralQuandoNaoEUm() {
        assertEquals("unidade", Formatos.unidade(1.0, "unidade"))
        assertEquals("unidades", Formatos.unidade(5.0, "unidade"))
        assertEquals("galões", Formatos.unidade(2.0, "galão"))
        assertEquals("pares", Formatos.unidade(2.0, "par"))
        assertEquals("metros", Formatos.unidade(2.5, "metro"))
        assertEquals("kg", Formatos.unidade(3.0, "kg"))
        assertEquals("m²", Formatos.unidade(3.0, "m²"))
        assertEquals("peças", Formatos.unidade(0.0, "peça"))
    }
}
