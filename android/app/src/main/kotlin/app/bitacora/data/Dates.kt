package app.bitacora.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

// Equivale a `frontend/src/dates.js`: fechas `YYYY-MM-DD` y meses `YYYY-MM`, siempre en hora local.

private val Months = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")

fun todayIso(): String = LocalDate.now().toString()

fun currentMonth(): String = todayIso().take(7)

/** Desplaza un mes `YYYY-MM` en `n` meses (negativo hacia atrás). */
fun shiftMonth(month: String, n: Int): String = YearMonth.parse(month).plusMonths(n.toLong()).toString()

/** «marzo de 2026» para un mes `YYYY-MM`. */
fun monthLabel(month: String): String = YearMonth.parse(month).let { "${Months[it.monthValue - 1]} de ${it.year}" }

/** «ene» o «ene 26» para un mes `YYYY-MM`. */
fun monthShort(month: String, withYear: Boolean = false): String {
    val m = YearMonth.parse(month)
    val name = Months[m.monthValue - 1].take(3)
    return if (withYear) "$name ${m.year.toString().drop(2)}" else name
}

/** Suma `n` días a una fecha `YYYY-MM-DD`. */
fun addDays(date: String, n: Int): String = LocalDate.parse(date).plusDays(n.toLong()).toString()

/** Días enteros desde `today` hasta una fecha (negativo si ya pasó). */
fun daysUntil(date: String, today: String = todayIso()): Int = ChronoUnit.DAYS.between(LocalDate.parse(today), LocalDate.parse(date)).toInt()

/** «hoy», «mañana», «en 3 días» o «hace 2 días». */
fun relativeDay(date: String, today: String = todayIso()): String {
    val d = daysUntil(date, today)
    return when {
        d == 0 -> "hoy"
        d == 1 -> "mañana"
        d > 0 -> "en $d días"
        else -> "hace ${-d} ${if (d == -1) "día" else "días"}"
    }
}
