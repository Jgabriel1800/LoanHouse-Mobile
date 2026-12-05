package br.edu.ifpe.loanhouse.ui.painel

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.annotation.IdRes
import androidx.core.widget.NestedScrollView
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import br.edu.ifpe.loanhouse.R
import br.edu.ifpe.loanhouse.data.model.Casa
import br.edu.ifpe.loanhouse.data.repository.CasaRepository
import br.edu.ifpe.loanhouse.databinding.FragmentPainelBinding
import br.edu.ifpe.loanhouse.domain.Busca
import br.edu.ifpe.loanhouse.domain.EstadoCasa
import br.edu.ifpe.loanhouse.domain.Formatos
import br.edu.ifpe.loanhouse.domain.Painel
import br.edu.ifpe.loanhouse.ui.casa.CasaActivity
import br.edu.ifpe.loanhouse.ui.comum.preencher
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration

/**
 * Aba Casas: Painel com as casas por situação.
 * A Home mostra só o que tem pendência; aqui aparecem todas, separadas em
 * Com pendência, Alugadas em dia e Vagas, com busca e filtro (cada filtro mostra quantas casas tem).
 * Os dados chegam em tempo real do Firestore, então o que for mudado no site aparece aqui sozinho.
 */
class PainelFragment : Fragment() {

    private var _binding: FragmentPainelBinding? = null
    private val binding get() = _binding!!

    private val repositorio = CasaRepository()
    private var escuta: ListenerRegistration? = null
    private val adapter = PainelAdapter { abrirCasa(it) }

    private var casas: List<Casa> = emptyList()
    private var filtro: EstadoCasa? = null
    private var busca = ""
    private var carregou = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentPainelBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        filtro = savedInstanceState?.getString(ESTADO_FILTRO)?.let { EstadoCasa.valueOf(it) }

        binding.cabecalho.preencher(getString(R.string.nav_casas))
        binding.listaCasas.layoutManager = LinearLayoutManager(requireContext())
        binding.listaCasas.adapter = adapter
        binding.botaoCadastrar.setOnClickListener { startActivity(CasaActivity.novaCasa(requireContext())) }

        binding.busca.entradaBusca.setHint(R.string.busca_casas)
        binding.busca.entradaBusca.doAfterTextChanged {
            busca = it?.toString().orEmpty()
            atualizarLista()
        }
        binding.busca.entradaBusca.setOnEditorActionListener { v, _, _ ->
            esconderTeclado(v)
            true
        }
        // O botão flutuante encolhe ao rolar, para não cobrir o último card
        binding.rolagem.setOnScrollChangeListener { _: NestedScrollView, _: Int, y: Int, _: Int, antigoY: Int ->
            if (y > antigoY) binding.botaoCadastrar.shrink() else if (y < antigoY) binding.botaoCadastrar.extend()
        }

        binding.filtroSituacao.check(chipDo(filtro))
        binding.filtroSituacao.setOnCheckedStateChangeListener { _, ids ->
            filtro = when (ids.firstOrNull()) {
                R.id.filtroPendencia -> EstadoCasa.COM_PENDENCIA
                R.id.filtroAlugadas -> EstadoCasa.ALUGADA
                R.id.filtroVagas -> EstadoCasa.VAGA
                else -> null
            }
            atualizarLista()
        }

        escuta = repositorio.escutarCasas(
            aoReceber = { lista ->
                casas = lista
                carregou = true
                _binding?.let { mostrar() }
            },
            aoFalhar = { erro -> _binding?.let { mostrarErro(erro) } },
        )
    }

    private fun mostrar() {
        val resumo = Painel.resumo(casas)
        binding.progresso.visibility = View.GONE
        binding.cabecalho.titulo.text = getString(R.string.filtro_com_contagem, getString(R.string.nav_casas), resumo.total)
        binding.filtroTodas.text = getString(R.string.filtro_com_contagem, getString(R.string.painel_filtro_todas), resumo.total)
        binding.filtroPendencia.text = getString(R.string.filtro_com_contagem, getString(R.string.painel_filtro_pendencia), resumo.comPendencia)
        binding.filtroAlugadas.text = getString(R.string.filtro_com_contagem, getString(R.string.painel_filtro_alugadas), resumo.alugadas)
        binding.filtroVagas.text = getString(R.string.filtro_com_contagem, getString(R.string.painel_filtro_vagas), resumo.vagas)
        binding.textoValores.text = if (resumo.aluguelEmAtraso > 0) {
            getString(R.string.painel_valores_atraso, Formatos.moeda(resumo.aluguelPrevisto), Formatos.moeda(resumo.aluguelEmAtraso))
        } else {
            getString(R.string.painel_valores, Formatos.moeda(resumo.aluguelPrevisto))
        }
        atualizarLista()
    }

    private fun atualizarLista() {
        if (!carregou) return
        val grupos = Painel.agrupar(Busca.casas(casas, busca), filtro)
        val itens = grupos.flatMap { (estado, lista) ->
            listOf(ItemPainel.Secao(estado, lista.size)) + lista.map { ItemPainel.CasaItem(it) }
        }
        val vazio = grupos.all { it.second.isEmpty() }
        adapter.submitList(if (vazio) emptyList() else itens)
        binding.textoMensagem.visibility = if (vazio) View.VISIBLE else View.GONE
        if (vazio) {
            binding.textoMensagem.text = when {
                casas.isEmpty() -> getString(R.string.casas_vazio)
                busca.isNotBlank() -> getString(R.string.busca_nada, busca.trim())
                else -> getString(R.string.painel_grupo_vazio)
            }
        }
    }

    @IdRes
    private fun chipDo(estado: EstadoCasa?) = when (estado) {
        EstadoCasa.COM_PENDENCIA -> R.id.filtroPendencia
        EstadoCasa.ALUGADA -> R.id.filtroAlugadas
        EstadoCasa.VAGA -> R.id.filtroVagas
        null -> R.id.filtroTodas
    }

    private fun mostrarErro(erro: FirebaseFirestoreException) {
        binding.progresso.visibility = View.GONE
        binding.textoMensagem.visibility = View.VISIBLE
        binding.textoMensagem.setText(
            if (erro.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) R.string.casas_sem_permissao else R.string.casas_erro,
        )
    }

    private fun esconderTeclado(v: View) {
        v.clearFocus()
        (requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(v.windowToken, 0)
    }

    private fun abrirCasa(casa: Casa) = startActivity(CasaActivity.intent(requireContext(), casa.codigo))

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        filtro?.let { outState.putString(ESTADO_FILTRO, it.name) }
    }

    override fun onDestroyView() {
        escuta?.remove()
        escuta = null
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ESTADO_FILTRO = "filtro"
    }
}
