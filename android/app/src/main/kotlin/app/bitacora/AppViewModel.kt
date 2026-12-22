package app.bitacora

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.bitacora.data.Api
import app.bitacora.data.ApiException
import app.bitacora.data.Phase
import app.bitacora.data.Project
import app.bitacora.data.Task
import app.bitacora.data.TaskInput
import app.bitacora.data.Transaction
import app.bitacora.data.User
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Estado de la pantalla de tarea: `task == null` es un alta. */
class TaskEditor(val task: Task?, val phases: List<Phase>, val projectId: Int)

/** Pestañas del inicio. */
enum class HomeSection { Dashboard, Pending, Projects, Finance }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val api = Api(app)
    val finance = FinanceState(api)
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var user by mutableStateOf<User?>(null)
    var users by mutableStateOf<List<User>>(emptyList())
    var projects by mutableStateOf<List<Project>>(emptyList())

    /** `false` hasta saber si la sesión guardada sigue vigente. */
    var ready by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    private var inFlight = 0

    private var nextKey = 1

    /** Pila de navegación; la primera entrada es siempre el inicio. */
    var stack by mutableStateOf(listOf(Entry(0, Screen.Home)))
        private set

    var phases by mutableStateOf<List<Phase>>(emptyList())
    var tasks by mutableStateOf<List<Task>>(emptyList())
    var includeChildren by mutableStateOf(false)

    /** El proyecto abierto más arriba en la pila (puede haber pantallas encima, como el formulario de tarea). */
    val currentProjectId get() = stack.asReversed().firstNotNullOfOrNull { (it.screen as? Screen.Project)?.id }

    /** Tareas de todos los proyectos que no están en una fase cerrada (pantalla «Pendientes»). */
    var pending by mutableStateOf<List<Task>>(emptyList())

    // Pestañas y filtros viven aquí para sobrevivir al cambio de pantalla.
    var homeSection by mutableStateOf(HomeSection.Dashboard)

    /** 0 = Tablero, 1 = Tabla, 2 = Finanzas. */
    var projectTab by mutableStateOf(0)
    var pendingSearch by mutableStateOf("")
    var pendingProjectFilter by mutableStateOf<Int?>(null)
    var pendingPhaseFilter by mutableStateOf<String?>(null)

    /** Id del responsable; 0 = sin asignar. */
    var pendingAssigneeFilter by mutableStateOf<Int?>(null)
    var collapsedProjects by mutableStateOf(setOf<Int>())
    var onlyOpenTasks by mutableStateOf(false)

    /** Última cuenta usada al registrar un movimiento. */
    var lastAccountId: Int
        get() = prefs.getInt("finance_account", 0)
        set(value) = prefs.edit().putInt("finance_account", value).apply()

    // Descarta respuestas de una carga anterior si el usuario ya abrió otro proyecto.
    private var loadSeq = 0

    init {
        // El aviso llega desde el hilo de red.
        api.onUnauthorized = { viewModelScope.launch { resetSession() } }
        viewModelScope.launch {
            if (api.serverUrl.isNotEmpty()) {
                try {
                    user = api.me()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // sin sesión o servidor inalcanzable: se muestra el login
                }
                if (user != null) guard { loadInitial() }
            }
            ready = true
        }
    }

    private fun resetSession() {
        user = null
        stack = listOf(Entry(nextKey++, Screen.Home))
        homeSection = HomeSection.Dashboard
        projectTab = 0
        pendingSearch = ""
        pendingProjectFilter = null
        pendingPhaseFilter = null
        pendingAssigneeFilter = null
        collapsedProjects = emptySet()
        onlyOpenTasks = false
        includeChildren = false
        projects = emptyList()
        phases = emptyList()
        tasks = emptyList()
        pending = emptyList()
        finance.clear()
    }

    /** Ejecuta una acción de red mostrando su fallo en `error` en lugar de dejar la excepción sin atender. */
    fun guard(block: suspend () -> Unit) {
        viewModelScope.launch {
            inFlight++
            loading = true
            try {
                block()
            } catch (e: ApiException) {
                error = e.message
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Cualquier otro fallo (respuesta inesperada, etc.) se muestra en lugar de cerrar la app.
                error = e.message ?: "Error inesperado"
            } finally {
                loading = --inFlight > 0
            }
        }
    }

    private suspend fun loadInitial() {
        projects = api.projects()
        users = api.users()
        pending = api.pendingTasks()
        finance.load()
    }

    fun login(server: String, username: String, password: String) = guard {
        // El servidor solo se recuerda si el acceso funciona; así un error de escritura no queda como valor por defecto.
        val previous = api.serverUrl
        api.serverUrl = server
        api.clearSession()
        try {
            user = api.login(username, password)
        } catch (e: ApiException) {
            api.serverUrl = previous
            throw e
        }
        loadInitial()
    }

    fun logout() = viewModelScope.launch {
        api.logout()
        resetSession()
    }

    fun refreshHome() = guard {
        projects = api.projects()
        users = api.users()
        pending = api.pendingTasks()
        finance.load()
    }

    // Navegación

    fun open(screen: Screen) = navigate(stack + Entry(nextKey++, screen))

    /** Vuelve a la pantalla anterior. */
    fun back() {
        if (stack.size > 1) navigate(stack.dropLast(1))
    }

    /** Cierra esa pantalla si sigue en la pila: al terminar de guardar, el usuario puede haber vuelto ya atrás. */
    fun close(entry: Entry) = navigate(stack.filter { it !== entry })

    /** Tras borrar una cuenta, fuera de la pila todo lo que la mostraba. */
    fun closeAccount(id: Int) = navigate(
        stack.filterNot { e ->
            val s = e.screen
            (s is Screen.AccountDetail && s.id == id) || (s is Screen.AccountForm && s.id == id)
        },
    )

    private fun navigate(next: List<Entry>) {
        val before = currentProjectId
        stack = next
        if (currentProjectId != before) {
            includeChildren = false
            phases = emptyList()
            tasks = emptyList()
            reload()
        }
    }

    fun openProject(id: Int) = open(Screen.Project(id))

    fun editPending(task: Task) = guard { open(Screen.TaskForm(TaskEditor(task, api.phases(task.projectId), task.projectId))) }

    /** Abre la pantalla de tarea del proyecto abierto; `task == null` crea una nueva. */
    fun openEditor(task: Task?) {
        val id = currentProjectId ?: return
        if (phases.isNotEmpty()) open(Screen.TaskForm(TaskEditor(task, phases, id)))
    }

    /** Formulario de movimiento; como el global de la web, necesita al menos una cuenta activa. */
    fun compose(accountId: Int? = null, projectId: Int? = null, transaction: Transaction? = null) {
        if (transaction == null && finance.activeAccounts.isEmpty()) {
            error = "Crea primero una cuenta en Finanzas"
        } else {
            open(Screen.TransactionForm(transaction, accountId, projectId))
        }
    }

    // Proyectos y tareas

    fun toggleChildren(value: Boolean) {
        includeChildren = value
        reload()
    }

    fun reload() {
        val id = currentProjectId ?: return
        val seq = ++loadSeq
        guard {
            val p = api.phases(id)
            val t = api.tasks(id, includeChildren)
            if (seq == loadSeq && id == currentProjectId) {
                phases = p
                tasks = t
            }
            projects = api.projects()
        }
    }

    fun saveTask(projectId: Int, taskId: Int?, input: TaskInput, onDone: () -> Unit) = guard {
        api.saveTask(projectId, taskId, input)
        refreshAfterChange(projectId)
        onDone()
    }

    fun moveTask(task: Task, phaseId: Int) = guard {
        // Al final de la fase destino: la posición es el número de tareas que ya tiene.
        api.moveTask(task.id, phaseId, tasks.count { it.phaseId == phaseId })
        refreshAfterChange(task.projectId)
    }

    fun deleteTask(task: Task, onDone: () -> Unit) = guard {
        api.deleteTask(task.id)
        refreshAfterChange(task.projectId)
        onDone()
    }

    /** Tras un cambio se recargan el proyecto abierto (si es ese), la lista de pendientes y el progreso. */
    private suspend fun refreshAfterChange(projectId: Int) {
        if (projectId == currentProjectId) {
            val p = api.phases(projectId)
            val t = api.tasks(projectId, includeChildren)
            if (projectId == currentProjectId) {
                phases = p
                tasks = t
            }
        }
        pending = api.pendingTasks()
        projects = api.projects()
    }
}
