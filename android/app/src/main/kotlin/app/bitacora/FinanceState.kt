package app.bitacora

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.bitacora.data.Account
import app.bitacora.data.Api
import app.bitacora.data.ApiException
import app.bitacora.data.Category
import app.bitacora.data.Goal
import app.bitacora.data.Recurring
import app.bitacora.data.todayIso
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

enum class FinancePart { Accounts, Categories, Recurring, Goals }

/** Cuentas, categorías, recurrentes y metas del usuario; equivale al objeto `finance` de `store.js`. */
class FinanceState(private val api: Api) {
    var accounts by mutableStateOf<List<Account>>(emptyList())
        private set
    var categories by mutableStateOf<List<Category>>(emptyList())
        private set
    var recurring by mutableStateOf<List<Recurring>>(emptyList())
        private set
    var goals by mutableStateOf<List<Goal>>(emptyList())
        private set

    /** Sube con cada cambio para que las pantallas abiertas vuelvan a pedir lo suyo. */
    var version by mutableIntStateOf(0)
        private set
    var loaded by mutableStateOf(false)
        private set

    /** Motivo por el que no se pudo cargar (servidor sin el módulo, sin conexión…); el resto de la app sigue funcionando. */
    var error by mutableStateOf<String?>(null)
        private set

    // Cambia al cerrar sesión: una respuesta que llegue tarde no puede mostrar los datos del usuario anterior.
    private var session = 0

    val activeAccounts get() = accounts.filter { !it.isArchived }
    val netWorth get() = activeAccounts.sumOf { it.value }
    val dueRecurring get() = todayIso().let { today -> recurring.filter { !it.finished && it.nextDate <= today } }

    fun account(id: Int?) = accounts.firstOrNull { it.id == id }
    fun category(id: Int?) = categories.firstOrNull { it.id == id }

    /** Recarga todo y deja el fallo en `error` en lugar de lanzarlo. */
    suspend fun load() {
        val mine = session
        try {
            refresh(FinancePart.entries.toSet())
        } catch (e: ApiException) {
            if (mine != session) return
            error = if (e.status == 404) "Este servidor no tiene el módulo de finanzas (requiere Bitácora 0.10 o posterior)." else e.message
        }
        if (mine == session) version++
    }

    /** Tras crear, editar o borrar algo; sin partes se recarga todo (ver `finance.changed` en la web). */
    suspend fun changed(vararg parts: FinancePart) {
        // Aunque la recarga falle, el dato cambió: las pantallas abiertas deben volver a pedirlo.
        try {
            refresh(if (parts.isEmpty()) FinancePart.entries.toSet() else parts.toSet())
        } finally {
            version++
        }
    }

    private suspend fun refresh(parts: Set<FinancePart>) = coroutineScope {
        val mine = session
        // Las categorías se piden primero: la primera vez que el usuario entra, esta petición las siembra.
        val newCategories = if (FinancePart.Categories in parts) api.categories() else null
        val newAccounts = if (FinancePart.Accounts in parts) async { api.accounts() } else null
        val newRecurring = if (FinancePart.Recurring in parts) async { api.recurring() } else null
        val newGoals = if (FinancePart.Goals in parts) async { api.goals() } else null
        val a = newAccounts?.await()
        val r = newRecurring?.await()
        val g = newGoals?.await()
        if (mine != session) return@coroutineScope
        newCategories?.let { categories = it }
        a?.let { accounts = it }
        r?.let { recurring = it }
        g?.let { goals = it }
        if (parts.size == FinancePart.entries.size) {
            loaded = true
            error = null
        }
    }

    fun clear() {
        session++
        accounts = emptyList()
        categories = emptyList()
        recurring = emptyList()
        goals = emptyList()
        loaded = false
        error = null
    }
}
