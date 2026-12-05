package br.edu.ifpe.loanhouse.ui.casas

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.appcompat.content.res.AppCompatResources
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import br.edu.ifpe.loanhouse.R
import br.edu.ifpe.loanhouse.data.model.Casa
import br.edu.ifpe.loanhouse.databinding.ItemCasaBinding
import br.edu.ifpe.loanhouse.domain.EstadoCasa
import br.edu.ifpe.loanhouse.domain.Formatos
import br.edu.ifpe.loanhouse.domain.Pendencias
import br.edu.ifpe.loanhouse.ui.comum.aparencia
import br.edu.ifpe.loanhouse.ui.comum.pintar
import br.edu.ifpe.loanhouse.ui.comum.descreverPendencias

/** Card de casa do Figma. É o mesmo na Home e no Painel da aba Casas. */
class CasaAdapter(
    private val aoAbrir: (Casa) -> Unit,
) : ListAdapter<Casa, CasaAdapter.CasaViewHolder>(Diferenca) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CasaViewHolder =
        CasaViewHolder(ItemCasaBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: CasaViewHolder, position: Int) = holder.mostrar(getItem(position))

    inner class CasaViewHolder(private val b: ItemCasaBinding) : RecyclerView.ViewHolder(b.root) {
        fun mostrar(casa: Casa) = b.mostrarCasa(casa, aoAbrir)
    }

    private object Diferenca : DiffUtil.ItemCallback<Casa>() {
        override fun areItemsTheSame(oldItem: Casa, newItem: Casa) = oldItem.codigo == newItem.codigo
        override fun areContentsTheSame(oldItem: Casa, newItem: Casa) = oldItem == newItem
    }
}

/** Preenche o card de casa compacto. Usado aqui e no PainelAdapter, para o card ser igual nas duas telas. */
fun ItemCasaBinding.mostrarCasa(casa: Casa, aoAbrir: (Casa) -> Unit) {
    val contexto = root.context
    val estado = Pendencias.estado(casa)
    val visual = aparencia(estado)
    val pendencias = Pendencias.listar(casa)

    cartaoCasa.strokeColor = ContextCompat.getColor(contexto, visual.borda)
    cartaoCasa.setCardBackgroundColor(
        ContextCompat.getColor(contexto, if (estado == EstadoCasa.COM_PENDENCIA) R.color.vermelho_fundo else R.color.fundo),
    )
    iconeCasa.pintar(estado)
    textoCodigo.text = casa.codigo
    textoValor.text = Formatos.moeda(casa.valorExibido)

    // Linha 2: bairro e quem mora (o que a pessoa procura de olho na lista)
    val morador = casa.inquilinoNome?.takeIf { it.isNotBlank() }
        ?: contexto.getString(if (casa.situacao == "vaga") R.string.casa_vaga_curto else R.string.casa_sem_morador)
    textoBairro.text = contexto.getString(R.string.casa_linha_morador, casa.bairro.ifBlank { "Centro" }, morador)

    // Linha 3: o que precisa de atenção, numa cor só
    val (texto, cor, icone) = when {
        pendencias.isNotEmpty() -> Triple(descreverPendencias(contexto, pendencias), R.color.vermelho, R.drawable.ic_alerta)
        estado == EstadoCasa.VAGA -> Triple(contexto.getString(R.string.badge_vaga), R.color.cinza, R.drawable.ic_casa)
        else -> Triple(contexto.getString(R.string.pagamento_em_dia), R.color.verde, R.drawable.ic_ok)
    }
    val corInt = ContextCompat.getColor(contexto, cor)
    textoPendencias.text = texto
    textoPendencias.setTextColor(corInt)
    // ícone de 16dp, do tamanho do texto (os de 24dp ficavam grandes demais na linha)
    val tamanho = (16 * contexto.resources.displayMetrics.density).toInt()
    val desenho = AppCompatResources.getDrawable(contexto, icone)?.mutate()?.apply {
        setBounds(0, 0, tamanho, tamanho)
        setTint(corInt)
    }
    textoPendencias.setCompoundDrawablesRelative(desenho, null, null, null)

    root.setOnClickListener { aoAbrir(casa) }
}
