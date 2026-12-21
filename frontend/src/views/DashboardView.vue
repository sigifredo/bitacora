<template>
    <header class="page-head">
        <h1>Inicio</h1>
        <div class="actions">
            <button :disabled="!finance.activeAccounts.length" @click="finance.compose()">+ Movimiento</button>
        </div>
    </header>
    <p v-if="error" class="error">{{ error }}</p>

    <div class="dash">
        <template v-if="hasAccounts">
            <ChartCard class="worth" title="Patrimonio neto" subtitle="Cuentas activas; las deudas restan">
                <div class="hero">
                    <strong class="amount" :class="{ neg: finance.netWorth < 0 }">{{ formatMoney(finance.netWorth) }}</strong>
                    <span v-if="delta !== null" class="delta muted">{{ delta >= 0 ? '+' : '−' }}{{ formatMoney(Math.abs(delta)) }} vs. hace 5 meses</span>
                </div>
                <Sparkline v-if="worthValues.length > 1" :values="worthValues" color="var(--chart-net)" label="Patrimonio neto de los últimos 6 meses" :width="240" />
                <router-link to="/finanzas" class="more">Ver cuentas</router-link>
            </ChartCard>

            <ChartCard class="flow" title="Ingresos y gastos" subtitle="Últimos 6 meses, sin contar transferencias">
                <ColumnChart v-if="flow" :items="flowItems" :series="flowSeries" :format="formatMoney" label="Ingresos y gastos de los últimos 6 meses" :height="190" />
                <p v-if="flow" class="muted this-month">
                    {{ monthLabel(month) }}: ingresos <strong class="amount">{{ formatMoney(flow.months.at(-1).income) }}</strong> · gastos <strong class="amount">{{ formatMoney(flow.months.at(-1).expense) }}</strong>
                </p>
                <router-link to="/finanzas/reportes" class="more">Ver reportes</router-link>
            </ChartCard>

            <ChartCard title="Presupuesto del mes" :subtitle="monthLabel(month)">
                <ul v-if="budgetRows.length" class="meters">
                    <li v-for="r in budgetRows" :key="r.category_id">
                        <div class="line"><span>{{ r.name }}</span><span class="amount" :class="{ neg: r.available < 0 }">{{ formatMoney(r.spent) }} <small class="muted">de {{ formatMoney(r.budget + r.carry) }}</small></span></div>
                        <ProgressBar :value="r.spent" :max="r.budget + r.carry" :label="`Gastado de ${r.name}`" />
                    </li>
                </ul>
                <p v-else class="muted">Aún no hay límites para este mes. Fíjalos en «Presupuesto».</p>
                <router-link to="/finanzas/presupuesto" class="more">Ver presupuesto</router-link>
            </ChartCard>

            <ChartCard title="Próximos pagos" subtitle="Recurrentes y cuotas de préstamos, vencidos y de los próximos 7 días">
                <ul v-if="upcoming.length" class="list">
                    <li v-for="r in upcoming" :key="r.key">
                        <span class="when" :class="{ late: r.date <= todayStr }">{{ whenText(r.date) }}</span>
                        <router-link v-if="r.to" :to="r.to" class="what">{{ r.title }}</router-link>
                        <span v-else class="what">{{ r.title }}</span>
                        <span class="amount" :class="{ pos: r.income }">{{ r.income ? '' : '−' }}{{ formatMoney(r.amount) }}</span>
                    </li>
                </ul>
                <p v-else class="muted">Nada por pagar en los próximos días.</p>
                <router-link to="/finanzas/recurrentes" class="more">Ver recurrentes</router-link>
            </ChartCard>

            <ChartCard v-if="finance.goals.length" title="Metas de ahorro" subtitle="Las más avanzadas sin cumplir">
                <ul class="meters">
                    <li v-for="g in goals" :key="g.id">
                        <div class="line"><router-link to="/finanzas/metas">{{ g.name }}</router-link><span class="amount">{{ formatMoney(g.saved) }} <small class="muted">de {{ formatMoney(g.target_amount) }}</small></span></div>
                        <ProgressBar :value="g.saved" :max="g.target_amount" :label="`Avance de ${g.name}`" />
                    </li>
                </ul>
                <router-link to="/finanzas/metas" class="more">Ver metas</router-link>
            </ChartCard>

            <ChartCard v-if="cards.length" title="Tarjetas de crédito" subtitle="Lo que falta por pagar del último corte">
                <ul class="list">
                    <li v-for="c in cards" :key="c.account.id">
                        <router-link :to="`/finanzas/cuentas/${c.account.id}`" class="what">{{ c.account.name }}</router-link>
                        <span class="muted">{{ c.status.payment_date && c.status.due_amount > 0 ? whenText(c.status.payment_date) : `usado ${formatMoney(c.status.used)}` }}</span>
                        <span class="amount" :class="{ neg: c.status.due_amount > 0 && c.status.payment_date && c.status.payment_date < todayStr }">{{ formatMoney(c.status.due_amount ?? c.status.used) }}</span>
                    </li>
                </ul>
            </ChartCard>
        </template>
        <section v-else class="onboarding">
            <h3>Empieza con tus finanzas</h3>
            <p class="muted">Crea tu primera cuenta (una cuenta de ahorros, tu efectivo o una tarjeta) y registra movimientos para ver aquí tu patrimonio, el flujo del mes y el presupuesto.</p>
            <router-link to="/finanzas" class="button-link">Crear una cuenta</router-link>
        </section>

        <ChartCard title="Tareas por atender" subtitle="Vencidas y de los próximos 7 días">
            <ul v-if="dueTasks.length" class="list">
                <li v-for="t in dueTasks" :key="t.id" class="task">
                    <span class="when" :class="{ late: overdue(t) }">{{ whenText(t.due_date) }}</span>
                    <span class="what"><router-link :to="`/projects/${t.project_id}`">{{ t.title }}</router-link><small class="muted">{{ t.project_name }}</small></span>
                </li>
            </ul>
            <p v-else class="muted">No tienes tareas vencidas ni con fecha en los próximos 7 días.</p>
            <router-link to="/pendientes" class="more">Ver tareas pendientes</router-link>
        </ChartCard>

        <ChartCard title="Proyectos activos" subtitle="Progreso de las tareas, con subproyectos">
            <ul v-if="projects.length" class="meters">
                <li v-for="p in projects" :key="p.id">
                    <div class="line"><router-link :to="`/projects/${p.id}`">{{ p.name }}</router-link><small class="muted">{{ p.total_done_count }}/{{ p.total_task_count }}</small></div>
                    <ProgressBar :value="p.total_done_count" :max="p.total_task_count" :label="`Progreso de ${p.name}`" />
                </li>
            </ul>
            <p v-else class="muted">No hay proyectos activos. Crea uno con «+» en la barra lateral.</p>
        </ChartCard>
    </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue';
import ChartCard from '../components/charts/ChartCard.vue';
import ColumnChart from '../components/charts/ColumnChart.vue';
import ProgressBar from '../components/ProgressBar.vue';
import Sparkline from '../components/charts/Sparkline.vue';
import { api } from '../api.js';
import { addDays, currentMonth, daysUntil, isOverdue as overdue, monthLabel, monthShort, shiftMonth, today } from '../dates.js';
import { formatMoney } from '../money.js';
import { finance, store } from '../store.js';
import { useGuard } from '../composables/useGuard.js';

const month = currentMonth();
const todayStr = today();
const flow = ref(null);
const worth = ref(null);
const budget = ref(null);
const cards = ref([]);
const loans = ref([]); // próxima cuota de cada préstamo con tabla de amortización
const tasks = ref([]);
const { error, guard } = useGuard();

const hasAccounts = computed(() => finance.activeAccounts.length > 0);

// Cada bloque se pide aparte: uno que falle no deja en blanco el resto del tablero.
async function load() {
    const first = shiftMonth(month, -5);
    const jobs = [
        api.pendingTasks().then(r => (tasks.value = r)),
        ...(hasAccounts.value
            ? [
                  api.reportCashflow(first, month).then(r => (flow.value = r)),
                  api.reportNetworth(first, month).then(r => (worth.value = r)),
                  api.budgets(month).then(r => (budget.value = r)),
                  Promise.all(
                      finance.activeAccounts
                          .filter(a => a.type === 'loan')
                          .map(a => api.loanSchedule(a.id).then(s => ({ account: a, next: s.next, total: s.rows.length })).catch(() => null))
                  ).then(r => (loans.value = r.filter(l => l?.next))),
                  Promise.all(finance.activeAccounts.filter(a => a.type === 'credit_card').map(async account => ({ account, status: await api.accountCard(account.id, todayStr) }))).then(r => (cards.value = r)),
              ]
            : []),
    ];
    const results = await Promise.allSettled(jobs);
    const failed = results.find(r => r.status === 'rejected');
    if (failed) throw failed.reason;
}
onMounted(() => guard(load));
watch(() => finance.version, () => guard(load));

const flowSeries = [
    { name: 'Ingresos', color: 'var(--chart-income)' },
    { name: 'Gastos', color: 'var(--chart-expense)' },
];
const flowItems = computed(() => flow.value.months.map(m => ({ label: monthShort(m.month), values: [m.income, m.expense] })));
const worthValues = computed(() => worth.value?.months.map(m => m.value) ?? []);
const delta = computed(() => (worthValues.value.length > 1 ? worthValues.value.at(-1) - worthValues.value[0] : null));

// Las categorías con límite, de la más cerca de agotarse a la más holgada.
const budgetRows = computed(() =>
    (budget.value?.items ?? [])
        .filter(i => i.budget !== null && i.budget + i.carry > 0)
        .sort((a, b) => b.spent / (b.budget + b.carry) - a.spent / (a.budget + a.carry))
        .slice(0, 5)
);

// Recurrentes y cuotas de préstamos que vencen en la semana (o ya vencieron), en un solo orden.
const upcoming = computed(() => {
    const limit = addDays(todayStr, 7);
    const items = [
        ...finance.recurring
            .filter(r => !r.finished && r.next_date <= limit)
            .map(r => ({ key: `r${r.id}`, date: r.next_date, title: recurringTitle(r), amount: r.amount, income: r.type === 'income', to: null })),
        ...loans.value
            .filter(l => l.next.date <= limit)
            .map(l => ({ key: `l${l.account.id}`, date: l.next.date, title: `Cuota ${l.next.n}/${l.total} · ${l.account.name}`, amount: l.next.payment, income: false, to: `/finanzas/cuentas/${l.account.id}` })),
    ];
    return items.sort((a, b) => a.date.localeCompare(b.date)).slice(0, 6);
});
const recurringTitle = r => (r.type === 'transfer' ? `Transferencia a ${r.to_account_name}` : r.payee || r.category_name || 'Sin nombre');
const goals = computed(() => finance.goals.filter(g => g.remaining > 0).sort((a, b) => b.percent - a.percent).slice(0, 4));

const dueTasks = computed(() => {
    const limit = addDays(todayStr, 7);
    return tasks.value.filter(t => t.due_date && t.due_date <= limit).sort((a, b) => a.due_date.localeCompare(b.due_date)).slice(0, 6);
});
const projects = computed(() => store.children(null).filter(p => p.status === 'active' && p.total_task_count > 0).slice(0, 6));

function whenText(date) {
    const d = daysUntil(date);
    if (d === 0) return 'hoy';
    if (d === 1) return 'mañana';
    return d > 0 ? `en ${d} días` : `hace ${-d} ${d === -1 ? 'día' : 'días'}`;
}
</script>

<style scoped lang="scss">
@use '../styles/tokens' as *;

.dash {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(380px, 1fr));
    gap: var(--s-4);
    align-items: start;
}
.worth {
    .hero {
        display: flex;
        flex-direction: column;
        margin-bottom: var(--s-3);

        strong {
            font-size: 48px;
            line-height: 1.1;
            letter-spacing: -0.03em;
            text-align: left;
        }
    }
    .delta {
        font-size: 12px;
    }
}
.this-month {
    margin: var(--s-2) 0 0;

    strong {
        color: var(--text);
    }
}
.more {
    display: inline-block;
    margin-top: var(--s-3);
    font-size: 12px;
}
.meters,
.list {
    list-style: none;
    margin: 0;
    padding: 0;
    display: grid;
    gap: var(--s-3);
}
.meters .line {
    display: flex;
    justify-content: space-between;
    gap: var(--s-3);
    margin-bottom: 4px;
}
.list li {
    display: grid;
    grid-template-columns: 90px 1fr auto;
    align-items: baseline;
    gap: var(--s-2);

    .when {
        color: var(--muted);
        font-size: 12px;

        &.late {
            color: var(--danger);
            font-weight: 600;
        }
    }
    .what {
        min-width: 0;
        overflow: hidden;
        text-overflow: ellipsis;
        white-space: nowrap;
    }
    &.task {
        grid-template-columns: 90px 1fr;

        .what {
            display: flex;
            flex-direction: column;
        }
    }
}
.onboarding {
    @include panel(var(--radius-panel));
    grid-column: span 2;
    padding: var(--s-5);

    h3 {
        margin: 0 0 var(--s-2);
    }
    .button-link {
        display: inline-block;
        padding: 6px 12px;
        border-radius: var(--radius-control);
        background: var(--accent);
        color: var(--on-accent);
        font-weight: 500;

        &:hover {
            text-decoration: none;
        }
    }
}

@media (max-width: $breakpoint-drawer) {
    .onboarding {
        grid-column: auto;
    }
}
</style>
