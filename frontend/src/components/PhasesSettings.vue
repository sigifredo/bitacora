<template>
    <div class="settings">
        <p class="muted">Arrastra o usa las flechas para reordenar. Una fase «cerrada» cuenta como trabajo terminado en el progreso del proyecto. Los subproyectos nuevos heredan estas fases.</p>
        <ul class="phase-list">
            <li v-for="(f, i) in rows" :key="f.id" draggable="true" @dragstart="dragIndex = i" @dragover.prevent @drop.prevent="reorder(dragIndex, i)">
                <span class="grip" aria-hidden="true">⠿</span>
                <button class="icon" :disabled="i === 0" :aria-label="`Subir fase ${f.name}`" @click="reorder(i, i - 1)">▲</button>
                <button class="icon" :disabled="i === rows.length - 1" :aria-label="`Bajar fase ${f.name}`" @click="reorder(i, i + 1)">▼</button>
                <input type="color" v-model="f.color" aria-label="Color de la fase" @change="save(f)" />
                <input class="name" v-model="f.name" aria-label="Nombre de la fase" @change="f.name.trim() && save(f)" />
                <span v-if="f.is_closed" class="closed-mark" title="Fase cerrada" aria-hidden="true">✓</span>
                <label class="inline"><input type="checkbox" v-model="f.is_closed" @change="save(f)" /> Cerrada</label>
                <span class="muted">{{ taskCount(f.id) }} {{ taskCount(f.id) === 1 ? 'tarea' : 'tareas' }}</span>
                <button class="danger" :aria-label="`Eliminar fase ${f.name}`" @click="askRemove(f)">Eliminar</button>
            </li>
        </ul>
        <form class="phase-new" @submit.prevent="add">
            <input type="color" v-model="draft.color" aria-label="Color de la nueva fase" />
            <span class="swatches">
                <button v-for="c in PHASE_COLORS" :key="c.value" type="button" class="icon swatch" :style="{ background: c.value }" :title="c.name" :aria-label="c.name" :aria-pressed="draft.color === c.value" @click="draft.color = c.value" />
            </span>
            <input class="name" v-model="draft.name" placeholder="Nueva fase…" aria-label="Nombre de la nueva fase" required maxlength="100" />
            <label class="inline"><input type="checkbox" v-model="draft.is_closed" /> Cerrada</label>
            <button class="primary">Añadir</button>
        </form>
        <p v-if="error" class="error">{{ error }}</p>
    </div>

    <Modal v-if="removing" :title="`Eliminar la fase «${removing.name}»`" :guard="false" @close="removing = null">
        <form @submit.prevent="confirmRemove">
            <template v-if="removing.count > 0">
                <p>La fase tiene {{ removing.count }} {{ removing.count === 1 ? 'tarea' : 'tareas' }}. Se moverán a la fase que elijas.</p>
                <label
                    >Fase destino
                    <select v-model="removing.moveTo" autofocus>
                        <option v-for="o in removing.options" :key="o.id" :value="o.id">{{ o.name }}</option>
                    </select>
                </label>
            </template>
            <p v-else>Se eliminará la fase. No tiene tareas.</p>
            <footer>
                <button type="button" @click="removing = null">Cancelar</button>
                <button class="danger solid">Eliminar</button>
            </footer>
        </form>
    </Modal>
</template>

<script setup>
import { reactive, ref, watch } from 'vue';
import { api } from '../api.js';
import { useGuard } from '../composables/useGuard.js';
import { toast } from '../composables/useToast.js';
import Modal from './Modal.vue';

const props = defineProps({ projectId: Number, phases: Array, tasks: Array });
const emit = defineEmits(['changed']);

const rows = reactive([]);
// Colores sugeridos para las fases: todos superan 3:1 contra --panel en claro y oscuro.
const PHASE_COLORS = [
    { name: 'Sepia', value: '#8a7e68' },
    { name: 'Cereza', value: '#c95d6f' },
    { name: 'Ocre', value: '#a9751b' },
    { name: 'Musgo', value: '#578d45' },
    { name: 'Pizarra', value: '#5384a8' },
    { name: 'Ciruela', value: '#ad68a2' },
];
const DEFAULT_COLOR = PHASE_COLORS[0].value;

const draft = reactive({ name: '', color: DEFAULT_COLOR, is_closed: false });
const dragIndex = ref(null);
const removing = ref(null); // { id, name, count, options, moveTo }
const { error, guard } = useGuard(() => emit('changed'));

watch(
    () => props.phases,
    v => rows.splice(0, rows.length, ...v.map(f => ({ ...f, is_closed: !!f.is_closed }))),
    { immediate: true },
);

const taskCount = id => props.tasks.filter(t => t.phase_id === id).length;

const save = f =>
    guard(async () => {
        await api.updatePhase(f.id, { name: f.name, color: f.color, is_closed: f.is_closed });
        toast('Fase guardada');
    });

const add = () =>
    guard(async () => {
        await api.createPhase(props.projectId, draft);
        toast('Fase añadida');
        Object.assign(draft, { name: '', color: DEFAULT_COLOR, is_closed: false });
    });

// Con tareas hay que elegir adónde van, en un selector.
function askRemove(f) {
    const options = rows.filter(x => x.id !== f.id);
    removing.value = { id: f.id, name: f.name, count: taskCount(f.id), options, moveTo: options[0]?.id ?? null };
}

function confirmRemove() {
    const { id, count, moveTo } = removing.value;
    removing.value = null;
    return guard(async () => {
        await api.deletePhase(id, count > 0 ? moveTo : null);
        toast('Fase eliminada');
    });
}

const reorder = (from, to) =>
    guard(async () => {
        dragIndex.value = null;
        if (from === null || from === to || to < 0 || to >= rows.length) return;
        const ids = rows.map(f => f.id);
        ids.splice(to, 0, ids.splice(from, 1)[0]);
        await api.reorderPhases(props.projectId, ids);
    });
</script>

<style scoped lang="scss">
@use '../styles/tokens' as *;

.settings {
    max-width: 760px;

    .phase-list {
        list-style: none;
        padding: 0;
        margin: 0 0 12px;
    }
    .grip {
        cursor: grab;
        color: var(--muted);
    }
    .name {
        flex: 1;
    }
    .closed-mark {
        color: var(--accent);
        font-weight: 600;
    }
    .swatches {
        display: inline-flex;
        gap: 6px;
    }
    .swatch {
        width: 22px;
        height: 22px;
        padding: 0;
        border-radius: 50%;
        border: 1px solid var(--line-strong);

        &[aria-pressed='true'] {
            outline: 2px solid var(--accent);
            outline-offset: 2px;
        }
    }
}

.phase-list li,
.phase-new {
    @include panel;
    display: flex;
    gap: 10px;
    align-items: center;
    padding: 6px 10px;
    margin-bottom: 6px;
}

@media (max-width: $breakpoint-compact) {
    .phase-list li,
    .phase-new {
        flex-wrap: wrap;

        .name {
            flex: 1 1 140px;
        }
    }
}
</style>
