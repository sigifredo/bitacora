package app.bitacora

import app.bitacora.data.formatMoney
import app.bitacora.data.formatPlain
import app.bitacora.data.parseMoney
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Las salidas esperadas son las de `frontend/src/money.js` con las mismas entradas. */
class MoneyTest {
    @Test
    fun interpretaComoLaWeb() {
        val valid = mapOf(
            "0" to 0L, "12" to 1200L, "12.5" to 1250L, "12.50" to 1250L, "12,5" to 1250L, "1.234" to 123400L,
            "12.345.678" to 1234567800L, "1.234,56" to 123456L, "1.234.567,50" to 123456750L, "$ 1.234" to 123400L,
            "$\u00A01.234" to 123400L, "-1.500.000" to -150000000L, "-12.5" to -1250L, "1 000" to 100000L,
            "100000000000" to 10000000000000L, "007" to 700L,
        )
        valid.forEach { (text, cents) -> assertEquals(text, cents, parseMoney(text)) }
    }

    @Test
    fun rechazaLoQueNoEsUnImporte() {
        listOf("", "   ", "1,234", "1.23.4", "12.", ".5", "abc", "--1", "100000000000.01", "99999999999999999999", "1.2345", ",")
            .forEach { assertNull(it, parseMoney(it)) }
    }

    @Test
    fun formateaComoLaWeb() {
        val cases = mapOf(
            0L to "0", 1L to "0,01", 50L to "0,50", 100L to "1", 123450L to "1.234,50", 123456700L to "1.234.567",
            123456750L to "1.234.567,50", -123450L to "-1.234,50", -5L to "-0,05", 100000000000L to "1.000.000.000",
        )
        cases.forEach { (cents, plain) ->
            assertEquals(plain, formatPlain(cents))
            val money = if (cents < 0) "-$\u00A0${plain.drop(1)}" else "$\u00A0$plain"
            assertEquals(money, formatMoney(cents))
        }
    }
}
