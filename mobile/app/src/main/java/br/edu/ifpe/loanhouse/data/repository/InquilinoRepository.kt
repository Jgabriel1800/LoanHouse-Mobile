package br.edu.ifpe.loanhouse.data.repository

import br.edu.ifpe.loanhouse.data.model.Inquilino
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration

/** Acesso à coleção "inquilinos", compartilhada com o site (web/js/services/inquilinos.js). */
class InquilinoRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {

    /** Todos os inquilinos em ordem alfabética, em tempo real. */
    fun escutarInquilinos(
        aoReceber: (List<Inquilino>) -> Unit,
        aoFalhar: (FirebaseFirestoreException) -> Unit,
    ): ListenerRegistration =
        db.collection(COLECAO).addSnapshotListener { snapshot, erro ->
            if (erro != null) {
                aoFalhar(erro)
                return@addSnapshotListener
            }
            val lista = snapshot?.documents.orEmpty().mapNotNull { doc ->
                doc.toObject(Inquilino::class.java)?.apply { id = doc.id }
            }
            aoReceber(lista.sortedBy { it.nomeCompleto.lowercase() })
        }

    fun escutarInquilino(
        id: String,
        aoReceber: (Inquilino?) -> Unit,
        aoFalhar: (FirebaseFirestoreException) -> Unit,
    ): ListenerRegistration =
        db.collection(COLECAO).document(id).addSnapshotListener { doc, erro ->
            if (erro != null) {
                aoFalhar(erro)
                return@addSnapshotListener
            }
            aoReceber(if (doc != null && doc.exists()) doc.toObject(Inquilino::class.java)?.apply { this.id = doc.id } else null)
        }

    /** Leitura única, para a janela de vincular inquilino à casa. */
    fun listar(): Task<List<Inquilino>> =
        db.collection(COLECAO).get().continueWith { consulta ->
            consulta.result.documents
                .mapNotNull { doc -> doc.toObject(Inquilino::class.java)?.apply { id = doc.id } }
                .sortedBy { it.nomeCompleto.lowercase() }
        }

    /** Cria com ID automático, igual ao addDoc do site. Devolve o ID. */
    fun criar(dados: Map<String, Any?>): Task<String> {
        val ref = db.collection(COLECAO).document()
        val documento = mapOf(
            "fotoUrl" to null,
            "alugariaNovamente" to true,
            "documentos" to emptyList<Any>(),
        ) + dados + mapOf(
            "criadoEm" to FieldValue.serverTimestamp(),
            "atualizadoEm" to FieldValue.serverTimestamp(),
        )
        return ref.set(documento).continueWith { gravacao ->
            gravacao.result
            ref.id
        }
    }

    fun atualizar(id: String, dados: Map<String, Any?>): Task<Void> =
        db.collection(COLECAO).document(id).update(dados + mapOf("atualizadoEm" to FieldValue.serverTimestamp()))

    /** Exclui os fiadores (subcoleção) e depois o inquilino, igual ao excluirInquilino() do site. */
    fun excluir(id: String): Task<Void> {
        val ref = db.collection(COLECAO).document(id)
        return ref.collection("fiadores").get().continueWithTask { consulta ->
            val lote = db.batch()
            consulta.result.documents.forEach { lote.delete(it.reference) }
            lote.delete(ref)
            lote.commit()
        }
    }

    companion object {
        const val COLECAO = "inquilinos"
    }
}
