package br.edu.ifpe.loanhouse.domain

import br.edu.ifpe.loanhouse.data.model.Casa
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Cadastro da casa (código, validação, documento gravado) e Painel por situação. */
class CadastroEPainelTest {

    private fun dados(
        cep: String = "55150-010",
        bairro: String = "Boa Vista",
        numero: String = "205",
        valor: String = "950,00",
        alugada: Boolean = true,
        aluguelPago: Boolean = true,
        uf: String = "pe",
    ) = DadosCasa(
        cep = cep, rua = "Rua do Sol", numero = numero, bairro = bairro, cidade = "Belo Jardim", uf = uf,
        valorAluguel = valor, inquilinoNome = "Pedro Lima", alugada = alugada, aluguelPago = aluguelPago,
        iptuPago = true, aguaPendente = false, luzPendente = false,
    )

    @Test
    fun codigoRepetidoGanhaSufixoIgualAoSite() {
        assertEquals("BOA-123", CodigoCasa.disponivel("BOA-123", listOf("SAO-123")))
        assertEquals("BOA-123-2", CodigoCasa.disponivel("BOA-123", listOf("BOA-123")))
        assertEquals("BOA-123-3", CodigoCasa.disponivel("BOA-123", listOf("BOA-123", "BOA-123-2")))
        assertTrue(CodigoCasa.FORMATO.matches("BOA-123-2"))
    }

    @Test
    fun previaDoCodigoSoComBairroENumero() {
        assertEquals("CEN-45", CodigoCasa.previa("Centro", "45"))
        assertNull(CodigoCasa.previa("", "45"))
        assertNull(CodigoCasa.previa("Centro", "  "))
    }

    @Test
    fun cepEValor() {
        assertEquals("55150-000", ValidacaoCasa.formatarCep("55150000"))
        assertEquals(1200.5, ValidacaoCasa.lerValor("1.200,50")!!, 0.001)
        assertEquals(1200.5, ValidacaoCasa.lerValor("1200.50")!!, 0.001)
        assertEquals(0.0, ValidacaoCasa.lerValor("")!!, 0.001)
        assertNull(ValidacaoCasa.lerValor("abc"))
    }

    @Test
    fun validacaoApontaOCampoErrado() {
        fun campoDoErro(d: DadosCasa): CampoCasa? = try {
            ValidacaoCasa.validar(d); null
        } catch (e: ErroCasa) {
            e.campo
        }
        assertEquals(CampoCasa.CEP, campoDoErro(dados(cep = "5515")))
        assertEquals(CampoCasa.BAIRRO, campoDoErro(dados(bairro = "123")))
        assertEquals(CampoCasa.NUMERO, campoDoErro(dados(numero = "--")))
        assertEquals(CampoCasa.VALOR, campoDoErro(dados(valor = "-10")))
        assertEquals(CampoCasa.UF, campoDoErro(dados(uf = "Pernambuco")))
        assertNull(campoDoErro(dados()))
    }

    @Test
    fun documentoGravadoIgualAoDoSite() {
        val doc = ValidacaoCasa.paraFirestore(dados(aluguelPago = false), 2026)
        assertEquals("atrasada", doc["situacao"])
        assertEquals(true, doc["aluguelAtrasado"])
        assertEquals("PE", doc["uf"])
        assertEquals(950.0, doc["valorAluguel"])
        assertEquals(2026, doc["iptuAno"])

        val vaga = ValidacaoCasa.paraFirestore(dados(alugada = false, aluguelPago = false), 2026)
        assertEquals("vaga", vaga["situacao"])
        assertEquals(false, vaga["aluguelAtrasado"])
        assertNull(vaga["inquilinoNome"])
    }

    @Test
    fun dadosInvalidosNaoViramDocumento() {
        try {
            ValidacaoCasa.paraFirestore(dados(cep = ""), 2026)
            fail("Deveria recusar CEP vazio")
        } catch (e: ErroCasa) {
            assertEquals(CampoCasa.CEP, e.campo)
        }
    }

    private val casas = listOf(
        Casa(codigo = "SAN-124", situacao = "vaga", valorAluguel = 750.0),
        Casa(codigo = "SAO-123", situacao = "alugada", valorAluguel = 1900.0, iptuAno = 2026, iptuPago = true),
        Casa(codigo = "TAN-210", situacao = "alugada", valorAluguel = 1200.0, aluguelAtrasado = true),
        Casa(codigo = "BOA-205", situacao = "alugada", valorAluguel = 950.0, aguaPendente = true),
        Casa(codigo = "CEN-45", situacao = "vaga", valorAluguel = 800.0),
    )

    @Test
    fun resumoDoPainel() {
        val r = Painel.resumo(casas)
        assertEquals(5, r.total)
        assertEquals(2, r.comPendencia)
        assertEquals(1, r.alugadas)
        assertEquals(2, r.vagas)
        assertEquals(1900.0 + 1200.0 + 950.0, r.aluguelPrevisto, 0.001)
        assertEquals(1200.0, r.aluguelEmAtraso, 0.001)
    }

    @Test
    fun gruposNaOrdemDoApp() {
        val grupos = Painel.agrupar(casas)
        assertEquals(listOf(EstadoCasa.COM_PENDENCIA, EstadoCasa.ALUGADA, EstadoCasa.VAGA), grupos.map { it.first })
        assertEquals(listOf("BOA-205", "TAN-210"), grupos[0].second.map { it.codigo })
        assertEquals(listOf("CEN-45", "SAN-124"), grupos[2].second.map { it.codigo })
    }

    @Test
    fun filtroMostraSoUmGrupoMesmoVazio() {
        assertEquals(listOf("SAO-123"), Painel.agrupar(casas, EstadoCasa.ALUGADA).single().second.map { it.codigo })
        val semVagas = Painel.agrupar(casas.filter { it.situacao != "vaga" }, EstadoCasa.VAGA)
        assertEquals(1, semVagas.size)
        assertTrue(semVagas.single().second.isEmpty())
        // Sem filtro, grupo vazio não aparece
        assertEquals(2, Painel.agrupar(casas.filter { it.situacao != "vaga" }).size)
    }
}
