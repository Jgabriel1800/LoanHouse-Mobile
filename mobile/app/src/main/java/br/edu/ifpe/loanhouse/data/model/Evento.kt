package br.edu.ifpe.loanhouse.data.model

import com.google.firebase.firestore.Exclude

/**
 * Documento da coleção "eventos" (docs/modelagem-banco.md): visitas e compromissos do calendário.
 * Datas em AAAA-MM-DD, como o resto do banco. Os vencimentos de aluguel não ficam aqui:
 * são calculados dos contratos e pagamentos.
 */
data class Evento(
    @get:Exclude var id: String = "",
    var titulo: String = "",
    /** visita ou compromisso */
    var tipo: String = "compromisso",
    /** AAAA-MM-DD */
    var inicio: String = "",
    var fim: String? = null,
    /** HH:MM, opcional */
    var hora: String? = null,
    var casaId: String? = null,
    var descricao: String? = null,
)
