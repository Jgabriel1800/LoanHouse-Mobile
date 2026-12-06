package br.edu.ifpe.loanhouse.domain

import br.edu.ifpe.loanhouse.data.model.Contrato
import br.edu.ifpe.loanhouse.data.model.Pagamento
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Inquilino, contrato e mensalidades, com as regras de docs/regras-de-negocio.md. */
class InquilinosEPagamentosTest {

    @Test
    fun formatosDoInquilinoIguaisAoSite() {
        assertEquals("123.456.789-01", ValidacaoInquilino.formatarCpf("12345678901"))
        assertEquals("•••.•••.•••-01", ValidacaoInquilino.mascararCpf("123.456.789-01"))
        assertEquals("(81) 99999-0000", ValidacaoInquilino.formatarTelefone("81999990000"))
        assertEquals("(81) 3333-4444", ValidacaoInquilino.formatarTelefone("+55 81 3333-4444"))
        assertEquals("••.•••.456-PE", ValidacaoInquilino.mascararRg("9.123.456-PE"))
        assertFalse(ValidacaoInquilino.cpfValido("111.111.111-11"))
        assertTrue(ValidacaoInquilino.telefoneValido("5581999990000"))
    }

    @Test
    fun validacaoDoInquilino() {
        fun campo(d: DadosInquilino) = try {
            ValidacaoInquilino.validar(d); null
        } catch (e: ErroInquilino) {
            e.campo
        }
        val ok = DadosInquilino("Maria Souza", "52998224725", "", "81999990000", "solteiro")
        assertNull(campo(ok))
        assertEquals(CampoInquilino.NOME, campo(ok.copy(nomeCompleto = " ")))
        assertEquals(CampoInquilino.CPF, campo(ok.copy(cpf = "123")))
        assertEquals(CampoInquilino.TELEFONE, campo(ok.copy(telefone = "9999")))
        assertEquals(CampoInquilino.CONJUGE_NOME, campo(ok.copy(estadoCivil = "casado")))

        val doc = ValidacaoInquilino.paraFirestore(ok.copy(estadoCivil = "casado", conjugeNome = "João Souza"))
        assertEquals("529.982.247-25", doc["cpf"])
        assertEquals("(81) 99999-0000", doc["telefone"])
        assertEquals("João Souza", (doc["conjuge"] as Map<*, *>)["nomeCompleto"])
        assertNull(ValidacaoInquilino.paraFirestore(ok)["conjuge"])
    }

    @Test
    fun datas() {
        assertEquals("05/11/2026", Datas.paraBr("2026-11-05"))
        assertEquals("2026-11-05", Datas.deBr("5/11/2026"))
        assertNull(Datas.deBr("31/02/2026"))
        assertEquals(29, Datas.diasNoMes(2028, 2))
        assertEquals("11/2026", Datas.referenciaBr("2026-11"))
    }

    @Test
    fun vencimentoNoUltimoDiaQuandoOMesEhCurto() {
        assertEquals("2026-02-28", Mensalidades.vencimento("2026-02", 31))
        assertEquals("2026-11-05", Mensalidades.vencimento("2026-11", 5))
    }

    @Test
    fun mesesDoContrato() {
        // Começou em 10/09 com vencimento dia 5: setembro não entra (venceu antes do início)
        assertEquals(listOf("2026-10", "2026-11"), Mensalidades.referencias("2026-09-10", 5, "2026-11-15"))
        // Começou em 01/09 com vencimento dia 5: setembro entra
        assertEquals(listOf("2026-09", "2026-10", "2026-11"), Mensalidades.referencias("2026-09-01", 5, "2026-11-15"))
        // Virada de ano
        assertEquals(listOf("2026-12", "2027-01"), Mensalidades.referencias("2026-12-01", 10, "2027-01-02"))
    }

    @Test
    fun statusEDiaDoVencimentoAindaEmDia() {
        assertEquals(StatusMensalidade.PENDENTE, Mensalidades.status(false, "2026-11-15", "2026-11-15"))
        assertEquals(StatusMensalidade.ATRASADO, Mensalidades.status(false, "2026-11-14", "2026-11-15"))
        assertEquals(StatusMensalidade.PAGO, Mensalidades.status(true, "2026-10-05", "2026-11-15"))
    }

    @Test
    fun situacaoDaCasaPelasMensalidades() {
        val contrato = Contrato(id = "c1", casaId = "BOA-123", inquilinoId = "i1", dataInicio = "2026-09-01", valorAluguel = 900.0, diaVencimento = 5)
        val pagoSetembro = Pagamento(id = "c1_2026-09", contratoId = "c1", referencia = "2026-09", status = "pago")
        val lista = Mensalidades.montar(contrato, listOf(pagoSetembro), "2026-11-15")

        assertEquals(listOf("2026-11", "2026-10", "2026-09"), lista.map { it.referencia })
        assertEquals("c1_2026-11", lista.first().id)
        assertEquals(StatusMensalidade.PAGO, lista.last().status)
        assertEquals("atrasada", Mensalidades.situacaoDaCasa(lista))
        assertEquals("05/10/2026", Mensalidades.vencimentoAtrasado(lista))

        val tudoPago = lista.map { it.copy(status = StatusMensalidade.PAGO) }
        assertEquals("alugada", Mensalidades.situacaoDaCasa(tudoPago))
        assertNull(Mensalidades.vencimentoAtrasado(tudoPago))
    }

    @Test
    fun contratoIgualAoSite() {
        val doc = ValidacaoContrato.normalizar("boa-123", "i1", DadosContrato("1.200,50", "5", "01/11/2026"))
        assertEquals("BOA-123", doc["casaId"])
        assertEquals("2026-11-01", doc["dataInicio"])
        assertEquals(1200.5, doc["valorAluguel"])
        assertEquals(5, doc["diaVencimento"])
        assertEquals("ativo", doc["status"])

        fun campo(inq: String?, d: DadosContrato) = try {
            ValidacaoContrato.normalizar("BOA-123", inq, d); null
        } catch (e: ErroContrato) {
            e.campo
        }
        val ok = DadosContrato("900", "5", "01/11/2026")
        assertEquals(CampoContrato.INQUILINO, campo(null, ok))
        assertEquals(CampoContrato.VALOR, campo("i1", ok.copy(valorAluguel = "0")))
        assertEquals(CampoContrato.DIA, campo("i1", ok.copy(diaVencimento = "32")))
        assertEquals(CampoContrato.DATA, campo("i1", ok.copy(dataInicioBr = "2026-11-01")))
    }
}
