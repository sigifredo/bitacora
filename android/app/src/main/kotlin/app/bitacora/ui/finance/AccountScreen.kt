package app.bitacora.ui.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.bitacora.AppViewModel
import app.bitacora.Entry
import app.bitacora.FinancePart
import app.bitacora.Screen
import app.bitacora.data.ACCOUNT_TYPES
import app.bitacora.data.Account
import app.bitacora.data.CardStatus
import app.bitacora.data.Loan
import app.bitacora.data.LoanRow
import app.bitacora.data.Valuations
import app.bitacora.data.daysUntil
import app.bitacora.data.formatMoney
import app.bitacora.data.formatPlain
import app.bitacora.data.label
import app.bitacora.data.monthShort
import app.bitacora.data.parseMoney
import app.bitacora.data.todayIso
import app.bitacora.ui.BackScaffold
import app.bitacora.ui.ConfirmDialog
import app.bitacora.ui.DateField
import app.bitacora.ui.ErrorText
import app.bitacora.ui.FormScaffold
import app.bitacora.ui.LabelRow
import app.bitacora.ui.Loaded
import app.bitacora.ui.MoneyField
import app.bitacora.ui.MutedText
import app.bitacora.ui.Panel
import app.bitacora.ui.ProgressBar
import app.bitacora.ui.SelectField
import app.bitacora.ui.amountColor
import app.bitacora.ui.charts.LineChart
import app.bitacora.ui.rememberLoad
import app.bitacora.ui.theme.BitacoraTheme

/** «vence hoy», «vence en 3 días» o «vencida hace 2 días». */
private fun dueText(date: String, overdue: String = "vencida"): String {
    val d = daysUntil(date)
    val unit = if (d == 1 || d == -1) "día" else "días"
    return if (d == 0) "vence hoy" else if (d > 0) "vence en $d $unit" else "$overdue hace ${-d} $unit"
}

/** Una cuenta: saldo, lo propio de su tipo y sus movimientos (como `AccountView.vue`). */
@Composable
fun AccountScreen(vm: AppViewModel, entry: Entry, id: Int) {
    val account = vm.finance.account(id)
    val list = rememberTransactionList(vm, entry, accountId = id)
    val version = vm.finance.version
    // Cada bloque se pide solo para el tipo al que pertenece y se recalcula con cada cambio financiero.
    val card = if (account?.type == "credit_card") rememberLoad(entry, "card", version) { vm.api.accountCard(id) } else null
    val loan = if (account?.type == "loan") rememberLoad(entry, "loan", version) { vm.api.loan(id) } else null
    val valuations = if (account?.type == "investment") rememberLoad(entry, "valuations", version) { vm.api.valuations(id) } else null
    var showSchedule by rememberSaveable { mutableStateOf(false) }
    var valuationDate by rememberSaveable { mutableStateOf(todayIso()) }
    var valuationValue by rememberSaveable { mutableStateOf("") }
    var removing by rememberSaveable { mutableStateOf<Int?>(null) }

    BackScaffold(
        account?.name ?: "Cuenta", { vm.close(entry) },
        actions = { if (account != null) IconButton({ vm.open(Screen.AccountForm(id)) }) { Icon(Icons.Default.Edit, "Editar cuenta") } },
        floatingActionButton = {
            if (account != null) FloatingActionButton({ vm.compose(accountId = id) }) { Icon(Icons.Default.Add, "Nuevo movimiento") }
        },
    ) {
        if (account == null) {
            MutedText(if (vm.finance.loaded) "La cuenta no existe." else "Cargando…", Modifier.padding(16.dp))
            return@BackScaffold
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
            item { BalancePanel(account) }
            if (card != null) item { CardPanel(account, card) }
            if (loan != null) loanItems(vm, account, loan, showSchedule) { showSchedule = !showSchedule }
            if (valuations != null) {
                item {
                    InvestmentPanel(account, valuations) {
                        DateField("Fecha", valuationDate) { valuationDate = it }
                        MoneyField("Valor de hoy", valuationValue) { valuationValue = it }
                        Button(
                            {
                                val cents = parseMoney(valuationValue)
                                if (cents == null || cents < 0) {
                                    vm.error = "Indica el valor actual de la inversión, por ejemplo 5.250.000"
                                } else {
                                    vm.guard {
                                        vm.api.setValuation(id, valuationDate, cents)
                                        valuationValue = ""
                                        vm.finance.changed(FinancePart.Accounts, FinancePart.Goals)
                                    }
                                }
                            },
                            enabled = !vm.loading,
                        ) { Text("Registrar valor") }
                        valuations.data?.items?.forEach { v ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MutedText(v.date, Modifier.weight(1f))
                                Text(formatMoney(v.value), style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
                                TextButton({ removing = v.id }) { Text("Quitar") }
                            }
                        }
                    }
                }
            }
            transactionList(vm, list, showAccount = false)
        }
    }

    valuations?.data?.items?.firstOrNull { it.id == removing }?.let { v ->
        ConfirmDialog("Quitar valorización", "¿Quitar la valorización del ${v.date}?", { removing = null }, confirmLabel = "Quitar") {
            vm.guard {
                vm.api.deleteValuation(v.id)
                vm.finance.changed(FinancePart.Accounts, FinancePart.Goals)
            }
        }
    }
}

@Composable
private fun BalancePanel(a: Account) {
    Panel(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        MutedText(ACCOUNT_TYPES.label(a.type) + (a.institution?.let { " · $it" } ?: "") + if (a.isArchived) " · archivada" else "")
        MutedText(if (a.type == "investment") "Valor" else "Saldo")
        Text(
            formatMoney(a.value), style = MaterialTheme.typography.headlineSmall,
            color = if (a.value < 0) BitacoraTheme.colors.danger else BitacoraTheme.colors.text,
        )
        if (a.type == "investment") {
            MutedText("Aportado ${formatMoney(a.balance)} · " + (a.valuedOn?.let { "valorizada el $it" } ?: "sin valorizar: registra su valor abajo"))
        }
        if (a.type == "credit_card" && a.creditLimit != null) {
            MutedText(
                "Cupo ${formatMoney(a.creditLimit)} · disponible ${formatMoney(a.creditLimit + a.balance)}" +
                    (a.statementDay?.let { " · corte el $it" } ?: "") + (a.paymentDay?.let { " · pago el $it" } ?: ""),
            )
        }
    }
}

@Composable
private fun CardPanel(a: Account, load: Loaded<CardStatus>) {
    Panel(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        load.error?.let { ErrorText(it) }
        val card = load.data ?: return@Panel
        LabelRow("Usado", formatMoney(card.used))
        a.creditLimit?.let { ProgressBar(card.used, it, "Cupo usado") }
        card.available?.let { MutedText("Disponible ${formatMoney(it)} de ${formatMoney(a.creditLimit ?: 0)}") }
        if (card.statementDate == null) {
            MutedText("Indica el día de corte y el de pago de la tarjeta («Editar cuenta») para ver cuánto debes pagar y cuándo.")
            return@Panel
        }
        LabelRow("Último corte", "${card.statementDate} · debías ${formatMoney(card.statementBalance ?: 0)}")
        LabelRow("Abonos desde el corte", formatMoney(card.paymentsSince ?: 0))
        val due = card.dueAmount ?: 0
        val late = card.paymentDate != null && due > 0 && daysUntil(card.paymentDate) < 0
        LabelRow("Por pagar", formatMoney(due), valueColor = if (late) BitacoraTheme.colors.danger else BitacoraTheme.colors.text)
        if (card.paymentDate != null && due > 0) MutedText("${card.paymentDate} (${dueText(card.paymentDate, "vencido")})")
        card.nextStatementDate?.let { LabelRow("Próximo corte", it) }
    }
}

private fun LazyListScope.loanItems(vm: AppViewModel, a: Account, load: Loaded<Loan>, showSchedule: Boolean, toggle: () -> Unit) {
    item {
        Panel(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            // Sin monto, plazo o fecha de inicio no hay tabla: el servidor explica qué falta.
            load.error?.let { MutedText(it) }
            val loan = load.data ?: return@Panel
            val principal = a.principal ?: 0
            LabelRow("Deuda", formatMoney(loan.debt))
            ProgressBar((principal - loan.debt).coerceAtLeast(0), principal, "Capital pagado")
            MutedText("${loan.paidCount} de ${loan.rows.size} cuotas pagadas · intereses de toda la vida del préstamo ${formatMoney(loan.totalInterest)}")
            val next = loan.next
            if (next == null) {
                MutedText("Préstamo pagado por completo.")
            } else {
                HorizontalDivider()
                MutedText("Cuota ${next.n} de ${loan.rows.size} · ${next.date} (${dueText(next.date)})")
                Text(
                    formatMoney(next.payment), style = MaterialTheme.typography.titleLarge,
                    color = if (daysUntil(next.date) < 0) BitacoraTheme.colors.danger else BitacoraTheme.colors.text,
                )
                MutedText("capital ${formatMoney(next.capital)} · intereses ${formatMoney(next.interest)}")
                Button({ vm.open(Screen.LoanPayment(a.id, next, loan.rows.size)) }) { Text("Pagar cuota") }
            }
            TextButton(toggle) { Text(if (showSchedule) "Ocultar la tabla de amortización" else "Tabla de amortización") }
        }
    }
    val loan = load.data
    if (showSchedule && loan != null) {
        items(loan.rows, key = { "cuota${it.n}" }) { ScheduleRow(it, current = loan.next?.n == it.n) }
        item { MutedText("La tabla es la original del préstamo; un abono extra a capital adelanta las cuotas siguientes.", Modifier.padding(16.dp)) }
    }
}

@Composable
private fun ScheduleRow(r: LoanRow, current: Boolean) {
    val c = BitacoraTheme.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val color = if (r.paid) c.muted else if (current) c.accent else c.text
            Text("${r.n} · ${r.date}" + if (r.paid) " ✓" else "", Modifier.weight(1f), color = color, style = MaterialTheme.typography.titleSmall)
            Text(formatMoney(r.payment), color = color, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"))
        }
        MutedText("capital ${formatMoney(r.capital)} · intereses ${formatMoney(r.interest)} · deuda ${formatMoney(r.balance)}")
    }
    HorizontalDivider()
}

@Composable
private fun InvestmentPanel(a: Account, load: Loaded<Valuations>, form: @Composable () -> Unit) {
    Panel(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        load.error?.let { ErrorText(it) }
        load.data?.let { v ->
            LabelRow("Aportado", formatMoney(v.contributed))
            LabelRow("Valor", formatMoney(v.value))
            v.gain?.let { gain ->
                val percent = v.gainPercent?.let { " (${it.toString().removeSuffix(".0").replace('.', ',')} %)" } ?: ""
                LabelRow("Ganancia", (if (gain > 0) "+" else "") + formatMoney(gain) + percent, valueColor = amountColor(gain))
            }
            v.projection?.let {
                LabelRow("Al vencimiento (${it.date})", formatMoney(it.value))
                MutedText("Estimado con la tasa del ${a.rateEa.toString().removeSuffix(".0").replace('.', ',')} % EA")
            }
            if (v.items.size > 1) {
                val points = v.items.asReversed()
                LineChart(
                    points.map { monthShort(it.date.take(7), withYear = true) }, points.map { it.value },
                    BitacoraTheme.colors.chartNet, "Valor", "Valor de la inversión en cada valorización",
                )
            }
        }
        form()
    }
}

/** Pagar la siguiente cuota: una transferencia por el capital y un gasto por los intereses. */
@Composable
fun LoanPaymentScreen(vm: AppViewModel, entry: Entry, screen: Screen.LoanPayment) {
    val account = vm.finance.account(screen.accountId)
    val next = screen.next
    val sources = vm.finance.activeAccounts.filter { it.type !in listOf("loan", "credit_card", "investment") }
    var from by rememberSaveable { mutableStateOf(sources.firstOrNull()?.id) }
    var date by rememberSaveable { mutableStateOf(todayIso()) }
    var capital by rememberSaveable { mutableStateOf(formatPlain(next.capital)) }
    var interest by rememberSaveable { mutableStateOf(formatPlain(next.interest)) }

    fun save() {
        val source = from
        val c = parseMoney(capital)
        val i = parseMoney(interest)
        if (source == null) {
            vm.error = "Necesitas una cuenta de efectivo o de bancos desde la cual pagar"
        } else if (c == null || i == null || c < 0 || i < 0) {
            vm.error = "Los importes no son válidos; usa un formato como 1.250.000"
        } else {
            vm.guard {
                vm.api.payLoan(screen.accountId, source, date, c, i)
                vm.close(entry)
                vm.finance.changed(FinancePart.Accounts, FinancePart.Goals)
            }
        }
    }

    FormScaffold("Pagar la cuota ${next.n} de ${screen.total}", { vm.close(entry) }, ::save, !vm.loading) {
        MutedText(
            "Según la tabla, vence el ${next.date}: capital ${formatMoney(next.capital)} e intereses ${formatMoney(next.interest)}. " +
                "Si tu banco cobró otra cifra, corrígela abajo. Se registra una transferencia por el capital hacia «${account?.name ?: ""}» y un gasto por los intereses.",
        )
        SelectField("Pagar desde", from, sources.map { it.id to it.name }) { from = it }
        DateField("Fecha", date) { date = it }
        MoneyField("Capital", capital) { capital = it }
        MoneyField("Intereses", interest) { interest = it }
        LabelRow("Total a pagar", formatMoney((parseMoney(capital) ?: 0) + (parseMoney(interest) ?: 0)))
    }
}
