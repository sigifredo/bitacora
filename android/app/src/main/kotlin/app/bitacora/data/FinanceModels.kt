package app.bitacora.data

import org.json.JSONObject

// Modelos de `/api/finance/*`. Los importes son centavos en `Long`.

private fun JSONObject.money(key: String): Long = long(key) ?: 0L
private fun JSONObject.id(key: String): Int = int(key)!!
private fun <T> JSONObject.items(key: String, f: (JSONObject) -> T): List<T> = optJSONArray(key)?.mapObjects(f) ?: emptyList()

val ACCOUNT_TYPES = listOf(
    "cash" to "Efectivo", "checking" to "Cuenta corriente", "savings" to "Cuenta de ahorros", "credit_card" to "Tarjeta de crédito",
    "loan" to "Préstamo", "investment" to "Inversión", "other" to "Otra",
)

/** Agrupación de las cuentas en la pantalla de finanzas. */
val ACCOUNT_GROUPS = listOf(
    "Efectivo y bancos" to listOf("cash", "checking", "savings", "other"),
    "Tarjetas de crédito" to listOf("credit_card"),
    "Préstamos" to listOf("loan"),
    "Inversiones" to listOf("investment"),
)

val TX_TYPES = listOf("expense" to "Gasto", "income" to "Ingreso", "transfer" to "Transferencia")

val FREQUENCIES = listOf("weekly" to "Cada semana", "biweekly" to "Cada 2 semanas", "monthly" to "Cada mes", "yearly" to "Cada año")

fun List<Pair<String, String>>.label(key: String) = firstOrNull { it.first == key }?.second ?: key

data class Account(
    val id: Int,
    val name: String,
    val type: String,
    val institution: String?,
    val openingBalance: Long,
    val openingDate: String,
    val color: String,
    val isArchived: Boolean,
    val creditLimit: Long?,
    val statementDay: Int?,
    val paymentDay: Int?,
    val principal: Long?,
    val rateEa: Double?,
    val termMonths: Int?,
    val startDate: String?,
    val maturityDate: String?,
    val balance: Long,
    /** Lo que vale hoy: en una inversión valorizada no coincide con `balance` (lo aportado). */
    val value: Long,
    val valuedOn: String?,
) {
    companion object {
        fun from(o: JSONObject) = Account(
            o.id("id"), o.text("name") ?: "", o.text("type") ?: "other", o.text("institution"), o.money("opening_balance"),
            o.text("opening_date") ?: "", o.text("color") ?: "#64748b", o.flag("is_archived"), o.long("credit_limit"),
            o.int("statement_day"), o.int("payment_day"), o.long("principal"), o.double("rate_ea"), o.int("term_months"),
            o.text("start_date"), o.text("maturity_date"), o.money("balance"), o.money("value"), o.text("valued_on"),
        )
    }
}

data class Category(
    val id: Int,
    val parentId: Int?,
    val name: String,
    val kind: String,
    val color: String,
    val rollover: Boolean,
    val isArchived: Boolean,
) {
    companion object {
        fun from(o: JSONObject) = Category(
            o.id("id"), o.int("parent_id"), o.text("name") ?: "", o.text("kind") ?: "expense", o.text("color") ?: "#64748b",
            o.flag("rollover"), o.flag("is_archived"),
        )
    }
}

data class Transaction(
    val id: Int,
    val accountId: Int,
    val date: String,
    /** Con signo: negativo en un gasto o en la pata de salida de una transferencia. */
    val amount: Long,
    val categoryId: Int?,
    val payee: String?,
    val note: String?,
    val projectId: Int?,
    val goalId: Int?,
    val type: String,
    val accountName: String,
    val categoryName: String?,
    val categoryColor: String?,
    val projectName: String?,
    val peerAccountId: Int?,
    val peerAccountName: String?,
) {
    val title get() = if (type == "transfer") "${if (amount < 0) "Transferencia a" else "Transferencia de"} ${peerAccountName ?: ""}" else payee ?: "—"

    companion object {
        fun from(o: JSONObject) = Transaction(
            o.id("id"), o.id("account_id"), o.text("date") ?: "", o.money("amount"), o.int("category_id"), o.text("payee"), o.text("note"),
            o.int("project_id"), o.int("goal_id"), o.text("type") ?: "expense", o.text("account_name") ?: "", o.text("category_name"),
            o.text("category_color"), o.text("project_name"), o.int("peer_account_id"), o.text("peer_account_name"),
        )
    }
}

data class TransactionPage(val items: List<Transaction>, val total: Int, val income: Long, val expense: Long) {
    companion object {
        fun from(o: JSONObject) = TransactionPage(o.items("items", Transaction::from), o.int("total") ?: 0, o.money("income"), o.money("expense"))
    }
}

data class Recurring(
    val id: Int,
    val accountId: Int,
    val toAccountId: Int?,
    val categoryId: Int?,
    val payee: String?,
    /** Siempre positivo; el sentido lo da `type`. */
    val amount: Long,
    val frequency: String,
    val nextDate: String,
    val endDate: String?,
    val type: String,
    val finished: Boolean,
    val accountName: String,
    val toAccountName: String?,
    val categoryName: String?,
) {
    val title get() = if (type == "transfer") "Transferencia a ${toAccountName ?: ""}" else payee ?: categoryName ?: "Sin nombre"

    companion object {
        fun from(o: JSONObject) = Recurring(
            o.id("id"), o.id("account_id"), o.int("to_account_id"), o.int("category_id"), o.text("payee"), o.money("amount"),
            o.text("frequency") ?: "monthly", o.text("next_date") ?: "", o.text("end_date"), o.text("type") ?: "expense", o.flag("finished"),
            o.text("account_name") ?: "", o.text("to_account_name"), o.text("category_name"),
        )
    }
}

data class Goal(
    val id: Int,
    val name: String,
    val target: Long,
    val targetDate: String?,
    val accountId: Int?,
    val accountName: String?,
    val projectId: Int?,
    val projectName: String?,
    val color: String,
    val saved: Long,
    val remaining: Long,
    val percent: Int,
    val monthsLeft: Int?,
    val monthlyNeeded: Long?,
) {
    companion object {
        fun from(o: JSONObject) = Goal(
            o.id("id"), o.text("name") ?: "", o.money("target_amount"), o.text("target_date"), o.int("account_id"), o.text("account_name"),
            o.int("project_id"), o.text("project_name"), o.text("color") ?: "#64748b", o.money("saved"), o.money("remaining"),
            o.int("percent") ?: 0, o.int("months_left"), o.long("monthly_needed"),
        )
    }
}

data class BudgetItem(
    val categoryId: Int,
    val parentId: Int?,
    val name: String,
    val color: String,
    val rollover: Boolean,
    val isArchived: Boolean,
    val budget: Long?,
    val spent: Long,
    val carry: Long,
    val available: Long?,
) {
    /** Límite del mes más lo arrastrado. */
    val limit get() = (budget ?: 0L) + carry

    companion object {
        fun from(o: JSONObject) = BudgetItem(
            o.id("category_id"), o.int("parent_id"), o.text("name") ?: "", o.text("color") ?: "#64748b", o.flag("rollover"),
            o.flag("is_archived"), o.long("budget"), o.money("spent"), o.money("carry"), o.long("available"),
        )
    }
}

data class Budget(val month: String, val items: List<BudgetItem>, val budgeted: Long, val spentBudgeted: Long, val expense: Long, val income: Long) {
    companion object {
        fun from(o: JSONObject): Budget {
            val totals = o.getJSONObject("totals")
            return Budget(
                o.text("month") ?: "", o.items("items", BudgetItem::from), totals.money("budget"), totals.money("spent_budgeted"),
                totals.money("expense"), totals.money("income"),
            )
        }
    }
}

data class CardStatus(
    val used: Long,
    val available: Long?,
    val statementDate: String?,
    val nextStatementDate: String?,
    val statementBalance: Long?,
    val paymentsSince: Long?,
    val dueAmount: Long?,
    val paymentDate: String?,
) {
    companion object {
        fun from(o: JSONObject) = CardStatus(
            o.money("used"), o.long("available"), o.text("statement_date"), o.text("next_statement_date"), o.long("statement_balance"),
            o.long("payments_since"), o.long("due_amount"), o.text("payment_date"),
        )
    }
}

data class LoanRow(val n: Int, val date: String, val payment: Long, val capital: Long, val interest: Long, val balance: Long, val paid: Boolean) {
    companion object {
        fun from(o: JSONObject) = LoanRow(
            o.id("n"), o.text("date") ?: "", o.money("payment"), o.money("capital"), o.money("interest"), o.money("balance"), o.flag("paid"),
        )
    }
}

data class Loan(val debt: Long, val paidCount: Int, val next: LoanRow?, val rows: List<LoanRow>, val totalInterest: Long) {
    companion object {
        fun from(o: JSONObject) = Loan(
            o.money("debt"), o.int("paid_count") ?: 0, o.optJSONObject("next")?.let(LoanRow::from), o.items("rows", LoanRow::from),
            o.money("total_interest"),
        )
    }
}

data class Valuation(val id: Int, val date: String, val value: Long)

data class Projection(val date: String, val value: Long)

data class Valuations(
    val items: List<Valuation>,
    val contributed: Long,
    val value: Long,
    val gain: Long?,
    val gainPercent: Double?,
    val projection: Projection?,
) {
    companion object {
        fun from(o: JSONObject) = Valuations(
            o.items("items") { Valuation(it.id("id"), it.text("date") ?: "", it.money("value")) },
            o.money("contributed"), o.money("value"), o.long("gain"), o.double("gain_percent"),
            o.optJSONObject("projection")?.let { Projection(it.text("date") ?: "", it.money("value")) },
        )
    }
}

data class UpcomingLoan(val accountId: Int, val next: LoanRow, val total: Int)

data class UpcomingCard(val accountId: Int, val status: CardStatus)

data class Upcoming(val loans: List<UpcomingLoan>, val cards: List<UpcomingCard>) {
    companion object {
        fun from(o: JSONObject) = Upcoming(
            o.items("loans") { UpcomingLoan(it.id("account_id"), LoanRow.from(it.getJSONObject("next")), it.int("total") ?: 0) },
            o.items("cards") { UpcomingCard(it.id("account_id"), CardStatus.from(it)) },
        )
    }
}

data class MonthFlow(val month: String, val income: Long, val expense: Long) {
    companion object {
        fun list(o: JSONObject) = o.items("months") { MonthFlow(it.text("month") ?: "", it.money("income"), it.money("expense")) }
    }
}

data class MonthWorth(val month: String, val value: Long) {
    companion object {
        fun list(o: JSONObject) = o.items("months") { MonthWorth(it.text("month") ?: "", it.money("value")) }
    }
}

data class CategorySpend(val categoryId: Int, val name: String, val spent: Long, val own: Long, val children: List<CategorySpend>) {
    companion object {
        fun from(o: JSONObject): CategorySpend =
            CategorySpend(o.id("category_id"), o.text("name") ?: "", o.money("spent"), o.money("own"), o.items("children", ::from))
    }
}

data class CategoryReport(val items: List<CategorySpend>, val uncategorized: Long, val total: Long) {
    companion object {
        fun from(o: JSONObject) = CategoryReport(o.items("items", CategorySpend::from), o.money("uncategorized"), o.money("total"))
    }
}

data class ProjectCosts(val count: Int, val expense: Long, val income: Long) {
    companion object {
        fun from(o: JSONObject) = ProjectCosts(o.int("count") ?: 0, o.money("expense"), o.money("income"))
    }
}
