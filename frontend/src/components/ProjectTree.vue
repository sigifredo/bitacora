<template>
    <ul class="tree">
        <li v-for="p in shown(parentId)" :key="p.id">
            <div class="tree-row">
                <button class="caret" :class="{ hidden: !shown(p.id).length }" :aria-label="`${collapsed.has(p.id) ? 'Expandir' : 'Contraer'} ${p.name}`" :aria-expanded="!collapsed.has(p.id)" @click="toggle(p.id)">{{ collapsed.has(p.id) ? '▸' : '▾' }}</button>
                <router-link :to="`/projects/${p.id}`" active-class="active" :class="{ archived: p.status === 'archived' }">
                    {{ p.name }}
                </router-link>
            </div>
            <ProjectTree v-if="!collapsed.has(p.id)" :parent-id="p.id" />
        </li>
    </ul>
    <button v-if="parentId === null && closedCount" type="button" class="link show-closed" :aria-pressed="showClosed" @click="toggleClosed">
        {{ showClosed ? 'Ocultar cerrados' : `Mostrar cerrados (${closedCount})` }}
    </button>
</template>

<script setup>
import { computed } from 'vue';
import { useRoute } from 'vue-router';
import { store } from '../store.js';
import { useCollapsed } from '../composables/useCollapsed.js';

defineProps({ parentId: { type: Number, default: null } });
const { collapsed, toggle, showClosed, toggleClosed } = useCollapsed();
const route = useRoute();

const isClosed = p => p.status === 'completed' || p.status === 'archived';
// El proyecto abierto y sus ancestros se muestran aunque estén cerrados.
const openPath = computed(() => new Set(route.path.startsWith('/projects/') ? store.path(route.params.id).map(p => p.id) : []));
const shown = id => store.children(id).filter(p => showClosed.value || !isClosed(p) || openPath.value.has(p.id));
const closedCount = computed(() => store.projects.filter(isClosed).length);
</script>

<style scoped lang="scss">
@use '../styles/tokens' as *;

.tree {
    list-style: none;
    margin: 0;
    padding: 0;

    .tree {
        padding-left: 14px;
    }

    .tree-row {
        display: flex;
        align-items: center;

        a {
            flex: 1;
            padding: 3px 6px;
            border-radius: var(--radius-row);
            color: var(--text);
            overflow: hidden;
            text-overflow: ellipsis;
            white-space: nowrap;

            &:hover {
                background: color-mix(in srgb, var(--line) 55%, transparent);
                text-decoration: none;
            }
            &.active {
                background: var(--line);
                font-weight: 600;
            }
            &.archived {
                opacity: 0.55;
            }
        }
    }

    .caret {
        width: 18px;
        padding: 0;
        border: 0;
        background: none;
        color: var(--muted);

        &.hidden {
            visibility: hidden;
        }
    }
}

.show-closed {
    margin: var(--s-2) 0 0 24px;
    font-size: 12px;
    color: var(--muted);
}
</style>
