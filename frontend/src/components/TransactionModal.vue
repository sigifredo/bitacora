<template>
    <Modal ref="modal" :title="transaction ? 'Editar movimiento' : 'Nuevo movimiento'" @close="$emit('close')">
        <form @submit.prevent="save(false)">
            <div class="types" role="radiogroup" aria-label="Tipo de movimiento">
                <label v-for="(label, key) in TX_TYPE" :key="key" :class="{ on: form.type === key, off: typeLocked(key) }">
                    <input v-model="form.type" type="radio" :value="key" :disabled="typeLocked(key)" />{{ label }}
                </label>
            </div>
            <div class="row">
                <label>Importe<MoneyInput v-model="form.amount" required autofocus /></label>
                <label>Fecha<input v-model="form.date" type="date" required /></label>
            </div>
            <div class="row">
                <label
                    >{{ isTransfer ? 'Desde la cuenta' : 'Cuenta' }}
                    <select v-model="form.account_id" required>
                        <option v-for="a in accounts" :key="a.id" :value="a.id">{{ a.name }}</option>
                    </select>
                </label>
                <label v-if="isTransfer"
                    >Hacia la cuenta
                    <select v-model="form.to_account_id" required>
                        <option :value="null" disabled>Elige una cuenta…</option>
                        <option v-for="a in accounts.filter(x => x.id !== form.account_id)" :key="a.id" :value="a.id">{{ a.name }}</option>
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
            <label v-if="!isTransfer">Concepto<input v-model="form.payee" maxlength="160" placeholder="Mercado, arriendo, salario…" /></label>
            <details class="more" :open="showDetails" @toggle="showDetails = $event.target.open">
                <summary>Más detalles</summary>
                <label v-if="!isTransfer && goals.length"
                    >Meta de ahorro (opcional)
                    <select v-model="form.goal_id">
                        <option :value="null">(ninguna)</option>
                        <option v-for="g in goals" :key="g.id" :value="g.id">{{ g.name }}</option>
                    </select>
                </label>
                <label>Nota<input v-model="form.note" maxlength="500" /></label>
                <label
                    >Proyecto (opcional)
                    <select v-model="form.project_id">
                        <option :value="null">(ninguno)</option>
                        <option v-for="p in store.projects" :key="p.id" :value="p.id">
                            {{
                                store
                                    .path(p.id)
                                    .map(x => x.name)
                                    .join(' / ')
                            }}
                        </option>
                    </select>
                </label>
            </details>
            <p v-if="error" class="error">{{ error }}</p>
            <footer>
                <button v-if="transaction" type="button" class="danger" @click="remove">Eliminar</button>
                <span class="spacer" />
                <button type="button" @click="$emit('close')">Cancelar</button>
                <button v-if="!transaction" type="button" :disabled="busy" @click="save(true)">Guardar y añadir otro</button>
                <button class="primary" :disabled="busy">Guardar</button>
            </footer>
        </form>
    </Modal>
</template>

<script setup>
import { computed, reactive, ref } from 'vue';
import Modal from './Modal.vue';
import MoneyInput from './MoneyInput.vue';
import { api } from '../api.js';
import { today } from '../dates.js';
import { TX_TYPE, finance, store } from '../store.js';
import { useGuard } from '../composables/useGuard.js';
import { ask } from '../composables/useConfirm.js';
import { toast } from '../composables/useToast.js';

const props = defineProps({ transaction: Object, accountId: { type: Number, default: null }, projectId: { type: Number, default: null }, preset: { type: Object, default: null } });
const emit = defineEmits(['close', 'saved', 'deleted']);

const LAST_ACCOUNT = 'bitacora.finance.account';
const accounts = computed(() => finance.accounts.filter(a => !a.is_archived || a.id === props.transaction?.account_id));

// En una transferencia, la pata que se abre puede ser la de entrada: el formulario siempre muestra origen y destino.
function initial() {
    const t = props.transaction;
    if (!t) {
        const p = props.preset ?? {};
        // Al pagar algo (transferencia con destino) el dinero sale de efectivo o bancos, no de otra deuda ni inversión.
        const sources = p.toAccountId ? finance.activeAccounts.filter(a => !['credit_card', 'loan', 'investment'].includes(a.type)) : finance.activeAccounts;
        const remembered = Number(localStorage.getItem(LAST_ACCOUNT));
        const first = props.accountId ?? (sources.find(a => a.id === remembered) ?? sources[0])?.id ?? null;
        return { type: p.type ?? 'expense', account_id: first, to_account_id: p.toAccountId ?? null, amount: p.amount ?? null, date: today(), category_id: null, payee: '', note: '', project_id: props.projectId, goal_id: null };
    }
    const isIn = t.type === 'transfer' && t.amount > 0;
    return {
        type: t.type,
        account_id: isIn ? t.peer_account_id : t.account_id,
        to_account_id: t.type === 'transfer' ? (isIn ? t.account_id : t.peer_account_id) : null,
        amount: Math.abs(t.amount),
        date: t.date,
        category_id: t.category_id,
        payee: t.payee ?? '',
        note: t.note ?? '',
        project_id: t.project_id,
        goal_id: t.goal_id,
    };
}
const form = reactive(initial());
// Nota, meta y proyecto van plegados, salvo que ya traigan algo.
const showDetails = ref(!!(form.note || form.goal_id || form.project_id));
const { error, guard } = useGuard();
const busy = ref(false);
const modal = ref(null);

const isTransfer = computed(() => form.type === 'transfer');
// Una transferencia no se convierte en gasto o ingreso (ni al revés): el servidor lo rechaza.
const typeLocked = key => !!props.transaction && (key === 'transfer') !== (props.transaction.type === 'transfer');

// Las metas con cuenta asociada se miden por el valor de la cuenta; solo las demás cuentan los movimientos marcados.
const goals = computed(() => finance.goals.filter(g => g.account_id === null || g.id === props.transaction?.goal_id));
const kind = computed(() => (form.type === 'income' ? 'income' : 'expense'));
const usable = c => !c.is_archived || c.id === props.transaction?.category_id;
const parents = computed(() => finance.categories.filter(c => c.parent_id === null && c.kind === kind.value && usable(c)));
const subs = id => finance.categories.filter(c => c.parent_id === id && usable(c));

function body() {
    const b = { type: form.type, account_id: form.account_id, amount: form.amount, date: form.date, note: form.note.trim() || null, project_id: form.project_id };
    if (isTransfer.value) return { ...b, to_account_id: form.to_account_id };
    return { ...b, category_id: form.category_id, payee: form.payee.trim() || null, goal_id: form.goal_id };
}

const save = again =>
    guard(async () => {
        if (!form.amount || form.amount <= 0) throw new Error('Indica un importe mayor que cero, por ejemplo 25.000 o 1.250,50');
        busy.value = true;
        try {
            const saved = props.transaction ? await api.updateTransaction(props.transaction.id, body()) : await api.createTransaction(body());
            localStorage.setItem(LAST_ACCOUNT, String(form.account_id));
            await finance.changed(['accounts', 'goals']);
            toast(props.transaction ? 'Movimiento guardado' : 'Movimiento registrado');
            emit('saved', saved);
            if (again) {
                Object.assign(form, { amount: null, payee: '', note: '' }); // conserva cuenta, fecha y categoría
                modal.value.markClean();
            } else emit('close');
        } finally {
            busy.value = false;
        }
    });

const remove = () =>
    guard(async () => {
        const extra = props.transaction.type === 'transfer' ? ' También se elimina la otra pata de la transferencia.' : '';
        if (!(await ask({ title: 'Eliminar movimiento', message: `¿Eliminar este movimiento?${extra}` }))) return;
        await api.deleteTransaction(props.transaction.id);
        await finance.changed(['accounts', 'goals']);
        toast('Movimiento eliminado');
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
        gap: 6px;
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
            margin: 0;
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

.more {
    margin-bottom: 10px;

    summary {
        cursor: pointer;
        color: var(--muted);
        font-size: 12px;
        font-weight: 500;
        padding: 4px 0;
    }
    &[open] summary {
        margin-bottom: 8px;
    }
}
</style>
