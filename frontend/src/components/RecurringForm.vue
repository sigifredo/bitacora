<template>
    <Modal :title="recurring ? 'Editar recurrente' : 'Nueva recurrente'" @close="$emit('close')">
        <form @submit.prevent="save">
            <div class="types" role="radiogroup" aria-label="Tipo">
                <label v-for="(label, key) in TX_TYPE" :key="key" :class="{ on: form.type === key, off: typeLocked(key) }">
                    <input v-model="form.type" type="radio" :value="key" :disabled="typeLocked(key)" />{{ label }}
                </label>
            </div>
            <div class="row">
                <label
                    >{{ isTransfer ? 'Desde la cuenta' : 'Cuenta' }}
                    <select v-model="form.account_id" required>
                        <option v-for="a in finance.activeAccounts" :key="a.id" :value="a.id">{{ a.name }}</option>
                    </select>
                </label>
                <label v-if="isTransfer"
                    >Hacia la cuenta
                    <select v-model="form.to_account_id" required>
                        <option :value="null" disabled>Elige una cuenta…</option>
                        <option v-for="a in finance.activeAccounts.filter(x => x.id !== form.account_id)" :key="a.id" :value="a.id">{{ a.name }}</option>
                    </select>
                </label>
                <label v-else
                    >Categoría
                    <select v-model="form.category_id">
                        <option :value="null">(sin categoría)</option>
                        <template v-for="c in parents" :key="c.id">
                            <option :value="c.id">{{ c.name }}</option>
                            <option v-for="s in subs(c.id)" :key="s.id" :value="s.id">{{ c.name }} › {{ s.name }}</option>
                        </template>
                    </select>
                </label>
            </div>
            <div class="row">
                <label>Importe<MoneyInput v-model="form.amount" required autofocus /></label>
                <label
                    >Frecuencia
                    <select v-model="form.frequency">
                        <option v-for="(label, key) in FREQUENCY" :key="key" :value="key">{{ label }}</option>
                    </select>
                </label>
            </div>
            <div class="row">
                <label>Próxima fecha<input v-model="form.next_date" type="date" required /></label>
                <label>Termina (opcional)<input v-model="form.end_date" type="date" :min="form.next_date" /></label>
            </div>
            <label v-if="!isTransfer">Concepto<input v-model="form.payee" maxlength="160" placeholder="Arriendo, Netflix, nómina…" /></label>
            <p v-if="error" class="error">{{ error }}</p>
            <footer>
                <button v-if="recurring" type="button" class="danger" @click="remove">Eliminar</button>
                <span class="spacer" />
                <button type="button" @click="$emit('close')">Cancelar</button>
                <button class="primary">Guardar</button>
            </footer>
        </form>
    </Modal>
</template>

<script setup>
import { computed, reactive } from 'vue';
import Modal from './Modal.vue';
import MoneyInput from './MoneyInput.vue';
import { api } from '../api.js';
import { today } from '../dates.js';
import { FREQUENCY, TX_TYPE, finance } from '../store.js';
import { useGuard } from '../composables/useGuard.js';
import { ask } from '../composables/useConfirm.js';
import { toast } from '../composables/useToast.js';

const props = defineProps({ recurring: Object });
const emit = defineEmits(['close', 'saved', 'deleted']);

const r = props.recurring;
const form = reactive({
    type: r?.type ?? 'expense',
    account_id: r?.account_id ?? finance.activeAccounts[0]?.id ?? null,
    to_account_id: r?.to_account_id ?? null,
    category_id: r?.category_id ?? null,
    payee: r?.payee ?? '',
    amount: r?.amount ?? null,
    frequency: r?.frequency ?? 'monthly',
    next_date: r?.next_date ?? today(),
    end_date: r?.end_date ?? '',
});
const { error, guard } = useGuard();

const isTransfer = computed(() => form.type === 'transfer');
// Una recurrencia no cambia entre transferencia y gasto o ingreso: se elimina y se crea otra.
const typeLocked = key => !!r && (key === 'transfer') !== (r.type === 'transfer');
const kind = computed(() => (form.type === 'income' ? 'income' : 'expense'));
const usable = c => !c.is_archived || c.id === r?.category_id;
const parents = computed(() => finance.categories.filter(c => c.parent_id === null && c.kind === kind.value && usable(c)));
const subs = id => finance.categories.filter(c => c.parent_id === id && usable(c));

const save = () =>
    guard(async () => {
        if (!form.amount || form.amount <= 0) throw new Error('Indica un importe mayor que cero, por ejemplo 25.000 o 1.250,50');
        const body = { ...form, end_date: form.end_date || null, payee: form.payee.trim() || null };
        if (isTransfer.value) Object.assign(body, { category_id: null, payee: null });
        else body.to_account_id = null;
        const saved = r ? await api.updateRecurring(r.id, body) : await api.createRecurring(body);
        await finance.changed(['recurring']);
        toast(r ? 'Recurrente guardada' : 'Recurrente creada');
        emit('saved', saved);
    });

const remove = () =>
    guard(async () => {
        if (!(await ask({ title: 'Eliminar recurrente', message: '¿Eliminar esta recurrente? Los movimientos que ya registró se conservan.' }))) return;
        await api.deleteRecurring(r.id);
        await finance.changed(['recurring']);
        toast('Recurrente eliminada');
        emit('deleted');
    });
</script>

<style scoped lang="scss">
@use '../styles/tokens' as *;

.types {
    display: flex;
    gap: 6px;
    margin-bottom: 12px;

    label {
        flex: 1;
        display: flex;
        align-items: center;
        justify-content: center;
        margin: 0;
        padding: 6px 8px;
        border: 1px solid var(--line);
        border-radius: var(--radius-control);
        color: var(--text);
        font-size: 14px;
        cursor: pointer;

        &.on {
            border-color: var(--accent);
            font-weight: 600;
            @include tint(8%);
        }
        &.off {
            opacity: 0.45;
            cursor: not-allowed;
        }
        input {
            position: absolute;
            opacity: 0;
            pointer-events: none;
        }
        &:has(:focus-visible) {
            outline: 2px solid var(--accent);
            outline-offset: 2px;
        }
    }
}
</style>
