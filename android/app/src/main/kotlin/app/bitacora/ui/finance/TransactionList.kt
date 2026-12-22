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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.bitacora.AppViewModel
import app.bitacora.Entry
import app.bitacora.data.TX_TYPES
import app.bitacora.data.Transaction
import app.bitacora.data.TransactionPage
import app.bitacora.data.formatMoney
import app.bitacora.ui.AmountText
import app.bitacora.ui.BackScaffold
import app.bitacora.ui.DateField
import app.bitacora.ui.Dot
import app.bitacora.ui.ErrorText
import app.bitacora.ui.MutedText
import app.bitacora.ui.SelectField
import app.bitacora.ui.theme.BitacoraTheme
import kotlin.math.abs
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PageSize = 100
private const val MaxPage = 500

/** Filtros y páginas cargadas de una lista de movimientos (la general, la de una cuenta o la de un proyecto). */
class TransactionListUi(
    val fixedAccount: Boolean,
    val page: TransactionPage?,
    val loading: Boolean,
    val error: String?,
    val filters: Filters,
    val loadMore: () -> Unit,
)

class Filters(
    val q: String,
    val accountId: Int?,
    val type: String?,
    val categoryId: Int?,
    val from: String,
    val to: String,
    val visible: Boolean,
    val change: (Filters) -> Unit,
) {
    val active get() = accountId != null || type != null || categoryId != null || from.isNotEmpty() || to.isNotEmpty()

    fun copy(
        q: String = this.q,
        accountId: Int? = this.accountId,
        type: String? = this.type,
        categoryId: Int? = this.categoryId,
        from: String = this.from,
        to: String = this.to,
        visible: Boolean = this.visible,
    ) = Filters(q, accountId, type, categoryId, from, to, visible, change)
}

@Composable
fun rememberTransactionList(vm: AppViewModel, entry: Entry, accountId: Int? = null, projectId: Int? = null): TransactionListUi {
    var q by rememberSaveable { mutableStateOf("") }
    var account by rememberSaveable { mutableStateOf<Int?>(null) }
    var type by rememberSaveable { mutableStateOf<String?>(null) }
    var category by rememberSaveable { mutableStateOf<Int?>(null) }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    var visible by rememberSaveable { mutableStateOf(false) }

    val name = "tx.$accountId.$projectId"
    var page by remember(name) { mutableStateOf(entry.cache[name] as TransactionPage?) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loadedQ by remember { mutableStateOf(q) }
    // Cambia con cada recarga: una página pedida con los filtros anteriores se descarta.
    var generation by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    suspend fun fetch(limit: Int, offset: Int) = vm.api.transactions(accountId ?: account, type, category, from, to, q.trim(), projectId, limit, offset)

    fun keep(value: TransactionPage) {
        page = value
        entry.cache[name] = value
    }

    LaunchedEffect(q, account, type, category, from, to, vm.finance.version) {
        // La búsqueda espera a que se deje de teclear.
        if (q != loadedQ) delay(250)
        loadedQ = q
        generation++
        loading = true
        try {
            // Al recargar se piden tantos como había, para no perder las páginas ya abiertas.
            keep(fetch((page?.items?.size ?: 0).coerceIn(PageSize, MaxPage), 0))
            error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            page = null
            error = e.message
        }
        loading = false
    }

    val loadMore = loadMore@{
        val current = page
        if (current == null || loadingMore) return@loadMore
        val mine = generation
        loadingMore = true
        scope.launch {
            try {
                val next = fetch(PageSize, current.items.size)
                if (mine == generation) keep(next.copy(items = current.items + next.items))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message
            } finally {
                loadingMore = false
            }
        }
        Unit
    }
    val filters = Filters(q, account, type, category, from, to, visible) {
        q = it.q
        account = it.accountId
        type = it.type
        category = it.categoryId
        from = it.from
        to = it.to
        visible = it.visible
    }
    return TransactionListUi(accountId != null, page, loading, error, filters, loadMore)
}

fun LazyListScope.transactionList(vm: AppViewModel, list: TransactionListUi, showAccount: Boolean) {
    item(key = "tx-filters") { FilterBar(vm, list) }
    list.error?.let { item(key = "tx-error") { ErrorText(it, Modifier.padding(16.dp)) } }
    val page = list.page
    if (page == null || page.items.isEmpty()) {
        if (list.error == null) {
            item(key = "tx-empty") { MutedText(if (list.loading) "Cargando…" else "No hay movimientos con estos filtros.", Modifier.padding(16.dp)) }
        }
        return
    }
    items(page.items, key = { "tx${it.id}" }) { TransactionRow(it, showAccount) { vm.compose(transaction = it) } }
    item(key = "tx-summary") {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            MutedText("${page.total} movimientos · ingresos ${formatMoney(page.income)} · gastos ${formatMoney(abs(page.expense))} (sin contar transferencias)")
            if (page.items.size < page.total) OutlinedButton(list.loadMore) { Text("Cargar más") }
        }
    }
}

@Composable
private fun FilterBar(vm: AppViewModel, list: TransactionListUi) {
    val f = list.filters
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            f.q, { f.change(f.copy(q = it)) }, Modifier.fillMaxWidth(), singleLine = true, shape = MaterialTheme.shapes.small,
            placeholder = { Text("Buscar concepto o nota…") },
        )
        TextButton({ f.change(f.copy(visible = !f.visible)) }) {
            Text(if (f.visible) "Ocultar filtros" else if (f.active) "Filtros (aplicados)" else "Filtros")
        }
        if (f.visible) {
            if (!list.fixedAccount) {
                SelectField<Int?>("Cuenta", f.accountId, listOf<Pair<Int?, String>>(null to "Todas") + vm.finance.accounts.map { it.id to it.name }) {
                    f.change(f.copy(accountId = it))
                }
            }
            SelectField<String?>("Tipo", f.type, listOf<Pair<String?, String>>(null to "Todos") + TX_TYPES) { f.change(f.copy(type = it)) }
            SelectField<Int?>(
                "Categoría", f.categoryId,
                listOf<Pair<Int?, String>>(null to "Todas") + vm.finance.categories.map { it.id to (if (it.parentId != null) "— " else "") + it.name },
            ) { f.change(f.copy(categoryId = it)) }
            DateField("Desde", f.from, clearable = true) { f.change(f.copy(from = it)) }
            DateField("Hasta", f.to, clearable = true) { f.change(f.copy(to = it)) }
            if (f.active) TextButton({ f.change(f.copy(accountId = null, type = null, categoryId = null, from = "", to = "")) }) { Text("Quitar filtros") }
        }
    }
}

@Composable
private fun TransactionRow(t: Transaction, showAccount: Boolean, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(t.title, style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                t.categoryColor?.let { Dot(it) }
                val category = t.categoryName ?: if (t.type == "transfer") null else "Sin categoría"
                MutedText(listOfNotNull(t.date, category, t.accountName.takeIf { showAccount }).joinToString(" · "))
            }
            val extra = listOfNotNull(t.note, t.projectName).joinToString(" · ")
            if (extra.isNotEmpty()) MutedText(extra)
        }
        AmountText(t.amount, color = if (t.type == "income") BitacoraTheme.colors.pos else BitacoraTheme.colors.text)
    }
    HorizontalDivider()
}

@Composable
fun TransactionsScreen(vm: AppViewModel, entry: Entry) {
    val list = rememberTransactionList(vm, entry)
    BackScaffold(
        "Movimientos", { vm.close(entry) },
        floatingActionButton = { FloatingActionButton({ vm.compose() }) { Icon(Icons.Default.Add, "Nuevo movimiento") } },
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) { transactionList(vm, list, showAccount = true) }
    }
}
