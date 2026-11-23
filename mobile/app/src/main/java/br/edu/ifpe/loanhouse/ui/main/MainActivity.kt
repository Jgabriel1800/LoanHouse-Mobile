package br.edu.ifpe.loanhouse.ui.main

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.IdRes
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import br.edu.ifpe.loanhouse.R
import br.edu.ifpe.loanhouse.databinding.ActivityMainBinding
import br.edu.ifpe.loanhouse.notificacao.AgendaAtrasos
import br.edu.ifpe.loanhouse.notificacao.NotificacaoAtraso
import br.edu.ifpe.loanhouse.ui.calendario.CalendarioFragment
import br.edu.ifpe.loanhouse.ui.embreve.EmBreveFragment
import br.edu.ifpe.loanhouse.ui.home.HomeFragment
import br.edu.ifpe.loanhouse.ui.inquilinos.InquilinosFragment
import br.edu.ifpe.loanhouse.ui.login.LoginActivity
import br.edu.ifpe.loanhouse.ui.painel.PainelFragment
import com.google.firebase.auth.FirebaseAuth

/**
 * Tela principal: a navegação inferior do Figma (Home, Casas, Inquilinos, Calendário, Recursos)
 * troca o Fragment mostrado. Cada Fragment tem o próprio cabeçalho.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val auth by lazy { FirebaseAuth.getInstance() }

    /** Android 13+: pede para mostrar notificações (aviso de aluguel atrasado). */
    private val pedirNotificacao = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (auth.currentUser == null) {
            irParaLogin()
            return
        }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.navegacao.setOnItemSelectedListener { item ->
            mostrar(item.itemId)
            true
        }

        if (savedInstanceState == null) binding.navegacao.selectedItemId = R.id.nav_home

        // Notificação de atraso: canal, permissão e o WorkManager rodando todo dia às 9h
        NotificacaoAtraso.criarCanal(this)
        if (savedInstanceState == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !NotificacaoAtraso.podeNotificar(this)) {
            pedirNotificacao.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        AgendaAtrasos.agendar(this)
    }

    private fun mostrar(@IdRes itemId: Int) {
        val fragment: Fragment = when (itemId) {
            R.id.nav_casas -> PainelFragment()
            R.id.nav_inquilinos -> InquilinosFragment()
            R.id.nav_calendario -> CalendarioFragment()
            R.id.nav_recursos -> EmBreveFragment.novo(R.string.nav_recursos, R.string.em_breve_recursos, R.drawable.ic_recursos)
            else -> HomeFragment()
        }
        supportFragmentManager.beginTransaction()
            .setReorderingAllowed(true)
            .replace(R.id.conteudo, fragment)
            .commit()
    }

    /** Chamado pelo botão Logout da Home. */
    fun sair() {
        AgendaAtrasos.cancelar(this)
        auth.signOut()
        irParaLogin()
    }

    private fun irParaLogin() {
        startActivity(
            Intent(this, LoginActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        finish()
    }
}
