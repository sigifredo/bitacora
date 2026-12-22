package app.bitacora

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.bitacora.ui.ErrorDialog
import app.bitacora.ui.HomeScreen
import app.bitacora.ui.LoginScreen
import app.bitacora.ui.ProjectScreen
import app.bitacora.ui.TaskScreen
import app.bitacora.ui.finance.AccountFormScreen
import app.bitacora.ui.finance.AccountScreen
import app.bitacora.ui.finance.BudgetScreen
import app.bitacora.ui.finance.CategoriesScreen
import app.bitacora.ui.finance.CategoryFormScreen
import app.bitacora.ui.finance.GoalFormScreen
import app.bitacora.ui.finance.GoalsScreen
import app.bitacora.ui.finance.LoanPaymentScreen
import app.bitacora.ui.finance.RecurringFormScreen
import app.bitacora.ui.finance.RecurringScreen
import app.bitacora.ui.finance.ReportsScreen
import app.bitacora.ui.finance.TransactionFormScreen
import app.bitacora.ui.finance.TransactionsScreen
import app.bitacora.ui.theme.BitacoraTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            BitacoraTheme {
                Surface(Modifier.fillMaxSize()) { Root(vm) }
            }
        }
    }
}

@Composable
private fun Root(vm: AppViewModel) {
    ErrorDialog(vm)
    // Cada pantalla de la pila conserva su estado guardado (filtros, posición, formulario a medias) mientras siga en ella.
    val holder = rememberSaveableStateHolder()
    val known = remember { mutableSetOf<Int>() }
    val live = vm.stack.map { it.key }.toSet()
    LaunchedEffect(live) {
        (known - live).forEach(holder::removeState)
        known.clear()
        known.addAll(live)
    }
    when {
        !vm.ready -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        vm.user == null -> LoginScreen(vm)
        else -> {
            val entry = vm.stack.last()
            BackHandler(enabled = vm.stack.size > 1) { vm.back() }
            holder.SaveableStateProvider(entry.key) { ScreenContent(vm, entry) }
        }
    }
}

@Composable
private fun ScreenContent(vm: AppViewModel, entry: Entry) {
    when (val screen = entry.screen) {
        Screen.Home -> HomeScreen(vm, entry)
        is Screen.Project -> ProjectScreen(vm, entry, screen.id)
        is Screen.TaskForm -> TaskScreen(vm, entry, screen.editor)
        Screen.Transactions -> TransactionsScreen(vm, entry)
        is Screen.TransactionForm -> TransactionFormScreen(vm, entry, screen)
        is Screen.AccountDetail -> AccountScreen(vm, entry, screen.id)
        is Screen.AccountForm -> AccountFormScreen(vm, entry, screen.id)
        is Screen.LoanPayment -> LoanPaymentScreen(vm, entry, screen)
        Screen.RecurringList -> RecurringScreen(vm)
        is Screen.RecurringForm -> RecurringFormScreen(vm, entry, screen.id)
        Screen.Budgets -> BudgetScreen(vm, entry)
        Screen.Goals -> GoalsScreen(vm)
        is Screen.GoalForm -> GoalFormScreen(vm, entry, screen.id)
        Screen.Categories -> CategoriesScreen(vm)
        is Screen.CategoryForm -> CategoryFormScreen(vm, entry, screen)
        Screen.Reports -> ReportsScreen(vm, entry)
    }
}
