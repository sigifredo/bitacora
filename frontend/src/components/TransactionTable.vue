<template>
    <div class="toolbar">
        <input v-model="filters.q" type="search" placeholder="Buscar concepto o nota…" aria-label="Buscar" />
        <select v-if="!accountId" v-model="filters.account_id" aria-label="Cuenta">
            <option value="">Todas las cuentas</option>
            <option v-for="a in finance.accounts" :key="a.id" :value="a.id">{{ a.name }}</option>
        </select>
        <select v-model="filters.type" aria-label="Tipo">
            <option value="">Todos los tipos</option>
            <option v-for="(label, key) in TX_TYPE" :key="key" :value="key">{{ label }}</option>
        </select>
        <select v-model="filters.category_id" aria-label="Categoría">
            <option value="">Todas las categorías</option>
            <option v-for="c in finance.categories" :key="c.id" :value="c.id">{{ c.parent_id ? '— ' : '' }}{{ c.name }}</option>
        </select>
        <select v-model="period" aria-label="Periodo">
            <option value="all">Todo el tiempo</option>
            <option value="month">Este mes</option>
            <option value="last">Mes pasado</option>
            <option value="custom">Entre fechas…</option>
        </select>
        <template v-if="period === 'custom'">
            <input v-model="filters.from" type="date" aria-label="Desde" title="Desde" />
            <input v-model="filters.to" type="date" aria-label="Hasta" title="Hasta" />
        </template>
    </div>
    <p v-if="error" class="error">{{ error }}</p>
    <p class="summary muted">
        {{ total }} {{ total === 1 ? 'movimiento' : 'movimientos' }} · ingresos <span class="amount pos">{{ formatMoney(sums.income) }}</span> · gastos <span class="amount">{{ formatMoney(Math.abs(sums.expense)) }}</span> · neto
        <span class="amount">{{ formatMoney(sums.income - Math.abs(sums.expense)) }}</span> (sin contar transferencias)
    </p>
    <table class="grid ledger">
        <thead>
            <tr>
                <th>Fecha</th>
                <th>Descripción</th>
                <th>Categoría</th>
                <th v-if="!accountId">Cuenta</th>
                <th class="end">Importe</th>
            </tr>
        </thead>
        <tbody>
            <tr v-for="t in items" :key="t.id" tabindex="0" @click="edit(t)" @keydown.enter.self.prevent="edit(t)" @keydown.space.self.prevent="edit(t)">
                <td class="date">{{ formatDate(t.date) }}</td>
                <td class="what">
                    {{ describe(t) }}
                    <small v-if="t.note" class="muted"> · {{ t.note }}</small>
                    <small v-if="t.project_name" class="muted"> · {{ t.project_name }}</small>
                </td>
                <td class="category">
                    <template v-if="t.category_name"><span class="dot" :style="{ background: t.category_color }" />{{ t.category_name }}</template>
                    <span v-else-if="t.type === 'transfer'" class="muted">—</span>
                    <span v-else class="muted">Sin categoría</span>
                </td>
                <td v-if="!accountId" class="account">{{ t.account_name }}</td>
                <td class="amount" :class="{ pos: t.type === 'income' }">{{ formatMoney(t.amount) }}</td>
            </tr>
            <tr v-if="!items.length" class="empty">
                <td :colspan="accountId ? 4 : 5" class="muted">{{ loading ? 'Cargando…' : 'No hay movimientos con estos filtros. Registra uno con «+ Movimiento».' }}</td>
            </tr>
        </tbody>
    </table>
    <p v-if="items.length < total"><button :disabled="loading" @click="load(true)">Cargar más</button></p>

    <TransactionModal v-if="editing" :transaction="editing" @close="editing = null" @saved="editing = null" @deleted="editing = null" />
</template>

<script setup>
import { onBeforeUnmount, reactive, ref, watch } from 'vue';
import TransactionModal from './TransactionModal.vue';
import { api } from '../api.js';
import { addDays, currentMonth, formatDate, shiftMonth } from '../dates.js';
import { formatMoney } from '../money.js';
import { TX_TYPE, finance } from '../store.js';
import { useGuard } from '../composables/useGuard.js';

const props = defineProps({ accountId: { type: Number, default: null }, projectId: { type: Number, default: null }, includeChildren: Boolean, initialPeriod: { type: String, default: 'all' } });
const PAGE = 100;

const period = ref(props.initialPeriod);
/** Primer y último día de cada periodo rápido. */
function range(p) {
    if (p !== 'month' && p !== 'last') return { from: '', to: '' };
    const month = p === 'month' ? currentMonth() : shiftMonth(currentMonth(), -1);
    return { from: `${month}-01`, to: addDays(`${shiftMonth(month, 1)}-01`, -1) };
}
const filters = reactive({ q: '', account_id: '', type: '', category_id: '', ...range(period.value) });
// «Entre fechas» parte de las que hubiera; los demás periodos las fijan.
watch(period, p => p !== 'custom' && Object.assign(filters, range(p)));
const items = ref([]);
const total = ref(0);
const sums = reactive({ income: 0, expense: 0 });
const loading = ref(true);
const editing = ref(null);
const { error, guard } = useGuard();
let seq = 0; // descarta respuestas de una carga anterior que llegan tarde

const describe = t => (t.type === 'transfer' ? `${t.amount < 0 ? 'Transferencia a' : 'Transferencia de'} ${t.peer_account_name}` : t.payee || '—');
const edit = t => (editing.value = t);

function load(more = false) {
    const mine = ++seq;
    loading.value = true;
    return guard(async () => {
        const r = await api.transactions({ ...filters, account_id: props.accountId ?? filters.account_id, project_id: props.projectId, include_children: props.projectId && props.includeChildren ? 1 : null, limit: PAGE, offset: more ? items.value.length : 0 });
        if (mine !== seq) return;
        items.value = more ? [...items.value, ...r.items] : r.items;
        total.value = r.total;
        sums.income = r.income;
        sums.expense = r.expense;
    }).finally(() => {
        if (mine === seq) loading.value = false;
    });
}

let timer;
watch(
    () => ({ ...filters }),
    (now, before) => {
        clearTimeout(timer);
        timer = setTimeout(() => load(), now.q !== before.q ? 250 : 0); // la búsqueda espera a que se deje de teclear
    }
);
watch(() => [props.accountId, props.projectId, finance.version], () => load());
onBeforeUnmount(() => clearTimeout(timer));
load();
</script>

<style scoped lang="scss">
@use '../styles/tokens' as *;

.summary {
    margin: 0 0 var(--s-2);
}
td.date {
    white-space: nowrap;
}

// En un teléfono cada movimiento es un bloque: descripción e importe arriba; fecha, categoría y cuenta debajo.
@media (max-width: $breakpoint-compact) {
    .ledger {
        display: block;
        white-space: normal;

        thead {
            display: none;
        }
        tbody {
            display: block;
        }
        tbody tr {
            display: grid;
            grid-template-columns: auto auto minmax(0, 1fr) auto;
            column-gap: var(--s-2);
            padding: var(--s-2) var(--s-3);
            border-bottom: 1px solid var(--line);

            &:last-child {
                border-bottom: 0;
            }
        }
        tbody td {
            padding: 0;
            border: 0;
            font-size: 12px;
        }
        td.what {
            grid-area: 1 / 1 / 2 / 4;
            font-size: 14px;
        }
        td.amount {
            grid-area: 1 / 4;
            font-size: 14px;
            white-space: nowrap;
        }
        td.date {
            grid-area: 2 / 1;
        }
        td.category {
            grid-area: 2 / 2;
        }
        td.account {
            grid-area: 2 / 3 / 3 / 5;
            color: var(--muted);
        }
        tr.empty td {
            grid-column: 1 / -1;
        }
    }
}
</style>
