<template>
    <div class="toolbar">
        <input v-model="search" placeholder="Buscar tarea…" />
        <select v-model="filterPhase">
            <option value="">Todas las fases</option>
            <option v-for="f in phases" :key="f.id" :value="f.id">{{ f.name }}</option>
        </select>
        <select v-if="auth.multiuser" v-model="filterAssignee">
            <option value="">Todos los responsables</option>
            <option value="none">Sin asignar</option>
            <option v-for="u in auth.users" :key="u.id" :value="u.id">{{ u.username }}</option>
        </select>
        <span class="muted">{{ rows.length }} tareas</span>
    </div>
    <TaskTable :rows="rows" :columns="columns" :sort="sort" :arrow="arrow" :aria-sort="ariaSort" @open="t => emit('open', t)" />
</template>

<script setup>
import { computed, ref } from 'vue';
import TaskTable from './TaskTable.vue';
import { auth } from '../store.js';
import { TASK_SORTERS, useTaskTable } from '../composables/useTaskTable.js';

const props = defineProps({ phases: Array, tasks: Array, showProject: Boolean });
const emit = defineEmits(['open']);

const filterPhase = ref('');
const columns = computed(() => [
    { key: 'title', label: 'Tarea' },
    ...(props.showProject ? [{ key: 'project_name', label: 'Proyecto' }] : []),
    { key: 'phase', label: 'Fase' },
    { key: 'assignee', label: 'Responsable' },
    { key: 'priority', label: 'Prioridad' },
    { key: 'due_date', label: 'Fecha límite' },
]);
const phaseIndex = computed(() => Object.fromEntries(props.phases.map((f, i) => [f.id, i])));
const { search, assignee: filterAssignee, rows, sort, arrow, ariaSort } = useTaskTable(() => props.tasks, {
    sortKey: 'phase',
    sorters: { ...TASK_SORTERS, phase: t => phaseIndex.value[t.phase_id] ?? 999 },
    matches: t => !filterPhase.value || t.phase_id === filterPhase.value,
});
</script>
