package com.cinemapr.dannytv.core

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object Dates {
    private fun iso() = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val es = Locale("es", "PR")

    fun today(): String = iso().format(Date())

    fun plusDays(n: Int): String {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_YEAR, n)
        return iso().format(c.time)
    }

    private fun parse(d: String): Date? = runCatching { iso().parse(d) }.getOrNull()

    fun daysUntil(d: String): Int? {
        val date = parse(d) ?: return null
        val today = iso().parse(today()) ?: return null
        return Math.round((date.time - today.time) / 86_400_000.0).toInt()
    }

    fun pretty(d: String?): String {
        if (d.isNullOrBlank()) return "Sin fecha"
        val date = parse(d) ?: return d
        val text = SimpleDateFormat("EEEE d 'de' MMMM yyyy", es).format(date).replaceFirstChar { it.uppercase() }
        return when (val days = daysUntil(d)) {
            null -> text
            0 -> "¡Hoy! · $text"
            1 -> "Mañana · $text"
            in 2..60 -> "En $days días · $text"
            in Int.MIN_VALUE..-1 -> "$text (ya salió)"
            else -> text
        }
    }

    /** Abre el calendario del equipo con el estreno como evento de todo el día. */
    fun addToCalendar(ctx: Context, title: String, d: String, description: String): Boolean {
        val f = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val ms = runCatching { f.parse(d)?.time }.getOrNull() ?: return false
        val i = Intent(Intent.ACTION_INSERT)
            .setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, ms)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, ms + 86_400_000L)
            .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
            .putExtra(CalendarContract.Events.TITLE, title)
            .putExtra(CalendarContract.Events.DESCRIPTION, description)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            ctx.startActivity(i); true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }
}
