package br.edu.ifpe.loanhouse.ui.painel

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import br.edu.ifpe.loanhouse.R
import br.edu.ifpe.loanhouse.data.model.Casa
import br.edu.ifpe.loanhouse.databinding.ItemCasaBinding
import br.edu.ifpe.loanhouse.databinding.ItemSecaoPainelBinding
import br.edu.ifpe.loanhouse.domain.EstadoCasa
import br.edu.ifpe.loanhouse.ui.casas.mostrarCasa
import br.edu.ifpe.loanhouse.ui.comum.aparencia

/** Linha da lista do Painel: um título de grupo ou um card de casa. */
sealed class ItemPainel {
    data class Secao(val estado: EstadoCasa, val quantidade: Int) : ItemPainel()
    data class CasaItem(val casa: Casa) : ItemPainel()
}

class PainelAdapter(
    private val aoAbrir: (Casa) -> Unit,
) : ListAdapter<ItemPainel, RecyclerView.ViewHolder>(Diferenca) {

    override fun getItemViewType(position: Int) = when (getItem(position)) {
        is ItemPainel.Secao -> TIPO_SECAO
        is ItemPainel.CasaItem -> TIPO_CASA
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TIPO_SECAO) {
            SecaoViewHolder(ItemSecaoPainelBinding.inflate(inflater, parent, false))
        } else {
            CasaViewHolder(ItemCasaBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is ItemPainel.Secao -> (holder as SecaoViewHolder).mostrar(item)
            is ItemPainel.CasaItem -> (holder as CasaViewHolder).b.mostrarCasa(item.casa, aoAbrir)
        }
    }

    class SecaoViewHolder(private val b: ItemSecaoPainelBinding) : RecyclerView.ViewHolder(b.root) {
        fun mostrar(secao: ItemPainel.Secao) {
            val contexto = b.root.context
            val visual = aparencia(secao.estado)
            val cor = ContextCompat.getColor(contexto, visual.cor)
            b.iconeSecao.setImageResource(visual.icone)
            b.iconeSecao.imageTintList = ColorStateList.valueOf(cor)
            b.textoSecao.setTextColor(cor)
            b.textoSecao.text = contexto.getString(tituloDaSecao(secao.estado), secao.quantidade)
        }
    }

    class CasaViewHolder(val b: ItemCasaBinding) : RecyclerView.ViewHolder(b.root)

    private object Diferenca : DiffUtil.ItemCallback<ItemPainel>() {
        override fun areItemsTheSame(oldItem: ItemPainel, newItem: ItemPainel) = when {
            oldItem is ItemPainel.Secao && newItem is ItemPainel.Secao -> oldItem.estado == newItem.estado
            oldItem is ItemPainel.CasaItem && newItem is ItemPainel.CasaItem -> oldItem.casa.codigo == newItem.casa.codigo
            else -> false
        }

        override fun areContentsTheSame(oldItem: ItemPainel, newItem: ItemPainel) = oldItem == newItem
    }

    companion object {
        private const val TIPO_SECAO = 0
        private const val TIPO_CASA = 1

        fun tituloDaSecao(estado: EstadoCasa) = when (estado) {
            EstadoCasa.COM_PENDENCIA -> R.string.painel_secao_pendencia
            EstadoCasa.ALUGADA -> R.string.painel_secao_alugadas
            EstadoCasa.VAGA -> R.string.painel_secao_vagas
        }
    }
}
