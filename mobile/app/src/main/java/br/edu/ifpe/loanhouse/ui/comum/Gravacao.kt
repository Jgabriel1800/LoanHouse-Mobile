package br.edu.ifpe.loanhouse.ui.comum

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import br.edu.ifpe.loanhouse.R
import com.google.android.gms.tasks.Task

/**
 * Sem internet, o Firestore grava no celular na hora, mas só confirma quando a conexão volta.
 * Antes a tela ficava em "Salvando..." sem fim. Agora, se em 2,5 s não houver resposta e o
 * aparelho estiver sem internet, avisamos que ficou salvo e seguimos (o dado sobe sozinho depois).
 */
object Gravacao {

    private const val ESPERA_MS = 2500L

    fun temInternet(contexto: Context): Boolean {
        val cm = contexto.getSystemService(ConnectivityManager::class.java) ?: return true
        val rede = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return rede.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            rede.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /**
     * [aoGravar] roda quando o servidor confirma. [semInternet] roda no lugar dele quando o aparelho
     * está offline (o dado já está no celular). [aoFalhar] roda se o servidor recusar.
     */
    fun <T> acompanhar(
        contexto: Context,
        tarefa: Task<T>,
        aoGravar: (T) -> Unit,
        semInternet: () -> Unit,
        aoFalhar: (Exception) -> Unit,
    ) {
        val app = contexto.applicationContext
        var resolvido = false
        tarefa.addOnSuccessListener { if (!resolvido) { resolvido = true; aoGravar(it) } }
        tarefa.addOnFailureListener { if (!resolvido) { resolvido = true; aoFalhar(it) } }
        Handler(Looper.getMainLooper()).postDelayed({
            if (!resolvido && !temInternet(app)) {
                resolvido = true
                Toast.makeText(app, R.string.salvo_sem_internet, Toast.LENGTH_LONG).show()
                semInternet()
            }
        }, ESPERA_MS)
    }
}
