package br.edu.ifpe.loanhouse.data.model

import com.google.firebase.firestore.Exclude

/** Documento da coleção "parceiros": prestadores de serviço (eletricista, encanador...). */
data class Parceiro(
    @get:Exclude var id: String = "",
    var nome: String = "",
    var servico: String = "",
    var telefone: String = "",
    var observacoes: String? = null,
)

/** Documento da coleção "estoque": materiais guardados para manutenção. */
data class ItemEstoque(
    @get:Exclude var id: String = "",
    var nome: String = "",
    var quantidade: Double = 0.0,
    var unidade: String = "unidade",
    var nomeBusca: String? = null,
)
