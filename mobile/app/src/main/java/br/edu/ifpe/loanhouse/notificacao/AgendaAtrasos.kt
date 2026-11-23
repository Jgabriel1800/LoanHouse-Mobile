package br.edu.ifpe.loanhouse.notificacao

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import br.edu.ifpe.loanhouse.domain.Datas
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** Agendamento da verificação de atrasos no WorkManager. */
object AgendaAtrasos {

    const val CHAVE_MANUAL = "manual"
    private const val DIARIA = "verificacao-atrasos-diaria"
    private const val AGORA = "verificacao-atrasos-agora"
    private const val HORA = 9

    private val comInternet = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Todo dia por volta das 9h (horário de Recife). KEEP: abrir o app de novo não reagenda. */
    fun agendar(context: Context) {
        val pedido = PeriodicWorkRequestBuilder<VerificacaoAtrasoWorker>(1, TimeUnit.DAYS)
            .setConstraints(comInternet)
            .setInitialDelay(minutosAteAsNove(), TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(DIARIA, ExistingPeriodicWorkPolicy.KEEP, pedido)
    }

    /** Roda uma vez agora (botão "Verificar atrasos agora" da Home). */
    fun verificarAgora(context: Context) {
        val pedido = OneTimeWorkRequestBuilder<VerificacaoAtrasoWorker>()
            .setConstraints(comInternet)
            .setInputData(workDataOf(CHAVE_MANUAL to true))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(AGORA, ExistingWorkPolicy.REPLACE, pedido)
    }

    /** Ao sair da conta, para de verificar. */
    fun cancelar(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(DIARIA)
        WorkManager.getInstance(context).cancelUniqueWork(AGORA)
    }

    private fun minutosAteAsNove(): Long {
        val agora = Calendar.getInstance(Datas.FUSO)
        val alvo = (agora.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, HORA)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (!after(agora)) add(Calendar.DAY_OF_MONTH, 1)
        }
        return TimeUnit.MILLISECONDS.toMinutes(alvo.timeInMillis - agora.timeInMillis)
    }
}
