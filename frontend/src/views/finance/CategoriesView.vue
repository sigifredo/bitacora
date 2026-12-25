<template>
    <header class="page-head">
        <h1>Categorías</h1>
        <div class="actions"><button class="primary" @click="edit({ kind: 'expense' })">+ Categoría</button></div>
    </header>
    <section v-for="k in kinds" :key="k.kind" class="group">
        <h2>{{ k.label }}</h2>
        <ul class="cats">
            <template v-for="c in parents(k.kind)" :key="c.id">
                <li :class="{ archived: c.is_archived }">
                    <span class="dot" :style="{ background: c.color }" />
                    <span class="name">{{ c.name }}<small v-if="c.is_archived" class="muted"> · archivada</small></span>
                    <button class="link" @click="edit({ kind: k.kind, parent_id: c.id })">+ Subcategoría</button>
                    <button class="link" @click="edit(c)">Editar</button>
                </li>
                <li v-for="s in subs(c.id)" :key="s.id" class="sub" :class="{ archived: s.is_archived }">
                    <span class="dot" :style="{ background: s.color }" />
                    <span class="name">{{ s.name }}<small v-if="s.is_archived" class="muted"> · archivada</small></span>
                    <button class="link" @click="edit(s)">Editar</button>
                </li>
            </template>
        </ul>
    </section>

    <Modal v-if="editing" :title="editing.id ? 'Editar categoría' : editing.parent_id ? 'Nueva subcategoría' : 'Nueva categoría'" @close="editing = null">
        <form @submit.prevent="save">
            <label>Nombre<input v-model="form.name" required maxlength="100" autofocus /></label>
            <div class="row">
                <label
                    >Tipo
                    <select v-model="form.kind" :disabled="!!editing.id || !!form.parent_id">
                        <option v-for="k in kinds" :key="k.kind" :value="k.kind">{{ k.label.replace(/s$/, '') }}</option>
                    </select>
                </label>
                <label
                    >Categoría padre
                    <select v-model="form.parent_id" :disabled="hasChildren">
                        <option :value="null">(ninguna)</option>
                        <option v-for="c in parents(form.kind).filter(x => x.id !== editing.id)" :key="c.id" :value="c.id">{{ c.name }}</option>
                    </select>
                </label>
            </div>
            <div class="row">
                <label>Color<input v-model="form.color" type="color" /></label>
                <label class="inline"><input v-model="form.is_archived" type="checkbox" /> Archivada (no se ofrece al registrar)</label>
            </div>
            <label v-if="form.kind === 'expense'" class="inline"><input v-model="form.rollover" type="checkbox" /> Acumula el sobrante (o el exceso) al mes siguiente en el presupuesto</label>
            <p v-if="formError" class="error">{{ formError }}</p>
            <footer>
                <button v-if="editing.id" type="button" class="danger" @click="remove">Eliminar</button>
                <span class="spacer" />
                <button type="button" @click="editing = null">Cancelar</button>
                <button class="primary">Guardar</button>
            </footer>
        </form>
    </Modal>
</template>

<script setup>
import { computed, reactive, ref } from 'vue';
import Modal from '../../components/Modal.vue';
import { api } from '../../api.js';
import { finance } from '../../store.js';
import { useGuard } from '../../composables/useGuard.js';
import { ask } from '../../composables/useConfirm.js';
import { toast } from '../../composables/useToast.js';

const kinds = [
    { kind: 'expense', label: 'Gastos' },
    { kind: 'income', label: 'Ingresos' },
];
const editing = ref(null);
const form = reactive({ name: '', kind: 'expense', color: '#64748b', parent_id: null, is_archived: false, rollover: false });
const { error: formError, guard: formGuard } = useGuard();

const parents = kind => finance.categories.filter(c => c.kind === kind && c.parent_id === null);
const subs = id => finance.categories.filter(c => c.parent_id === id);
// Una categoría con subcategorías no puede pasar a ser subcategoría.
const hasChildren = computed(() => !!editing.value?.id && subs(editing.value.id).length > 0);

function edit(c) {
    editing.value = c;
    formError.value = '';
    Object.assign(form, { name: c.name ?? '', kind: c.kind, color: c.color ?? '#64748b', parent_id: c.parent_id ?? null, is_archived: !!c.is_archived, rollover: !!c.rollover });
}

const save = () =>
    formGuard(async () => {
        const body = { name: form.name, color: form.color, parent_id: form.parent_id, is_archived: form.is_archived, rollover: form.kind === 'expense' && form.rollover };
        if (editing.value.id) await api.updateFinanceCategory(editing.value.id, body);
        else await api.createFinanceCategory({ ...body, kind: form.kind });
        await finance.changed(['categories', 'recurring']);
        toast(editing.value.id ? 'Categoría guardada' : 'Categoría creada');
        editing.value = null;
    });

const remove = () =>
    formGuard(async () => {
        if (!(await ask({ title: 'Eliminar categoría', message: `¿Eliminar «${editing.value.name}»? Sus movimientos quedan sin categoría y se eliminan sus subcategorías.` }))) return;
        await api.deleteFinanceCategory(editing.value.id);
        await finance.changed(['categories', 'recurring']);
        toast('Categoría eliminada');
        editing.value = null;
    });
</script>

<style scoped lang="scss">
@use '../../styles/tokens' as *;

.group h2 {
    font-size: 14px;
    margin: var(--s-5) 0 var(--s-2);
}

.cats {
    list-style: none;
    margin: 0;
    padding: 0;
    @include panel;

    li {
        display: flex;
        align-items: center;
        gap: var(--s-3);
        padding: 8px var(--s-3);
        border-bottom: 1px solid var(--line);

        &:last-child {
            border-bottom: 0;
        }
        &.sub {
            padding-left: 36px;
        }
        &.archived {
            opacity: 0.6;
        }
    }
    .name {
        flex: 1;
    }
    .dot {
        width: 9px;
        height: 9px;
        border-radius: 50%;
    }
}
</style>
