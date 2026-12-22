package app.bitacora

import app.bitacora.data.Account
import app.bitacora.data.Budget
import app.bitacora.data.CardStatus
import app.bitacora.data.Category
import app.bitacora.data.CategoryReport
import app.bitacora.data.Goal
import app.bitacora.data.Loan
import app.bitacora.data.MonthFlow
import app.bitacora.data.MonthWorth
import app.bitacora.data.Project
import app.bitacora.data.ProjectCosts
import app.bitacora.data.Recurring
import app.bitacora.data.Task
import app.bitacora.data.TransactionPage
import app.bitacora.data.Upcoming
import app.bitacora.data.Valuations
import app.bitacora.data.mapObjects
import app.bitacora.data.upcomingPayments
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Los archivos de `fixtures/` son respuestas reales de la API con datos de prueba. */
class FinanceModelsTest {
    private fun text(name: String) = javaClass.getResource("/fixtures/$name.json")!!.readText()
    private fun obj(name: String) = JSONObject(text(name))
    private fun <T> list(name: String, f: (JSONObject) -> T) = JSONArray(text(name)).mapObjects(f)

    private val accounts = list("accounts", Account::from)
    private fun account(name: String) = accounts.first { it.name == name }

    @Test
    fun cuentas() {
        assertEquals(100_000_000L, account("CDT").balance)
        assertEquals(103_500_000L, account("CDT").value)
        assertEquals(11.25, account("CDT").rateEa!!, 0.0)
        assertEquals(300_000_000L, account("Visa").creditLimit)
        assertEquals(15, account("Visa").statementDay)
        assertEquals(24, account("Carro").termMonths)
        assertTrue(account("Vieja").isArchived)
        assertNull(account("Efectivo").creditLimit)
    }

    @Test
    fun categorias() {
        val categories = list("categories", Category::from)
        val fruit = categories.first { it.name == "Frutas" }
        assertEquals(categories.first { it.name == "Mercado" }.id, fruit.parentId)
        assertTrue(categories.first { it.name == "Mercado" }.rollover)
    }

    @Test
    fun movimientos() {
        val page = TransactionPage.from(obj("transactions"))
        assertEquals(8, page.items.size)
        assertTrue(page.total > page.items.size)
        val out = page.items.first { it.type == "transfer" && it.amount < 0 }
        assertEquals("Transferencia a Efectivo", out.title)
        assertEquals("Ahorros", out.accountName)
        assertTrue(page.expense < 0)
    }

    @Test
    fun recurrentesYMetas() {
        val recurring = list("recurring", Recurring::from)
        assertEquals(listOf("expense", "income", "transfer"), recurring.map { it.type }.sorted())
        assertTrue(recurring.all { it.amount > 0 })
        assertEquals("Transferencia a CDT", recurring.first { it.type == "transfer" }.title)
        assertEquals("Sin nombre", recurring.first { it.type == "income" }.title)

        val goals = list("goals", Goal::from)
        val trip = goals.first { it.name == "Viaje" }
        assertEquals(50_000_000L, trip.saved)
        assertNotNull(trip.monthlyNeeded)
        assertNull(goals.first { it.name == "Emergencias" }.monthlyNeeded)
    }

    @Test
    fun presupuestoTarjetaPrestamoEInversion() {
        val budget = Budget.from(obj("budgets"))
        assertEquals(80_000_000L, budget.budgeted)
        assertNotNull(budget.items.first { it.name == "Mercado" }.available)

        val card = CardStatus.from(obj("card"))
        assertEquals(35_000_000L, card.used)
        assertNotNull(card.paymentDate)

        val loan = Loan.from(obj("schedule"))
        assertEquals(24, loan.rows.size)
        assertEquals(1, loan.next!!.n)
        assertEquals(2_000_000_000L, loan.debt)

        val valuations = Valuations.from(obj("valuations"))
        assertEquals(2, valuations.items.size)
        assertEquals(3_500_000L, valuations.gain)
        assertEquals(3.5, valuations.gainPercent!!, 0.0)
        assertNotNull(valuations.projection)
    }

    @Test
    fun reportesYCostos() {
        assertEquals(6, MonthFlow.list(obj("cashflow")).size)
        assertEquals(6, MonthWorth.list(obj("networth")).size)
        val report = CategoryReport.from(obj("report-categories"))
        assertEquals(report.total, report.items.sumOf { it.spent } + report.uncategorized)
        assertEquals(1, report.items.sumOf { it.children.size })
        assertEquals(2, ProjectCosts.from(obj("costs")).count)
        assertEquals(2, list("projects", Project::from).size)
        assertTrue(list("pending", Task::from).single().createdAt.isNotEmpty())
    }

    @Test
    fun pagosProximos() {
        val upcoming = Upcoming.from(obj("upcoming"))
        val recurring = list("recurring", Recurring::from)
        val today = upcoming.loans.single().next.date
        val items = upcomingPayments(recurring, upcoming.loans, accounts, today)
        assertEquals(items.map { it.date }.sorted(), items.map { it.date })
        assertTrue(items.any { it.accountId == account("Carro").id && it.title == "Cuota 1/24 · Carro" })
        assertTrue(items.any { it.title == "Arriendo" })
        // La transferencia a la inversión vence más de una semana después.
        assertTrue(items.none { it.title == "Transferencia a CDT" })
        // Sin la cuenta del préstamo (otro usuario, o aún sin cargar) la cuota no se muestra.
        assertTrue(upcomingPayments(emptyList(), upcoming.loans, emptyList(), today).isEmpty())
    }
}
