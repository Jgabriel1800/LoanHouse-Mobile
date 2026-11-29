package br.edu.ifpe.loanhouse.data.repository

import br.edu.ifpe.loanhouse.data.model.ItemEstoque
import br.edu.ifpe.loanhouse.data.model.Parceiro
import br.edu.ifpe.loanhouse.domain.ValidacaoEstoque
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration

/** Coleções "parceiros" e "estoque" (aba Recursos), as mesmas do site. */
class RecursosRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {

    fun escutarParceiros(aoReceber: (List<Parceiro>) -> Unit, aoFalhar: (FirebaseFirestoreException) -> Unit): ListenerRegistration =
        db.collection(PARCEIROS).addSnapshotListener { snapshot, erro ->
            if (erro != null) {
                aoFalhar(erro)
                return@addSnapshotListener
            }
            aoReceber(snapshot?.documents.orEmpty().mapNotNull { d -> d.toObject(Parceiro::class.java)?.apply { id = d.id } })
        }

    fun escutarEstoque(aoReceber: (List<ItemEstoque>) -> Unit, aoFalhar: (FirebaseFirestoreException) -> Unit): ListenerRegistration =
        db.collection(ESTOQUE).addSnapshotListener { snapshot, erro ->
            if (erro != null) {
                aoFalhar(erro)
                return@addSnapshotListener
            }
            aoReceber(snapshot?.documents.orEmpty().mapNotNull { d -> d.toObject(ItemEstoque::class.java)?.apply { id = d.id } })
        }

    /** Cria (id vazio) ou atualiza um documento da coleção. */
    fun salvar(colecao: String, id: String, dados: Map<String, Any?>): Task<Void> {
        val ref = db.collection(colecao)
        return if (id.isBlank()) {
            ref.document().set(dados + mapOf("criadoEm" to FieldValue.serverTimestamp(), "atualizadoEm" to FieldValue.serverTimestamp()))
        } else {
            ref.document(id).update(dados + mapOf("atualizadoEm" to FieldValue.serverTimestamp()))
        }
    }

    fun excluir(colecao: String, id: String): Task<Void> = db.collection(colecao).document(id).delete()

    /**
     * Soma ou tira do estoque numa transação (igual ao alterarQuantidadeEstoque do site),
     * para não perder cliques seguidos nem alterações feitas ao mesmo tempo pelo site.
     */
    fun alterarQuantidade(id: String, delta: Double): Task<Double> {
        val ref = db.collection(ESTOQUE).document(id)
        return db.runTransaction { transacao ->
            val doc = transacao.get(ref)
            if (!doc.exists()) throw IllegalStateException("Esse material não existe mais no estoque.")
            val atual = doc.getDouble("quantidade") ?: 0.0
            val nova = ValidacaoEstoque.novaQuantidade(atual, delta)
            transacao.update(ref, mapOf("quantidade" to nova, "atualizadoEm" to FieldValue.serverTimestamp()))
            nova
        }
    }

    companion object {
        const val PARCEIROS = "parceiros"
        const val ESTOQUE = "estoque"
    }
}
