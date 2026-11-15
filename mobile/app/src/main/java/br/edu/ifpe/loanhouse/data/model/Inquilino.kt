package br.edu.ifpe.loanhouse.data.model

import com.google.firebase.firestore.Exclude

/** Cônjuge, guardado dentro do próprio documento do inquilino (igual ao site). */
data class Conjuge(
    var nomeCompleto: String = "",
    var cpf: String = "",
    var rg: String = "",
    var telefone: String = "",
)

/** Documento da coleção "inquilinos". Mesmos campos de normalizarDadosInquilino() do site. */
data class Inquilino(
    @get:Exclude var id: String = "",
    var nomeCompleto: String = "",
    var cpf: String = "",
    var rg: String = "",
    var telefone: String = "",
    /** solteiro, casado, divorciado ou viuvo */
    var estadoCivil: String = "solteiro",
    var fotoUrl: String? = null,
    var conjuge: Conjuge? = null,
    var alugariaNovamente: Boolean? = true,
)
