package br.edu.ifpe.loanhouse.notificacao

import android.content.Context
import android.util.Log
import androidx.work.Worker
import androidx.work.WorkerParameters
import br.edu.ifpe.loanhouse.domain.Datas
import com.google.firebase.auth.FirebaseAuth

/**
 * Trabalho em segundo plano do WorkManager: confere os aluguéis e mostra a notificação de atraso.
 * O agendamento (todo dia às 9h, só com internet) fica em AgendaAtrasos.
 * O WorkManager roda mesmo com o app fechado e depois de reiniciar o celular.
 */
class VerificacaoAtrasoWorker(
    contexto: Context,
    parametros: WorkerParameters,
) : Worker(contexto, parametros) {

    override fun doWork(): Result {
        // Sem login as regras do Firestore bloqueiam a leitura; não há o que verificar
        if (FirebaseAuth.getInstance().currentUser == null) return Result.success()

        return try {
            val atrasadas = VerificacaoAtrasos().executar(Datas.hoje())
            val manual = inputData.getBoolean(AgendaAtrasos.CHAVE_MANUAL, false)
            // No agendamento diário só avisa se tiver atraso; no botão "Verificar agora" sempre responde
            if (atrasadas.isNotEmpty() || manual) NotificacaoAtraso.mostrar(applicationContext, atrasadas)
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Falha ao verificar atrasos, o WorkManager tenta de novo", e)
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val TAG = "VerificacaoAtraso"
    }
}
