package app.bitacora.ui.finance

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import app.bitacora.AppViewModel
import app.bitacora.Entry
import app.bitacora.data.ACCOUNT_TYPES
import app.bitacora.data.formatPlain
import app.bitacora.data.parseMoney
import app.bitacora.data.todayIso
import app.bitacora.ui.ColorField
import app.bitacora.ui.ConfirmDialog
import app.bitacora.ui.DateField
import app.bitacora.ui.FormScaffold
import app.bitacora.ui.MoneyField
import app.bitacora.ui.SelectField
import app.bitacora.ui.SwitchRow
import app.bitacora.ui.TextInput
import org.json.JSONObject

/** Alta o edición de una cuenta; los campos cambian con el tipo (como `AccountForm.vue`). */
@Composable
fun AccountFormScreen(vm: AppViewModel, entry: Entry, id: Int?) {
    val a = vm.finance.account(id)
    var name by rememberSaveable { mutableStateOf(a?.name ?: "") }
    var type by rememberSaveable { mutableStateOf(a?.type ?: "checking") }
    var institution by rememberSaveable { mutableStateOf(a?.institution ?: "") }
    var openingBalance by rememberSaveable { mutableStateOf(formatPlain(a?.openingBalance ?: 0)) }
    var openingDate by rememberSaveable { mutableStateOf(a?.openingDate ?: todayIso()) }
    var color by rememberSaveable { mutableStateOf(a?.color ?: "#64748b") }
    var archived by rememberSaveable { mutableStateOf(a?.isArchived ?: false) }
    var creditLimit by rememberSaveable { mutableStateOf(a?.creditLimit?.let(::formatPlain) ?: "") }
    var statementDay by rememberSaveable { mutableStateOf(a?.statementDay?.toString() ?: "") }
    var paymentDay by rememberSaveable { mutableStateOf(a?.paymentDay?.toString() ?: "") }
    var principal by rememberSaveable { mutableStateOf(a?.principal?.let(::formatPlain) ?: "") }
    var rate by rememberSaveable { mutableStateOf(a?.rateEa?.toString()?.removeSuffix(".0")?.replace('.', ',') ?: "") }
    var term by rememberSaveable { mutableStateOf(a?.termMonths?.toString() ?: "") }
    var startDate by rememberSaveable { mutableStateOf(a?.startDate ?: "") }
    var maturityDate by rememberSaveable { mutableStateOf(a?.maturityDate ?: "") }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val debtLike = type == "credit_card" || type == "loan"

    fun save() {
        val opening = parseMoney(openingBalance)
        if (name.isBlank()) {
            vm.error = "Indica el nombre de la cuenta"
            return
        }
        if (opening == null) {
            vm.error = "El saldo inicial no es un importe válido; usa un formato como 1.250.000 o 1.250,50"
            return
        }
        // Vacío es «sin dato»; algo escrito que no se entiende se avisa en lugar de borrarlo en silencio.
        fun <T : Any> optional(text: String, what: String, parse: (String) -> T?): Any? =
            if (text.isBlank()) JSONObject.NULL else parse(text.trim()).also { if (it == null) vm.error = "$what no es válido" }
        val limit = optional(creditLimit, "El cupo", ::parseMoney) ?: return
        val cut = optional(statementDay, "El día de corte", String::toIntOrNull) ?: return
        val pay = optional(paymentDay, "El día de pago", String::toIntOrNull) ?: return
        val amount = optional(principal, "El monto desembolsado", ::parseMoney) ?: return
        val rateValue = optional(rate, "La tasa") { it.replace(',', '.').toDoubleOrNull() } ?: return
        val months = optional(term, "El plazo", String::toIntOrNull) ?: return
        val body = JSONObject()
            .put("name", name.trim()).put("type", type).put("institution", institution.trim().ifEmpty { null } ?: JSONObject.NULL)
            .put("opening_balance", opening).put("opening_date", openingDate).put("color", color).put("is_archived", archived)
            .put("credit_limit", limit).put("statement_day", cut).put("payment_day", pay)
            .put("principal", amount).put("rate_ea", rateValue).put("term_months", months)
            .put("start_date", startDate.ifEmpty { null } ?: JSONObject.NULL)
            .put("maturity_date", maturityDate.ifEmpty { null } ?: JSONObject.NULL)
        vm.guard {
            vm.api.saveAccount(a?.id, body)
            vm.close(entry)
            vm.finance.changed()
        }
    }

    FormScaffold(if (id == null) "Nueva cuenta" else "Editar cuenta", { vm.close(entry) }, ::save, !vm.loading && (id == null || a != null)) {
        TextInput("Nombre", name, max = 120) { name = it }
        SelectField("Tipo", type, ACCOUNT_TYPES) { type = it }
        TextInput("Entidad", institution, max = 120) { institution = it }
        MoneyField(if (debtLike) "Deuda inicial (en negativo)" else "Saldo inicial", openingBalance, signed = true) { openingBalance = it }
        DateField("Fecha del saldo inicial", openingDate) { openingDate = it }
        if (type == "credit_card") {
            MoneyField("Cupo", creditLimit) { creditLimit = it }
            TextInput("Día de corte", statementDay, max = 2, keyboard = KeyboardType.Number) { statementDay = it }
            TextInput("Día de pago", paymentDay, max = 2, keyboard = KeyboardType.Number) { paymentDay = it }
        }
        if (type == "loan") {
            MoneyField("Monto desembolsado", principal) { principal = it }
            TextInput("Tasa efectiva anual (%)", rate, max = 8, keyboard = KeyboardType.Decimal) { rate = it }
            TextInput("Plazo (meses)", term, max = 4, keyboard = KeyboardType.Number) { term = it }
            DateField("Fecha de inicio", startDate, clearable = true) { startDate = it }
        }
        if (type == "investment") {
            TextInput("Tasa efectiva anual (%)", rate, max = 8, keyboard = KeyboardType.Decimal) { rate = it }
            DateField("Vencimiento", maturityDate, clearable = true) { maturityDate = it }
        }
        ColorField(color) { color = it }
        if (a != null) {
            SwitchRow("Archivada (se oculta del patrimonio)", archived) { archived = it }
            TextButton({ confirmDelete = true }) { Text("Eliminar cuenta", color = MaterialTheme.colorScheme.error) }
        }
    }

    if (confirmDelete && a != null) {
        ConfirmDialog("Eliminar cuenta", "¿Eliminar la cuenta «${a.name}» y todos sus movimientos? Esta acción no se puede deshacer.", { confirmDelete = false }) {
            vm.guard {
                vm.api.deleteAccount(a.id)
                vm.closeAccount(a.id)
                vm.finance.changed()
            }
        }
    }
}
