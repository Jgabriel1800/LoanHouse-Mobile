package br.edu.ifpe.loanhouse.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Datas no formato AAAA-MM-DD (o mesmo que o site grava).
 * "Hoje" é sempre em America/Recife (docs/regras-de-negocio.md).
 * Sem java.time, porque o app roda a partir do Android 7 (API 24).
 */
object Datas {

    val FUSO: TimeZone = TimeZone.getTimeZone("America/Recife")
    private val ISO = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$")
    private val BR = Regex("^(\\d{1,2})/(\\d{1,2})/(\\d{4})$")

    fun hoje(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = FUSO }.format(Date())

    fun diasNoMes(ano: Int, mes: Int): Int = when (mes) {
        2 -> if ((ano % 4 == 0 && ano % 100 != 0) || ano % 400 == 0) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }

    fun valida(iso: String?): Boolean {
        val m = ISO.matchEntire(iso.orEmpty().trim()) ?: return false
        val (a, me, d) = m.destructured
        val mes = me.toInt()
        return mes in 1..12 && d.toInt() in 1..diasNoMes(a.toInt(), mes)
    }

    /** "2026-11-05" -> "05/11/2026" */
    fun paraBr(iso: String?): String {
        if (!valida(iso)) return iso?.ifBlank { null } ?: "—"
        val (a, m, d) = iso!!.trim().split("-")
        return "$d/$m/$a"
    }

    /** "5/11/2026" -> "2026-11-05". Null se a data não existir. */
    fun deBr(texto: String): String? {
        val m = BR.matchEntire(texto.trim()) ?: return null
        val (d, me, a) = m.destructured
        val iso = "%s-%02d-%02d".format(Locale.US, a, me.toInt(), d.toInt())
        return iso.takeIf { valida(it) }
    }

    fun anoAtual(): Int = hoje().take(4).toInt()

    /** Ano dentro de uma faixa que faz sentido para aluguel (ex.: de 2000 até o ano que vem). */
    fun anoEntre(iso: String, de: Int, ate: Int): Boolean = iso.take(4).toIntOrNull()?.let { it in de..ate } ?: false

    /** "2026-11" -> "11/2026" */
    fun referenciaBr(ref: String): String = ref.split("-").let { if (it.size == 2) "${it[1]}/${it[0]}" else ref }
}
