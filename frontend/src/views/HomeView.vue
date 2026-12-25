<template>
    <h1>Tareas</h1>
    <p v-if="error" class="error">{{ error }}</p>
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
        <select v-if="auth.multiuser" v-model="filterAssignee">
            <option value="">Todos los responsables</option>
            <option value="none">Sin asignar</option>
            <option v-for="u in auth.users" :key="u.id" :value="u.id">{{ u.username }}</option>
        </select>
        <span class="muted">{{ rows.length }} tareas</span>
    </div>
    <p v-if="inactiveCount" class="muted inactive-note">
        {{ showInactive ? 'Se incluyen' : 'Se ocultan' }} {{ inactiveCount }} {{ inactiveCount === 1 ? 'tarea' : 'tareas' }} de proyectos en pausa o cerrados ·
        <button type="button" class="link" :aria-pressed="showInactive" @click="showInactive = !showInactive">{{ showInactive ? 'Ocultar' : 'Mostrar' }}</button>
    </p>
    <TaskTable :rows="rows" :columns="columns" :sort="sort" :arrow="arrow" :aria-sort="ariaSort" :empty="loading ? 'Cargando…' : 'No hay tareas pendientes.'" @open="open" />

    <TaskModal v-if="modal" :task="modal.task" :phases="modal.phases" :project-id="modal.task.project_id" @close="modal = null" @saved="changed" @deleted="changed" />
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue';
import { auth, store, taskForm } from '../store.js';
import { api } from '../api.js';
import { useGuard } from '../composables/useGuard.js';
import { TASK_SORTERS, compare, useTaskTable } from '../composables/useTaskTable.js';
import TaskModal from '../components/TaskModal.vue';
import TaskTable from '../components/TaskTable.vue';

const tasks = ref([]);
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
const showInactive = ref(false);
const inactiveCount = computed(() => tasks.value.filter(t => !store.isActive(t.project_id)).length);
// Lo pendiente de proyectos en pausa o cerrados (o dentro de uno) no se mezcla con lo que hay que hacer.
const visible = computed(() => (showInactive.value ? tasks.value : tasks.value.filter(t => store.isActive(t.project_id))));
const {
    search,
    assignee: filterAssignee,
    rows,
    sort,
    arrow,
    ariaSort,
} = useTaskTable(visible, {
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
    const ids = new Set(visible.value.map(t => t.project_id));
    return store.projects.filter(p => ids.has(p.id));
});

// Las fases son por proyecto: se filtra por nombre, que se repite entre proyectos hermanos.
const phaseNames = computed(() => [...new Set(visible.value.map(t => t.phase_name))].sort((a, b) => compare(a.toLowerCase(), b.toLowerCase())));
</script>

<style scoped>
.inactive-note {
    margin: 0 0 var(--s-2);
    font-size: 12px;
}
</style>
