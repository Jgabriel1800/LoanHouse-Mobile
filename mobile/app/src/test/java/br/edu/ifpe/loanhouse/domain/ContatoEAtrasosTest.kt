package br.edu.ifpe.loanhouse.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Botões de WhatsApp e ligação e textos da notificação de atraso. */
class ContatoEAtrasosTest {

    @Test
    fun numerosParaOsIntents() {
        assertEquals("5581999990000", Cobranca.numeroWhatsApp("(81) 99999-0000"))
        assertEquals("5581999990000", Cobranca.numeroWhatsApp("+55 81 99999-0000"))
        assertNull(Cobranca.numeroWhatsApp("9999"))
        assertEquals("81999990000", Cobranca.numeroLigacao("+55 (81) 99999-0000"))
        assertNull(Cobranca.numeroLigacao(""))
    }

    @Test
    fun mensagemDeCobrancaDasRegrasDeNegocio() {
        assertEquals(
            "Olá, Antonio, tudo bem? Passando pra lembrar do aluguel da casa COH-135, que venceu no dia 05/10.",
            Cobranca.mensagem("Antonio Mario", "COH-135", "05/10/2026"),
        )
        assertEquals(
            "Olá, Antonio, tudo bem? Passando pra lembrar do aluguel da casa COH-135, que venceu no dia 05/10.",
            Cobranca.mensagem("Antonio Mario", "COH-135", "2026-10-05"),
        )
        assertEquals(
            "Olá, tudo bem? Passando pra lembrar do aluguel da casa TAN-210.",
            Cobranca.mensagem(null, "TAN-210", null),
        )
    }

    @Test
    fun textosDaNotificacao() {
        val casas = listOf(
            CasaAtrasada("TAN-210", "Carlos Silva", null, 1200.0),
            CasaAtrasada("COH-135", "Antonio Mario", "05/10/2026", 1900.0),
        )
        assertEquals("2 casas com aluguel atrasado", Atrasos.titulo(casas))
        assertEquals("Aluguel atrasado na casa TAN-210", Atrasos.titulo(casas.take(1)))
        assertEquals("Nenhum aluguel atrasado", Atrasos.titulo(emptyList()))
        assertEquals(listOf("COH-135 • Antonio • venceu 05/10", "TAN-210 • Carlos"), Atrasos.linhas(casas))
        assertEquals(true, Atrasos.resumo(casas).contains("3.100,00"))
    }
}
