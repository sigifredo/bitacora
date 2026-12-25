<template>
    <Modal ref="modal" :title="task ? 'Editar tarea' : 'Nueva tarea'" @close="$emit('close')">
        <form @submit.prevent="save">
            <label>Título<input v-model="form.title" required maxlength="250" autofocus /></label>
            <label v-if="choosingProject"
                >Proyecto
                <select v-model="target" required>
                    <option v-for="p in projectChoices" :key="p.id" :value="p.id">{{ store.path(p.id).map(x => x.name).join(' / ') }}</option>
                </select>
            </label>
            <label>Descripción<textarea v-model="form.description" rows="5" /></label>
            <fieldset class="checklist">
                <legend>
                    Checklist <small v-if="form.checklist.length" class="muted">{{ form.checklist.filter(i => i.done).length }}/{{ form.checklist.length }}</small>
                </legend>
                <div v-for="(item, i) in form.checklist" :key="i" class="check-item">
                    <input type="checkbox" v-model="item.done" aria-label="Completado" />
                    <input v-model="item.text" maxlength="250" aria-label="Texto del elemento" :class="{ done: item.done }" />
                    <button type="button" class="icon" aria-label="Quitar elemento" title="Quitar" @click="removeItem(i)">×</button>
                </div>
                <div class="check-item">
                    <input v-model="newItem" maxlength="250" placeholder="Nuevo elemento…" aria-label="Nuevo elemento del checklist" @keydown.enter.prevent="addItem" />
                    <button type="button" @click="addItem">Añadir</button>
                </div>
            </fieldset>
            <div class="row">
                <label
                    >Fase
                    <select v-model="form.phase_id">
                        <option v-for="f in phaseList" :key="f.id" :value="f.id">{{ f.name }}</option>
                    </select>
                </label>
                <label
                    >Prioridad
                    <select v-model="form.priority">
                        <option v-for="(label, key) in PRIORITY" :key="key" :value="key">{{ label }}</option>
                    </select>
                </label>
            </div>
            <div class="row">
                <label v-if="auth.multiuser"
                    >Responsable
                    <select v-model="form.assignee_id">
                        <option :value="null">(sin asignar)</option>
                        <option v-for="u in auth.users.filter(x => x.is_active || x.id === task?.assignee_id)" :key="u.id" :value="u.id">{{ u.username }}</option>
                    </select>
                </label>
                <label>Fecha límite<input type="date" v-model="form.due_date" /></label>
            </div>
            <p v-if="error" class="error">{{ error }}</p>
            <footer>
                <button v-if="task" type="button" class="danger" @click="remove">Eliminar</button>
                <span class="spacer" />
                <button type="button" @click="$emit('close')">Cancelar</button>
                <button class="primary">Guardar</button>
            </footer>
        </form>
    </Modal>
</template>

<script setup>
import { computed, reactive, ref, watch } from 'vue';
import Modal from './Modal.vue';
import { api } from '../api.js';
import { PRIORITY, auth, store } from '../store.js';
import { useGuard } from '../composables/useGuard.js';
import { ask } from '../composables/useConfirm.js';
import { toast } from '../composables/useToast.js';

// Sin `phases` es el formulario global: elige el proyecto (`projectId` es solo la sugerencia) y carga sus fases.
const props = defineProps({ task: Object, phases: Array, projectId: Number, phaseId: Number });
const emit = defineEmits(['close', 'saved', 'deleted']);

const LAST_PROJECT = 'bitacora.tasks.project';
const choosingProject = !props.task && !props.phases;
const projectChoices = computed(() => store.projects.filter(p => !['completed', 'archived'].includes(p.status) || p.id === props.projectId));
const pickProject = () => {
    const wanted = [props.projectId, Number(localStorage.getItem(LAST_PROJECT))];
    return wanted.find(id => projectChoices.value.some(p => p.id === id)) ?? projectChoices.value[0]?.id ?? null;
};
const target = ref(choosingProject ? pickProject() : props.projectId);
const loadedPhases = ref([]);
const phaseList = computed(() => props.phases ?? loadedPhases.value);

const initialForm = () => ({
    title: props.task?.title ?? '',
    description: props.task?.description ?? '',
    checklist: (props.task?.checklist ?? []).map(i => ({ ...i })),
    priority: props.task?.priority ?? 'normal',
    assignee_id: props.task ? props.task.assignee_id : auth.user.id, // al crear, el responsable es quien la crea
    due_date: props.task?.due_date ?? '',
    phase_id: props.task?.phase_id ?? props.phaseId ?? props.phases?.[0]?.id,
});
const form = reactive(initialForm());
// Si el padre entrega otra tarea con el modal abierto, el formulario pasa a mostrarla.
watch(() => props.task, () => Object.assign(form, initialForm()));
const { error, guard } = useGuard();

// Cada proyecto tiene sus propias fases: al cambiarlo se cargan las suyas y la tarea va a la primera.
watch(
    target,
    id => {
        if (!choosingProject || id === null) return;
        loadedPhases.value = [];
        form.phase_id = undefined;
        guard(async () => {
            const list = await api.phases(id);
            if (id !== target.value) return;
            loadedPhases.value = list;
            form.phase_id = list[0]?.id;
        });
    },
    { immediate: true }
);
const newItem = ref('');
const modal = ref(null);

function addItem() {
    const text = newItem.value.trim();
    if (!text) return;
    form.checklist.push({ text, done: false });
    newItem.value = '';
}

function removeItem(i) {
    form.checklist.splice(i, 1);
    modal.value.markDirty();
}

const save = () =>
    guard(async () => {
        addItem();
        const saved = props.task ? await api.updateTask(props.task.id, form) : await api.createTask(target.value, form);
        if (choosingProject) localStorage.setItem(LAST_PROJECT, String(target.value));
        toast(props.task ? 'Tarea guardada' : 'Tarea creada');
        emit('saved', saved);
    });

const remove = () =>
    guard(async () => {
        if (!(await ask({ title: 'Eliminar tarea', message: `¿Eliminar «${props.task.title}»? No se puede deshacer.` }))) return;
        await api.deleteTask(props.task.id);
        toast('Tarea eliminada');
        emit('deleted');
    });
</script>

<style scoped lang="scss">
@use '../styles/tokens' as *;

.checklist {
    border: 1px solid var(--line);
    border-radius: $radius;
    margin: 0 0 12px;
    padding: 6px 10px 10px;

    legend {
        padding: 0 4px;
    }
    .check-item {
        display: flex;
        align-items: center;
        gap: 8px;
        margin-top: 6px;

        input:not([type='checkbox']) {
            flex: 1;
        }
        input.done {
            text-decoration: line-through;
            color: var(--muted);
        }
    }
}
</style>
