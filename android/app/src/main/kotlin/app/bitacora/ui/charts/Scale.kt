package app.bitacora.ui.charts

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/** Escala vertical con marcas «redondas» (como `scale.js`). */
class Scale(val min: Double, val max: Double, val ticks: List<Double>)

fun niceScale(min: Double, max: Double, count: Int = 4): Scale {
    val top = if (min == max) min + 1 else max
    val raw = (top - min) / count
    val power = 10.0.pow(floor(log10(raw)))
    val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * power }.first { it >= raw }
    val lo = floor(min / step) * step
    val hi = ceil(top / step) * step
    val ticks = generateSequence(lo) { it + step }.takeWhile { it <= hi + step / 2 }.toList()
    return Scale(lo, hi, ticks)
}

/** Marca del eje en pesos, compacta («500 mil», «1,5 M»); recibe centavos. */
fun axisLabel(cents: Double): String {
    val pesos = cents / 100
    val size = abs(pesos)
    val (divisor, suffix) = when {
        size >= 1e9 -> 1e9 to " mil M"
        size >= 1e6 -> 1e6 to " M"
        size >= 1e3 -> 1e3 to " mil"
        else -> 1.0 to ""
    }
    val tenths = (pesos / divisor * 10).roundToLong()
    val number = if (tenths % 10 == 0L) "${tenths / 10}" else String.format(Locale.ROOT, "%.1f", tenths / 10.0).replace('.', ',')
    return number + suffix
}
