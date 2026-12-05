package br.edu.ifpe.loanhouse.ui.inquilinos

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.core.widget.NestedScrollView
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import br.edu.ifpe.loanhouse.R
import br.edu.ifpe.loanhouse.data.model.Casa
import br.edu.ifpe.loanhouse.data.model.Inquilino
import br.edu.ifpe.loanhouse.data.repository.CasaRepository
import br.edu.ifpe.loanhouse.data.repository.InquilinoRepository
import br.edu.ifpe.loanhouse.databinding.FragmentInquilinosBinding
import br.edu.ifpe.loanhouse.domain.Busca
import br.edu.ifpe.loanhouse.ui.comum.preencher
import br.edu.ifpe.loanhouse.ui.inquilino.InquilinoActivity
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration

/**
 * Aba Inquilinos: todos os inquilinos em ordem alfabética, em tempo real, com busca por nome, telefone ou casa.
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
    private var busca = ""

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentInquilinosBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.cabecalho.preencher(getString(R.string.nav_inquilinos))
        binding.listaInquilinos.layoutManager = LinearLayoutManager(requireContext())
        binding.listaInquilinos.adapter = adapter
        binding.botaoCadastrar.setOnClickListener { startActivity(InquilinoActivity.novo(requireContext())) }

        binding.busca.entradaBusca.setHint(R.string.busca_inquilinos)
        binding.busca.entradaBusca.doAfterTextChanged {
            busca = it?.toString().orEmpty()
            _binding?.let { mostrar() }
        }
        binding.busca.entradaBusca.setOnEditorActionListener { v, _, _ ->
            v.clearFocus()
            (requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(v.windowToken, 0)
            true
        }
        // O botão flutuante encolhe ao rolar, para não cobrir o último card
        binding.rolagem.setOnScrollChangeListener { _: NestedScrollView, _: Int, y: Int, _: Int, antigoY: Int ->
            if (y > antigoY) binding.botaoCadastrar.shrink() else if (y < antigoY) binding.botaoCadastrar.extend()
        }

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
        val comCasa = lista.count { casaDe[it.id] != null }
        val achados = Busca.inquilinos(lista, casaDe, busca)
        val itens = achados.map { InquilinoNaLista(it, casaDe[it.id]) }

        binding.progresso.visibility = View.GONE
        binding.cabecalho.titulo.text = getString(R.string.inquilinos_titulo, lista.size)
        binding.textoResumo.text = getString(R.string.inquilinos_resumo, comCasa, lista.size - comCasa)
        adapter.submitList(itens)
        binding.textoMensagem.visibility = if (itens.isEmpty()) View.VISIBLE else View.GONE
        if (itens.isEmpty()) {
            binding.textoMensagem.text =
                if (lista.isEmpty()) getString(R.string.inquilinos_vazio) else getString(R.string.busca_nada, busca.trim())
        }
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
