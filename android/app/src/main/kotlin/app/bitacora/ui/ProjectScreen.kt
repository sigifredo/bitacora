package app.bitacora.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.bitacora.AppViewModel
import app.bitacora.Entry
import app.bitacora.data.Phase
import app.bitacora.data.Project
import app.bitacora.data.ProjectCosts
import app.bitacora.data.Task
import app.bitacora.data.formatMoney
import app.bitacora.data.priorityRank
import app.bitacora.data.todayIso
import app.bitacora.ui.finance.TransactionListUi
import app.bitacora.ui.finance.rememberTransactionList
import app.bitacora.ui.finance.transactionList
import app.bitacora.ui.theme.BitacoraTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectScreen(vm: AppViewModel, entry: Entry, projectId: Int) {
    val project = vm.projects.firstOrNull { it.id == projectId }
    // Lo registrado en finanzas contra el proyecto y sus subproyectos; si falla, simplemente no se muestra.
    val costs = rememberLoad(entry, "costs", projectId, vm.finance.version) { vm.api.projectCosts(projectId) }
    val list = rememberTransactionList(vm, entry, projectId = projectId)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(project?.name ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton({ vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") } },
                actions = { IconButton({ vm.reload() }) { Icon(Icons.Default.Refresh, "Actualizar") } },
            )
        },
        floatingActionButton = {
            if (vm.projectTab == 2) {
                if (vm.finance.activeAccounts.isNotEmpty()) FloatingActionButton({ vm.compose(projectId = projectId) }) { Icon(Icons.Default.Add, "Nuevo movimiento") }
            } else if (vm.phases.isNotEmpty()) {
                FloatingActionButton({ vm.openEditor(null) }) { Icon(Icons.Default.Add, "Nueva tarea") }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            TabRow(selectedTabIndex = vm.projectTab) {
                Tab(vm.projectTab == 0, { vm.projectTab = 0 }, text = { Text("Tablero") })
                Tab(vm.projectTab == 1, { vm.projectTab = 1 }, text = { Text("Tabla") })
                Tab(vm.projectTab == 2, { vm.projectTab = 2 }, text = { Text("Finanzas") })
            }
            if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            // En «Finanzas» la cabecera va dentro de la lista, para que no le quite la pantalla a los movimientos.
            if (vm.projectTab != 2) project?.let { ProjectHeader(vm, it, costs.data) }
            // Las tareas de un subproyecto se editan en el propio subproyecto: cada uno tiene sus fases.
            val open = { t: Task -> if (t.projectId == vm.currentProjectId) vm.openEditor(t) else vm.openProject(t.projectId) }
            when (vm.projectTab) {
                0 -> BoardView(vm, open)
                1 -> TableView(vm, open)
                else -> ProjectFinance(vm, costs, list) { project?.let { ProjectHeader(vm, it, costs.data) } }
            }
        }
    }
}

/** Cabecera del proyecto, como el `page-head` de la web: ruta, estado, descripción, fechas, progreso y subproyectos. */
@Composable
private fun ProjectHeader(vm: AppViewModel, project: Project, costs: ProjectCosts?) {
    val c = BitacoraTheme.colors
    val crumbs = generateSequence(vm.projects.firstOrNull { it.id == project.parentId }) { p -> vm.projects.firstOrNull { it.id == p.parentId } }.toList().reversed()
    val children = vm.projects.filter { it.parentId == project.id }.sortedBy { it.position }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (crumbs.isNotEmpty()) Text(crumbs.joinToString(" / ") { it.name } + " /", style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(project.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            StatusBadge(project.status, Modifier.padding(start = 8.dp))
        }
        project.description?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 3, overflow = TextOverflow.Ellipsis) }
        val info = buildList {
            project.startDate?.let { add("Inicio $it") }
            project.dueDate?.let { add("Límite $it") }
            add("${project.totalDone}/${project.totalTasks} tareas (${project.percent} %)")
            if (children.isNotEmpty()) add("propias ${project.ownDone}/${project.ownTasks}")
        }
        Text(info.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = c.muted)
        if (project.totalTasks > 0) {
            LinearProgressIndicator(
                progress = { project.totalDone.toFloat() / project.totalTasks },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                color = MaterialTheme.colorScheme.primary, trackColor = c.line, drawStopIndicator = {},
            )
        }
        if (costs != null && costs.count > 0) {
            Text(
                "Finanzas: ${costs.count} ${if (costs.count == 1) "movimiento" else "movimientos"}",
                Modifier.clickable { vm.projectTab = 2 }, style = MaterialTheme.typography.bodySmall, color = c.accent,
            )
        }
        if (children.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Subproyectos:", style = MaterialTheme.typography.bodySmall, color = c.muted)
                children.forEach { ch ->
                    Row(
                        Modifier.clip(CircleShape).border(1.dp, c.line, CircleShape).background(c.panel).clickable { vm.openProject(ch.id) }.padding(horizontal = 10.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(ch.name, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        Text(" ${ch.totalDone}/${ch.totalTasks}", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoardView(vm: AppViewModel, onOpen: (Task) -> Unit) {
    val phases = vm.phases
    if (phases.isEmpty()) {
        EmptyState(if (vm.loading) "Cargando…" else "Sin fases.")
        return
    }
    val pager = rememberPagerState { phases.size }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(selectedTabIndex = pager.currentPage.coerceAtMost(phases.lastIndex), edgePadding = 0.dp) {
            phases.forEachIndexed { i, ph ->
                Tab(
                    pager.currentPage == i, { scope.launch { pager.animateScrollToPage(i) } },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).background(parseColor(ph.color), CircleShape))
                            Text("  ${ph.name}${if (ph.isClosed) " ✓" else ""} (${vm.tasks.count { it.phaseId == ph.id }})")
                        }
                    },
                )
            }
        }
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            val phase = phases[page]
            val inPhase = vm.tasks.filter { it.phaseId == phase.id }
            Column(Modifier.fillMaxSize()) {
                // Borde superior de 3 dp con el color de la fase, como la cabecera de columna de la web.
                Box(Modifier.fillMaxWidth().height(3.dp).background(parseColor(phase.color)))
                if (inPhase.isEmpty()) {
                    EmptyState("Sin tareas.")
                } else {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(inPhase, key = { it.id }) { TaskCard(vm, it, phases, onOpen) }
                    }
                }
            }
        }
    }
}

/** Sin arrastrar: el cambio de fase se hace desde el menú de la tarjeta («Mover a»). */
@Composable
private fun TaskCard(vm: AppViewModel, task: Task, phases: List<Phase>, onOpen: (Task) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Card(
        Modifier.fillMaxWidth().clickable { onOpen(task) },
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = BitacoraTheme.colors.panel),
        border = BorderStroke(1.dp, BitacoraTheme.colors.line),
        elevation = CardDefaults.cardElevation(0.dp),
    ) {
        Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(task.title, style = MaterialTheme.typography.titleSmall)
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PriorityBadge(task.priority)
                    if (task.checklist.isNotEmpty()) {
                        Text("☑ ${task.checklist.count { it.done }}/${task.checklist.size}", style = MaterialTheme.typography.bodySmall, color = BitacoraTheme.colors.muted)
                    }
                    task.assigneeUsername?.let { Avatar(it) }
                    task.dueDate?.let {
                        val overdue = task.isOverdue(todayIso())
                        Text(it, style = MaterialTheme.typography.bodySmall, color = dueColor(overdue), fontWeight = if (overdue) FontWeight.SemiBold else null)
                    }
                }
            }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "Mover a") }
                DropdownMenu(menu, { menu = false }) {
                    phases.filter { it.id != task.phaseId }.forEach { ph ->
                        DropdownMenuItem(text = { Text("Mover a ${ph.name}") }, onClick = { menu = false; vm.moveTask(task, ph.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun TableView(vm: AppViewModel, onOpen: (Task) -> Unit) {
    val hasChildren = vm.projects.any { it.parentId == vm.currentProjectId }
    var onlyOpen by vm::onlyOpenTasks
    val rows = vm.tasks
        .filter { !onlyOpen || !it.isClosed }
        .sortedWith(compareBy({ it.isClosed }, { priorityRank(it.priority) }, { it.dueDate ?: "9999" }))
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Solo abiertas", Modifier.weight(1f))
            Switch(onlyOpen, { onlyOpen = it })
        }
        if (hasChildren) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Incluir subproyectos", Modifier.weight(1f))
                Switch(vm.includeChildren, { vm.toggleChildren(it) })
            }
        }
        HorizontalDivider()
        if (rows.isEmpty()) {
            EmptyState("Sin tareas.")
        } else {
            val today = todayIso()
            LazyColumn(Modifier.fillMaxSize()) {
                items(rows, key = { it.id }) { t ->
                    Column(Modifier.fillMaxWidth().clickable { onOpen(t) }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(t.title, style = MaterialTheme.typography.titleSmall)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).background(parseColor(t.phaseColor), CircleShape))
                            Text(" ${t.phaseName} · ", style = MaterialTheme.typography.bodySmall)
                            PriorityBadge(t.priority)
                            val overdue = t.isOverdue(today)
                            t.dueDate?.let {
                                Text(" · ", style = MaterialTheme.typography.bodySmall)
                                Text(it, style = MaterialTheme.typography.bodySmall, color = dueColor(overdue), fontWeight = if (overdue) FontWeight.SemiBold else null)
                            }
                            val meta = listOfNotNull(
                                t.assigneeName,
                                t.projectName.takeIf { t.projectId != vm.currentProjectId },
                            ).joinToString(" · ")
                            if (meta.isNotEmpty()) Text(" · $meta", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

/** Pestaña «Finanzas»: lo que el usuario registró en este proyecto y sus subproyectos. */
@Composable
private fun ProjectFinance(vm: AppViewModel, costs: Loaded<ProjectCosts>, list: TransactionListUi, header: @Composable () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
        item { header() }
        if (vm.finance.activeAccounts.isEmpty()) {
            item { MutedText(vm.finance.error ?: "Aún no tienes cuentas: crea una en Finanzas para registrar lo que cuesta este proyecto.", Modifier.padding(16.dp)) }
        } else {
            item {
                Panel(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    costs.error?.let { ErrorText(it) }
                    val data = costs.data
                    val net = (data?.income ?: 0) - (data?.expense ?: 0)
                    LabelRow("Gastos", formatMoney(data?.expense ?: 0))
                    LabelRow("Ingresos", formatMoney(data?.income ?: 0), valueColor = if ((data?.income ?: 0) > 0) BitacoraTheme.colors.pos else Color.Unspecified)
                    LabelRow("Neto", formatMoney(net), valueColor = amountColor(net))
                    LabelRow("Movimientos", "${data?.count ?: 0}")
                    MutedText("Solo ves lo que tú registraste: las finanzas de cada persona son privadas, aunque el proyecto sea compartido. Las transferencias no cuentan.")
                }
            }
            transactionList(vm, list, showAccount = true)
        }
    }
}
