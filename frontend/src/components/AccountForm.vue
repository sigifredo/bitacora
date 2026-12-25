<template>
    <Modal :title="account ? 'Editar cuenta' : 'Nueva cuenta'" @close="$emit('close')">
        <form @submit.prevent="save">
            <label>Nombre<input v-model="form.name" required maxlength="120" autofocus /></label>
            <div class="row">
                <label
                    >Tipo
                    <select v-model="form.type">
                        <option v-for="(label, key) in ACCOUNT_TYPE" :key="key" :value="key">{{ label }}</option>
                    </select>
                </label>
                <label>Entidad<input v-model="form.institution" maxlength="120" placeholder="Banco, billetera…" /></label>
            </div>
            <div class="row">
                <label
                    >{{ debtLike ? 'Deuda inicial (en negativo)' : 'Saldo inicial' }}
                    <MoneyInput v-model="form.opening_balance" required :placeholder="debtLike ? '-1.500.000' : '0'" />
                </label>
                <label>Fecha del saldo inicial<input v-model="form.opening_date" type="date" required /></label>
            </div>
            <template v-if="form.type === 'credit_card'">
                <label>Cupo<MoneyInput v-model="form.credit_limit" /></label>
                <div class="row">
                    <label>Día de corte<input v-model.number="form.statement_day" type="number" min="1" max="31" /></label>
                    <label>Día de pago<input v-model.number="form.payment_day" type="number" min="1" max="31" /></label>
                </div>
            </template>
            <template v-if="form.type === 'loan'">
                <div class="row">
                    <label>Monto desembolsado<MoneyInput v-model="form.principal" /></label>
                    <label>Tasa efectiva anual (%)<input v-model.number="form.rate_ea" type="number" min="0" max="1000" step="0.01" /></label>
                </div>
                <div class="row">
                    <label>Plazo (meses)<input v-model.number="form.term_months" type="number" min="1" max="1200" /></label>
                    <label>Fecha de inicio<input v-model="form.start_date" type="date" /></label>
                </div>
            </template>
            <template v-if="form.type === 'investment'">
                <div class="row">
                    <label>Tasa efectiva anual (%)<input v-model.number="form.rate_ea" type="number" min="0" max="1000" step="0.01" /></label>
                    <label>Vencimiento<input v-model="form.maturity_date" type="date" /></label>
                </div>
            </template>
            <div class="row">
                <label>Color<input v-model="form.color" type="color" /></label>
                <label v-if="account" class="inline"><input v-model="form.is_archived" type="checkbox" /> Archivada (se oculta del patrimonio)</label>
            </div>
            <p v-if="error" class="error">{{ error }}</p>
            <footer>
                <button v-if="account" type="button" class="danger" @click="remove">Eliminar</button>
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
import { ACCOUNT_TYPE, finance } from '../store.js';
import { useGuard } from '../composables/useGuard.js';
import { ask } from '../composables/useConfirm.js';
import { toast } from '../composables/useToast.js';

const props = defineProps({ account: Object });
const emit = defineEmits(['close', 'saved', 'deleted']);

const a = props.account;
const form = reactive({
    name: a?.name ?? '',
    type: a?.type ?? 'checking',
    institution: a?.institution ?? '',
    opening_balance: a?.opening_balance ?? 0,
    opening_date: a?.opening_date ?? today(),
    color: a?.color ?? '#64748b',
    is_archived: !!a?.is_archived,
    credit_limit: a?.credit_limit ?? null,
    statement_day: a?.statement_day ?? null,
    payment_day: a?.payment_day ?? null,
    principal: a?.principal ?? null,
    rate_ea: a?.rate_ea ?? null,
    term_months: a?.term_months ?? null,
    start_date: a?.start_date ?? '',
    maturity_date: a?.maturity_date ?? '',
});
const { error, guard } = useGuard();
const debtLike = computed(() => form.type === 'credit_card' || form.type === 'loan');
const blank = v => (v === '' || v === undefined ? null : v);

const save = () =>
    guard(async () => {
        if (form.opening_balance === null) throw new Error('El saldo inicial no es un importe válido; usa un formato como 1.250.000 o 1.250,50');
        const body = { ...form, institution: blank(form.institution.trim()), start_date: blank(form.start_date), maturity_date: blank(form.maturity_date) };
        for (const k of ['statement_day', 'payment_day', 'rate_ea', 'term_months']) body[k] = blank(body[k]);
        const saved = a ? await api.updateFinanceAccount(a.id, body) : await api.createFinanceAccount(body);
        await finance.changed();
        toast(a ? 'Cuenta guardada' : 'Cuenta creada');
        emit('saved', saved);
    });

const remove = () =>
    guard(async () => {
        if (!(await ask({ title: 'Eliminar cuenta', message: `¿Eliminar la cuenta «${a.name}» y todos sus movimientos? Esta acción no se puede deshacer.` }))) return;
        await api.deleteFinanceAccount(a.id);
        await finance.changed();
        toast('Cuenta eliminada');
        emit('deleted');
    });
</script>
