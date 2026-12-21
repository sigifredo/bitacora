import { computed, ref } from 'vue';
import { api } from '../api.js';
import { addDays, today } from '../dates.js';
import { finance } from '../store.js';

const recurringTitle = r => (r.type === 'transfer' ? `Transferencia a ${r.to_account_name}` : r.payee || r.category_name || 'Sin nombre');

/**
 * Pagos que ya vencieron o vencen en `days` días: recurrentes por registrar y la próxima cuota de cada préstamo.
 * Las cuotas se piden a la API (`load`); los recurrentes salen de `finance`. `items` viene ordenado por fecha.
 */
export function useUpcomingPayments(days = 7) {
    const loans = ref([]); // { account, next, total } de cada préstamo con cuota pendiente

    async function load() {
        const all = await Promise.all(
            finance.activeAccounts
                .filter(a => a.type === 'loan')
                .map(a => api.loanSchedule(a.id).then(s => ({ account: a, next: s.next, total: s.rows.length })).catch(() => null))
        );
        loans.value = all.filter(l => l?.next);
    }

    const items = computed(() => {
        const limit = addDays(today(), days);
        return [
            ...finance.recurring
                .filter(r => !r.finished && r.next_date <= limit)
                .map(r => ({ key: `r${r.id}`, date: r.next_date, title: recurringTitle(r), amount: r.amount, income: r.type === 'income', to: '/finanzas/recurrentes' })),
            ...loans.value
                .filter(l => l.next.date <= limit)
                .map(l => ({ key: `l${l.account.id}`, date: l.next.date, title: `Cuota ${l.next.n}/${l.total} · ${l.account.name}`, amount: l.next.payment, income: false, to: `/finanzas/cuentas/${l.account.id}` })),
        ].sort((a, b) => a.date.localeCompare(b.date));
    });

    return { items, load };
}
