package br.edu.ifpe.loanhouse.ui.inquilinos

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import br.edu.ifpe.loanhouse.R
import br.edu.ifpe.loanhouse.data.model.Casa
import br.edu.ifpe.loanhouse.data.model.Inquilino
import br.edu.ifpe.loanhouse.data.repository.CasaRepository
import br.edu.ifpe.loanhouse.data.repository.InquilinoRepository
import br.edu.ifpe.loanhouse.databinding.FragmentInquilinosBinding
import br.edu.ifpe.loanhouse.ui.comum.preencher
import br.edu.ifpe.loanhouse.ui.inquilino.InquilinoActivity
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration

/**
 * Aba Inquilinos: todos os inquilinos em ordem alfabética, em tempo real.
 * Também escuta as casas, para mostrar onde cada um mora (campo inquilinoAtualId da casa).
 */
class InquilinosFragment : Fragment() {

    private var _binding: FragmentInquilinosBinding? = null
    private val binding get() = _binding!!

    private val repositorio = InquilinoRepository()
    private val casasRepositorio = CasaRepository()
    private var escutaInquilinos: ListenerRegistration? = null
    private var escutaCasas: ListenerRegistration? = null
    private val adapter = InquilinoAdapter { abrir(it) }

    private var inquilinos: List<Inquilino>? = null
    private var casas: List<Casa> = emptyList()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentInquilinosBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.cabecalho.preencher(getString(R.string.nav_inquilinos))
        binding.listaInquilinos.layoutManager = LinearLayoutManager(requireContext())
        binding.listaInquilinos.adapter = adapter
        binding.textoTitulo.text = getString(R.string.inquilinos_titulo, 0)
        binding.botaoCadastrar.setOnClickListener { startActivity(InquilinoActivity.novo(requireContext())) }

        escutaCasas = casasRepositorio.escutarCasas(
            aoReceber = { lista ->
                casas = lista
                _binding?.let { mostrar() }
            },
            aoFalhar = { },
        )
        escutaInquilinos = repositorio.escutarInquilinos(
            aoReceber = { lista ->
                inquilinos = lista
                _binding?.let { mostrar() }
            },
            aoFalhar = { erro -> _binding?.let { mostrarErro(erro) } },
        )
    }

    private fun mostrar() {
        val lista = inquilinos ?: return
        val casaDe = casas.filter { !it.inquilinoAtualId.isNullOrBlank() }.associate { it.inquilinoAtualId!! to it.codigo }
        val itens = lista.map { InquilinoNaLista(it, casaDe[it.id]) }
        val comCasa = itens.count { it.casa != null }

        binding.progresso.visibility = View.GONE
        binding.textoTitulo.text = getString(R.string.inquilinos_titulo, lista.size)
        binding.textoResumo.text = getString(R.string.inquilinos_resumo, comCasa, lista.size - comCasa)
        adapter.submitList(itens)
        binding.textoMensagem.visibility = if (lista.isEmpty()) View.VISIBLE else View.GONE
        if (lista.isEmpty()) binding.textoMensagem.setText(R.string.inquilinos_vazio)
    }

    private fun mostrarErro(erro: FirebaseFirestoreException) {
        binding.progresso.visibility = View.GONE
        binding.textoMensagem.visibility = View.VISIBLE
        binding.textoMensagem.setText(
            if (erro.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) R.string.casas_sem_permissao else R.string.inquilinos_erro,
        )
    }

    private fun abrir(inquilino: Inquilino) = startActivity(InquilinoActivity.intent(requireContext(), inquilino.id))

    override fun onDestroyView() {
        escutaInquilinos?.remove()
        escutaCasas?.remove()
        escutaInquilinos = null
        escutaCasas = null
        _binding = null
        super.onDestroyView()
    }
}
