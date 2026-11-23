package br.edu.ifpe.loanhouse.data.repository

import br.edu.ifpe.loanhouse.data.model.Evento
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration

/** Coleção "eventos" (visitas e compromissos do calendário), compartilhada com o site. */
class EventoRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {

    /** Eventos entre [inicio] e [fim] (AAAA-MM-DD), em tempo real. Filtro de um campo só, sem índice. */
    fun escutarPeriodo(
        inicio: String,
        fim: String,
        aoReceber: (List<Evento>) -> Unit,
        aoFalhar: (FirebaseFirestoreException) -> Unit,
    ): ListenerRegistration =
        db.collection(COLECAO)
            .whereGreaterThanOrEqualTo("inicio", inicio)
            .whereLessThanOrEqualTo("inicio", fim)
            .addSnapshotListener { snapshot, erro ->
                if (erro != null) {
                    aoFalhar(erro)
                    return@addSnapshotListener
                }
                aoReceber(snapshot?.documents.orEmpty().mapNotNull { d -> d.toObject(Evento::class.java)?.apply { id = d.id } })
            }

    /** Cria (id vazio) ou atualiza o evento. */
    fun salvar(id: String, dados: Map<String, Any?>): Task<Void> {
        val colecao = db.collection(COLECAO)
        return if (id.isBlank()) {
            colecao.document().set(dados + mapOf("criadoEm" to FieldValue.serverTimestamp(), "atualizadoEm" to FieldValue.serverTimestamp()))
        } else {
            colecao.document(id).update(dados + mapOf("atualizadoEm" to FieldValue.serverTimestamp()))
        }
    }

    fun excluir(id: String): Task<Void> = db.collection(COLECAO).document(id).delete()

    companion object {
        const val COLECAO = "eventos"
    }
}
