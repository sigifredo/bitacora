package app.bitacora.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.bitacora.AppViewModel
import app.bitacora.BuildConfig
import app.bitacora.Entry
import app.bitacora.HomeSection
import app.bitacora.data.ApiException
import app.bitacora.data.Project
import app.bitacora.ui.finance.FinanceContent
import app.bitacora.ui.theme.BitacoraTheme

/** Inicio: tablero, «Pendientes», árbol de proyectos y finanzas, con «Acerca de» en el menú. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: AppViewModel, entry: Entry) {
    var menu by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    val section = vm.homeSection
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (section) {
                            HomeSection.Dashboard -> "Inicio"
                            HomeSection.Pending -> "Tareas pendientes"
                            HomeSection.Projects -> "Proyectos"
                            HomeSection.Finance -> "Finanzas"
                        },
                    )
                },
                actions = {
                    IconButton({ vm.refreshHome() }) { Icon(Icons.Default.Refresh, "Actualizar") }
                    IconButton({ vm.logout() }) { Icon(Icons.AutoMirrored.Filled.Logout, "Cerrar sesión") }
                    Box {
                        IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "Más opciones") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("Acerca de...") }, onClick = { menu = false; about = true })
                        }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                val items = listOf(
                    Triple(HomeSection.Dashboard, "Inicio", Icons.Default.Home),
                    Triple(HomeSection.Pending, "Pendientes", Icons.Default.Checklist),
                    Triple(HomeSection.Projects, "Proyectos", Icons.Default.Folder),
                    Triple(HomeSection.Finance, "Finanzas", Icons.Default.AccountBalanceWallet),
                )
                items.forEach { (target, label, icon) ->
                    NavigationBarItem(
                        section == target, { vm.homeSection = target },
                        {
                            val due = if (target == HomeSection.Finance) vm.finance.dueRecurring.size else 0
                            if (due > 0) BadgedBox({ Badge { Text("$due") } }) { Icon(icon, null) } else Icon(icon, null)
                        },
                        label = { Text(label, maxLines = 1) },
                    )
                }
            }
        },
        floatingActionButton = {
            val canCompose = vm.finance.activeAccounts.isNotEmpty()
            if (canCompose && (section == HomeSection.Dashboard || section == HomeSection.Finance)) {
                FloatingActionButton({ vm.compose() }) { Icon(Icons.Default.Add, "Nuevo movimiento") }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (section) {
                HomeSection.Dashboard -> DashboardContent(vm, entry)
                HomeSection.Pending -> PendingList(vm, entry)
                HomeSection.Projects -> ProjectTree(vm)
                HomeSection.Finance -> FinanceContent(vm)
            }
        }
    }
    if (about) AboutDialog(vm) { about = false }
}

/** Muestra la versión de la app y la del backend (consultada al abrir el diálogo). */
@Composable
private fun AboutDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    var backend by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        try {
            backend = vm.api.version()
        } catch (_: ApiException) {
            failed = true
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text("Cerrar") } },
        title = { Text("Acerca de Bitácora") },
        text = {
            Column {
                Text("Versión: v${BuildConfig.VERSION_NAME}")
                Text("Backend: " + (backend?.let { "v$it" } ?: if (failed) "no disponible" else "consultando…"))
            }
        },
    )
}

/** Proyectos como árbol plano con sangría; los subproyectos de uno colapsado se ocultan. */
@Composable
private fun ProjectTree(vm: AppViewModel) {
    var collapsed by vm::collapsedProjects
    val children = remember(vm.projects) { vm.projects.groupBy { it.parentId }.mapValues { e -> e.value.sortedBy { it.position } } }
    val rows = buildList<Pair<Project, Int>> {
        fun walk(parent: Int?, depth: Int) {
            children[parent]?.forEach {
                add(it to depth)
                if (it.id !in collapsed) walk(it.id, depth + 1)
            }
        }
        walk(null, 0)
    }
    if (rows.isEmpty()) {
        EmptyState(if (vm.loading) "Cargando…" else "Aún no hay proyectos.")
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(rows, key = { it.first.id }) { (p, depth) ->
            val hasChildren = children.containsKey(p.id)
            Row(
                Modifier.fillMaxWidth().clickable { vm.openProject(p.id) }.padding(start = (16 + depth * 20).dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        StatusBadge(p.status, Modifier.padding(start = 8.dp))
                    }
                    Text("${p.totalDone}/${p.totalTasks} tareas · ${p.percent} %", style = MaterialTheme.typography.bodySmall, color = BitacoraTheme.colors.muted)
                    if (p.totalTasks > 0) {
                        LinearProgressIndicator(
                            progress = { p.totalDone.toFloat() / p.totalTasks },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(6.dp).clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = BitacoraTheme.colors.line,
                            drawStopIndicator = {},
                        )
                    }
                }
                if (hasChildren) {
                    TextButton({ collapsed = if (p.id in collapsed) collapsed - p.id else collapsed + p.id }) {
                        Text(if (p.id in collapsed) "▸" else "▾")
                    }
                }
            }
            HorizontalDivider()
        }
    }
}
