<template>
    <Modal :title="`Pagar la cuota ${next.n} de ${total}`" @close="$emit('close')">
        <form @submit.prevent="save">
            <p class="muted">
                Según la tabla, vence el {{ formatDate(next.date, false) }}: capital {{ formatMoney(next.capital) }} e intereses {{ formatMoney(next.interest) }}. Si tu banco cobró otra cifra, corrígela abajo.
                Se registra una transferencia por el capital hacia «{{ account.name }}» y un gasto por los intereses.
            </p>
            <div class="row">
                <label
                    >Pagar desde
                    <select v-model="form.from_account_id" required>
                        <option v-for="a in sources" :key="a.id" :value="a.id">{{ a.name }}</option>
                    </select>
                </label>
                <label>Fecha<input v-model="form.date" type="date" required /></label>
            </div>
            <div class="row">
                <label>Capital<MoneyInput v-model="form.capital" required /></label>
                <label>Intereses<MoneyInput v-model="form.interest" required /></label>
            </div>
            <p class="total">Total a pagar: <strong class="amount">{{ formatMoney((form.capital ?? 0) + (form.interest ?? 0)) }}</strong></p>
            <p v-if="error" class="error">{{ error }}</p>
            <footer>
                <span class="spacer" />
                <button type="button" @click="$emit('close')">Cancelar</button>
                <button class="primary" :disabled="busy">Registrar pago</button>
            </footer>
        </form>
    </Modal>
</template>

<script setup>
import { computed, reactive, ref } from 'vue';
import Modal from './Modal.vue';
import MoneyInput from './MoneyInput.vue';
import { api } from '../api.js';
import { formatDate, today } from '../dates.js';
import { formatMoney } from '../money.js';
import { finance } from '../store.js';
import { useGuard } from '../composables/useGuard.js';
import { toast } from '../composables/useToast.js';

const props = defineProps({ account: { type: Object, required: true }, next: { type: Object, required: true }, total: { type: Number, required: true } });
const emit = defineEmits(['close', 'saved']);

const sources = computed(() => finance.activeAccounts.filter(a => !['loan', 'credit_card', 'investment'].includes(a.type)));
const form = reactive({ from_account_id: sources.value[0]?.id ?? null, date: today(), capital: props.next.capital, interest: props.next.interest });
const { error, guard } = useGuard();
const busy = ref(false);

const save = () =>
    guard(async () => {
        if (form.from_account_id === null) throw new Error('Necesitas una cuenta de efectivo o de bancos desde la cual pagar');
        if (form.capital === null || form.interest === null) throw new Error('Los importes no son válidos; usa un formato como 1.250.000');
        busy.value = true;
        try {
            await api.payLoan(props.account.id, { from_account_id: form.from_account_id, date: form.date, capital: form.capital, interest: form.interest });
            await finance.changed(['accounts', 'goals']);
            toast(`Cuota ${props.next.n} pagada`);
            emit('saved');
        } finally {
            busy.value = false;
        }
    });
</script>

<style scoped lang="scss">
.total {
    margin: 0 0 12px;
}
</style>
