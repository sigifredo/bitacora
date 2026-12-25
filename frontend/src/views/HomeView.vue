<template>
    <h1>Tareas</h1>
    <p v-if="error" class="error">{{ error }}</p>
    <section v-if="payments.items.value.length" class="payments">
        <h2>Pagos por registrar</h2>
        <ul>
            <li v-for="p in payments.items.value" :key="p.key">
                <span class="when" :class="{ late: p.date <= todayStr }">{{ relativeDay(p.date) }}</span>
                <router-link :to="p.to" class="what">{{ p.title }}</router-link>
                <span class="amount" :class="{ pos: p.income }">{{ p.income ? '' : '−' }}{{ formatMoney(p.amount) }}</span>
            </li>
        </ul>
    </section>
    <div class="toolbar">
        <input v-model="search" placeholder="Buscar tarea…" />
        <select v-model="filterProject">
            <option value="">Todos los proyectos</option>
            <option v-for="p in projects" :key="p.id" :value="p.id">{{ p.name }}</option>
        </select>
        <select v-model="filterPhase">
            <option value="">Todas las fases</option>
            <option v-for="n in phaseNames" :key="n" :value="n">{{ n }}</option>
        </select>
        <select v-model="filterAssignee">
            <option value="">Todos los responsables</option>
            <option value="none">Sin asignar</option>
            <option v-for="u in auth.users" :key="u.id" :value="u.id">{{ u.username }}</option>
        </select>
        <span class="muted">{{ rows.length }} tareas</span>
    </div>
    <table class="grid">
        <thead>
            <tr>
                <th v-for="c in columns" :key="c.key" tabindex="0" :aria-sort="ariaSort(c.key)" @click="sort(c.key)" @keydown.enter.prevent="sort(c.key)" @keydown.space.prevent="sort(c.key)">{{ c.label }}{{ arrow(c.key) }}</th>
            </tr>
        </thead>
        <tbody>
            <tr v-for="t in rows" :key="t.id" tabindex="0" @click="open(t)" @keydown.enter.self.prevent="open(t)" @keydown.space.self.prevent="open(t)">
                <td>{{ t.title }}</td>
                <td>{{ t.project_name }}</td>
                <td><span class="dot" :style="{ background: t.phase_color }" />{{ t.phase_name }}</td>
                <td>{{ t.assignee_name ?? '' }}</td>
                <td>
                    <span class="badge" :class="`prio-${t.priority}`">{{ PRIORITY[t.priority] }}</span>
                </td>
                <td>{{ t.created_at.slice(0, 10) }}</td>
                <td :class="{ overdue: overdue(t) }">{{ t.due_date ?? '' }}</td>
            </tr>
            <tr v-if="!rows.length">
                <td :colspan="columns.length" class="muted">{{ loading ? 'Cargando…' : 'No hay tareas pendientes.' }}</td>
            </tr>
        </tbody>
    </table>

    <TaskModal v-if="modal" :task="modal.task" :phases="modal.phases" :project-id="modal.task.project_id" @close="modal = null" @saved="changed" @deleted="changed" />

    <h2 class="section-title">Proyectos</h2>
    <p v-if="!roots.length" class="muted">Aún no hay proyectos. Crea el primero con «+» en la barra lateral.</p>
    <div class="cards-grid">
        <router-link v-for="p in roots" :key="p.id" :to="`/projects/${p.id}`" class="project-card">
            <h3>{{ p.name }}</h3>
            <span v-if="p.status !== 'active'" class="badge" :class="`st-${p.status}`">{{ STATUS[p.status] }}</span>
            <p class="muted">{{ p.description || 'Sin descripción' }}</p>
            <div class="progress"><div :style="{ width: pct(p) + '%' }" /></div>
            <small class="muted">{{ p.total_done_count }}/{{ p.total_task_count }} tareas · {{ store.children(p.id).length }} subproyectos</small>
        </router-link>
    </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue';
import { PRIORITY, STATUS, auth, finance, store, taskForm } from '../store.js';
import { api } from '../api.js';
import { isOverdue as overdue, relativeDay, today } from '../dates.js';
import { formatMoney } from '../money.js';
import { useGuard } from '../composables/useGuard.js';
import { useUpcomingPayments } from '../composables/useUpcomingPayments.js';
import { TASK_SORTERS, compare, useTaskTable } from '../composables/useTaskTable.js';
import TaskModal from '../components/TaskModal.vue';

const tasks = ref([]);
// Un `<td>` por columna, en este mismo orden (ver la fila de la tabla).
const columns = [
    { key: 'title', label: 'Tarea' },
    { key: 'project_name', label: 'Proyecto' },
    { key: 'phase_name', label: 'Fase' },
    { key: 'assignee', label: 'Responsable' },
    { key: 'priority', label: 'Prioridad' },
    { key: 'created_at', label: 'Creada' },
    { key: 'due_date', label: 'Fecha límite' },
];
const { error, guard } = useGuard();
const modal = ref(null); // { task, phases }
const loading = ref(true);
const filterProject = ref('');
const filterPhase = ref('');
const {
    search,
    assignee: filterAssignee,
    rows,
    sort,
    arrow,
    ariaSort,
} = useTaskTable(tasks, {
    sortKey: 'priority',
    sorters: { ...TASK_SORTERS, phase_name: t => t.phase_name.toLowerCase(), created_at: t => t.created_at },
    matches: t => (!filterProject.value || t.project_id === filterProject.value) && (!filterPhase.value || t.phase_name === filterPhase.value),
    tieBreak: (a, b) => compare(a.created_at, b.created_at) || a.id - b.id,
});

async function load() {
    try {
        tasks.value = await api.pendingTasks();
    } finally {
        loading.value = false;
    }
}
onMounted(() => guard(load));
watch(() => taskForm.version, () => guard(load));

// Recurrentes y cuotas de préstamos vencidos o de la semana, junto a las tareas (solo si el usuario usa finanzas).
const payments = useUpcomingPayments();
const todayStr = today();
watch(() => finance.version, () => payments.load().catch(() => {}), { immediate: true });

// El modal necesita las fases del proyecto de la tarea (cada proyecto tiene las suyas).
const open = t =>
    guard(async () => {
        modal.value = { task: t, phases: await api.phases(t.project_id) };
    });

const changed = () =>
    guard(async () => {
        modal.value = null;
        await Promise.all([load(), store.refresh()]);
    });

const projects = computed(() => {
    const ids = new Set(tasks.value.map(t => t.project_id));
    return store.projects.filter(p => ids.has(p.id));
});

// Las fases son por proyecto: se filtra por nombre, que se repite entre proyectos hermanos.
const phaseNames = computed(() => [...new Set(tasks.value.map(t => t.phase_name))].sort((a, b) => compare(a.toLowerCase(), b.toLowerCase())));

const roots = computed(() => store.children(null));
const pct = p => (p.total_task_count ? Math.round((p.total_done_count / p.total_task_count) * 100) : 0);
</script>

<style scoped lang="scss">
@use '../styles/tokens' as *;

.payments {
    @include panel(var(--radius-panel));
    padding: var(--s-4) var(--s-5);
    margin-bottom: var(--s-4);

    h2 {
        margin: 0 0 var(--s-3);
        font-size: 15px;
    }
    ul {
        list-style: none;
        margin: 0;
        padding: 0;
        display: grid;
        gap: var(--s-2);
    }
    li {
        display: grid;
        grid-template-columns: 100px 1fr auto;
        align-items: baseline;
        gap: var(--s-2);
    }
    .when {
        color: var(--muted);
        font-size: 12px;

        &.late {
            color: var(--danger);
            font-weight: 600;
        }
    }
}

.grid td.overdue {
    color: var(--danger);
    font-weight: 600;
}

.section-title {
    margin-top: 32px;
}

.cards-grid {
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
    gap: 14px;
    margin-top: 14px;
}

.project-card {
    @include panel;
    position: relative;
    display: flex;
    flex-direction: column;
    gap: 6px;
    padding: 14px;
    color: var(--text);

    &:hover {
        border-color: var(--line-strong);
        text-decoration: none;
    }

    h3 {
        margin: 0;
    }

    p {
        margin: 0;
        display: -webkit-box;
        -webkit-line-clamp: 2;
        -webkit-box-orient: vertical;
        overflow: hidden;
    }

    .progress {
        height: 6px;
        background: var(--line);
        border-radius: 3px;
        overflow: hidden;

        div {
            height: 100%;
            background: var(--accent);
            border-radius: 3px;
        }
    }
}

@media (max-width: $breakpoint-compact) {
    .cards-grid {
        grid-template-columns: 1fr;
    }
}
</style>
