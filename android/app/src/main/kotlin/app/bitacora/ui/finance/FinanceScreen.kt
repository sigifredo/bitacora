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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.bitacora.AppViewModel
import app.bitacora.Screen
import app.bitacora.data.ACCOUNT_GROUPS
import app.bitacora.data.ACCOUNT_TYPES
import app.bitacora.data.Account
import app.bitacora.data.formatMoney
import app.bitacora.data.label
import app.bitacora.ui.AmountText
import app.bitacora.ui.BigFigure
import app.bitacora.ui.Dot
import app.bitacora.ui.ErrorText
import app.bitacora.ui.MutedText
import app.bitacora.ui.Panel
import app.bitacora.ui.SectionTitle
import app.bitacora.ui.theme.BitacoraTheme

/** Resumen de finanzas: patrimonio, cuentas por grupo y el resto de secciones. */
@Composable
fun FinanceContent(vm: AppViewModel) {
    val finance = vm.finance
    if (!finance.loaded) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val error = finance.error
            if (error == null) {
                MutedText("Cargando…")
            } else {
                ErrorText(error)
                OutlinedButton({ vm.guard { finance.load() } }, enabled = !vm.loading) { Text("Reintentar") }
            }
        }
        return
    }
    val active = finance.activeAccounts
    val archived = finance.accounts.filter { it.isArchived }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
        item {
            Panel(Modifier.padding(16.dp)) {
                MutedText("Patrimonio neto")
                BigFigure(
                    formatMoney(finance.netWorth), if (finance.netWorth < 0) BitacoraTheme.colors.danger else BitacoraTheme.colors.text,
                    MaterialTheme.typography.displaySmall,
                )
                MutedText("Suma del valor de las cuentas activas (una inversión, por su última valorización); las deudas restan.")
            }
        }
        val due = finance.dueRecurring.size
        val sections = listOf(
            "Movimientos" to Screen.Transactions,
            (if (due > 0) "Recurrentes ($due por registrar)" else "Recurrentes") to Screen.RecurringList,
            "Presupuesto" to Screen.Budgets,
            "Metas" to Screen.Goals,
            "Reportes" to Screen.Reports,
            "Categorías" to Screen.Categories,
        )
        items(sections) { (label, screen) ->
            Row(Modifier.fillMaxWidth().clickable { vm.open(screen) }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text("›", color = BitacoraTheme.colors.muted)
            }
            HorizontalDivider()
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Cuentas", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                OutlinedButton({ vm.open(Screen.AccountForm(null)) }) { Text("Nueva cuenta") }
            }
        }
        if (finance.accounts.isEmpty()) {
            item { MutedText("Aún no hay cuentas. Crea la primera (una cuenta de ahorros, tu efectivo o una tarjeta) y luego registra movimientos.", Modifier.padding(16.dp)) }
        }
        ACCOUNT_GROUPS.forEach { (label, types) ->
            val group = active.filter { it.type in types }
            if (group.isNotEmpty()) {
                item { SectionTitle(label, trailing = formatMoney(group.sumOf { it.value })) }
                items(group, key = { it.id }) { AccountRow(vm, it) }
            }
        }
        if (archived.isNotEmpty()) {
            item { SectionTitle("Archivadas") }
            items(archived, key = { it.id }) { AccountRow(vm, it) }
        }
    }
}

@Composable
private fun AccountRow(vm: AppViewModel, a: Account) {
    Row(
        Modifier.fillMaxWidth().clickable { vm.open(Screen.AccountDetail(a.id)) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Dot(a.color)
        Column(Modifier.weight(1f)) {
            Text(a.name, style = MaterialTheme.typography.titleSmall)
            val available = if (a.type == "credit_card") a.creditLimit?.let { " · disponible ${formatMoney(it + a.balance)}" } else null
            MutedText((a.institution ?: ACCOUNT_TYPES.label(a.type)) + (available ?: ""))
        }
        AmountText(a.value, color = if (a.value < 0) BitacoraTheme.colors.danger else BitacoraTheme.colors.text)
    }
    HorizontalDivider()
}
