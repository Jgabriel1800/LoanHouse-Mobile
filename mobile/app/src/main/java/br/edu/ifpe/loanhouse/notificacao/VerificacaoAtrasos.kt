package br.edu.ifpe.loanhouse.notificacao

import br.edu.ifpe.loanhouse.data.model.Casa
import br.edu.ifpe.loanhouse.data.model.Contrato
import br.edu.ifpe.loanhouse.data.model.Pagamento
import br.edu.ifpe.loanhouse.data.repository.CasaRepository
import br.edu.ifpe.loanhouse.data.repository.ContratoRepository
import br.edu.ifpe.loanhouse.domain.CasaAtrasada
import br.edu.ifpe.loanhouse.domain.Mensalidades
import br.edu.ifpe.loanhouse.domain.Pendencias
import br.edu.ifpe.loanhouse.domain.StatusMensalidade
import br.edu.ifpe.loanhouse.domain.TipoPendencia
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import java.util.concurrent.TimeUnit

/**
 * A mesma verificação diária do site (docs/regras-de-negocio.md, seção 3), feita no celular:
 * para cada casa com contrato ativo, monta as mensalidades com os pagamentos, acerta a situação
 * da casa no Firestore (alugada ou atrasada) e devolve as casas com aluguel atrasado.
 * Casas sem contrato no sistema entram pelo campo aluguelAtrasado / situacao "atrasada".
 * Roda dentro do Worker, fora da thread principal, por isso usa Tasks.await.
 */
class VerificacaoAtrasos(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    private val contratos = ContratoRepository(db)

    private fun <T> esperar(tarefa: Task<T>): T = Tasks.await(tarefa, 30, TimeUnit.SECONDS)

    fun executar(hoje: String): List<CasaAtrasada> {
        val casas = esperar(db.collection(CasaRepository.COLECAO).get()).documents.mapNotNull { doc ->
            doc.toObject(Casa::class.java)?.apply { if (codigo.isBlank()) codigo = doc.id }
        }
        return casas.mapNotNull { casa -> verificar(casa, hoje) }
    }

    private fun verificar(casa: Casa, hoje: String): CasaAtrasada? {
        val contratoId = casa.contratoAtivoId?.takeIf { it.isNotBlank() }
        val contrato = contratoId?.let { id ->
            val doc = esperar(db.collection(ContratoRepository.CONTRATOS).document(id).get())
            doc.toObject(Contrato::class.java)?.apply { this.id = doc.id }
        }?.takeIf { it.status == "ativo" }

        if (contrato == null) {
            // Casa sem contrato no sistema: vale o que está gravado nela
            return if (TipoPendencia.ALUGUEL in Pendencias.listar(casa)) {
                CasaAtrasada(casa.codigo, casa.inquilinoNome, casa.vencimentoAtrasado, casa.valorExibido)
            } else {
                null
            }
        }

        val pagamentos = esperar(
            db.collection(ContratoRepository.PAGAMENTOS).whereEqualTo("contratoId", contrato.id).get(),
        ).documents.mapNotNull { d -> d.toObject(Pagamento::class.java)?.apply { id = d.id } }
        val mensalidades = Mensalidades.montar(contrato, pagamentos, hoje)

        val situacao = Mensalidades.situacaoDaCasa(mensalidades)
        val atrasada = situacao == "atrasada"
        if (casa.situacao != situacao || (casa.aluguelAtrasado == true) != atrasada) {
            esperar(contratos.atualizarSituacaoDaCasa(casa.codigo, mensalidades))
        }
        if (!atrasada) return null

        val emAtraso = mensalidades.filter { it.status == StatusMensalidade.ATRASADO }
        return CasaAtrasada(
            codigo = casa.codigo,
            inquilino = contrato.inquilinoNome.ifBlank { casa.inquilinoNome.orEmpty() },
            vencimento = Mensalidades.vencimentoAtrasado(mensalidades),
            valor = emAtraso.sumOf { it.valor },
        )
    }
}
