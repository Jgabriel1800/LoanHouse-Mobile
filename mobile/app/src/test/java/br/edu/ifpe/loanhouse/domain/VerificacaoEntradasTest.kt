package br.edu.ifpe.loanhouse.domain

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verificação das entradas que o professor pode tentar na apresentação.
 * Cada teste diz o que DEVERIA acontecer: verde = o app já se protege; vermelho = o app aceita algo que não devia.
 * Com as correções de 06/12 todos ficam verdes: serve de prova de que as entradas absurdas são recusadas.
 */
class VerificacaoEntradasTest {

    private fun recusa(acao: () -> Unit) = runCatching(acao).isFailure

    private fun casa(valor: String = "800", cidade: String = "Belo Jardim", uf: String = "PE", rua: String = "Rua A", inquilino: String = "") =
        DadosCasa(cep = "55150-550", rua = rua, numero = "10", bairro = "Centro", cidade = cidade, uf = uf, valorAluguel = valor,
            inquilinoNome = inquilino, alugada = inquilino.isNotEmpty(), aluguelPago = true, iptuPago = true, aguaPendente = false, luzPendente = false)

    private fun inquilino(nome: String = "Maria Souza", cpf: String = "529.982.247-25", telefone: String = "(81) 99999-1234") =
        DadosInquilino(nomeCompleto = nome, cpf = cpf, rg = "", telefone = telefone, estadoCivil = "solteiro")

    private fun contrato(valor: String = "800", dia: String = "10", inicio: String = "01/01/2026") =
        ValidacaoContrato.normalizar("BOA-1", "x", DadosContrato(valor, dia, inicio))

    // ---------- Já protegido (devem ficar verdes) ----------

    @Test fun ok_cep_com_letras_e_recusado() = assertTrue(recusa { ValidacaoCasa.paraFirestore(casa().copy(cep = "abcdefgh"), 2026) })
    @Test fun ok_valor_com_letras_e_recusado() = assertTrue(recusa { ValidacaoCasa.paraFirestore(casa(valor = "12a"), 2026) })
    @Test fun ok_valor_negativo_e_recusado() = assertTrue(recusa { ValidacaoCasa.paraFirestore(casa(valor = "-50"), 2026) })
    @Test fun ok_bairro_so_com_numeros_e_recusado() = assertTrue(recusa { ValidacaoCasa.paraFirestore(casa().copy(bairro = "123"), 2026) })
    @Test fun ok_dia_de_vencimento_32_e_recusado() = assertTrue(recusa { contrato(dia = "32") })
    @Test fun ok_dia_de_vencimento_com_letras_e_recusado() = assertTrue(recusa { contrato(dia = "abc") })
    @Test fun ok_data_31_de_fevereiro_e_recusada() = assertTrue(recusa { contrato(inicio = "31/02/2026") })
    @Test fun ok_hora_25h_e_recusada() = assertTrue(recusa { ValidacaoEvento.normalizarHora("25:00") })
    @Test fun ok_cpf_com_letras_e_recusado() = assertTrue(recusa { ValidacaoInquilino.paraFirestore(inquilino(cpf = "abc")) })
    @Test fun ok_quantidade_negativa_e_recusada() = assertTrue(recusa { ValidacaoEstoque.paraFirestore("Tomada", "-5", "unidade") })
    @Test fun ok_estoque_nao_fica_negativo() = assertTrue(recusa { ValidacaoEstoque.novaQuantidade(5.0, -6.0) })

    // ---------- Pontos que o professor pode achar (vermelho = problema) ----------

    @Test fun problema_nome_do_inquilino_so_com_numeros() = assertTrue(recusa { ValidacaoInquilino.paraFirestore(inquilino(nome = "12345")) })
    @Test fun problema_nome_do_inquilino_com_uma_letra() = assertTrue(recusa { ValidacaoInquilino.paraFirestore(inquilino(nome = "A")) })
    @Test fun problema_morador_da_casa_so_com_numeros() = assertTrue(recusa { ValidacaoCasa.paraFirestore(casa(inquilino = "123"), 2026) })
    @Test fun problema_parceiro_com_nome_numerico() = assertTrue(recusa { ValidacaoParceiro.paraFirestore("12", "Eletricista", "81999991234", "") })
    @Test fun problema_cpf_com_digito_verificador_errado() = assertTrue(recusa { ValidacaoInquilino.paraFirestore(inquilino(cpf = "123.456.789-00")) })
    @Test fun problema_telefone_com_ddd_00() = assertTrue(recusa { ValidacaoInquilino.paraFirestore(inquilino(telefone = "(00) 00000-0000")) })
    @Test fun problema_contrato_no_ano_1000() = assertTrue(recusa { contrato(inicio = "01/01/1000") })
    @Test fun problema_contrato_no_ano_9999() = assertTrue(recusa { contrato(inicio = "01/01/9999") })
    @Test fun problema_cidade_so_com_numeros() = assertTrue(recusa { ValidacaoCasa.paraFirestore(casa(cidade = "123"), 2026) })
    @Test fun problema_uf_que_nao_existe() = assertTrue(recusa { ValidacaoCasa.paraFirestore(casa(uf = "XX"), 2026) })
    @Test fun problema_rua_so_com_simbolos() = assertTrue(recusa { ValidacaoCasa.paraFirestore(casa(rua = "!!!"), 2026) })
    @Test fun problema_rua_com_500_letras() = assertTrue(recusa { ValidacaoCasa.paraFirestore(casa(rua = "a".repeat(500)), 2026) })
    @Test fun problema_titulo_do_evento_com_500_letras() = assertTrue(recusa { ValidacaoEvento.paraFirestore("a".repeat(500), "visita", "10/12/2026", "", null, "") })
    @Test fun problema_valor_infinity() = assertTrue(recusa { ValidacaoCasa.paraFirestore(casa(valor = "Infinity"), 2026) })
    @Test fun problema_valor_nan() = assertTrue(recusa { ValidacaoCasa.paraFirestore(casa(valor = "NaN"), 2026) })
    @Test fun problema_valor_em_notacao_cientifica() = assertTrue(recusa { ValidacaoCasa.paraFirestore(casa(valor = "1e5"), 2026) })
    @Test fun problema_contrato_com_valor_infinity() = assertTrue(recusa { contrato(valor = "Infinity") })
}
