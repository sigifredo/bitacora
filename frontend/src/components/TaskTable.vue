<template>
    <table class="grid tasks">
        <thead>
            <tr>
                <th class="check"><span class="sr-only">Completar</span></th>
                <th v-for="c in shown" :key="c.key" tabindex="0" :aria-sort="ariaSort(c.key)" @click="sort(c.key)" @keydown.enter.prevent="sort(c.key)" @keydown.space.prevent="sort(c.key)">{{ c.label }}{{ arrow(c.key) }}</th>
            </tr>
        </thead>
        <tbody>
            <tr v-for="t in rows" :key="t.id" tabindex="0" :class="{ done: t.is_closed }" @click="emit('open', t)" @keydown.enter.self.prevent="emit('open', t)" @keydown.space.self.prevent="emit('open', t)">
                <td class="check" @click.stop>
                    <input type="checkbox" :checked="!!t.is_closed" :disabled="!!t.is_closed || completing.has(t.id)" :aria-label="t.is_closed ? `${t.title}: completada` : `Completar ${t.title}`" @click.prevent="completeTask(t, { open: x => emit('open', x) })" />
                </td>
                <td v-for="c in shown" :key="c.key" :class="[c.key, { overdue: c.key === 'due_date' && isOverdue(t) }]">
                    <template v-if="c.key === 'title'">{{ t.title }}</template>
                    <template v-else-if="c.key === 'project_name'">{{ t.project_name }}</template>
                    <template v-else-if="c.key === 'phase' || c.key === 'phase_name'"><span class="dot" :style="{ background: t.phase_color }" />{{ t.phase_name }}</template>
                    <template v-else-if="c.key === 'assignee'">{{ t.assignee_name ?? '' }}</template>
                    <span v-else-if="c.key === 'priority'" class="badge" :class="`prio-${t.priority}`">{{ PRIORITY[t.priority] }}</span>
                    <template v-else-if="c.key === 'created_at'">{{ formatDate(t.created_at.slice(0, 10)) }}</template>
                    <template v-else-if="c.key === 'due_date'">{{ formatDate(t.due_date) }}</template>
                </td>
            </tr>
            <tr v-if="!rows.length" class="empty">
                <td :colspan="shown.length + 1" class="muted">{{ empty }}</td>
            </tr>
        </tbody>
    </table>
</template>

<script setup>
import { computed } from 'vue';
import { PRIORITY, auth } from '../store.js';
import { formatDate, isOverdue } from '../dates.js';
import { completeTask, completing } from '../composables/useCompleteTask.js';

const props = defineProps({
    rows: { type: Array, required: true },
    /** `{ key, label }`; la de responsable se omite si hay un solo usuario activo. */
    columns: { type: Array, required: true },
    sort: { type: Function, required: true },
    arrow: { type: Function, required: true },
    ariaSort: { type: Function, required: true },
    empty: { type: String, default: 'Sin tareas.' },
});
const emit = defineEmits(['open']);

const shown = computed(() => props.columns.filter(c => c.key !== 'assignee' || auth.multiuser));
</script>

<style scoped lang="scss">
@use '../styles/tokens' as *;

.tasks {
    .check {
        width: 1%;
        cursor: default;
    }
    .check input {
        width: 16px;
        height: 16px;
        margin: 0;
        vertical-align: middle;
    }
    tr.done td.title {
        color: var(--muted);
        text-decoration: line-through;
    }
}

// En un teléfono cada tarea es un bloque: casilla y título arriba, el resto en una línea debajo. Los encabezados
// quedan como fichas para ordenar.
@media (max-width: $breakpoint-compact) {
    .tasks {
        display: block;
        white-space: normal;

        thead,
        tbody {
            display: block;
        }
        thead tr {
            display: flex;
            flex-wrap: wrap;
        }
        th {
            border: 0;
            padding: 6px 8px;

            &.check {
                display: none;
            }
        }
        tbody tr {
            display: flex;
            flex-wrap: wrap;
            align-items: center;
            column-gap: var(--s-2);
            padding: var(--s-2) var(--s-3);
            border-top: 1px solid var(--line);
        }
        td {
            display: block;
            padding: 0;
            border: 0;
            font-size: 12px;

            &:empty {
                display: none;
            }
            &.check {
                width: 22px;
            }
            &.title {
                flex: 0 0 calc(100% - 22px - var(--s-2));
                font-size: 14px;
            }
            // La segunda línea empieza alineada con el título.
            &.title + td {
                margin-left: calc(22px + var(--s-2));
            }
            // Sin encabezados de columna, dos fechas se confunden: queda la límite, rotulada.
            &.created_at {
                display: none;
            }
            &.due_date::before {
                content: 'Vence ';
            }
        }
        tr.empty td {
            font-size: 14px;
        }
    }
}
</style>
