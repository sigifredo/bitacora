package app.bitacora.ui.finance

import app.bitacora.FinanceState
import app.bitacora.data.Account
import app.bitacora.data.Category
import app.bitacora.data.Project

/** Cuentas que se ofrecen en un formulario: las activas y, si la fila ya usa una archivada, esa. */
fun accountOptions(finance: FinanceState, keep: Int?, filter: (Account) -> Boolean = { true }): List<Pair<Int?, String>> =
    finance.accounts.filter { (!it.isArchived && filter(it)) || it.id == keep }.map { it.id to it.name }

/** Categorías de un tipo, cada padre seguido de sus subcategorías («Mercado › Frutas»). */
fun categoryOptions(categories: List<Category>, kind: String, keep: Int?): List<Pair<Int?, String>> {
    val usable = categories.filter { it.kind == kind && (!it.isArchived || it.id == keep) }
    return listOf<Pair<Int?, String>>(null to "(sin categoría)") + usable.filter { it.parentId == null }.flatMap { parent ->
        listOf<Pair<Int?, String>>(parent.id to parent.name) +
            usable.filter { it.parentId == parent.id }.map { it.id to "${parent.name} › ${it.name}" }
    }
}

/** Proyectos con su ruta completa («Casa / Cocina»). */
fun projectOptions(projects: List<Project>): List<Pair<Int?, String>> {
    val byId = projects.associateBy { it.id }
    return listOf<Pair<Int?, String>>(null to "(ninguno)") + projects.map { p ->
        p.id to generateSequence(p) { byId[it.parentId] }.toList().asReversed().joinToString(" / ") { it.name }
    }
}
