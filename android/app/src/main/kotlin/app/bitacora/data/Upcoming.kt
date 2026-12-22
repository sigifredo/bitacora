package app.bitacora.data

/** Un pago vencido o próximo: una recurrencia (`recurringId`) o la cuota de un préstamo (`accountId`). */
data class PaymentItem(
    val key: String,
    val date: String,
    val title: String,
    val amount: Long,
    val income: Boolean,
    val accountId: Int? = null,
    val recurringId: Int? = null,
)

/** Lo que vence hasta `days` días después de `today`, por fecha; igual que `useUpcomingPayments.js`. */
fun upcomingPayments(recurring: List<Recurring>, loans: List<UpcomingLoan>, accounts: List<Account>, today: String, days: Int = 7): List<PaymentItem> {
    val limit = addDays(today, days)
    val names = accounts.associate { it.id to it.name }
    val fromRecurring = recurring.filter { !it.finished && it.nextDate <= limit }.map {
        PaymentItem("r${it.id}", it.nextDate, it.title, it.amount, it.type == "income", recurringId = it.id)
    }
    val fromLoans = loans.filter { it.next.date <= limit && it.accountId in names }.map {
        PaymentItem("l${it.accountId}", it.next.date, "Cuota ${it.next.n}/${it.total} · ${names[it.accountId]}", it.next.payment, false, accountId = it.accountId)
    }
    return (fromRecurring + fromLoans).sortedBy { it.date }
}
