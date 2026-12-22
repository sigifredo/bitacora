package app.bitacora.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.bitacora.AppViewModel
import app.bitacora.Entry
import app.bitacora.Screen
import app.bitacora.data.PaymentItem
import app.bitacora.data.Task
import app.bitacora.data.relativeDay
import app.bitacora.data.todayIso
import app.bitacora.data.upcomingPayments
import app.bitacora.ui.theme.BitacoraTheme

/** Pagos por registrar y tareas sin cerrar de todos los proyectos, urgentes primero (como «Tareas pendientes» en la web). */
@Composable
fun PendingList(vm: AppViewModel, entry: Entry) {
    var search by vm::pendingSearch
    var projectId by vm::pendingProjectFilter
    var phase by vm::pendingPhaseFilter
    var assignee by vm::pendingAssigneeFilter
    val today = remember { todayIso() }
    val upcoming = rememberLoad(entry, "upcoming", vm.finance.version) { vm.api.upcoming() }
    val payments = upcomingPayments(vm.finance.recurring, upcoming.data?.loans ?: emptyList(), vm.finance.accounts, today)

    val projectNames = remember(vm.pending) { vm.pending.associate { it.projectId to it.projectName } }
    // Las fases son por proyecto: se filtra por nombre, que se repite entre proyectos hermanos.
    val phaseNames = remember(vm.pending) { vm.pending.map { it.phaseName }.distinct().sortedBy { it.lowercase() } }
    val rows = vm.pending.filter {
        (projectId == null || it.projectId == projectId) &&
            (phase == null || it.phaseName == phase) &&
            (assignee == null || (it.assigneeId ?: 0) == assignee) &&
            (search.isBlank() || it.title.contains(search.trim(), ignoreCase = true))
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        if (payments.isNotEmpty()) {
            item { SectionTitle("Pagos por registrar") }
            items(payments, key = { it.key }) { PaymentRow(it, today, Modifier.clickable { openPayment(vm, it) }.padding(horizontal = 16.dp, vertical = 6.dp)) }
            item { HorizontalDivider(Modifier.padding(top = 8.dp)) }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), singleLine = true, shape = MaterialTheme.shapes.small, placeholder = { Text("Buscar tarea…") })
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectField<Int?>(
                        "Proyecto", projectId,
                        listOf<Pair<Int?, String>>(null to "Todos") + projectNames.entries.sortedBy { it.value.lowercase() }.map { it.key to it.value },
                        Modifier,
                    ) { projectId = it }
                    SelectField<String?>("Fase", phase, listOf<Pair<String?, String>>(null to "Todas") + phaseNames.map { it to it }, Modifier) { phase = it }
                    SelectField<Int?>(
                        "Responsable", assignee,
                        listOf<Pair<Int?, String>>(null to "Todos", 0 to "Sin asignar") + vm.users.map { it.id to it.username },
                        Modifier,
                    ) { assignee = it }
                }
                Text("${rows.size} tareas", style = MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider()
        }
        if (rows.isEmpty()) {
            item { MutedText(if (vm.loading) "Cargando…" else "No hay tareas pendientes.", Modifier.padding(16.dp)) }
        }
        items(rows, key = { "t${it.id}" }) { PendingTaskRow(it, today) { vm.editPending(it) } }
    }
}

@Composable
private fun PendingTaskRow(t: Task, today: String, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(t.title, style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(t.phaseColor)
            Text(" ${t.projectName} · ${t.phaseName} · ", style = MaterialTheme.typography.bodySmall)
            PriorityBadge(t.priority)
        }
        val meta = listOfNotNull(t.assigneeName, t.dueDate?.let { "vence $it" })
        if (meta.isNotEmpty()) {
            val overdue = t.isOverdue(today)
            Text(
                meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                color = dueColor(overdue), fontWeight = if (overdue) FontWeight.SemiBold else null,
            )
        }
    }
    HorizontalDivider()
}

/** Una recurrencia se registra en «Recurrentes» y una cuota, en la cuenta del préstamo. */
fun openPayment(vm: AppViewModel, item: PaymentItem) {
    val account = item.accountId
    vm.open(if (account != null) Screen.AccountDetail(account) else Screen.RecurringList)
}

@Composable
fun PaymentRow(item: PaymentItem, today: String, modifier: Modifier = Modifier) {
    val c = BitacoraTheme.colors
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.bodyMedium)
            val late = item.date <= today
            Text(
                relativeDay(item.date, today), style = MaterialTheme.typography.bodySmall,
                color = dueColor(late), fontWeight = if (late) FontWeight.SemiBold else null,
            )
        }
        AmountText(item.amount, color = if (item.income) c.pos else c.text, text = (if (item.income) "" else "−") + app.bitacora.data.formatMoney(item.amount))
    }
}
