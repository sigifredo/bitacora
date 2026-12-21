<template>
    <div class="toolbar">
        <input v-model="filters.q" type="search" placeholder="Buscar beneficiario o nota…" aria-label="Buscar" />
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
        <input v-model="filters.from" type="date" aria-label="Desde" title="Desde" />
        <input v-model="filters.to" type="date" aria-label="Hasta" title="Hasta" />
    </div>
    <p v-if="error" class="error">{{ error }}</p>
    <table class="grid">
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
                <td>{{ t.date }}</td>
                <td>
                    {{ describe(t) }}
                    <small v-if="t.note" class="muted"> · {{ t.note }}</small>
                    <small v-if="t.project_name" class="muted"> · {{ t.project_name }}</small>
                </td>
                <td>
                    <template v-if="t.category_name"><span class="dot" :style="{ background: t.category_color }" />{{ t.category_name }}</template>
                    <span v-else-if="t.type === 'transfer'" class="muted">—</span>
                    <span v-else class="muted">Sin categoría</span>
                </td>
                <td v-if="!accountId">{{ t.account_name }}</td>
                <td class="amount" :class="{ pos: t.type === 'income' }">{{ formatMoney(t.amount) }}</td>
            </tr>
            <tr v-if="!items.length">
                <td :colspan="accountId ? 4 : 5" class="muted">{{ loading ? 'Cargando…' : 'No hay movimientos con estos filtros. Registra uno con «+ Movimiento».' }}</td>
            </tr>
        </tbody>
    </table>
    <p class="summary muted">
        {{ total }} movimientos · ingresos <span class="amount pos">{{ formatMoney(sums.income) }}</span> · gastos <span class="amount">{{ formatMoney(Math.abs(sums.expense)) }}</span> (sin contar transferencias)
    </p>
    <p v-if="items.length < total"><button :disabled="loading" @click="load(true)">Cargar más</button></p>

    <TransactionModal v-if="editing" :transaction="editing" @close="editing = null" @saved="editing = null" @deleted="editing = null" />
</template>

<script setup>
import { onBeforeUnmount, reactive, ref, watch } from 'vue';
import TransactionModal from './TransactionModal.vue';
import { api } from '../api.js';
import { formatMoney } from '../money.js';
import { TX_TYPE, finance } from '../store.js';
import { useGuard } from '../composables/useGuard.js';

const props = defineProps({ accountId: { type: Number, default: null }, projectId: { type: Number, default: null }, includeChildren: Boolean });
const PAGE = 100;

const filters = reactive({ q: '', account_id: '', type: '', category_id: '', from: '', to: '' });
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
.end {
    text-align: right;
}
.summary {
    margin: 10px 0;
}
</style>
