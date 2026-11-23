package br.edu.ifpe.loanhouse.ui.calendario

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import br.edu.ifpe.loanhouse.R
import br.edu.ifpe.loanhouse.databinding.ItemDiaCalendarioBinding

/** Uma casa da grade. [dia] null = espaço vazio antes do dia 1 ou depois do fim do mês. */
data class CelulaDia(
    val posicao: Int,
    val dia: Int?,
    val data: String?,
    val hoje: Boolean,
    val selecionado: Boolean,
    /** Cores (R.color) das bolinhas, no máximo 4. */
    val pontos: List<Int>,
)

class DiaAdapter(
    private val aoEscolher: (String) -> Unit,
) : ListAdapter<CelulaDia, DiaAdapter.ViewHolder>(Diferenca) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ItemDiaCalendarioBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.mostrar(getItem(position))

    inner class ViewHolder(private val b: ItemDiaCalendarioBinding) : RecyclerView.ViewHolder(b.root) {
        fun mostrar(c: CelulaDia) {
            val contexto = b.root.context
            b.pontos.removeAllViews()
            if (c.dia == null) {
                b.textoNumero.text = ""
                b.celula.background = null
                b.celula.setOnClickListener(null)
                b.celula.isClickable = false
                return
            }
            b.textoNumero.text = c.dia.toString()
            b.textoNumero.setTypeface(null, if (c.hoje || c.selecionado) Typeface.BOLD else Typeface.NORMAL)
            b.textoNumero.setTextColor(ContextCompat.getColor(contexto, if (c.selecionado) R.color.fundo else R.color.texto))
            b.celula.background = GradientDrawable().apply {
                cornerRadius = contexto.resources.getDimension(R.dimen.raio_botao)
                when {
                    c.selecionado -> setColor(ContextCompat.getColor(contexto, R.color.azul))
                    c.hoje -> {
                        setColor(ContextCompat.getColor(contexto, R.color.azul_claro))
                        setStroke(2, ContextCompat.getColor(contexto, R.color.azul))
                    }
                    else -> setColor(ContextCompat.getColor(contexto, R.color.fundo))
                }
            }
            val tamanho = contexto.resources.getDimensionPixelSize(R.dimen.ponto_calendario)
            c.pontos.take(4).forEach { cor ->
                b.pontos.addView(
                    View(contexto).apply {
                        layoutParams = LinearLayout.LayoutParams(tamanho, tamanho).apply { marginStart = 2; marginEnd = 2 }
                        setBackgroundResource(R.drawable.bg_ponto)
                        backgroundTintList = ColorStateList.valueOf(
                            ContextCompat.getColor(contexto, if (c.selecionado) R.color.fundo else cor),
                        )
                    },
                )
            }
            b.celula.contentDescription = contexto.getString(R.string.calendario_dia_descricao, c.dia, c.pontos.size)
            b.celula.setOnClickListener { c.data?.let(aoEscolher) }
        }
    }

    private object Diferenca : DiffUtil.ItemCallback<CelulaDia>() {
        override fun areItemsTheSame(oldItem: CelulaDia, newItem: CelulaDia) = oldItem.posicao == newItem.posicao
        override fun areContentsTheSame(oldItem: CelulaDia, newItem: CelulaDia) = oldItem == newItem
    }
}
