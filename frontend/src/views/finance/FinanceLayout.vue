<template>
    <nav class="tabs" aria-label="Secciones de finanzas">
        <router-link v-for="t in tabs" :key="t.to" :to="t.to" :class="{ active: isActive(t) }" :aria-current="isActive(t) ? 'page' : undefined">
            {{ t.label }} <span v-if="t.count" class="due-count" :title="`${t.count} por registrar`">{{ t.count }}</span>
        </router-link>
    </nav>
    <router-view :key="$route.path" />
</template>

<script setup>
import { computed } from 'vue';
import { useRoute } from 'vue-router';
import { finance } from '../../store.js';

const route = useRoute();

// `also`: rutas que no tienen pestaña propia y se consideran parte de esta.
const tabs = computed(() => [
    { to: '/finanzas', label: 'Cuentas', also: ['/finanzas/cuentas/'] },
    { to: '/finanzas/movimientos', label: 'Movimientos' },
    { to: '/finanzas/presupuesto', label: 'Presupuesto', also: ['/finanzas/categorias'] },
    { to: '/finanzas/recurrentes', label: 'Recurrentes', count: finance.dueRecurring.length },
    { to: '/finanzas/metas', label: 'Metas' },
    { to: '/finanzas/reportes', label: 'Reportes' },
]);
const isActive = t => route.path === t.to || !!t.also?.some(p => route.path.startsWith(p));
</script>

<style scoped lang="scss">
@use '../../styles/tokens' as *;

.tabs {
    display: flex;
    gap: var(--s-1);
    border-bottom: 1px solid var(--line);
    margin-bottom: var(--s-4);
    padding-bottom: var(--s-2);
    overflow-x: auto;

    a {
        display: flex;
        align-items: center;
        gap: 6px;
        flex: none;
        padding: 6px 12px;
        border: 1px solid transparent;
        border-radius: var(--radius-control);
        color: var(--muted);
        font-weight: 500;

        &:hover {
            color: var(--text);
            text-decoration: none;
        }
        &.active {
            background: var(--panel);
            border-color: var(--line);
            color: var(--text);
            font-weight: 600;
            box-shadow: inset 0 -2px 0 var(--accent);
        }
    }
}
</style>
