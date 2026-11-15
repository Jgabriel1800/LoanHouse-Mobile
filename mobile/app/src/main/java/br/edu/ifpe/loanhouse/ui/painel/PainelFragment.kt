package br.edu.ifpe.loanhouse.ui.painel

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.IdRes
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import br.edu.ifpe.loanhouse.R
import br.edu.ifpe.loanhouse.data.model.Casa
import br.edu.ifpe.loanhouse.data.repository.CasaRepository
import br.edu.ifpe.loanhouse.databinding.FragmentPainelBinding
import br.edu.ifpe.loanhouse.databinding.ViewContadorBinding
import br.edu.ifpe.loanhouse.domain.EstadoCasa
import br.edu.ifpe.loanhouse.domain.Formatos
import br.edu.ifpe.loanhouse.domain.Painel
import br.edu.ifpe.loanhouse.ui.casa.CasaActivity
import br.edu.ifpe.loanhouse.ui.comum.aparencia
import br.edu.ifpe.loanhouse.ui.comum.preencher
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration

/**
 * Aba Casas: Painel com as casas por situação.
 * A Home mostra só o que tem pendência; aqui aparecem todas, separadas em
 * Com pendência, Alugadas em dia e Vagas, com contadores e filtro.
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
        binding.textoTitulo.text = getString(R.string.casas_titulo, 0)
        binding.botaoCadastrar.setOnClickListener { startActivity(CasaActivity.novaCasa(requireContext())) }

        prepararContador(binding.contadorPendencia, EstadoCasa.COM_PENDENCIA, R.string.painel_contador_pendencia)
        prepararContador(binding.contadorAlugadas, EstadoCasa.ALUGADA, R.string.painel_contador_alugadas)
        prepararContador(binding.contadorVagas, EstadoCasa.VAGA, R.string.painel_contador_vagas)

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

    private fun prepararContador(c: ViewContadorBinding, estado: EstadoCasa, rotulo: Int) {
        val visual = aparencia(estado)
        val contexto = requireContext()
        val cor = ContextCompat.getColor(contexto, visual.cor)
        c.cartaoContador.setCardBackgroundColor(ContextCompat.getColor(contexto, visual.fundo))
        c.cartaoContador.strokeColor = ContextCompat.getColor(contexto, R.color.borda)
        c.iconeContador.setImageResource(visual.icone)
        c.iconeContador.imageTintList = ColorStateList.valueOf(cor)
        c.numeroContador.setTextColor(cor)
        c.rotuloContador.setTextColor(cor)
        c.rotuloContador.setText(rotulo)
        c.numeroContador.text = "0"
        // Tocar no contador filtra; tocar de novo volta para "Todas"
        c.cartaoContador.setOnClickListener {
            binding.filtroSituacao.check(chipDo(if (filtro == estado) null else estado))
        }
    }

    private fun mostrar() {
        val resumo = Painel.resumo(casas)
        binding.progresso.visibility = View.GONE
        binding.textoTitulo.text = getString(R.string.casas_titulo, resumo.total)
        binding.textoValores.text = if (resumo.aluguelEmAtraso > 0) {
            getString(R.string.painel_valores_atraso, Formatos.moeda(resumo.aluguelPrevisto), Formatos.moeda(resumo.aluguelEmAtraso))
        } else {
            getString(R.string.painel_valores, Formatos.moeda(resumo.aluguelPrevisto))
        }
        binding.contadorPendencia.numeroContador.text = resumo.comPendencia.toString()
        binding.contadorAlugadas.numeroContador.text = resumo.alugadas.toString()
        binding.contadorVagas.numeroContador.text = resumo.vagas.toString()
        atualizarLista()
    }

    private fun atualizarLista() {
        if (!carregou) return
        marcarContadores()
        val grupos = Painel.agrupar(casas, filtro)
        val itens = grupos.flatMap { (estado, lista) ->
            listOf(ItemPainel.Secao(estado, lista.size)) + lista.map { ItemPainel.CasaItem(it) }
        }
        val vazio = grupos.all { it.second.isEmpty() }
        adapter.submitList(if (vazio) emptyList() else itens)
        binding.textoMensagem.visibility = if (vazio) View.VISIBLE else View.GONE
        if (vazio) binding.textoMensagem.setText(if (casas.isEmpty()) R.string.casas_vazio else R.string.painel_grupo_vazio)
    }

    /** Destaca com borda azul o contador do filtro escolhido. */
    private fun marcarContadores() {
        val contexto = requireContext()
        listOf(
            binding.contadorPendencia to EstadoCasa.COM_PENDENCIA,
            binding.contadorAlugadas to EstadoCasa.ALUGADA,
            binding.contadorVagas to EstadoCasa.VAGA,
        ).forEach { (c, estado) ->
            val ativo = filtro == estado
            c.cartaoContador.strokeColor = ContextCompat.getColor(contexto, if (ativo) R.color.azul else R.color.borda)
            c.cartaoContador.strokeWidth = resources.getDimensionPixelSize(if (ativo) R.dimen.borda_ativa else R.dimen.borda_normal)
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
