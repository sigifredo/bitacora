package app.bitacora.ui.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import app.bitacora.AppViewModel
import app.bitacora.Entry
import app.bitacora.data.CategoryReport
import app.bitacora.data.MonthFlow
import app.bitacora.data.MonthWorth
import app.bitacora.data.currentMonth
import app.bitacora.data.formatMoney
import app.bitacora.data.monthLabel
import app.bitacora.data.monthShort
import app.bitacora.data.shiftMonth
import app.bitacora.ui.BackScaffold
import app.bitacora.ui.ChoiceChips
import app.bitacora.ui.ErrorText
import app.bitacora.ui.MutedText
import app.bitacora.ui.charts.BarItem
import app.bitacora.ui.charts.BarList
import app.bitacora.ui.charts.ChartCard
import app.bitacora.ui.charts.ChartTable
import app.bitacora.ui.charts.ColumnChart
import app.bitacora.ui.charts.LineChart
import app.bitacora.ui.charts.Series
import app.bitacora.ui.rememberLoad
import app.bitacora.ui.theme.BitacoraTheme

private class Reports(val months: Int, val cashflow: List<MonthFlow>, val networth: List<MonthWorth>, val categories: CategoryReport)

private val Presets = listOf(3 to "3 meses", 6 to "6 meses", 12 to "12 meses", 24 to "24 meses")

@Composable
fun ReportsScreen(vm: AppViewModel, entry: Entry) {
    var months by rememberSaveable { mutableIntStateOf(12) }
    val to = currentMonth()
    val load = rememberLoad(entry, "reports", months, vm.finance.version) {
        val from = shiftMonth(to, 1 - months)
        Reports(months, vm.api.cashflow(from, to), vm.api.networth(from, to), vm.api.categoryReport(from, to))
    }

    BackScaffold("Reportes", { vm.close(entry) }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Un periodo único acota todas las tarjetas.
            ChoiceChips(Presets, months) { months = it }
            MutedText("${monthLabel(shiftMonth(to, 1 - months))} – ${monthLabel(to)}")
            load.error?.let { ErrorText(it) }
            val data = load.data
            if (data == null) {
                if (load.error == null) MutedText("Cargando…")
            } else {
                // Mientras recarga, los gráficos se quedan a menor opacidad en lugar de saltar.
                Column(Modifier.alpha(if (load.loading) 0.5f else 1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CashflowCard(data)
                    WorthCard(data)
                    CategoriesCard(data.categories)
                }
            }
        }
    }
}

@Composable
private fun CashflowCard(data: Reports) {
    val c = BitacoraTheme.colors
    val flow = data.cashflow
    val income = flow.sumOf { it.income }
    val expense = flow.sumOf { it.expense }
    ChartCard(
        "Ingresos y gastos por mes", subtitle = "Sin contar transferencias entre tus cuentas",
        table = ChartTable(
            listOf("Mes", "Ingresos", "Gastos", "Ahorro"),
            flow.map { listOf(monthShort(it.month, true), formatMoney(it.income), formatMoney(it.expense), formatMoney(it.income - it.expense)) },
        ),
    ) {
        ColumnChart(
            flow.map { monthShort(it.month, data.months > 12) }, listOf(Series("Ingresos", c.chartIncome), Series("Gastos", c.chartExpense)),
            flow.map { listOf(it.income, it.expense) }, "Ingresos y gastos por mes",
        )
        MutedText("Ingresos ${formatMoney(income)} · Gastos ${formatMoney(expense)} · Ahorro ${formatMoney(income - expense)}")
    }
}

@Composable
private fun WorthCard(data: Reports) {
    ChartCard(
        "Patrimonio neto", subtitle = "Al cierre de cada mes, con las cuentas activas",
        table = ChartTable(listOf("Mes", "Patrimonio"), data.networth.map { listOf(monthLabel(it.month), formatMoney(it.value)) }),
    ) {
        LineChart(
            data.networth.map { monthShort(it.month, data.months > 12) }, data.networth.map { it.value },
            BitacoraTheme.colors.chartNet, "Patrimonio", "Patrimonio neto al cierre de cada mes",
        )
    }
}

@Composable
private fun CategoriesCard(report: CategoryReport) {
    val items = report.items.map { c ->
        val own = if (c.own != 0L && c.children.isNotEmpty()) listOf(BarItem(-c.categoryId, "${c.name} (general)", c.own)) else emptyList()
        BarItem(c.categoryId, c.name, c.spent, own + c.children.map { BarItem(it.categoryId, it.name, it.spent) })
    } + if (report.uncategorized != 0L) listOf(BarItem(0, "Sin categoría", report.uncategorized)) else emptyList()
    val sorted = items.sortedByDescending { it.value }
    ChartCard(
        "Gasto por categoría", subtitle = "Total ${formatMoney(report.total)}",
        table = ChartTable(
            listOf("Categoría", "Gastado"),
            sorted.flatMap { item -> listOf(listOf(item.name, formatMoney(item.value))) + item.children.map { listOf("— ${it.name}", formatMoney(it.value)) } },
        ),
    ) {
        if (sorted.isEmpty()) MutedText("No hay gastos en este periodo.") else BarList(sorted, BitacoraTheme.colors.chartExpense)
    }
}
