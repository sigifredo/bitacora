package app.bitacora.ui.finance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import app.bitacora.data.FREQUENCIES
import app.bitacora.data.Recurring
import app.bitacora.data.TX_TYPES
import app.bitacora.data.formatMoney
import app.bitacora.data.formatPlain
import app.bitacora.data.label
import app.bitacora.data.parseMoney
import app.bitacora.data.todayIso
import app.bitacora.ui.AmountText
import app.bitacora.ui.BackScaffold
import app.bitacora.ui.ChoiceChips
import app.bitacora.ui.ConfirmDialog
import app.bitacora.ui.DateField
import app.bitacora.ui.FormScaffold
import app.bitacora.ui.MoneyField
import app.bitacora.ui.MutedText
import app.bitacora.ui.SectionTitle
import app.bitacora.ui.SelectField
import app.bitacora.ui.TextInput
import app.bitacora.ui.theme.BitacoraTheme
import org.json.JSONObject

/** Recurrentes: las que ya toca registrar, las próximas y las terminadas. Nada se crea solo. */
@Composable
fun RecurringScreen(vm: AppViewModel) {
    var adjusting by rememberSaveable { mutableStateOf<Int?>(null) }
    val due = vm.finance.dueRecurring
    val upcoming = vm.finance.recurring.filter { !it.finished && it !in due }
    val finished = vm.finance.recurring.filter { it.finished }

    // Registrar u omitir cambia saldos, movimientos y el contador de pendientes.
    fun run(action: suspend () -> Unit) = vm.guard {
        action()
        vm.finance.changed()
    }

    BackScaffold(
        "Recurrentes", { vm.back() },
        floatingActionButton = {
            if (vm.finance.activeAccounts.isNotEmpty()) {
                FloatingActionButton({ vm.open(Screen.RecurringForm(null)) }) { Icon(Icons.Default.Add, "Nueva recurrente") }
            }
        },
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
            if (vm.finance.recurring.isEmpty()) {
                item { MutedText("Aquí van los movimientos que se repiten: arriendo, servicios, suscripciones, nómina o un ahorro mensual.", Modifier.padding(16.dp)) }
            }
            if (due.isNotEmpty()) {
                item { SectionTitle("Por registrar (${due.size})") }
                items(due, key = { it.id }) { r ->
                    RecurringRow(r, { vm.open(Screen.RecurringForm(r.id)) }) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button({ run { vm.api.confirmRecurring(r.id) } }, enabled = !vm.loading) { Text("Registrar") }
                            OutlinedButton({ adjusting = r.id }, enabled = !vm.loading) { Text("Ajustar…") }
                            TextButton({ run { vm.api.skipRecurring(r.id) } }, enabled = !vm.loading) { Text("Omitir") }
                        }
                    }
                }
            }
            if (upcoming.isNotEmpty()) {
                item { SectionTitle("Próximas") }
                items(upcoming, key = { it.id }) { r -> RecurringRow(r, { vm.open(Screen.RecurringForm(r.id)) }) }
            }
            if (finished.isNotEmpty()) {
                item { SectionTitle("Terminadas") }
                items(finished, key = { it.id }) { r -> RecurringRow(r, { vm.open(Screen.RecurringForm(r.id)) }) }
            }
        }
    }

    vm.finance.recurring.firstOrNull { it.id == adjusting }?.let { r ->
        AdjustDialog(vm, r, { adjusting = null }) { amount, date ->
            run {
                vm.api.confirmRecurring(r.id, amount, date)
                adjusting = null
            }
        }
    }
}

@Composable
private fun RecurringRow(r: Recurring, onOpen: () -> Unit, actions: @Composable () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(r.title, style = MaterialTheme.typography.titleSmall)
                val accounts = r.accountName + (r.toAccountName?.let { " → $it" } ?: "")
                val date = if (r.finished) "terminó el ${r.endDate}" else r.nextDate
                val end = r.endDate?.takeIf { !r.finished }?.let { " · hasta $it" } ?: ""
                MutedText("$date · ${FREQUENCIES.label(r.frequency)} · $accounts$end")
            }
            val sign = if (r.type == "expense") "−" else ""
            AmountText(r.amount, color = if (r.type == "income") BitacoraTheme.colors.pos else BitacoraTheme.colors.text, text = sign + formatMoney(r.amount))
        }
        actions()
    }
    HorizontalDivider()
}

/** Registrar esta vez con otro importe o fecha, por ejemplo una factura de servicios distinta. */
@Composable
private fun AdjustDialog(vm: AppViewModel, r: Recurring, onDismiss: () -> Unit, onConfirm: (Long, String) -> Unit) {
    var amount by rememberSaveable { mutableStateOf(formatPlain(r.amount)) }
    var date by rememberSaveable { mutableStateOf(r.nextDate) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar ${r.title}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField("Importe", amount) { amount = it }
                DateField("Fecha", date) { date = it }
                MutedText("La próxima ocurrencia se calcula desde la fecha prevista (${r.nextDate}), no desde la que pongas aquí.")
            }
        },
        confirmButton = {
            TextButton(
                {
                    val cents = parseMoney(amount)
                    if (cents == null || cents <= 0) vm.error = "Indica un importe mayor que cero, por ejemplo 25.000 o 1.250,50" else onConfirm(cents, date)
                },
                enabled = !vm.loading,
            ) { Text("Registrar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun RecurringFormScreen(vm: AppViewModel, entry: Entry, id: Int?) {
    val r = vm.finance.recurring.firstOrNull { it.id == id }
    var type by rememberSaveable { mutableStateOf(r?.type ?: "expense") }
    var accountId by rememberSaveable { mutableStateOf(r?.accountId ?: vm.finance.activeAccounts.firstOrNull()?.id) }
    var toAccountId by rememberSaveable { mutableStateOf(r?.toAccountId) }
    var categoryId by rememberSaveable { mutableStateOf(r?.categoryId) }
    var payee by rememberSaveable { mutableStateOf(r?.payee ?: "") }
    var amount by rememberSaveable { mutableStateOf(r?.let { formatPlain(it.amount) } ?: "") }
    var frequency by rememberSaveable { mutableStateOf(r?.frequency ?: "monthly") }
    var nextDate by rememberSaveable { mutableStateOf(r?.nextDate ?: todayIso()) }
    var endDate by rememberSaveable { mutableStateOf(r?.endDate ?: "") }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val transfer = type == "transfer"
    val categories = categoryOptions(vm.finance.categories, if (type == "income") "income" else "expense", r?.categoryId)
    val category = categoryId?.takeIf { c -> categories.any { it.first == c } }

    fun save() {
        val cents = parseMoney(amount)
        if (cents == null || cents <= 0) {
            vm.error = "Indica un importe mayor que cero, por ejemplo 25.000 o 1.250,50"
            return
        }
        if (accountId == null || (transfer && (toAccountId == null || toAccountId == accountId))) {
            vm.error = if (transfer) "Elige dos cuentas distintas" else "Elige una cuenta"
            return
        }
        val body = JSONObject()
            .put("type", type).put("account_id", accountId).put("amount", cents).put("frequency", frequency)
            .put("next_date", nextDate).put("end_date", endDate.ifEmpty { null } ?: JSONObject.NULL)
            .put("to_account_id", toAccountId?.takeIf { transfer } ?: JSONObject.NULL)
            .put("category_id", category?.takeIf { !transfer } ?: JSONObject.NULL)
            .put("payee", payee.trim().takeIf { !transfer && it.isNotEmpty() } ?: JSONObject.NULL)
        vm.guard {
            vm.api.saveRecurring(r?.id, body)
            vm.close(entry)
            vm.finance.changed(FinancePart.Recurring)
        }
    }

    FormScaffold(if (id == null) "Nueva recurrente" else "Editar recurrente", { vm.close(entry) }, ::save, !vm.loading && (id == null || r != null)) {
        // Una recurrencia no cambia entre transferencia y gasto o ingreso: se elimina y se crea otra.
        ChoiceChips(TX_TYPES, type, disabled = { r != null && (it == "transfer") != (r.type == "transfer") }) { type = it }
        SelectField(if (transfer) "Desde la cuenta" else "Cuenta", accountId, accountOptions(vm.finance, r?.accountId)) { accountId = it }
        if (transfer) {
            SelectField("Hacia la cuenta", toAccountId, accountOptions(vm.finance, r?.toAccountId).filter { it.first != accountId }) { toAccountId = it }
        } else {
            SelectField("Categoría", category, categories) { categoryId = it }
        }
        MoneyField("Importe", amount) { amount = it }
        SelectField("Frecuencia", frequency, FREQUENCIES) { frequency = it }
        DateField("Próxima fecha", nextDate) { nextDate = it }
        DateField("Termina", endDate, clearable = true) { endDate = it }
        if (!transfer) TextInput("Concepto", payee) { payee = it }
        if (r != null) TextButton({ confirmDelete = true }) { Text("Eliminar recurrente", color = MaterialTheme.colorScheme.error) }
    }

    if (confirmDelete && r != null) {
        ConfirmDialog("Eliminar recurrente", "¿Eliminar esta recurrente? Los movimientos que ya registró se conservan.", { confirmDelete = false }) {
            vm.guard {
                vm.api.deleteRecurring(r.id)
                vm.close(entry)
                vm.finance.changed(FinancePart.Recurring)
            }
        }
    }
}
