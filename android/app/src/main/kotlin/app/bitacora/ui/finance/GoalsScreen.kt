package app.bitacora.ui.finance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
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
import app.bitacora.data.Goal
import app.bitacora.data.formatMoney
import app.bitacora.data.formatPlain
import app.bitacora.data.parseMoney
import app.bitacora.data.todayIso
import app.bitacora.ui.BackScaffold
import app.bitacora.ui.ColorField
import app.bitacora.ui.ConfirmDialog
import app.bitacora.ui.DateField
import app.bitacora.ui.Dot
import app.bitacora.ui.FormScaffold
import app.bitacora.ui.MoneyField
import app.bitacora.ui.MutedText
import app.bitacora.ui.Panel
import app.bitacora.ui.ProgressBar
import app.bitacora.ui.SelectField
import app.bitacora.ui.TextInput
import app.bitacora.ui.theme.BitacoraTheme
import org.json.JSONObject

private fun paceText(g: Goal): String = when {
    g.remaining == 0L -> "Meta cumplida"
    g.targetDate == null -> "Faltan ${formatMoney(g.remaining)}"
    g.targetDate < todayIso() -> "Venció el ${g.targetDate}; faltan ${formatMoney(g.remaining)}"
    else -> {
        val months = if (g.monthsLeft == 1) "mes" else "meses"
        "Faltan ${formatMoney(g.remaining)}: ${formatMoney(g.monthlyNeeded ?: 0)} al mes durante ${g.monthsLeft} $months (hasta el ${g.targetDate})"
    }
}

@Composable
fun GoalsScreen(vm: AppViewModel) {
    BackScaffold(
        "Metas", { vm.back() },
        floatingActionButton = { FloatingActionButton({ vm.open(Screen.GoalForm(null)) }) { Icon(Icons.Default.Add, "Nueva meta") } },
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 88.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (vm.finance.goals.isEmpty()) {
                item {
                    MutedText(
                        "Una meta es algo para lo que estás ahorrando: un fondo de emergencia, un viaje, un equipo. Respáldala con una cuenta de ahorros " +
                            "(su valor es lo ahorrado) o marca con ella los gastos que le aportes, y enlázala a un proyecto si lo hay.",
                    )
                }
            }
            items(vm.finance.goals, key = { it.id }) { g ->
                Panel(Modifier.clickable { vm.open(Screen.GoalForm(g.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Dot(g.color)
                        Text(g.name, style = MaterialTheme.typography.titleMedium)
                    }
                    Text("${formatMoney(g.saved)} de ${formatMoney(g.target)} · ${g.percent} %", style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
                    ProgressBar(g.saved, g.target, "Avance de ${g.name}")
                    val late = g.remaining > 0 && g.targetDate != null && g.targetDate < todayIso()
                    Text(paceText(g), style = MaterialTheme.typography.bodySmall, color = if (late) BitacoraTheme.colors.danger else BitacoraTheme.colors.muted)
                    MutedText(g.accountName ?: "Aportes con movimientos marcados")
                    Row {
                        g.accountId?.let { account -> TextButton({ vm.open(Screen.AccountDetail(account)) }) { Text("Ver cuenta") } }
                        g.projectId?.let { project -> TextButton({ vm.openProject(project) }) { Text(g.projectName ?: "Ver proyecto") } }
                    }
                }
            }
        }
    }
}

@Composable
fun GoalFormScreen(vm: AppViewModel, entry: Entry, id: Int?) {
    val g = vm.finance.goals.firstOrNull { it.id == id }
    var name by rememberSaveable { mutableStateOf(g?.name ?: "") }
    var target by rememberSaveable { mutableStateOf(g?.let { formatPlain(it.target) } ?: "") }
    var targetDate by rememberSaveable { mutableStateOf(g?.targetDate ?: "") }
    var accountId by rememberSaveable { mutableStateOf(g?.accountId) }
    var projectId by rememberSaveable { mutableStateOf(g?.projectId) }
    var color by rememberSaveable { mutableStateOf(g?.color ?: "#3f78a8") }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val accounts = accountOptions(vm.finance, g?.accountId) { it.type != "credit_card" && it.type != "loan" }

    fun save() {
        val cents = parseMoney(target)
        if (name.isBlank()) {
            vm.error = "Indica el nombre de la meta"
            return
        }
        if (cents == null || cents <= 0) {
            vm.error = "Indica un monto objetivo mayor que cero, por ejemplo 5.000.000"
            return
        }
        val body = JSONObject()
            .put("name", name.trim()).put("target_amount", cents).put("target_date", targetDate.ifEmpty { null } ?: JSONObject.NULL)
            .put("account_id", accountId ?: JSONObject.NULL).put("project_id", projectId ?: JSONObject.NULL).put("color", color)
        vm.guard {
            vm.api.saveGoal(g?.id, body)
            vm.close(entry)
            vm.finance.changed(FinancePart.Goals)
        }
    }

    FormScaffold(if (id == null) "Nueva meta" else "Editar meta", { vm.close(entry) }, ::save, !vm.loading && (id == null || g != null)) {
        TextInput("Nombre", name, max = 120) { name = it }
        MoneyField("Monto objetivo", target) { target = it }
        DateField("Fecha objetivo", targetDate, clearable = true) { targetDate = it }
        SelectField("Cuenta que la respalda", accountId, listOf<Pair<Int?, String>>(null to "(ninguna)") + accounts) { accountId = it }
        MutedText("Con una cuenta, lo ahorrado es lo que vale esa cuenta. Sin cuenta, lo ahorrado es la suma de los movimientos de gasto que marques con esta meta al registrarlos.")
        SelectField("Proyecto", projectId, projectOptions(vm.projects)) { projectId = it }
        ColorField(color) { color = it }
        if (g != null) TextButton({ confirmDelete = true }) { Text("Eliminar meta", color = MaterialTheme.colorScheme.error) }
    }

    if (confirmDelete && g != null) {
        ConfirmDialog("Eliminar meta", "¿Eliminar la meta «${g.name}»? Los movimientos marcados con ella se conservan.", { confirmDelete = false }) {
            vm.guard {
                vm.api.deleteGoal(g.id)
                vm.close(entry)
                vm.finance.changed(FinancePart.Goals)
            }
        }
    }
}
