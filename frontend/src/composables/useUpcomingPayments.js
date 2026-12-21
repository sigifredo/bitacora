import { computed, ref } from 'vue';
import { api } from '../api.js';
import { addDays, today } from '../dates.js';
import { finance } from '../store.js';

const recurringTitle = r => (r.type === 'transfer' ? `Transferencia a ${r.to_account_name}` : r.payee || r.category_name || 'Sin nombre');

/**
 * Pagos que ya vencieron o vencen en `days` días: recurrentes por registrar y la próxima cuota de cada préstamo.
 * Las cuotas y el estado de las tarjetas llegan en una sola petición a la API (`load`); los recurrentes salen de `finance`.
 * `items` viene ordenado por fecha.
 */
export function useUpcomingPayments(days = 7) {
    const loans = ref([]); // { account, next, total } de cada préstamo con cuota pendiente
    const cards = ref([]); // { account, status } de cada tarjeta de crédito, con el estado que devuelve la API

    async function load() {
        const r = await api.upcoming();
        loans.value = r.loans.map(l => ({ account: finance.account(l.account_id), next: l.next, total: l.total })).filter(l => l.account);
        cards.value = r.cards.map(({ account_id, ...status }) => ({ account: finance.account(account_id), status })).filter(c => c.account);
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

    return { items, cards, load };
}
