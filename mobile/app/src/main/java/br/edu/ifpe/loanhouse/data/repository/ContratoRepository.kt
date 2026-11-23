package br.edu.ifpe.loanhouse.data.repository

import br.edu.ifpe.loanhouse.data.model.Casa
import br.edu.ifpe.loanhouse.data.model.Contrato
import br.edu.ifpe.loanhouse.data.model.Inquilino
import br.edu.ifpe.loanhouse.data.model.Pagamento
import br.edu.ifpe.loanhouse.domain.Mensalidade
import br.edu.ifpe.loanhouse.domain.Mensalidades
import br.edu.ifpe.loanhouse.domain.StatusMensalidade
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration

/**
 * Contratos (vínculo inquilino-casa) e pagamentos.
 * Grava do mesmo jeito que web/js/services/contratos.js, para o site e o app enxergarem os mesmos dados.
 */
class ContratoRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {

    fun escutarContrato(
        id: String,
        aoReceber: (Contrato?) -> Unit,
        aoFalhar: (FirebaseFirestoreException) -> Unit,
    ): ListenerRegistration =
        db.collection(CONTRATOS).document(id).addSnapshotListener { doc, erro ->
            if (erro != null) {
                aoFalhar(erro)
                return@addSnapshotListener
            }
            aoReceber(if (doc != null && doc.exists()) doc.toObject(Contrato::class.java)?.apply { this.id = doc.id } else null)
        }

    /** Contratos de um inquilino (ficha do inquilino), do mais novo para o mais antigo. */
    fun escutarContratosDoInquilino(
        inquilinoId: String,
        aoReceber: (List<Contrato>) -> Unit,
        aoFalhar: (FirebaseFirestoreException) -> Unit,
    ): ListenerRegistration =
        db.collection(CONTRATOS).whereEqualTo("inquilinoId", inquilinoId).addSnapshotListener { snapshot, erro ->
            if (erro != null) {
                aoFalhar(erro)
                return@addSnapshotListener
            }
            val lista = snapshot?.documents.orEmpty().mapNotNull { d -> d.toObject(Contrato::class.java)?.apply { id = d.id } }
            aoReceber(lista.sortedByDescending { it.dataInicio })
        }

    /** Pagamentos de um contrato, em tempo real. */
    fun escutarPagamentos(
        contratoId: String,
        aoReceber: (List<Pagamento>) -> Unit,
        aoFalhar: (FirebaseFirestoreException) -> Unit,
    ): ListenerRegistration =
        db.collection(PAGAMENTOS).whereEqualTo("contratoId", contratoId).addSnapshotListener { snapshot, erro ->
            if (erro != null) {
                aoFalhar(erro)
                return@addSnapshotListener
            }
            aoReceber(snapshot?.documents.orEmpty().mapNotNull { d -> d.toObject(Pagamento::class.java)?.apply { id = d.id } })
        }

    /**
     * Vincula o inquilino à casa: cria o contrato e marca a casa como alugada, no mesmo lote
     * (igual ao criarContrato() do site). A casa precisa estar vaga e sem contrato ativo.
     */
    fun vincular(casa: Casa, inquilino: Inquilino, dadosContrato: Map<String, Any?>): Task<String> {
        val refContrato = db.collection(CONTRATOS).document()
        val refCasa = db.collection(CasaRepository.COLECAO).document(casa.codigo)
        val lote = db.batch()
        lote.set(
            refContrato,
            dadosContrato + mapOf(
                "inquilinoNome" to inquilino.nomeCompleto,
                "inquilinoTelefone" to inquilino.telefone,
                "inquilinoCpf" to inquilino.cpf,
                "criadoEm" to FieldValue.serverTimestamp(),
                "atualizadoEm" to FieldValue.serverTimestamp(),
            ),
        )
        lote.update(
            refCasa,
            mapOf(
                "codigo" to casa.codigo,
                "situacao" to "alugada",
                "contratoAtivoId" to refContrato.id,
                "inquilinoAtualId" to inquilino.id,
                "inquilinoNome" to inquilino.nomeCompleto,
                "inquilinoTelefone" to inquilino.telefone,
                "valorAluguel" to dadosContrato["valorAluguel"],
                "aluguelAtrasado" to false,
                "vencimentoAtrasado" to null,
                "atualizadoEm" to FieldValue.serverTimestamp(),
            ),
        )
        return lote.commit().continueWith { gravacao ->
            gravacao.result
            refContrato.id
        }
    }

    /**
     * Registra o pagamento de uma mensalidade em pagamentos/{contratoId}_{AAAA-MM}
     * e recalcula a situação da casa na hora (regras-de-negocio.md, seção 3).
     * [mensalidades] é a lista atual do contrato, para o recálculo já considerar este mês pago.
     */
    fun registrarPagamento(contrato: Contrato, mensalidade: Mensalidade, mensalidades: List<Mensalidade>): Task<Void> {
        val depois = mensalidades.map { if (it.id == mensalidade.id) it.copy(status = StatusMensalidade.PAGO) else it }
        val atrasada = Mensalidades.situacaoDaCasa(depois) == "atrasada"
        val lote = db.batch()
        lote.set(
            db.collection(PAGAMENTOS).document(mensalidade.id),
            mapOf(
                "contratoId" to contrato.id,
                "casaId" to contrato.casaId,
                "inquilinoId" to contrato.inquilinoId,
                "referencia" to mensalidade.referencia,
                "vencimento" to mensalidade.vencimento,
                "valor" to mensalidade.valor,
                "status" to StatusMensalidade.PAGO.valor,
                "pagoEm" to FieldValue.serverTimestamp(),
                "atualizadoEm" to FieldValue.serverTimestamp(),
            ),
        )
        lote.update(
            db.collection(CasaRepository.COLECAO).document(contrato.casaId),
            mapOf(
                "codigo" to contrato.casaId,
                "situacao" to if (atrasada) "atrasada" else "alugada",
                "aluguelAtrasado" to atrasada,
                "vencimentoAtrasado" to Mensalidades.vencimentoAtrasado(depois),
                "atualizadoEm" to FieldValue.serverTimestamp(),
            ),
        )
        return lote.commit()
    }

    /**
     * Acerta a situação da casa quando o cálculo das mensalidades não bate com o que está gravado
     * (ex.: venceu um mês desde a última vez). É a mesma conta da verificação diária do site.
     */
    fun atualizarSituacaoDaCasa(casaId: String, mensalidades: List<Mensalidade>): Task<Void> {
        val atrasada = Mensalidades.situacaoDaCasa(mensalidades) == "atrasada"
        return db.collection(CasaRepository.COLECAO).document(casaId).update(
            mapOf(
                "codigo" to casaId,
                "situacao" to if (atrasada) "atrasada" else "alugada",
                "aluguelAtrasado" to atrasada,
                "vencimentoAtrasado" to Mensalidades.vencimentoAtrasado(mensalidades),
                "atualizadoEm" to FieldValue.serverTimestamp(),
            ),
        )
    }

    /** Contratos ativos (calendário de vencimentos), em tempo real. */
    fun escutarContratosAtivos(
        aoReceber: (List<Contrato>) -> Unit,
        aoFalhar: (FirebaseFirestoreException) -> Unit,
    ): ListenerRegistration =
        db.collection(CONTRATOS).whereEqualTo("status", "ativo").addSnapshotListener { snapshot, erro ->
            if (erro != null) {
                aoFalhar(erro)
                return@addSnapshotListener
            }
            aoReceber(snapshot?.documents.orEmpty().mapNotNull { d -> d.toObject(Contrato::class.java)?.apply { id = d.id } })
        }

    /** Pagamentos de um mês (AAAA-MM) de todos os contratos, para o calendário. */
    fun escutarPagamentosDoMes(
        referencia: String,
        aoReceber: (List<Pagamento>) -> Unit,
        aoFalhar: (FirebaseFirestoreException) -> Unit,
    ): ListenerRegistration =
        db.collection(PAGAMENTOS).whereEqualTo("referencia", referencia).addSnapshotListener { snapshot, erro ->
            if (erro != null) {
                aoFalhar(erro)
                return@addSnapshotListener
            }
            aoReceber(snapshot?.documents.orEmpty().mapNotNull { d -> d.toObject(Pagamento::class.java)?.apply { id = d.id } })
        }

    /**
     * Encerra o contrato, igual ao encerrarContrato() do site: marca o contrato como encerrado,
     * deixa a casa vaga (só se ela ainda aponta para este contrato) e guarda no inquilino
     * se alugaria de novo. Tudo no mesmo lote.
     */
    fun encerrar(contrato: Contrato, casa: Casa?, encerramento: Map<String, Any?>): Task<Void> {
        val lote = db.batch()
        lote.update(
            db.collection(CONTRATOS).document(contrato.id),
            encerramento + mapOf("atualizadoEm" to FieldValue.serverTimestamp()),
        )
        if (casa != null && (casa.contratoAtivoId.isNullOrBlank() || casa.contratoAtivoId == contrato.id)) {
            lote.update(
                db.collection(CasaRepository.COLECAO).document(contrato.casaId),
                mapOf(
                    "codigo" to contrato.casaId,
                    "situacao" to "vaga",
                    "contratoAtivoId" to null,
                    "inquilinoAtualId" to null,
                    "inquilinoNome" to null,
                    "inquilinoTelefone" to null,
                    "aluguelAtrasado" to false,
                    "vencimentoAtrasado" to null,
                    "atualizadoEm" to FieldValue.serverTimestamp(),
                ),
            )
        }
        if (contrato.inquilinoId.isNotBlank()) {
            lote.update(
                db.collection(InquilinoRepository.COLECAO).document(contrato.inquilinoId),
                mapOf("alugariaNovamente" to encerramento["alugariaNovamente"], "atualizadoEm" to FieldValue.serverTimestamp()),
            )
        }
        return lote.commit()
    }

    companion object {
        const val CONTRATOS = "contratos"
        const val PAGAMENTOS = "pagamentos"
    }
}
