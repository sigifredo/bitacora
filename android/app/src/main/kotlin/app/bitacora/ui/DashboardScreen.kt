package app.bitacora.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.bitacora.AppViewModel
import app.bitacora.Entry
import app.bitacora.HomeSection
import app.bitacora.Screen
import app.bitacora.data.addDays
import app.bitacora.data.currentMonth
import app.bitacora.data.formatMoney
import app.bitacora.data.monthLabel
import app.bitacora.data.monthShort
import app.bitacora.data.relativeDay
import app.bitacora.data.shiftMonth
import app.bitacora.data.todayIso
import app.bitacora.data.upcomingPayments
import app.bitacora.ui.charts.ChartCard
import app.bitacora.ui.charts.ChartTable
import app.bitacora.ui.charts.ColumnChart
import app.bitacora.ui.charts.Series
import app.bitacora.ui.charts.Sparkline
import app.bitacora.ui.theme.BitacoraTheme

/** Enlace al pie de una tarjeta. */
@Composable
private fun More(label: String, onClick: () -> Unit) {
    TextButton(onClick) { Text(label) }
}

@Composable
private fun CardLine(onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
}

/**
 * Tablero de inicio (como `DashboardView.vue`): finanzas, tareas y proyectos. Cada bloque se pide aparte, para que uno que
 * falle no deje en blanco el resto.
 */
@Composable
fun DashboardContent(vm: AppViewModel, entry: Entry) {
    val c = BitacoraTheme.colors
    val finance = vm.finance
    val today = remember { todayIso() }
    val month = remember { currentMonth() }
    val first = shiftMonth(month, -5)
    val hasAccounts = finance.activeAccounts.isNotEmpty()
    val version = finance.version
    val flow = if (hasAccounts) rememberLoad(entry, "flow", version) { vm.api.cashflow(first, month) } else null
    val worth = if (hasAccounts) rememberLoad(entry, "worth", version) { vm.api.networth(first, month) } else null
    val budget = if (hasAccounts) rememberLoad(entry, "budget", version) { vm.api.budgets(month) } else null
    val upcoming = if (hasAccounts) rememberLoad(entry, "upcoming", version) { vm.api.upcoming() } else null

    val limit = addDays(today, 7)
    val dueTasks = vm.pending.filter { it.dueDate != null && it.dueDate <= limit }.sortedBy { it.dueDate }.take(6)
    val projects = vm.projects.filter { it.parentId == null && it.status == "active" && it.totalTasks > 0 }.sortedBy { it.position }.take(6)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 88.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!finance.loaded) {
            item {
                Panel {
                    val error = finance.error
                    if (error == null) {
                        MutedText("Cargando las finanzas…")
                    } else {
                        ErrorText(error)
                        OutlinedButton({ vm.guard { finance.load() } }, enabled = !vm.loading) { Text("Reintentar") }
                    }
                }
            }
        } else if (!hasAccounts) {
            item {
                Panel {
                    Text("Empieza con tus finanzas", style = MaterialTheme.typography.titleMedium)
                    MutedText("Crea tu primera cuenta y registra movimientos para ver aquí tu patrimonio, el flujo del mes y el presupuesto.")
                    OutlinedButton({ vm.open(Screen.AccountForm(null)) }) { Text("Crear una cuenta") }
                }
            }
        } else {
            item {
                val values = worth?.data?.map { it.value } ?: emptyList()
                ChartCard("Patrimonio neto", subtitle = "Cuentas activas; las deudas restan") {
                    // La única cifra grande de la vista.
                    BigFigure(formatMoney(finance.netWorth), if (finance.netWorth < 0) c.danger else c.text, MaterialTheme.typography.displayMedium)
                    if (values.size > 1) {
                        val delta = values.last() - values.first()
                        MutedText((if (delta >= 0) "+" else "−") + formatMoney(kotlin.math.abs(delta)) + " vs. hace 5 meses")
                        Sparkline(values, c.chartNet, "Patrimonio neto de los últimos 6 meses")
                    }
                    worth?.error?.let { ErrorText(it) }
                    More("Ver cuentas") { vm.homeSection = HomeSection.Finance }
                }
            }
            item {
                val months = flow?.data ?: emptyList()
                ChartCard(
                    "Ingresos y gastos", subtitle = "Últimos 6 meses, sin contar transferencias",
                    table = if (months.isEmpty()) null else ChartTable(listOf("Mes", "Ingresos", "Gastos"), months.map { listOf(monthShort(it.month, true), formatMoney(it.income), formatMoney(it.expense)) }),
                ) {
                    flow?.error?.let { ErrorText(it) }
                    if (months.isNotEmpty()) {
                        ColumnChart(
                            months.map { monthShort(it.month) }, listOf(Series("Ingresos", c.chartIncome), Series("Gastos", c.chartExpense)),
                            months.map { listOf(it.income, it.expense) }, "Ingresos y gastos de los últimos 6 meses",
                        )
                        MutedText("${monthLabel(month)}: ingresos ${formatMoney(months.last().income)} · gastos ${formatMoney(months.last().expense)}")
                    }
                    More("Ver reportes") { vm.open(Screen.Reports) }
                }
            }
            item {
                // Las categorías con límite, de la más cerca de agotarse a la más holgada.
                val rows = budget?.data?.items.orEmpty().filter { it.budget != null && it.limit > 0 }.sortedByDescending { it.spent.toDouble() / it.limit }.take(5)
                ChartCard("Presupuesto del mes", subtitle = monthLabel(month)) {
                    budget?.error?.let { ErrorText(it) }
                    if (rows.isEmpty() && budget?.data != null) MutedText("Aún no hay límites para este mes. Fíjalos en «Presupuesto».")
                    rows.forEach { r ->
                        LabelRow(r.name, "${formatMoney(r.spent)} de ${formatMoney(r.limit)}", valueColor = if ((r.available ?: 0) < 0) c.danger else c.text)
                        ProgressBar(r.spent, r.limit, "Gastado de ${r.name}")
                    }
                    More("Ver presupuesto") { vm.open(Screen.Budgets) }
                }
            }
            item {
                val payments = upcomingPayments(finance.recurring, upcoming?.data?.loans ?: emptyList(), finance.accounts, today).take(6)
                ChartCard("Próximos pagos", subtitle = "Recurrentes y cuotas, vencidos y de los próximos 7 días") {
                    upcoming?.error?.let { ErrorText(it) }
                    if (payments.isEmpty()) MutedText("Nada por pagar en los próximos días.")
                    payments.forEach { PaymentRow(it, today, Modifier.clickable { openPayment(vm, it) }.padding(vertical = 4.dp)) }
                    More("Ver recurrentes") { vm.open(Screen.RecurringList) }
                }
            }
            if (finance.goals.isNotEmpty()) {
                item {
                    ChartCard("Metas de ahorro", subtitle = "Las más avanzadas sin cumplir") {
                        finance.goals.filter { it.remaining > 0 }.sortedByDescending { it.percent }.take(4).forEach { g ->
                            CardLine({ vm.open(Screen.Goals) }) {
                                LabelRow(g.name, "${formatMoney(g.saved)} de ${formatMoney(g.target)}")
                                ProgressBar(g.saved, g.target, "Avance de ${g.name}")
                            }
                        }
                        More("Ver metas") { vm.open(Screen.Goals) }
                    }
                }
            }
            val cards = upcoming?.data?.cards.orEmpty().mapNotNull { card -> finance.account(card.accountId)?.let { it to card.status } }
            if (cards.isNotEmpty()) {
                item {
                    ChartCard("Tarjetas de crédito", subtitle = "Lo que falta por pagar del último corte") {
                        cards.forEach { (account, status) ->
                            val due = status.dueAmount ?: 0
                            val pay = status.paymentDate
                            val late = due > 0 && pay != null && pay < today
                            CardLine({ vm.open(Screen.AccountDetail(account.id)) }) {
                                LabelRow(account.name, formatMoney(status.dueAmount ?: status.used), valueColor = if (late) c.danger else c.text)
                                MutedText(if (pay != null && due > 0) relativeDay(pay, today) else "usado ${formatMoney(status.used)}")
                            }
                        }
                    }
                }
            }
        }
        item {
            ChartCard("Tareas por atender", subtitle = "Vencidas y de los próximos 7 días") {
                if (dueTasks.isEmpty()) MutedText("No tienes tareas vencidas ni con fecha en los próximos 7 días.")
                dueTasks.forEach { t ->
                    CardLine({ vm.openProject(t.projectId) }) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(t.title, style = MaterialTheme.typography.bodyMedium)
                                MutedText(t.projectName)
                            }
                            val overdue = t.isOverdue(today)
                            Text(relativeDay(t.dueDate!!, today), style = MaterialTheme.typography.bodySmall, color = dueColor(overdue), fontWeight = if (overdue) FontWeight.SemiBold else null)
                        }
                    }
                }
                More("Ver tareas pendientes") { vm.homeSection = HomeSection.Pending }
            }
        }
        item {
            ChartCard("Proyectos activos", subtitle = "Progreso de las tareas, con subproyectos") {
                if (projects.isEmpty()) MutedText("No hay proyectos activos.")
                projects.forEach { p ->
                    CardLine({ vm.openProject(p.id) }) {
                        LabelRow(p.name, "${p.totalDone}/${p.totalTasks}")
                        ProgressBar(p.totalDone.toLong(), p.totalTasks.toLong(), "Progreso de ${p.name}")
                    }
                }
            }
        }
    }
}
