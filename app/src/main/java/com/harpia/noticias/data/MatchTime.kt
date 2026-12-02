package com.harpia.noticias.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Datas de jogos (ISO do ESPN, ex.: 2026-12-05T20:00Z) no fuso de Brasília. */
object MatchTime {
    private val BRT: TimeZone = TimeZone.getTimeZone("America/Sao_Paulo")
    private val PT = Locale("pt", "BR")

    fun parse(iso: String): Long? {
        if (iso.isBlank()) return null
        val s = iso.trim()
        return runCatching { java.time.Instant.parse(s).toEpochMilli() }.getOrNull()
            ?: runCatching { java.time.OffsetDateTime.parse(s).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { java.time.Instant.parse(s.removeSuffix("Z") + ":00Z").toEpochMilli() }.getOrNull()
    }

    private fun cal(ms: Long): Calendar = Calendar.getInstance(BRT, PT).apply { timeInMillis = ms }

    private fun sameDay(a: Calendar, b: Calendar) =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

    /** "Hoje · 17:00", "Amanhã · 17:00" ou "sex, 05/12 · 17:00". */
    fun kickoffLabel(iso: String): String {
        val ms = parse(iso) ?: return ""
        val c = cal(ms)
        val today = cal(System.currentTimeMillis())
        val tomorrow = cal(System.currentTimeMillis() + 86_400_000L)
        val hour = SimpleDateFormat("HH:mm", PT).apply { timeZone = BRT }.format(Date(ms))
        val day = when {
            sameDay(c, today) -> com.harpia.noticias.ui.tl("Hoje")
            sameDay(c, tomorrow) -> com.harpia.noticias.ui.tl("Amanhã")
            else -> SimpleDateFormat("EEE, dd/MM", com.harpia.noticias.ui.I18n.locale()).apply { timeZone = BRT }.format(Date(ms))
        }
        return "$day · $hour"
    }

    /** "yyyyMMdd" no fuso de Brasília, deslocado em dias a partir de hoje. */
    fun dateKey(offsetDays: Int = 0): String {
        val c = cal(System.currentTimeMillis())
        c.add(Calendar.DAY_OF_YEAR, offsetDays)
        return String.format(Locale.US, "%04d%02d%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    /** Data escolhida no calendário (meia-noite UTC) → "yyyyMMdd". */
    fun dateKeyUtc(ms: Long): String =
        SimpleDateFormat("yyyyMMdd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(ms))

    /** "yyyyMMdd" → "dd/MM". */
    fun shortLabel(key: String): String = if (key.length == 8) "${key.substring(6, 8)}/${key.substring(4, 6)}" else key

    /** Contagem regressiva: dias, horas, minutos, segundos (nunca negativos). */
    fun countdown(iso: String, nowMs: Long = System.currentTimeMillis()): LongArray {
        val ms = parse(iso) ?: return longArrayOf(0, 0, 0, 0)
        var left = ((ms - nowMs) / 1000L).coerceAtLeast(0L)
        val d = left / 86_400L; left %= 86_400L
        val h = left / 3_600L; left %= 3_600L
        val m = left / 60L
        val s = left % 60L
        return longArrayOf(d, h, m, s)
    }
}
