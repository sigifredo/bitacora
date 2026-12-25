<template>
    <header class="page-head"><h1>Reportes</h1></header>

    <div class="toolbar" role="group" aria-label="Periodo">
        <button v-for="p in PRESETS" :key="p.months" :class="{ on: months === p.months }" :aria-pressed="months === p.months" @click="months = p.months">{{ p.label }}</button>
        <span class="muted">{{ monthLabel(from) }} – {{ monthLabel(to) }}</span>
    </div>
    <p v-if="error" class="error">{{ error }}</p>

    <div class="charts" :class="{ stale: loading }">
        <ChartCard title="Ingresos y gastos por mes" subtitle="Sin contar transferencias entre tus cuentas" class="wide">
            <ColumnChart v-if="cashflow" :items="flowItems" :series="flowSeries" :format="formatMoney" label="Ingresos y gastos por mes" />
            <p v-if="cashflow" class="totals muted">
                Ingresos <strong class="amount">{{ formatMoney(sum('income')) }}</strong> · Gastos <strong class="amount">{{ formatMoney(sum('expense')) }}</strong> · Ahorro
                <strong class="amount" :class="{ neg: sum('income') < sum('expense') }">{{ formatMoney(sum('income') - sum('expense')) }}</strong>
            </p>
            <template #table>
                <table>
                    <thead><tr><th>Mes</th><th class="num">Ingresos</th><th class="num">Gastos</th><th class="num">Ahorro</th></tr></thead>
                    <tbody>
                        <tr v-for="m in cashflow?.months" :key="m.month">
                            <td>{{ monthLabel(m.month) }}</td><td class="num">{{ formatMoney(m.income) }}</td><td class="num">{{ formatMoney(m.expense) }}</td><td class="num">{{ formatMoney(m.income - m.expense) }}</td>
                        </tr>
                    </tbody>
                </table>
            </template>
        </ChartCard>

        <ChartCard title="Patrimonio neto" subtitle="Al cierre de cada mes, con las cuentas activas">
            <LineChart v-if="networth" :points="worthPoints" color="var(--chart-net)" name="Patrimonio" :format="formatMoney" label="Patrimonio neto al cierre de cada mes" />
            <template #table>
                <table>
                    <thead><tr><th>Mes</th><th class="num">Patrimonio</th></tr></thead>
                    <tbody><tr v-for="m in networth?.months" :key="m.month"><td>{{ monthLabel(m.month) }}</td><td class="num">{{ formatMoney(m.value) }}</td></tr></tbody>
                </table>
            </template>
        </ChartCard>

        <ChartCard title="Gasto por categoría" :subtitle="categories ? `Total ${formatMoney(categories.total)}` : ''">
            <div class="views" role="group" aria-label="Tipo de gráfico">
                <button v-for="v in CATEGORY_VIEWS" :key="v.key" type="button" :class="{ on: categoryView === v.key }" :aria-pressed="categoryView === v.key" @click="setCategoryView(v.key)">{{ v.label }}</button>
            </div>
            <p v-if="categories && !categoryItems.length" class="muted">No hay gastos en este periodo.</p>
            <PieChart v-else-if="categories && categoryView === 'pie'" :items="categoryItems" :format="formatMoney" label="Reparto del gasto por categoría" />
            <BarList v-else-if="categories" :items="categoryItems" color="var(--chart-expense)" :format="formatMoney" />
        </ChartCard>
    </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue';
import BarList from '../../components/charts/BarList.vue';
import ChartCard from '../../components/charts/ChartCard.vue';
import ColumnChart from '../../components/charts/ColumnChart.vue';
import LineChart from '../../components/charts/LineChart.vue';
import PieChart from '../../components/charts/PieChart.vue';
import { api } from '../../api.js';
import { currentMonth, monthLabel, monthShort, shiftMonth } from '../../dates.js';
import { formatMoney } from '../../money.js';
import { finance } from '../../store.js';
import { useGuard } from '../../composables/useGuard.js';

const PRESETS = [
    { months: 3, label: '3 meses' },
    { months: 6, label: '6 meses' },
    { months: 12, label: '12 meses' },
    { months: 24, label: '24 meses' },
];
const CATEGORY_VIEWS = [
    { key: 'bars', label: 'Gráfico de barras' },
    { key: 'pie', label: 'Gráfico de torta' },
];
// Se recuerda el gráfico elegido.
const VIEW_KEY = 'bitacora.reports.categories';
const categoryView = ref(localStorage.getItem(VIEW_KEY) === 'pie' ? 'pie' : 'bars');
function setCategoryView(key) {
    categoryView.value = key;
    localStorage.setItem(VIEW_KEY, key);
}
const months = ref(12);
const to = computed(() => currentMonth());
const from = computed(() => shiftMonth(to.value, 1 - months.value));
const cashflow = ref(null);
const networth = ref(null);
const categories = ref(null);
const loading = ref(true);
const { error, guard } = useGuard();
let seq = 0; // descarta respuestas de un periodo anterior que llegan tarde

// El periodo filtra todo lo de abajo; mientras recarga, los gráficos conservan su aspecto a menor opacidad.
function load() {
    const mine = ++seq;
    loading.value = true;
    return guard(async () => {
        const [a, b, c] = await Promise.all([api.reportCashflow(from.value, to.value), api.reportNetworth(from.value, to.value), api.reportCategories(from.value, to.value)]);
        if (mine !== seq) return;
        [cashflow.value, networth.value, categories.value] = [a, b, c];
    }).finally(() => {
        if (mine === seq) loading.value = false;
    });
}
watch([months, () => finance.version], load, { immediate: true });

const withYear = computed(() => months.value > 12);
const flowSeries = [
    { name: 'Ingresos', color: 'var(--chart-income)' },
    { name: 'Gastos', color: 'var(--chart-expense)' },
];
const flowItems = computed(() => cashflow.value.months.map(m => ({ label: monthShort(m.month, withYear.value), values: [m.income, m.expense] })));
const sum = key => cashflow.value.months.reduce((s, m) => s + m[key], 0);
const worthPoints = computed(() => networth.value.months.map(m => ({ label: monthShort(m.month, withYear.value), value: m.value })));
const categoryItems = computed(() => {
    const items = categories.value.items.map(c => ({
        key: c.category_id, name: c.name, value: c.spent, color: c.color,
        children: [...(c.own && c.children.length ? [{ key: `own-${c.category_id}`, name: `${c.name} (general)`, value: c.own }] : []), ...c.children.map(s => ({ key: s.category_id, name: s.name, value: s.spent }))],
    }));
    if (categories.value.uncategorized) items.push({ key: 'none', name: 'Sin categoría', value: categories.value.uncategorized, color: 'var(--line-strong)', children: [] });
    return items.sort((a, b) => b.value - a.value);
});
</script>

<style scoped lang="scss">
@use '../../styles/tokens' as *;

.toolbar {
    button.on {
        border-color: var(--accent);
        font-weight: 600;
        @include tint(8%);
    }
}
.charts {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: var(--s-4);
    transition: opacity var(--t-base) var(--ease);

    &.stale {
        opacity: 0.55;
    }
    .wide {
        grid-column: 1 / -1;
    }
}
.totals {
    margin: var(--s-3) 0 0;

    strong {
        color: var(--text);
    }
}

@media (max-width: $breakpoint-drawer) {
    .charts {
        grid-template-columns: 1fr;
    }
}
.views {
    display: flex;
    flex-wrap: wrap;
    gap: 4px;
    margin-bottom: var(--s-3);

    button {
        padding: 3px 8px;
        font-size: 12px;

        &.on {
            border-color: var(--accent);
            font-weight: 600;
        }
    }
}
</style>
