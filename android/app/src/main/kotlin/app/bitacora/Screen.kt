package app.bitacora

import app.bitacora.data.LoanRow
import app.bitacora.data.Transaction

/** Pantallas de la app una vez iniciada la sesión; se apilan en `AppViewModel.stack`. */
sealed interface Screen {
    data object Home : Screen
    class Project(val id: Int) : Screen
    class TaskForm(val editor: TaskEditor) : Screen

    data object Transactions : Screen

    /** `transaction == null` es un alta, con la cuenta y el proyecto sugeridos. */
    class TransactionForm(val transaction: Transaction?, val accountId: Int? = null, val projectId: Int? = null) : Screen
    class AccountDetail(val id: Int) : Screen
    class AccountForm(val id: Int?) : Screen
    class LoanPayment(val accountId: Int, val next: LoanRow, val total: Int) : Screen
    data object RecurringList : Screen
    class RecurringForm(val id: Int?) : Screen
    data object Budgets : Screen
    data object Goals : Screen
    class GoalForm(val id: Int?) : Screen
    data object Categories : Screen
    class CategoryForm(val id: Int?, val kind: String = "expense", val parentId: Int? = null) : Screen
    data object Reports : Screen
}

/** Una pantalla en la pila: `key` identifica su estado guardado y `cache`, lo último que cargó, para no perder la posición al volver. */
class Entry(val key: Int, val screen: Screen) {
    val cache = mutableMapOf<String, Any>()
}
