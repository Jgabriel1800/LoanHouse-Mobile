package br.edu.ifpe.loanhouse.data.model

import com.google.firebase.firestore.Exclude

/**
 * Documento da coleção "eventos": compromissos do calendário, no mesmo formato do site
 * (web/js/utils/validacao-evento.js): titulo, data (AAAA-MM-DD), hora (HH:MM, opcional),
 * tipo, casaId e descricao. Os vencimentos de aluguel não ficam aqui: saem dos contratos e pagamentos.
 */
data class Evento(
    @get:Exclude var id: String = "",
    var titulo: String = "",
    /** visita, vistoria, manutencao, reuniao ou outro */
    var tipo: String = "visita",
    /** AAAA-MM-DD */
    var data: String = "",
    /** Nome antigo do campo de data (eventos criados pelo app antes de 29/11). Só leitura. */
    @get:Exclude var inicio: String? = null,
    /** HH:MM, opcional */
    var hora: String? = null,
    var casaId: String? = null,
    var descricao: String? = null,
) {
    /** Data do evento, aceitando o campo antigo. */
    @get:Exclude val dia: String get() = data.ifBlank { inicio.orEmpty() }
}
