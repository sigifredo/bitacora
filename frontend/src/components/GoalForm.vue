<template>
    <Modal :title="goal ? 'Editar meta' : 'Nueva meta'" @close="$emit('close')">
        <form @submit.prevent="save">
            <label>Nombre<input v-model="form.name" required maxlength="120" autofocus placeholder="Fondo de emergencia, viaje…" /></label>
            <div class="row">
                <label>Monto objetivo<MoneyInput v-model="form.target_amount" required /></label>
                <label>Fecha objetivo (opcional)<input v-model="form.target_date" type="date" /></label>
            </div>
            <label
                >Cuenta que la respalda (opcional)
                <select v-model="form.account_id">
                    <option :value="null">(ninguna: cuento los gastos marcados con esta meta)</option>
                    <option v-for="a in accounts" :key="a.id" :value="a.id">{{ a.name }}</option>
                </select>
            </label>
            <p class="muted hint">Con una cuenta, lo ahorrado es lo que vale esa cuenta. Sin cuenta, lo ahorrado es la suma de los movimientos de gasto que marques con esta meta al registrarlos.</p>
            <label
                >Proyecto (opcional)
                <select v-model="form.project_id">
                    <option :value="null">(ninguno)</option>
                    <option v-for="p in store.projects" :key="p.id" :value="p.id">{{ store.path(p.id).map(x => x.name).join(' / ') }}</option>
                </select>
            </label>
            <label>Color<input v-model="form.color" type="color" /></label>
            <p v-if="error" class="error">{{ error }}</p>
            <footer>
                <button v-if="goal" type="button" class="danger" @click="remove">Eliminar</button>
                <span class="spacer" />
                <button type="button" @click="$emit('close')">Cancelar</button>
                <button class="primary">Guardar</button>
            </footer>
        </form>
    </Modal>
</template>

<script setup>
import { reactive } from 'vue';
import Modal from './Modal.vue';
import MoneyInput from './MoneyInput.vue';
import { api } from '../api.js';
import { finance, store } from '../store.js';
import { useGuard } from '../composables/useGuard.js';
import { ask } from '../composables/useConfirm.js';
import { toast } from '../composables/useToast.js';

const props = defineProps({ goal: Object });
const emit = defineEmits(['close', 'saved', 'deleted']);

const g = props.goal;
const accounts = finance.activeAccounts.filter(a => !['credit_card', 'loan'].includes(a.type) || a.id === g?.account_id);
const form = reactive({
    name: g?.name ?? '',
    target_amount: g?.target_amount ?? null,
    target_date: g?.target_date ?? '',
    account_id: g?.account_id ?? null,
    project_id: g?.project_id ?? null,
    color: g?.color ?? '#3f78a8',
});
const { error, guard } = useGuard();

const save = () =>
    guard(async () => {
        if (!form.target_amount || form.target_amount <= 0) throw new Error('Indica un monto objetivo mayor que cero, por ejemplo 5.000.000');
        const body = { ...form, name: form.name.trim(), target_date: form.target_date || null };
        const saved = g ? await api.updateGoal(g.id, body) : await api.createGoal(body);
        await finance.changed(['goals']);
        toast(g ? 'Meta guardada' : 'Meta creada');
        emit('saved', saved);
    });

const remove = () =>
    guard(async () => {
        if (!(await ask({ title: 'Eliminar meta', message: `¿Eliminar la meta «${g.name}»? Los movimientos marcados con ella se conservan.` }))) return;
        await api.deleteGoal(g.id);
        await finance.changed(['goals']);
        toast('Meta eliminada');
        emit('deleted');
    });
</script>

<style scoped lang="scss">
.hint {
    margin: -4px 0 12px;
    font-size: 12px;
}
</style>
