package app.bitacora

import app.bitacora.data.addDays
import app.bitacora.data.daysUntil
import app.bitacora.data.monthLabel
import app.bitacora.data.monthShort
import app.bitacora.data.relativeDay
import app.bitacora.data.shiftMonth
import app.bitacora.ui.charts.axisLabel
import app.bitacora.ui.charts.niceScale
import org.junit.Assert.assertEquals
import org.junit.Test

class DatesTest {
    @Test
    fun meses() {
        assertEquals("2025-11", shiftMonth("2026-01", -2))
        assertEquals("2027-01", shiftMonth("2026-12", 1))
        assertEquals("marzo de 2026", monthLabel("2026-03"))
        assertEquals("sep", monthShort("2026-09"))
        assertEquals("ene 26", monthShort("2026-01", withYear = true))
    }

    @Test
    fun dias() {
        assertEquals("2027-01-03", addDays("2026-12-27", 7))
        assertEquals(-2, daysUntil("2026-12-20", today = "2026-12-22"))
        assertEquals("hoy", relativeDay("2026-12-22", "2026-12-22"))
        assertEquals("mañana", relativeDay("2026-12-23", "2026-12-22"))
        assertEquals("en 3 días", relativeDay("2026-12-25", "2026-12-22"))
        assertEquals("hace 1 día", relativeDay("2026-12-21", "2026-12-22"))
    }

    @Test
    fun escalaDeLosGraficos() {
        val scale = niceScale(0.0, 450_000_000.0)
        assertEquals(0.0, scale.min, 0.0)
        assertEquals(600_000_000.0, scale.max, 0.0)
        assertEquals(listOf(0.0, 2e8, 4e8, 6e8), scale.ticks)
        assertEquals("0", axisLabel(0.0))
        assertEquals("500 mil", axisLabel(50_000_000.0))
        assertEquals("1,5 M", axisLabel(150_000_000.0))
        assertEquals("-2,5 M", axisLabel(-250_000_000.0))
    }
}
