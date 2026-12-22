package app.bitacora.ui.finance

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.bitacora.AppViewModel
import app.bitacora.Entry
import app.bitacora.FinancePart
import app.bitacora.Screen
import app.bitacora.data.TX_TYPES
import app.bitacora.data.formatPlain
import app.bitacora.data.parseMoney
import app.bitacora.data.todayIso
import app.bitacora.ui.ChoiceChips
import app.bitacora.ui.ConfirmDialog
import app.bitacora.ui.DateField
import app.bitacora.ui.FormScaffold
import app.bitacora.ui.MoneyField
import app.bitacora.ui.SelectField
import app.bitacora.ui.TextInput
import org.json.JSONObject
import kotlin.math.abs

/** Alta o edición de un gasto, ingreso o transferencia (como `TransactionModal.vue`). */
@Composable
fun TransactionFormScreen(vm: AppViewModel, entry: Entry, screen: Screen.TransactionForm) {
    val t = screen.transaction
    // En una transferencia se puede abrir la pata de entrada: el formulario siempre muestra origen y destino.
    val incoming = t != null && t.type == "transfer" && t.amount > 0
    val suggested = remember {
        screen.accountId
            ?: vm.lastAccountId.takeIf { vm.finance.account(it)?.isArchived == false }
            ?: vm.finance.activeAccounts.firstOrNull()?.id
    }
    var type by rememberSaveable { mutableStateOf(t?.type ?: "expense") }
    var accountId by rememberSaveable { mutableStateOf(if (t == null) suggested else if (incoming) t.peerAccountId else t.accountId) }
    var toAccountId by rememberSaveable { mutableStateOf(if (t?.type != "transfer") null else if (incoming) t.accountId else t.peerAccountId) }
    var amount by rememberSaveable { mutableStateOf(t?.let { formatPlain(abs(it.amount)) } ?: "") }
    var date by rememberSaveable { mutableStateOf(t?.date ?: todayIso()) }
    var categoryId by rememberSaveable { mutableStateOf(t?.categoryId) }
    var goalId by rememberSaveable { mutableStateOf(t?.goalId) }
    var payee by rememberSaveable { mutableStateOf(t?.payee ?: "") }
    var note by rememberSaveable { mutableStateOf(t?.note ?: "") }
    var projectId by rememberSaveable { mutableStateOf(if (t == null) screen.projectId else t.projectId) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    val transfer = type == "transfer"
    val categories = categoryOptions(vm.finance.categories, if (type == "income") "income" else "expense", t?.categoryId)
    // Las metas con cuenta se miden por el valor de la cuenta; solo las demás cuentan los movimientos marcados.
    val goals = vm.finance.goals.filter { it.accountId == null || it.id == t?.goalId }

    fun save(again: Boolean) {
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
            .put("type", type).put("account_id", accountId).put("amount", cents).put("date", date)
            .put("note", note.trim().ifEmpty { null } ?: JSONObject.NULL)
            .put("project_id", projectId ?: JSONObject.NULL)
        if (transfer) {
            body.put("to_account_id", toAccountId)
        } else {
            // Una categoría del otro tipo (al pasar de gasto a ingreso) no se envía.
            body.put("category_id", categoryId?.takeIf { id -> categories.any { it.first == id } } ?: JSONObject.NULL)
            body.put("payee", payee.trim().ifEmpty { null } ?: JSONObject.NULL)
            body.put("goal_id", goalId ?: JSONObject.NULL)
        }
        val account = accountId ?: return
        vm.guard {
            vm.api.saveTransaction(t?.id, body)
            vm.lastAccountId = account
            if (again) {
                // Se conservan la cuenta, la fecha y la categoría.
                amount = ""
                payee = ""
                note = ""
            } else {
                // Se cierra antes de recargar: si la recarga falla, no queda el formulario invitando a guardar dos veces.
                vm.close(entry)
            }
            vm.finance.changed(FinancePart.Accounts, FinancePart.Goals)
        }
    }

    FormScaffold(if (t == null) "Nuevo movimiento" else "Editar movimiento", { vm.close(entry) }, { save(false) }, !vm.loading) {
        // Una transferencia no se convierte en gasto o ingreso (ni al revés): el servidor lo rechaza.
        ChoiceChips(TX_TYPES, type, disabled = { t != null && (it == "transfer") != (t.type == "transfer") }) { type = it }
        SelectField(if (transfer) "Desde la cuenta" else "Cuenta", accountId, accountOptions(vm.finance, accountId)) { accountId = it }
        if (transfer) {
            SelectField("Hacia la cuenta", toAccountId, accountOptions(vm.finance, toAccountId).filter { it.first != accountId }) { toAccountId = it }
        } else {
            SelectField("Categoría", categoryId?.takeIf { id -> categories.any { it.first == id } }, categories) { categoryId = it }
        }
        MoneyField("Importe", amount) { amount = it }
        DateField("Fecha", date) { date = it }
        if (!transfer && goals.isNotEmpty()) {
            SelectField("Meta de ahorro", goalId, listOf<Pair<Int?, String>>(null to "(ninguna)") + goals.map { it.id to it.name }) { goalId = it }
        }
        if (!transfer) TextInput("Concepto", payee) { payee = it }
        TextInput("Nota", note, max = 500) { note = it }
        SelectField("Proyecto", projectId, projectOptions(vm.projects)) { projectId = it }
        if (t == null) {
            OutlinedButton({ save(true) }, enabled = !vm.loading) { Text("Guardar y añadir otro") }
        } else {
            TextButton({ confirmDelete = true }) { Text("Eliminar movimiento", color = MaterialTheme.colorScheme.error) }
        }
    }

    if (confirmDelete && t != null) {
        val peer = if (t.type == "transfer") " También se elimina la otra pata de la transferencia." else ""
        ConfirmDialog("Eliminar movimiento", "¿Eliminar este movimiento?$peer", { confirmDelete = false }) {
            vm.guard {
                vm.api.deleteTransaction(t.id)
                vm.close(entry)
                vm.finance.changed(FinancePart.Accounts, FinancePart.Goals)
            }
        }
    }
}
