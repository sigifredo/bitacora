<template>
    <h1>Hoy</h1>
    <p v-if="error" class="error">{{ error }}</p>

    <div class="today">
        <section class="card due">
            <header>
                <h2>Por atender</h2>
                <p class="muted">Lo vencido, lo de hoy y lo de los próximos 7 días</p>
            </header>
            <p v-if="!groups.length" class="muted">{{ loading ? 'Cargando…' : 'Nada pendiente para estos días.' }}</p>
            <template v-for="g in groups" :key="g.label">
                <h3 :class="{ late: g.late }">{{ g.label }}</h3>
                <ul>
                    <li v-for="row in g.rows" :key="row.key">
                        <template v-if="row.task">
                            <span class="lead"><input type="checkbox" :disabled="completing.has(row.task.id)" :aria-label="`Completar ${row.task.title}`" @click.prevent="completeTask(row.task, { open })" /></span>
                            <span class="what">
                                <button type="button" class="link title" @click="open(row.task)">{{ row.task.title }}</button>
                                <small class="muted"><span :class="{ late: g.late }">{{ whenText(row.date) }}</span> · {{ row.task.project_name }}</small>
                            </span>
                        </template>
                        <template v-else>
                            <span class="lead money" aria-hidden="true">$</span>
                            <span class="what">
                                <router-link :to="row.payment.to" class="title">{{ row.payment.title }}</router-link>
                                <small class="muted" :class="{ late: g.late }">{{ whenText(row.date) }}</small>
                            </span>
                            <span class="amount" :class="{ pos: row.payment.income }">{{ row.payment.income ? '' : '−' }}{{ formatMoney(row.payment.amount) }}</span>
                            <button type="button" class="act" :disabled="busy" @click="resolve(row.payment)">{{ row.payment.kind === 'recurring' ? 'Registrar' : 'Pagar' }}</button>
                        </template>
                    </li>
                </ul>
            </template>
            <p v-if="hiddenTasks" class="muted note">
                {{ hiddenTasks }} {{ hiddenTasks === 1 ? 'tarea con fecha está' : 'tareas con fecha están' }} en proyectos en pausa o cerrados. <router-link to="/tareas">Ver tareas</router-link>
            </p>
        </section>

        <div class="side">
            <section v-if="hasAccounts" class="card">
                <header>
                    <h2>Este mes</h2>
                    <p class="muted">{{ monthLabel(month) }}</p>
                </header>
                <div class="stats">
                    <router-link to="/finanzas/reportes">
                        <span class="muted">Ingresos</span>
                        <strong class="amount pos">{{ flow ? formatMoney(flow.income) : '—' }}</strong>
                    </router-link>
                    <router-link to="/finanzas/movimientos?periodo=mes">
                        <span class="muted">Gastos</span>
                        <strong class="amount">{{ flow ? formatMoney(flow.expense) : '—' }}</strong>
                    </router-link>
                    <router-link to="/finanzas/presupuesto">
                        <span class="muted">Disponible del presupuesto</span>
                        <strong class="amount" :class="{ neg: available < 0 }">{{ available === null ? '—' : formatMoney(available) }}</strong>
                        <small v-if="budget && available === null" class="muted">Sin límites este mes</small>
                    </router-link>
                    <router-link to="/finanzas">
                        <span class="muted">Patrimonio neto</span>
                        <strong class="amount" :class="{ neg: finance.netWorth < 0 }">{{ formatMoney(finance.netWorth) }}</strong>
                        <small v-if="delta !== null" class="muted">{{ delta >= 0 ? '+' : '−' }}{{ formatMoney(Math.abs(delta)) }} en el mes</small>
                    </router-link>
                </div>
                <ul v-if="tight.length" class="meters">
                    <li v-for="r in tight" :key="r.category_id">
                        <div class="line"><span>{{ r.name }}</span><span class="amount" :class="{ neg: r.available < 0 }">{{ formatMoney(r.spent) }} <small class="muted">de {{ formatMoney(r.budget + r.carry) }}</small></span></div>
                        <ProgressBar :value="r.spent" :max="r.budget + r.carry" :label="`Gastado de ${r.name}`" />
                    </li>
                </ul>
            </section>
            <section v-else class="card">
                <h2>Empieza con tus finanzas</h2>
                <p class="muted">Crea tu primera cuenta (una cuenta de ahorros, tu efectivo o una tarjeta) y registra movimientos para ver aquí el mes y lo que hay por pagar.</p>
                <button class="primary" @click="creatingAccount = true">Crear una cuenta</button>
            </section>

            <section class="card">
                <header>
                    <h2>Proyectos activos</h2>
                    <p class="muted">Progreso de las tareas, con subproyectos</p>
                </header>
                <ul v-if="projects.length" class="meters">
                    <li v-for="p in projects" :key="p.id">
                        <div class="line"><router-link :to="`/projects/${p.id}`">{{ p.name }}</router-link><small class="muted">{{ p.total_done_count }}/{{ p.total_task_count }}</small></div>
                        <ProgressBar :value="p.total_done_count" :max="p.total_task_count" :label="`Progreso de ${p.name}`" />
                    </li>
                </ul>
                <p v-else class="muted">No hay proyectos activos con tareas.</p>
            </section>
        </div>
    </div>

    <AccountForm v-if="creatingAccount" @close="creatingAccount = false" @saved="creatingAccount = false" />
    <LoanPayment v-if="paying" :account="paying.account" :next="paying.next" :total="paying.total" @close="paying = null" @saved="paying = null" />
    <TaskModal v-if="modal" :task="modal.task" :phases="modal.phases" :project-id="modal.task.project_id" @close="modal = null" @saved="changed" @deleted="changed" />
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue';
import AccountForm from '../components/AccountForm.vue';
import LoanPayment from '../components/LoanPayment.vue';
import ProgressBar from '../components/ProgressBar.vue';
import TaskModal from '../components/TaskModal.vue';
import { api } from '../api.js';
import { addDays, currentMonth, monthLabel, relativeDay as whenText, shiftMonth, today } from '../dates.js';
import { formatMoney } from '../money.js';
import { finance, store, taskForm } from '../store.js';
import { completeTask, completing } from '../composables/useCompleteTask.js';
import { useGuard } from '../composables/useGuard.js';
import { toast } from '../composables/useToast.js';
import { useUpcomingPayments } from '../composables/useUpcomingPayments.js';

const month = currentMonth();
const todayStr = today();
const flow = ref(null); // { income, expense } del mes
const worth = ref(null);
const budget = ref(null);
const payments = useUpcomingPayments();
const tasks = ref([]);
const loading = ref(true);
const busy = ref(false);
const creatingAccount = ref(false);
const paying = ref(null); // { account, next, total } del préstamo cuya cuota se paga
const modal = ref(null); // { task, phases }
const { error, guard } = useGuard();

const hasAccounts = computed(() => finance.activeAccounts.length > 0);

// Cada bloque se pide aparte: uno que falle no deja en blanco el resto.
async function load() {
    const jobs = [
        api.pendingTasks().then(r => (tasks.value = r)),
        ...(hasAccounts.value
            ? [
                  api.reportCashflow(month, month).then(r => (flow.value = r.months.at(-1))),
                  api.reportNetworth(shiftMonth(month, -1), month).then(r => (worth.value = r.months)),
                  api.budgets(month).then(r => (budget.value = r)),
                  payments.load(),
              ]
            : []),
    ];
    const results = await Promise.allSettled(jobs);
    loading.value = false;
    const failed = results.find(r => r.status === 'rejected');
    if (failed) throw failed.reason;
}
onMounted(() => guard(load));
watch([() => finance.version, () => taskForm.version], () => guard(load));

const limit = addDays(todayStr, 7);
const dated = computed(() => tasks.value.filter(t => t.due_date && t.due_date <= limit));
const hiddenTasks = computed(() => dated.value.filter(t => !store.isActive(t.project_id)).length);

// Tareas y pagos en una sola lista por fecha, repartida en vencido, hoy y lo que viene.
const groups = computed(() => {
    const rows = [
        ...dated.value.filter(t => store.isActive(t.project_id)).map(task => ({ key: `t${task.id}`, date: task.due_date, task })),
        ...payments.items.value.map(payment => ({ key: payment.key, date: payment.date, payment })),
    ].sort((a, b) => a.date.localeCompare(b.date));
    return [
        { label: 'Vencido', late: true, rows: rows.filter(r => r.date < todayStr) },
        { label: 'Hoy', rows: rows.filter(r => r.date === todayStr) },
        { label: 'Próximos 7 días', rows: rows.filter(r => r.date > todayStr) },
    ].filter(g => g.rows.length);
});

/** Cada pago se resuelve sin salir: registrar la recurrente, pagar la cuota o transferir a la tarjeta. */
function resolve(p) {
    if (p.kind === 'loan') paying.value = p.loan;
    else if (p.kind === 'card') finance.compose(null, null, { type: 'transfer', toAccountId: p.account.id, amount: p.amount });
    else
        guard(async () => {
            busy.value = true;
            try {
                await api.confirmRecurring(p.recurring.id);
                await finance.changed();
                toast(`${p.title}: registrado`);
            } finally {
                busy.value = false;
            }
        });
}

// El modal necesita las fases del proyecto de la tarea.
const open = t =>
    guard(async () => {
        modal.value = { task: t, phases: await api.phases(t.project_id) };
    });
const changed = () =>
    guard(async () => {
        modal.value = null;
        await Promise.all([load(), store.refresh()]);
    });

const budgeted = computed(() => (budget.value?.items ?? []).filter(i => i.budget !== null && i.budget + i.carry > 0));
const available = computed(() => (budgeted.value.length ? budgeted.value.reduce((s, i) => s + i.budget + i.carry - i.spent, 0) : null));
// Solo las categorías excedidas o cerca del límite; el resto está en Presupuesto.
const tight = computed(() =>
    budgeted.value
        .filter(i => i.spent >= (i.budget + i.carry) * 0.8)
        .sort((a, b) => b.spent / (b.budget + b.carry) - a.spent / (a.budget + a.carry))
        .slice(0, 4)
);
const delta = computed(() => (worth.value?.length > 1 ? worth.value.at(-1).value - worth.value[0].value : null));
const projects = computed(() => store.children(null).filter(p => p.status === 'active' && p.total_task_count > 0).slice(0, 6));
</script>

<style scoped lang="scss">
@use '../styles/tokens' as *;

.today {
    display: grid;
    grid-template-columns: minmax(0, 3fr) minmax(0, 2fr);
    gap: var(--s-4);
    align-items: start;
}
.side {
    display: grid;
    gap: var(--s-4);
    min-width: 0;
}
.card {
    @include panel(var(--radius-panel));
    padding: var(--s-4) var(--s-5);
    min-width: 0;

    header {
        margin-bottom: var(--s-3);

        p {
            margin: 2px 0 0;
            font-size: 12px;
        }
    }
    h2 {
        margin: 0;
        font-size: 15px;
        line-height: 22px;
    }
}

ul {
    list-style: none;
    margin: 0;
    padding: 0;
}

.due {
    h3 {
        margin: var(--s-3) 0 0;
        padding-bottom: var(--s-1);
        border-bottom: 1px solid var(--line);
        color: var(--muted);
        font-size: 11px;
        font-weight: 500;
        letter-spacing: 0.06em;
        text-transform: uppercase;
    }
    li {
        display: flex;
        align-items: center;
        gap: var(--s-3);
        padding: var(--s-2) 0;
        border-bottom: 1px solid var(--line);
    }
    ul:last-of-type li:last-child {
        border-bottom: 0;
    }
    .lead {
        flex: none;
        width: 18px;
        text-align: center;

        input {
            width: 16px;
            height: 16px;
            margin: 0;
            vertical-align: middle;
        }
        &.money {
            color: var(--muted);
            font-family: var(--font-mono);
        }
    }
    .what {
        flex: 1;
        display: flex;
        flex-direction: column;
        align-items: flex-start;
        min-width: 0;
    }
    .title {
        min-height: 0;
        text-align: left;
        font-weight: 400;
        color: var(--text);
    }
    small {
        font-size: 12px;
    }
    .late {
        color: var(--danger);
        font-weight: 600;
    }
    .amount {
        flex: none;
    }
    .act {
        flex: none;
        min-width: 84px;
        padding: 3px 10px;
    }
    .note {
        margin: var(--s-3) 0 0;
        font-size: 12px;
    }
}

.stats {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: var(--s-3);

    a {
        display: flex;
        flex-direction: column;
        color: var(--text);
        min-width: 0;

        &:hover {
            text-decoration: none;

            > span {
                text-decoration: underline;
            }
        }
    }
    span,
    small {
        font-size: 12px;
    }
    strong {
        font-size: 18px;
        text-align: left;
        overflow-wrap: anywhere;
    }
}

.meters {
    display: grid;
    gap: var(--s-3);

    .stats + & {
        margin-top: var(--s-4);
    }
    .line {
        display: flex;
        justify-content: space-between;
        gap: var(--s-3);
        margin-bottom: 4px;
    }
}

@media (max-width: 1100px) {
    .today {
        grid-template-columns: minmax(0, 1fr);
    }
}

@media (max-width: $breakpoint-compact) {
    .card {
        padding: var(--s-3);
    }
    // El importe y el botón bajan a una segunda línea para que el título se lea entero.
    .due li {
        flex-wrap: wrap;

        .what {
            flex-basis: calc(100% - 18px - var(--s-3));
        }
        .amount {
            margin-left: auto;
        }
    }
}
</style>
