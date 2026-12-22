package app.bitacora.ui.finance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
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
import app.bitacora.data.Category
import app.bitacora.ui.BackScaffold
import app.bitacora.ui.ChoiceChips
import app.bitacora.ui.ColorField
import app.bitacora.ui.ConfirmDialog
import app.bitacora.ui.Dot
import app.bitacora.ui.FormScaffold
import app.bitacora.ui.SectionTitle
import app.bitacora.ui.SelectField
import app.bitacora.ui.SwitchRow
import app.bitacora.ui.TextInput
import org.json.JSONObject

private val Kinds = listOf("expense" to "Gasto", "income" to "Ingreso")

@Composable
fun CategoriesScreen(vm: AppViewModel) {
    val categories = vm.finance.categories
    BackScaffold(
        "Categorías", { vm.back() },
        floatingActionButton = { FloatingActionButton({ vm.open(Screen.CategoryForm(null)) }) { Icon(Icons.Default.Add, "Nueva categoría") } },
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
            listOf("expense" to "Gastos", "income" to "Ingresos").forEach { (kind, label) ->
                item { SectionTitle(label) }
                val rows = categories.filter { it.kind == kind && it.parentId == null }
                    .flatMap { parent -> listOf(parent) + categories.filter { it.parentId == parent.id } }
                items(rows, key = { it.id }) { CategoryRow(vm, it) }
            }
        }
    }
}

@Composable
private fun CategoryRow(vm: AppViewModel, c: Category) {
    Row(
        Modifier.fillMaxWidth().clickable { vm.open(Screen.CategoryForm(c.id, c.kind, c.parentId)) }
            .padding(start = if (c.parentId != null) 32.dp else 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Dot(c.color)
        Text(c.name + if (c.isArchived) " · archivada" else "", Modifier.weight(1f).padding(vertical = 8.dp), style = MaterialTheme.typography.titleSmall)
        if (c.parentId == null) TextButton({ vm.open(Screen.CategoryForm(null, c.kind, c.id)) }) { Text("+ Subcategoría") }
    }
    HorizontalDivider()
}

@Composable
fun CategoryFormScreen(vm: AppViewModel, entry: Entry, screen: Screen.CategoryForm) {
    val c = vm.finance.category(screen.id)
    var name by rememberSaveable { mutableStateOf(c?.name ?: "") }
    var kind by rememberSaveable { mutableStateOf(c?.kind ?: screen.kind) }
    var parentId by rememberSaveable { mutableStateOf(c?.parentId ?: screen.parentId) }
    var color by rememberSaveable { mutableStateOf(c?.color ?: "#64748b") }
    var archived by rememberSaveable { mutableStateOf(c?.isArchived ?: false) }
    var rollover by rememberSaveable { mutableStateOf(c?.rollover ?: false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    // Una categoría con subcategorías no puede pasar a ser subcategoría.
    val hasChildren = c != null && vm.finance.categories.any { it.parentId == c.id }
    val parents = vm.finance.categories.filter { it.kind == kind && it.parentId == null && it.id != screen.id }

    fun save() {
        if (name.isBlank()) {
            vm.error = "Indica el nombre de la categoría"
            return
        }
        val body = JSONObject()
            .put("name", name.trim()).put("color", color).put("parent_id", parentId ?: JSONObject.NULL)
            .put("is_archived", archived).put("rollover", kind == "expense" && rollover)
        if (c == null) body.put("kind", kind)
        vm.guard {
            vm.api.saveCategory(c?.id, body)
            vm.close(entry)
            vm.finance.changed(FinancePart.Categories, FinancePart.Recurring)
        }
    }

    val title = if (screen.id != null) "Editar categoría" else if (screen.parentId != null) "Nueva subcategoría" else "Nueva categoría"
    FormScaffold(title, { vm.close(entry) }, ::save, !vm.loading && (screen.id == null || c != null)) {
        TextInput("Nombre", name, max = 100) { name = it }
        // El tipo no cambia una vez creada, y una subcategoría es del tipo de su padre.
        ChoiceChips(Kinds, kind, disabled = { it != kind && (c != null || parentId != null) }) { kind = it }
        SelectField(
            "Categoría padre", parentId, listOf<Pair<Int?, String>>(null to "(ninguna)") + parents.map { it.id to it.name }, enabled = !hasChildren,
        ) { parentId = it }
        ColorField(color) { color = it }
        SwitchRow("Archivada (no se ofrece al registrar)", archived) { archived = it }
        if (kind == "expense") SwitchRow("Acumula el sobrante (o el exceso) al mes siguiente en el presupuesto", rollover) { rollover = it }
        if (c != null) TextButton({ confirmDelete = true }) { Text("Eliminar categoría", color = MaterialTheme.colorScheme.error) }
    }

    if (confirmDelete && c != null) {
        ConfirmDialog("Eliminar categoría", "¿Eliminar «${c.name}»? Sus movimientos quedan sin categoría y se eliminan sus subcategorías.", { confirmDelete = false }) {
            vm.guard {
                vm.api.deleteCategory(c.id)
                vm.close(entry)
                vm.finance.changed(FinancePart.Categories, FinancePart.Recurring)
            }
        }
    }
}
