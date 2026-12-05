package br.edu.ifpe.loanhouse.ui.inquilinos

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import br.edu.ifpe.loanhouse.R
import br.edu.ifpe.loanhouse.data.model.Inquilino
import br.edu.ifpe.loanhouse.databinding.ItemInquilinoBinding
import br.edu.ifpe.loanhouse.domain.Formatos

/** Inquilino na lista, com o código da casa onde mora (null = sem casa). */
data class InquilinoNaLista(val inquilino: Inquilino, val casa: String?)

class InquilinoAdapter(
    private val aoAbrir: (Inquilino) -> Unit,
) : ListAdapter<InquilinoNaLista, InquilinoAdapter.ViewHolder>(Diferenca) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ItemInquilinoBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.mostrar(getItem(position))

    inner class ViewHolder(private val b: ItemInquilinoBinding) : RecyclerView.ViewHolder(b.root) {
        fun mostrar(item: InquilinoNaLista) {
            val contexto = b.root.context
            val i = item.inquilino
            b.avatar.text = Formatos.iniciais(i.nomeCompleto)
            b.textoNome.text = i.nomeCompleto
            b.textoTelefone.text = i.telefone.ifBlank { "—" }

            val temCasa = item.casa != null
            val cor = ContextCompat.getColor(contexto, if (temCasa) R.color.verde else R.color.cinza)
            // Etiqueta curta à direita: só o código (o card ficou compacto); "Sem casa" em cinza
            b.textoCasa.text = item.casa ?: contexto.getString(R.string.inquilino_sem_casa_curto)
            b.textoCasa.contentDescription = if (temCasa) contexto.getString(R.string.inquilino_mora_em, item.casa) else contexto.getString(R.string.inquilino_sem_casa)
            b.textoCasa.setTextColor(cor)
            b.textoCasa.background = GradientDrawable().apply {
                cornerRadius = contexto.resources.getDimension(R.dimen.raio_botao)
                setColor(ContextCompat.getColor(contexto, if (temCasa) R.color.verde_fundo else R.color.cinza_fundo))
            }
            b.textoCasa.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_casa, 0, 0, 0)
            androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(b.textoCasa, ColorStateList.valueOf(cor))
            b.root.setOnClickListener { aoAbrir(i) }
        }
    }

    private object Diferenca : DiffUtil.ItemCallback<InquilinoNaLista>() {
        override fun areItemsTheSame(oldItem: InquilinoNaLista, newItem: InquilinoNaLista) = oldItem.inquilino.id == newItem.inquilino.id
        override fun areContentsTheSame(oldItem: InquilinoNaLista, newItem: InquilinoNaLista) = oldItem == newItem
    }
}
