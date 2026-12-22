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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.bitacora.AppViewModel
import app.bitacora.Entry
import app.bitacora.data.BudgetItem
import app.bitacora.data.currentMonth
import app.bitacora.data.formatMoney
import app.bitacora.data.formatPlain
import app.bitacora.data.monthLabel
import app.bitacora.data.parseMoney
import app.bitacora.data.shiftMonth
import app.bitacora.ui.BackScaffold
import app.bitacora.ui.Dot
import app.bitacora.ui.ErrorText
import app.bitacora.ui.LabelRow
import app.bitacora.ui.MoneyField
import app.bitacora.ui.MutedText
import app.bitacora.ui.Panel
import app.bitacora.ui.ProgressBar
import app.bitacora.ui.amountColor
import app.bitacora.ui.rememberLoad
import app.bitacora.ui.theme.BitacoraTheme

/** Límite mensual por categoría de gasto (como `BudgetView.vue`); el límite se edita tocando la categoría. */
@Composable
fun BudgetScreen(vm: AppViewModel, entry: Entry) {
    var month by rememberSaveable { mutableStateOf(currentMonth()) }
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    var saved by remember { mutableIntStateOf(0) }
    val load = rememberLoad(entry, "budget", month, vm.finance.version, saved) { vm.api.budgets(month) }
    // Mientras llega el mes nuevo no se muestran las cifras del anterior bajo su nombre.
    val data = load.data?.takeIf { it.month == month }
    val ids = data?.items?.map { it.categoryId }?.toSet() ?: emptySet()
    val rows = data?.items
        ?.filter { it.parentId == null || it.parentId !in ids }
        ?.flatMap { parent -> listOf(parent) + data.items.filter { it.parentId == parent.categoryId } }
        ?: emptyList()

    BackScaffold(
        "Presupuesto", { vm.close(entry) },
        actions = {
            TextButton(
                {
                    vm.guard {
                        vm.api.copyBudgets(shiftMonth(month, -1), month)
                        saved++
                    }
                },
                enabled = !vm.loading,
            ) { Text("Copiar del anterior") }
        },
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ month = shiftMonth(month, -1) }) { Text("‹ Anterior") }
                    Text(monthLabel(month), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    TextButton({ month = shiftMonth(month, 1) }) { Text("Siguiente ›") }
                }
                if (month != currentMonth()) TextButton({ month = currentMonth() }, Modifier.padding(horizontal = 8.dp)) { Text("Ir al mes actual") }
                load.error?.let { ErrorText(it, Modifier.padding(16.dp)) }
            }
            if (data != null) {
                item {
                    Panel(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        LabelRow("Presupuestado", formatMoney(data.budgeted))
                        LabelRow(
                            "Gastado en lo presupuestado", formatMoney(data.spentBudgeted),
                            valueColor = if (data.spentBudgeted > data.budgeted) BitacoraTheme.colors.danger else BitacoraTheme.colors.text,
                        )
                        LabelRow("Ingresos del mes", formatMoney(data.income), valueColor = BitacoraTheme.colors.pos)
                        LabelRow("Gasto total del mes", formatMoney(data.expense))
                    }
                }
                if (rows.isEmpty()) item { MutedText("No hay categorías de gasto. Crea una en «Categorías».", Modifier.padding(16.dp)) }
                items(rows, key = { it.categoryId }) { BudgetRow(it) { editing = it.categoryId } }
                item {
                    MutedText(
                        "Cada categoría se presupuesta por separado: lo gastado en una categoría padre no incluye sus subcategorías. " +
                            "Un reembolso (ingreso en una categoría de gasto) resta de lo gastado.",
                        Modifier.padding(16.dp),
                    )
                }
            } else if (load.error == null) {
                item { MutedText("Cargando…", Modifier.padding(16.dp)) }
            }
        }
    }

    data?.items?.firstOrNull { it.categoryId == editing }?.let { item ->
        LimitDialog(vm, item, { editing = null }) { amount ->
            vm.guard {
                vm.api.setBudget(item.categoryId, month, amount)
                editing = null
                saved++
            }
        }
    }
}

@Composable
private fun BudgetRow(r: BudgetItem, onEdit: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(start = if (r.parentId != null) 32.dp else 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Dot(r.color)
            Text(r.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(
                formatMoney(r.spent) + if (r.budget != null || r.carry != 0L) " de ${formatMoney(r.limit)}" else "",
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            )
        }
        if (r.budget != null || r.carry != 0L) ProgressBar(r.spent, r.limit, "Gastado de ${r.name}")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val carry = if (!r.rollover) "" else if (r.carry != 0L) " · ↻ arrastre ${formatMoney(r.carry)}" else " · ↻ acumula"
            MutedText((if (r.budget == null) "Sin límite" else "Límite ${formatMoney(r.budget)}") + carry, Modifier.weight(1f))
            r.available?.let { Text("Disponible ${formatMoney(it)}", style = MaterialTheme.typography.bodySmall, color = amountColor(it)) }
        }
    }
    HorizontalDivider()
}

/** Vacío quita el límite. */
@Composable
private fun LimitDialog(vm: AppViewModel, item: BudgetItem, onDismiss: () -> Unit, onSave: (Long?) -> Unit) {
    var text by rememberSaveable { mutableStateOf(item.budget?.let(::formatPlain) ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Límite de ${item.name}") },
        text = {
            Column {
                MoneyField("Límite", text) { text = it }
                MutedText("Déjalo vacío para quitar el límite.")
            }
        },
        confirmButton = {
            TextButton(
                {
                    val cents = parseMoney(text)
                    if (text.isNotBlank() && (cents == null || cents < 0)) {
                        vm.error = "El límite no es un importe válido; usa un formato como 500.000 o 1.250,50"
                    } else {
                        onSave(cents)
                    }
                },
                enabled = !vm.loading,
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}
