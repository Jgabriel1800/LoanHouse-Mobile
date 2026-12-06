package br.edu.ifpe.loanhouse.ui.recursos

import android.content.DialogInterface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import br.edu.ifpe.loanhouse.R
import br.edu.ifpe.loanhouse.ui.comum.Gravacao
import br.edu.ifpe.loanhouse.data.model.ItemEstoque
import br.edu.ifpe.loanhouse.data.model.Parceiro
import br.edu.ifpe.loanhouse.data.repository.RecursosRepository
import br.edu.ifpe.loanhouse.databinding.DialogEstoqueBinding
import br.edu.ifpe.loanhouse.databinding.DialogParceiroBinding
import br.edu.ifpe.loanhouse.databinding.FragmentRecursosBinding
import br.edu.ifpe.loanhouse.databinding.ItemEstoqueBinding
import br.edu.ifpe.loanhouse.databinding.ItemParceiroBinding
import br.edu.ifpe.loanhouse.domain.CampoRecurso
import br.edu.ifpe.loanhouse.domain.ErroRecurso
import br.edu.ifpe.loanhouse.domain.Formatos
import br.edu.ifpe.loanhouse.domain.ValidacaoEstoque
import br.edu.ifpe.loanhouse.domain.ValidacaoParceiro
import br.edu.ifpe.loanhouse.ui.comum.abrirWhatsApp
import br.edu.ifpe.loanhouse.ui.comum.ligar
import br.edu.ifpe.loanhouse.ui.comum.preencher
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration

/**
 * Aba Recursos, com duas partes (as mesmas páginas do site):
 *  - Parceiros: prestadores de serviço por especialidade, com WhatsApp e ligação (Intents);
 *  - Estoque: materiais guardados, com + e - na quantidade (em transação) e aviso de falta.
 * Cadastrar, editar e excluir pelas janelas. Tudo em tempo real.
 */
class RecursosFragment : Fragment() {

    private enum class Aba { PARCEIROS, ESTOQUE }

    private var _binding: FragmentRecursosBinding? = null
    private val binding get() = _binding!!

    private val repositorio = RecursosRepository()
    private var escutaParceiros: ListenerRegistration? = null
    private var escutaEstoque: ListenerRegistration? = null

    private var parceiros: List<Parceiro>? = null
    private var estoque: List<ItemEstoque>? = null
    private var aba = Aba.PARCEIROS
    private var busca = ""

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentRecursosBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (savedInstanceState?.getString(ESTADO_ABA) == Aba.ESTOQUE.name) aba = Aba.ESTOQUE
        binding.cabecalho.preencher(getString(R.string.nav_recursos))
        binding.grupoAba.check(if (aba == Aba.ESTOQUE) R.id.abaEstoque else R.id.abaParceiros)
        binding.grupoAba.addOnButtonCheckedListener { _, id, marcado ->
            if (!marcado) return@addOnButtonCheckedListener
            aba = if (id == R.id.abaEstoque) Aba.ESTOQUE else Aba.PARCEIROS
            binding.entradaBusca.setText("")
            mostrar()
        }
        binding.entradaBusca.doAfterTextChanged {
            busca = it?.toString().orEmpty()
            mostrar()
        }
        binding.botaoNovo.setOnClickListener {
            if (aba == Aba.PARCEIROS) abrirParceiro(null) else abrirMaterial(null)
        }

        escutaParceiros = repositorio.escutarParceiros(
            aoReceber = { lista ->
                parceiros = lista
                _binding?.let { mostrar() }
            },
            aoFalhar = { erro -> _binding?.let { mostrarErro(erro) } },
        )
        escutaEstoque = repositorio.escutarEstoque(
            aoReceber = { lista ->
                estoque = lista
                _binding?.let { mostrar() }
            },
            aoFalhar = { erro -> _binding?.let { mostrarErro(erro) } },
        )
        mostrar()
    }

    private fun mostrar() {
        binding.lista.removeAllViews()
        binding.textoVazio.visibility = View.GONE
        binding.campoBusca.hint = getString(if (aba == Aba.PARCEIROS) R.string.parceiros_buscar else R.string.estoque_buscar)
        binding.botaoNovo.setText(if (aba == Aba.PARCEIROS) R.string.parceiros_novo else R.string.estoque_novo)

        val todosParceiros = parceiros
        val todoEstoque = estoque
        binding.abaParceiros.text = getString(R.string.recursos_parceiros_n, todosParceiros?.size ?: 0)
        binding.abaEstoque.text = getString(R.string.recursos_estoque_n, todoEstoque?.size ?: 0)

        if (aba == Aba.PARCEIROS) {
            if (todosParceiros == null) return
            binding.progresso.visibility = View.GONE
            val servicos = todosParceiros.map { it.servico }.distinct().size
            binding.textoResumo.text = getString(
                R.string.parceiros_resumo,
                Formatos.contagem(todosParceiros.size, "prestador", "prestadores"),
                Formatos.contagem(servicos, "especialidade", "especialidades"),
            )
            val lista = ValidacaoParceiro.filtrar(todosParceiros, busca)
            lista.forEach { cartaoParceiro(it) }
            vazio(lista.isEmpty(), if (todosParceiros.isEmpty()) R.string.parceiros_vazio else R.string.recursos_nada_encontrado)
        } else {
            if (todoEstoque == null) return
            binding.progresso.visibility = View.GONE
            val emFalta = todoEstoque.count { ValidacaoEstoque.emFalta(it) }
            binding.textoResumo.text = getString(R.string.estoque_resumo, Formatos.contagem(todoEstoque.size, "material", "materiais"), emFalta)
            val lista = ValidacaoEstoque.filtrar(todoEstoque, busca)
            lista.forEach { linhaMaterial(it) }
            vazio(lista.isEmpty(), if (todoEstoque.isEmpty()) R.string.estoque_vazio else R.string.recursos_nada_encontrado)
        }
    }

    private fun vazio(mostrar: Boolean, texto: Int) {
        binding.textoVazio.visibility = if (mostrar) View.VISIBLE else View.GONE
        if (mostrar) binding.textoVazio.setText(texto)
    }

    private fun mostrarErro(erro: FirebaseFirestoreException) {
        binding.progresso.visibility = View.GONE
        binding.textoVazio.visibility = View.VISIBLE
        binding.textoVazio.setText(
            if (erro.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) R.string.casas_sem_permissao else R.string.recursos_erro,
        )
    }

    // ---------- Parceiros ----------

    private fun cartaoParceiro(p: Parceiro) {
        val b = ItemParceiroBinding.inflate(layoutInflater, binding.lista, false)
        b.avatar.text = Formatos.iniciais(p.nome)
        b.textoNome.text = p.nome
        b.textoServico.text = p.servico
        b.textoTelefone.text = p.telefone
        b.textoObservacoes.text = p.observacoes.orEmpty()
        b.textoObservacoes.visibility = if (p.observacoes.isNullOrBlank()) View.GONE else View.VISIBLE
        val primeiroNome = p.nome.trim().substringBefore(' ')
        b.botaoWhatsApp.setOnClickListener { abrirWhatsApp(requireContext(), p.telefone, getString(R.string.mensagem_parceiro, primeiroNome)) }
        b.botaoLigar.setOnClickListener { ligar(requireContext(), p.telefone) }
        b.cartao.setOnClickListener { abrirParceiro(p) }
        binding.lista.addView(b.root)
    }

    private fun abrirParceiro(p: Parceiro?) {
        val d = DialogParceiroBinding.inflate(layoutInflater)
        d.entradaServico.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, ValidacaoParceiro.SERVICOS))
        d.entradaNome.setText(p?.nome.orEmpty())
        d.entradaServico.setText(p?.servico.orEmpty(), false)
        d.entradaTelefone.setText(p?.telefone.orEmpty())
        d.entradaObservacoes.setText(p?.observacoes.orEmpty())

        val dialogo = janela(if (p == null) R.string.parceiros_novo else R.string.parceiros_editar, d.root, p != null) {
            confirmarExclusao(p!!.nome) { repositorio.excluir(RecursosRepository.PARCEIROS, p.id) }
        }
        dialogo.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener { botao ->
            listOf(d.campoNome, d.campoServico, d.campoTelefone).forEach { it.error = null }
            val dados = try {
                ValidacaoParceiro.paraFirestore(
                    d.entradaNome.text.toString(),
                    d.entradaServico.text.toString(),
                    d.entradaTelefone.text.toString(),
                    d.entradaObservacoes.text.toString(),
                )
            } catch (e: ErroRecurso) {
                when (e.campo) {
                    CampoRecurso.SERVICO -> d.campoServico
                    CampoRecurso.TELEFONE -> d.campoTelefone
                    else -> d.campoNome
                }.error = e.message
                return@setOnClickListener
            }
            salvar(RecursosRepository.PARCEIROS, p?.id.orEmpty(), dados, dialogo, botao)
        }
    }

    // ---------- Estoque ----------

    private fun linhaMaterial(item: ItemEstoque) {
        val b = ItemEstoqueBinding.inflate(layoutInflater, binding.lista, false)
        val falta = ValidacaoEstoque.emFalta(item)
        b.textoNome.text = item.nome
        b.textoQuantidade.text = getString(R.string.estoque_quantidade, ValidacaoEstoque.formatarQuantidade(item.quantidade), Formatos.unidade(item.quantidade, item.unidade))
        b.textoFalta.visibility = if (falta) View.VISIBLE else View.GONE
        b.textoFalta.background = GradientDrawable().apply {
            cornerRadius = resources.getDimension(R.dimen.raio_botao)
            setColor(ContextCompat.getColor(requireContext(), R.color.vermelho_fundo))
        }
        b.cartao.strokeColor = ContextCompat.getColor(requireContext(), if (falta) R.color.vermelho_borda else R.color.borda)
        b.botaoMenos.isEnabled = !falta
        b.botaoMenos.setOnClickListener { alterar(item, -1.0) }
        b.botaoMais.setOnClickListener { alterar(item, 1.0) }
        b.cartao.setOnClickListener { abrirMaterial(item) }
        binding.lista.addView(b.root)
    }

    private fun alterar(item: ItemEstoque, delta: Double) {
        repositorio.alterarQuantidade(item.id, delta).addOnFailureListener { erro ->
            context?.let { Toast.makeText(it, erro.message ?: getString(R.string.erro_salvar), Toast.LENGTH_LONG).show() }
        }
    }

    private fun abrirMaterial(item: ItemEstoque?) {
        val d = DialogEstoqueBinding.inflate(layoutInflater)
        d.entradaUnidade.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, ValidacaoEstoque.UNIDADES))
        d.entradaNome.setText(item?.nome.orEmpty())
        d.entradaQuantidade.setText(item?.let { ValidacaoEstoque.formatarQuantidade(it.quantidade).replace(".", "") } ?: "0")
        d.entradaUnidade.setText(item?.unidade ?: ValidacaoEstoque.UNIDADES.first(), false)

        val dialogo = janela(if (item == null) R.string.estoque_novo else R.string.estoque_editar, d.root, item != null) {
            confirmarExclusao(item!!.nome) { repositorio.excluir(RecursosRepository.ESTOQUE, item.id) }
        }
        dialogo.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener { botao ->
            listOf(d.campoNome, d.campoQuantidade, d.campoUnidade).forEach { it.error = null }
            val dados = try {
                ValidacaoEstoque.paraFirestore(d.entradaNome.text.toString(), d.entradaQuantidade.text.toString(), d.entradaUnidade.text.toString())
            } catch (e: ErroRecurso) {
                when (e.campo) {
                    CampoRecurso.QUANTIDADE -> d.campoQuantidade
                    CampoRecurso.UNIDADE -> d.campoUnidade
                    else -> d.campoNome
                }.error = e.message
                return@setOnClickListener
            }
            salvar(RecursosRepository.ESTOQUE, item?.id.orEmpty(), dados, dialogo, botao)
        }
    }

    // ---------- Comum ----------

    /** Janela de formulário. Na edição tem também o botão Excluir. */
    private fun janela(titulo: Int, conteudo: View, editando: Boolean, aoExcluir: () -> Unit): androidx.appcompat.app.AlertDialog {
        val construtor = MaterialAlertDialogBuilder(requireContext())
            .setTitle(titulo)
            .setView(conteudo)
            .setNegativeButton(R.string.cancelar, null)
            .setPositiveButton(R.string.evento_salvar, null)
        if (editando) construtor.setNeutralButton(R.string.detalhe_excluir) { _, _ -> aoExcluir() }
        return construtor.show()
    }

    private fun salvar(colecao: String, id: String, dados: Map<String, Any?>, dialogo: androidx.appcompat.app.AlertDialog, botao: View) {
        botao.isEnabled = false
        Gravacao.acompanhar(
            requireContext(),
            repositorio.salvar(colecao, id, dados),
            aoGravar = {
                dialogo.dismiss()
                context?.let { Toast.makeText(it, R.string.recursos_salvo, Toast.LENGTH_SHORT).show() }
            },
            semInternet = { dialogo.dismiss() },
            aoFalhar = {
                botao.isEnabled = true
                context?.let { Toast.makeText(it, R.string.erro_salvar, Toast.LENGTH_LONG).show() }
            },
        )
    }

    private fun confirmarExclusao(nome: String, excluir: () -> com.google.android.gms.tasks.Task<Void>) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.recursos_excluir_titulo, nome))
            .setMessage(R.string.excluir_mensagem)
            .setNegativeButton(R.string.cancelar, null)
            .setPositiveButton(R.string.excluir_confirmar) { _, _ ->
                excluir().addOnFailureListener {
                    context?.let { Toast.makeText(it, R.string.erro_excluir, Toast.LENGTH_LONG).show() }
                }
            }
            .show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(ESTADO_ABA, aba.name)
    }

    override fun onDestroyView() {
        escutaParceiros?.remove()
        escutaEstoque?.remove()
        escutaParceiros = null
        escutaEstoque = null
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ESTADO_ABA = "aba"
    }
}
