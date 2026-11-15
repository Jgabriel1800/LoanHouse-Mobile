package br.edu.ifpe.loanhouse.data.model

import com.google.firebase.firestore.Exclude

/**
 * Documento da coleção "contratos": liga um inquilino a uma casa.
 * Datas no formato AAAA-MM-DD, como o site grava (web/js/utils/validacao-contrato.js).
 */
data class Contrato(
    @get:Exclude var id: String = "",
    var casaId: String = "",
    var inquilinoId: String = "",
    var inquilinoNome: String = "",
    var inquilinoTelefone: String = "",
    var dataInicio: String = "",
    var dataFim: String? = null,
    var valorAluguel: Double = 0.0,
    var diaVencimento: Long = 1,
    /** ativo ou encerrado */
    var status: String = "ativo",
    var comentarioFinal: String? = null,
)

/** Documento da coleção "pagamentos". ID = {contratoId}_{AAAA-MM}, uma mensalidade por mês. */
data class Pagamento(
    @get:Exclude var id: String = "",
    var contratoId: String = "",
    var casaId: String = "",
    var inquilinoId: String = "",
    var referencia: String = "",
    var vencimento: String = "",
    var valor: Double = 0.0,
    /** pendente, pago ou atrasado */
    var status: String = "pendente",
    var pagoEm: com.google.firebase.Timestamp? = null,
)
