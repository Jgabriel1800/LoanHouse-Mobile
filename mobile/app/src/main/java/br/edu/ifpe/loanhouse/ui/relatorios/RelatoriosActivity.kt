package br.edu.ifpe.loanhouse.ui.relatorios

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import br.edu.ifpe.loanhouse.R
import br.edu.ifpe.loanhouse.data.model.Casa
import br.edu.ifpe.loanhouse.data.model.Contrato
import br.edu.ifpe.loanhouse.data.model.Pagamento
import br.edu.ifpe.loanhouse.data.repository.CasaRepository
import br.edu.ifpe.loanhouse.data.repository.ContratoRepository
import br.edu.ifpe.loanhouse.databinding.ActivityRelatoriosBinding
import br.edu.ifpe.loanhouse.databinding.ItemEstatisticaBinding
import br.edu.ifpe.loanhouse.databinding.ItemEventoDiaBinding
import br.edu.ifpe.loanhouse.domain.Calendario
import br.edu.ifpe.loanhouse.domain.Datas
import br.edu.ifpe.loanhouse.domain.Formatos
import br.edu.ifpe.loanhouse.domain.Relatorio
import br.edu.ifpe.loanhouse.domain.ResumoMensal
import br.edu.ifpe.loanhouse.domain.StatusMensalidade
import br.edu.ifpe.loanhouse.ui.casa.CasaActivity
import com.google.firebase.firestore.ListenerRegistration

/**
 * "Relatórios mensais" do Figma: quanto estava previsto no mês, quanto entrou, quanto está
 * em atraso, a ocupação das casas e o aluguel de cada uma. O resumo pode ser compartilhado
 * (WhatsApp, e-mail) com um Intent ACTION_SEND.
 */
class RelatoriosActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRelatoriosBinding
    private val casasRepo = CasaRepository()
    private val contratosRepo = ContratoRepository()
    private var escutaCasas: ListenerRegistration? = null
    private var escutaContratos: ListenerRegistration? = null
    private var escutaPagamentos: ListenerRegistration? = null

    private var casas: List<Casa> = emptyList()
    private var contratos: List<Contrato> = emptyList()
    private var pagamentos: List<Pagamento> = emptyList()
    private var resumo: ResumoMensal? = null

    private val hoje = Datas.hoje()
    private var ano = hoje.take(4).toInt()
    private var mes = hoje.substring(5, 7).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRelatoriosBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.botaoMesAnterior.setOnClickListener { trocarMes(-1) }
        binding.botaoProximoMes.setOnClickListener { trocarMes(1) }
        binding.botaoCompartilhar.setOnClickListener { compartilhar() }

        escutaCasas = casasRepo.escutarCasas(aoReceber = { casas = it; mostrar() }, aoFalhar = { })
        escutaContratos = contratosRepo.escutarContratosAtivos(aoReceber = { contratos = it; mostrar() }, aoFalhar = { })
        escutarPagamentos()
    }

    private fun trocarMes(delta: Int) {
        val (a, m) = Calendario.somarMes(ano, mes, delta)
        ano = a
        mes = m
        escutarPagamentos()
    }

    private fun escutarPagamentos() {
        escutaPagamentos?.remove()
        pagamentos = emptyList()
        mostrar()
        escutaPagamentos = contratosRepo.escutarPagamentosDoMes(
            Calendario.referencia(ano, mes),
            aoReceber = { pagamentos = it; mostrar() },
            aoFalhar = { },
        )
    }

    private fun mostrar() {
        val r = Relatorio.resumo(casas, contratos, pagamentos, ano, mes, hoje)
        resumo = r
        binding.textoMes.text = Calendario.nomeMes(ano, mes)
        estatistica(binding.estatPrevisto, R.string.relatorio_previsto, Formatos.moeda(r.previsto), R.color.azul, R.color.azul_claro)
        estatistica(binding.estatRecebido, R.string.relatorio_recebido, Formatos.moeda(r.recebido), R.color.verde, R.color.verde_fundo)
        estatistica(binding.estatAtraso, R.string.relatorio_atraso, Formatos.moeda(r.emAtraso), R.color.vermelho, R.color.vermelho_fundo)
        estatistica(
            binding.estatOcupacao,
            R.string.relatorio_ocupacao,
            getString(R.string.relatorio_ocupacao_valor, r.ocupadas, r.totalCasas, r.ocupacao),
            R.color.texto,
            R.color.cinza_fundo,
        )

        binding.listaCasas.removeAllViews()
        binding.textoVazio.visibility = if (r.vencimentos.isEmpty()) View.VISIBLE else View.GONE
        r.vencimentos.forEach { v ->
            val b = ItemEventoDiaBinding.inflate(layoutInflater, binding.listaCasas, false)
            val (cor, fundo, rotulo) = when (v.status) {
                StatusMensalidade.PAGO -> Triple(R.color.verde, R.color.verde_fundo, R.string.mensalidade_paga)
                StatusMensalidade.ATRASADO -> Triple(R.color.vermelho, R.color.vermelho_fundo, R.string.mensalidade_atrasada)
                StatusMensalidade.PENDENTE -> Triple(R.color.azul, R.color.azul_claro, R.string.mensalidade_pendente)
            }
            val corInt = ContextCompat.getColor(this, cor)
            b.iconeItem.setImageResource(R.drawable.ic_casa)
            b.iconeItem.imageTintList = ColorStateList.valueOf(corInt)
            b.textoTitulo.text = getString(R.string.relatorio_linha, v.casaId, Formatos.moeda(v.valor))
            b.textoDetalhe.text = getString(R.string.relatorio_linha_detalhe, v.inquilino.ifBlank { "—" }, Datas.paraBr(v.data))
            b.textoStatus.setText(rotulo)
            b.textoStatus.setTextColor(corInt)
            b.textoStatus.background = GradientDrawable().apply {
                cornerRadius = resources.getDimension(R.dimen.raio_botao)
                setColor(ContextCompat.getColor(this@RelatoriosActivity, fundo))
            }
            b.cartaoItem.setOnClickListener { startActivity(CasaActivity.intent(this, v.casaId)) }
            binding.listaCasas.addView(b.root)
        }
    }

    private fun estatistica(e: ItemEstatisticaBinding, rotulo: Int, valor: String, cor: Int, fundo: Int) {
        val corInt = ContextCompat.getColor(this, cor)
        e.rotuloEstatistica.setText(rotulo)
        e.rotuloEstatistica.setTextColor(corInt)
        e.valorEstatistica.text = valor
        e.valorEstatistica.setTextColor(corInt)
        e.cartaoEstatistica.setCardBackgroundColor(ContextCompat.getColor(this, fundo))
    }

    /** Intent ACTION_SEND: o usuário escolhe o app (WhatsApp, Gmail...). */
    private fun compartilhar() {
        val r = resumo ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, getString(R.string.relatorio_assunto, Calendario.nomeMes(ano, mes)))
            putExtra(Intent.EXTRA_TEXT, Relatorio.texto(r, ano, mes))
        }
        startActivity(Intent.createChooser(intent, getString(R.string.relatorio_compartilhar)))
    }

    override fun onDestroy() {
        escutaCasas?.remove()
        escutaContratos?.remove()
        escutaPagamentos?.remove()
        super.onDestroy()
    }
}
