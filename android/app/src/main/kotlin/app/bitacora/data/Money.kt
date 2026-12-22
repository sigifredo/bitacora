package app.bitacora.data

import kotlin.math.abs

// Traducción de `frontend/src/money.js`: los importes son enteros en centavos (Long), nunca flotantes, en formato es-CO.

/** Tope de un importe, igual que en la web. */
private const val MaxCents = 10_000_000_000_000L

private fun digits(cents: Long): String {
    val value = abs(cents)
    val whole = (value / 100).toString().reversed().chunked(3).joinToString(".").reversed()
    val rest = value % 100
    return if (rest == 0L) whole else "$whole,${rest.toString().padStart(2, '0')}"
}

/** Centavos a texto con moneda («$ 1.234.567» o «$ 1.234.567,50»): los decimales solo aparecen si hay centavos. */
fun formatMoney(cents: Long): String = (if (cents < 0) "-" else "") + "$\u00A0" + digits(cents)

/** Centavos a texto sin símbolo, para los campos de entrada («1.234.567,50»). */
fun formatPlain(cents: Long): String = (if (cents < 0) "-" else "") + digits(cents)

private val Ignored = Regex("[$\\s\\u00A0\\u202F]")
private val Grouped = Regex("-?\\d{1,3}(\\.\\d{3})+")
private val Amount = Regex("(-?)(\\d+)(?:\\.(\\d{1,2}))?")

/**
 * Texto a centavos: el punto separa miles y la coma los decimales («1.234.567,50»). Un único punto con una o dos cifras
 * detrás se toma como decimal («12.5»). Devuelve null si el texto no es un importe válido.
 */
fun parseMoney(text: String): Long? {
    var s = text.replace(Ignored, "")
    if (s.isEmpty()) return null
    if (s.contains(',')) {
        s = s.replace(".", "").replaceFirst(",", ".")
    } else if (Grouped.matches(s)) {
        s = s.replace(".", "")
    }
    val (sign, whole, fraction) = Amount.matchEntire(s)?.destructured ?: return null
    val units = whole.toLongOrNull()?.takeIf { it <= MaxCents / 100 } ?: return null
    val cents = units * 100 + fraction.padEnd(2, '0').toLong()
    if (cents > MaxCents) return null
    return if (sign.isEmpty()) cents else -cents
}
