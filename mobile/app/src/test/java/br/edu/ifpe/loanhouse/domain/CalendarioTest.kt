package br.edu.ifpe.loanhouse.domain

import br.edu.ifpe.loanhouse.data.model.Contrato
import br.edu.ifpe.loanhouse.data.model.Evento
import br.edu.ifpe.loanhouse.data.model.Pagamento
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Calendário (grade, vencimentos, eventos) e encerramento de contrato. */
class CalendarioTest {

    @Test
    fun gradeComecaNoDomingoCerto() {
        // 01/11/2026 é domingo; 01/12/2026 é terça
        val novembro = Calendario.grade(2026, 11)
        assertEquals(1, novembro[0])
        assertEquals(0, novembro.size % 7)
        val dezembro = Calendario.grade(2026, 12)
        assertEquals(listOf(null, null, 1), dezembro.take(3))
        assertEquals(31, dezembro.filterNotNull().size)
    }

    @Test
    fun trocaDeMesEAno() {
        assertEquals(2027 to 1, Calendario.somarMes(2026, 12, 1))
        assertEquals(2025 to 12, Calendario.somarMes(2026, 1, -1))
        assertEquals("Novembro de 2026", Calendario.nomeMes(2026, 11))
    }

    private val contratos = listOf(
        Contrato(id = "c1", casaId = "COH-135", inquilinoNome = "Antonio", dataInicio = "2026-03-01", valorAluguel = 950.0, diaVencimento = 5),
        Contrato(id = "c2", casaId = "EDS-198", inquilinoNome = "Antonio", dataInicio = "2026-11-20", valorAluguel = 6000.0, diaVencimento = 10),
        Contrato(id = "c3", casaId = "TAN-210", dataInicio = "2026-01-01", valorAluguel = 1200.0, diaVencimento = 31, status = "encerrado"),
    )

    @Test
    fun vencimentosDoMes() {
        val pagos = listOf(Pagamento(contratoId = "c1", referencia = "2026-11", status = "pago"))
        val nov = Calendario.vencimentosDoMes(contratos, pagos, 2026, 11, "2026-11-23")
        // EDS-198 começou dia 20, o vencimento de novembro (dia 10) é antes: não entra
        assertEquals(listOf("COH-135"), nov.map { it.casaId })
        assertEquals(StatusMensalidade.PAGO, nov[0].status)

        val dez = Calendario.vencimentosDoMes(contratos, emptyList(), 2026, 12, "2026-11-23")
        assertEquals(listOf("2026-12-05", "2026-12-10"), dez.map { it.data })
        assertTrue(dez.all { it.status == StatusMensalidade.PENDENTE })

        val out = Calendario.vencimentosDoMes(contratos, emptyList(), 2026, 10, "2026-11-23")
        assertEquals(StatusMensalidade.ATRASADO, out.single().status)
    }

    @Test
    fun itensDoDiaVencimentoPrimeiroEventosPorHora() {
        val v = VencimentoDia("2026-12-05", "COH-135", "Antonio", 950.0, StatusMensalidade.PENDENTE)
        val eventos = listOf(
            Evento(id = "a", titulo = "Sem hora", data = "2026-12-05"),
            Evento(id = "b", titulo = "Tarde", data = "2026-12-05", hora = "14:00"),
            // Evento antigo, gravado com "inicio" em vez de "data"
            Evento(id = "c", titulo = "Manhã", inicio = "2026-12-05", hora = "09:00"),
            Evento(id = "d", titulo = "Outro dia", data = "2026-12-06"),
        )
        val itens = Calendario.itensDoDia("2026-12-05", listOf(v), eventos)
        assertTrue(itens[0] is ItemDia.Vencimento)
        assertEquals(listOf("Manhã", "Tarde", "Sem hora"), itens.drop(1).map { (it as ItemDia.Compromisso).e.titulo })
        assertEquals(listOf("a", "b", "c", "d"), Calendario.eventosDoMes(eventos, 2026, 12).map { it.id })
        assertEquals(0, Calendario.eventosDoMes(eventos, 2026, 11).size)
    }

    @Test
    fun validacaoDoEvento() {
        val doc = ValidacaoEvento.paraFirestore("Visita", "VISTORIA", "24/11/2026", "9:30", "coh-135", "")
        assertEquals("2026-11-24", doc["data"])
        assertEquals("vistoria", doc["tipo"])
        assertEquals("visita", ValidacaoEvento.paraFirestore("Reunião", "compromisso", "24/11/2026", "", null, "")["tipo"])
        assertEquals("09:30", doc["hora"])
        assertEquals("COH-135", doc["casaId"])
        assertNull(doc["descricao"])
        fun campo(titulo: String, data: String, hora: String) = try {
            ValidacaoEvento.paraFirestore(titulo, "visita", data, hora, null, ""); null
        } catch (e: ErroEvento) {
            e.campo
        }
        assertEquals(CampoEvento.TITULO, campo(" ", "24/11/2026", ""))
        assertEquals(CampoEvento.TITULO, campo("Oi", "24/11/2026", ""))
        assertEquals(CampoEvento.DATA, campo("Visita", "31/11/2026", ""))
        assertEquals(CampoEvento.HORA, campo("Visita", "24/11/2026", "25:00"))
    }

    @Test
    fun encerramentoIgualAoSite() {
        val doc = EncerramentoContrato.paraFirestore("23/11/2026", "2026-03-01", false, "", "2026-11-23")
        assertEquals("encerrado", doc["status"])
        assertEquals("2026-11-23", doc["dataFim"])
        assertEquals(false, doc["alugariaNovamente"])
        assertEquals("Contrato encerrado pelo app em 23/11/2026.", doc["comentarioFinal"])
        try {
            EncerramentoContrato.paraFirestore("01/01/2026", "2026-03-01", true, "x", "2026-11-23")
            throw AssertionError("deveria recusar data antes do início")
        } catch (e: IllegalArgumentException) {
            // ok
        }
    }
}
