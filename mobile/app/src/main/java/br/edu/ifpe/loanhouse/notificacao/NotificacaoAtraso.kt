package br.edu.ifpe.loanhouse.notificacao

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import br.edu.ifpe.loanhouse.R
import br.edu.ifpe.loanhouse.domain.Atrasos
import br.edu.ifpe.loanhouse.domain.CasaAtrasada
import br.edu.ifpe.loanhouse.ui.main.MainActivity

/** Canal e notificação "Aluguel atrasado". Tocar abre o app na Home, onde está o botão de cobrar. */
object NotificacaoAtraso {

    const val CANAL = "atrasos"
    private const val ID = 1001

    fun criarCanal(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val canal = NotificationChannel(CANAL, context.getString(R.string.notificacao_canal), NotificationManager.IMPORTANCE_HIGH).apply {
            description = context.getString(R.string.notificacao_canal_descricao)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
    }

    fun podeNotificar(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun mostrar(context: Context, casas: List<CasaAtrasada>) {
        if (!podeNotificar(context)) return
        criarCanal(context)

        val abrir = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val estilo = NotificationCompat.InboxStyle().setSummaryText(Atrasos.resumo(casas))
        Atrasos.linhas(casas).take(6).forEach { estilo.addLine(it) }

        val notificacao = NotificationCompat.Builder(context, CANAL)
            .setSmallIcon(R.drawable.ic_alerta)
            .setColor(ContextCompat.getColor(context, R.color.vermelho))
            .setContentTitle(Atrasos.titulo(casas))
            .setContentText(Atrasos.linhas(casas).firstOrNull() ?: Atrasos.resumo(casas))
            .setStyle(estilo)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(ID, notificacao)
        } catch (e: SecurityException) {
            // Permissão retirada entre a checagem e o aviso: não há o que fazer
        }
    }
}
