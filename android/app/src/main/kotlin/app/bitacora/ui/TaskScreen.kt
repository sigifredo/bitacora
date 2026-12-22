package app.bitacora.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.bitacora.AppViewModel
import app.bitacora.Entry
import app.bitacora.TaskEditor
import app.bitacora.data.ChecklistItem
import app.bitacora.data.PRIORITIES
import app.bitacora.data.TaskInput

/** Alta (`task == null`) o edición de una tarea del proyecto abierto, a pantalla completa. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskScreen(vm: AppViewModel, entry: Entry, editor: TaskEditor) {
    val task = editor.task
    val phases = editor.phases
    val onClose = { vm.close(entry) }
    var title by rememberSaveable { mutableStateOf(task?.title ?: "") }
    var description by rememberSaveable { mutableStateOf(task?.description ?: "") }
    var priority by rememberSaveable { mutableStateOf(task?.priority ?: "normal") }
    var phaseId by rememberSaveable { mutableStateOf(task?.phaseId ?: phases.first().id) }
    var assigneeId by rememberSaveable { mutableStateOf(if (task == null) vm.user?.id else task.assigneeId) }
    var dueDate by rememberSaveable { mutableStateOf(task?.dueDate ?: "") }
    val checklist = rememberSaveable(saver = ChecklistSaver) { mutableStateListOf<ChecklistItem>().apply { addAll(task?.checklist ?: emptyList()) } }
    var newItem by rememberSaveable { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (task == null) "Nueva tarea" else "Editar tarea") },
                navigationIcon = { IconButton(onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") } },
                actions = {
                    TextButton(
                        enabled = title.isNotBlank() && !vm.loading,
                        onClick = {
                            // Un elemento escrito y no añadido todavía también se guarda.
                            val items = checklist.toList() + listOfNotNull(newItem.trim().takeIf { it.isNotEmpty() }?.let { ChecklistItem(it, false) })
                            vm.saveTask(editor.projectId, task?.id, TaskInput(title.trim(), description, priority, phaseId, assigneeId, dueDate, items), onClose)
                        },
                    ) { Text("Guardar") }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small, label = { Text("Título") })
            OutlinedTextField(description, { description = it }, Modifier.fillMaxWidth(), label = { Text("Descripción") }, minLines = 3)
            SelectField("Fase", phaseId, phases.map { it.id to it.name }) { phaseId = it }
            SelectField("Prioridad", priority, PRIORITIES) { priority = it }
            SelectField<Int?>("Responsable", assigneeId, listOf<Pair<Int?, String>>(null to "Sin asignar") + vm.users.map { it.id to it.name }) { assigneeId = it }
            DateField("Vence", dueDate, clearable = true) { dueDate = it }
            Text("Checklist", style = MaterialTheme.typography.labelLarge)
            checklist.forEachIndexed { i, item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(item.done, { checklist[i] = item.copy(done = it) })
                    Text(item.text, Modifier.weight(1f))
                    IconButton({ checklist.removeAt(i) }) { Icon(Icons.Default.Close, "Quitar elemento") }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(newItem, { newItem = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Nuevo elemento") })
                TextButton({
                    if (newItem.isNotBlank()) checklist.add(ChecklistItem(newItem.trim(), false))
                    newItem = ""
                }) { Text("Añadir") }
            }
            if (task != null) {
                TextButton({ confirmDelete = true }) { Text("Eliminar tarea", color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    if (confirmDelete && task != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Eliminar tarea") },
            text = { Text("¿Eliminar «${task.title}»? No se puede deshacer.") },
            confirmButton = {
                Button(
                    { confirmDelete = false; vm.deleteTask(task, onClose) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                ) { Text("Eliminar") }
            },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("Cancelar") } },
        )
    }
}

/** Guarda el checklist a medio editar al rotar: cada elemento como «marca + texto». */
private val ChecklistSaver = listSaver<SnapshotStateList<ChecklistItem>, String>(
    save = { list -> list.map { (if (it.done) "1" else "0") + it.text } },
    restore = { saved -> mutableStateListOf<ChecklistItem>().apply { addAll(saved.map { ChecklistItem(it.drop(1), it.startsWith("1")) }) } },
)
