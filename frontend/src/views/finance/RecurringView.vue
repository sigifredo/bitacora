<template>
    <header class="page-head">
        <h1>Recurrentes</h1>
        <div class="actions"><button class="primary" :disabled="!finance.activeAccounts.length" @click="editing = {}">+ Recurrente</button></div>
    </header>
    <p v-if="error" class="error">{{ error }}</p>
    <p v-if="!finance.recurring.length" class="muted">Aquí van los movimientos que se repiten: arriendo, servicios, suscripciones, nómina o un ahorro mensual. Cuando llega la fecha aparecen como «por registrar» y tú decides si los registras, los ajustas u omites.</p>

    <section v-if="due.length" class="group">
        <h2>Por registrar <span class="count">{{ due.length }}</span></h2>
        <ul class="list">
            <li v-for="r in due" :key="r.id" class="due">
                <div class="info">
                    <strong>{{ title(r) }}</strong>
                    <small class="muted">{{ formatDate(r.next_date) }} · {{ FREQUENCY[r.frequency] }} · {{ r.account_name }}<template v-if="r.type === 'transfer'"> → {{ r.to_account_name }}</template></small>
                </div>
                <span class="amount" :class="{ pos: r.type === 'income' }">{{ r.type === 'expense' ? '−' : '' }}{{ formatMoney(r.amount) }}</span>
                <div class="buttons">
                    <button class="primary" :disabled="busy" @click="register(r)">Registrar</button>
                    <button :disabled="busy" @click="adjusting = r">Ajustar…</button>
                    <button :disabled="busy" @click="skip(r)">Omitir</button>
                </div>
            </li>
        </ul>
    </section>

    <section v-if="upcoming.length" class="group">
        <h2>Próximas</h2>
        <ul class="list">
            <li v-for="r in upcoming" :key="r.id">
                <div class="info">
                    <strong>{{ title(r) }}</strong>
                    <small class="muted">{{ formatDate(r.next_date) }} · {{ FREQUENCY[r.frequency] }} · {{ r.account_name }}<template v-if="r.type === 'transfer'"> → {{ r.to_account_name }}</template><template v-if="r.end_date"> · hasta el {{ formatDate(r.end_date, false) }}</template></small>
                </div>
                <span class="amount" :class="{ pos: r.type === 'income' }">{{ r.type === 'expense' ? '−' : '' }}{{ formatMoney(r.amount) }}</span>
                <div class="buttons"><button class="link" @click="editing = r">Editar</button></div>
            </li>
        </ul>
    </section>

    <section v-if="finished.length" class="group">
        <h2>Terminadas</h2>
        <ul class="list">
            <li v-for="r in finished" :key="r.id" class="finished">
                <div class="info">
                    <strong>{{ title(r) }}</strong>
                    <small class="muted">terminó el {{ formatDate(r.end_date, false) }} · {{ FREQUENCY[r.frequency] }}</small>
                </div>
                <span class="amount">{{ formatMoney(r.amount) }}</span>
                <div class="buttons"><button class="link" @click="editing = r">Editar</button></div>
            </li>
        </ul>
    </section>

    <RecurringForm v-if="editing" :recurring="editing.id ? editing : null" @close="editing = null" @saved="editing = null" @deleted="editing = null" />

    <Modal v-if="adjusting" :title="`Registrar ${title(adjusting)}`" @close="adjusting = null">
        <form @submit.prevent="confirmAdjusted">
            <div class="row">
                <label>Importe<MoneyInput v-model="adjust.amount" required autofocus /></label>
                <label>Fecha<input v-model="adjust.date" type="date" required /></label>
            </div>
            <p class="muted">La próxima ocurrencia se calcula desde la fecha prevista ({{ formatDate(adjusting.next_date) }}), no desde la que pongas aquí.</p>
            <p v-if="adjustError" class="error">{{ adjustError }}</p>
            <footer><button type="button" @click="adjusting = null">Cancelar</button><button class="primary">Registrar</button></footer>
        </form>
    </Modal>
</template>

<script setup>
import { computed, reactive, ref, watch } from 'vue';
import Modal from '../../components/Modal.vue';
import MoneyInput from '../../components/MoneyInput.vue';
import RecurringForm from '../../components/RecurringForm.vue';
import { api } from '../../api.js';
import { formatDate } from '../../dates.js';
import { formatMoney } from '../../money.js';
import { FREQUENCY, finance } from '../../store.js';
import { useGuard } from '../../composables/useGuard.js';
import { toast } from '../../composables/useToast.js';

const editing = ref(null);
const adjusting = ref(null);
const adjust = reactive({ amount: null, date: '' });
const busy = ref(false);
const { error, guard } = useGuard();
const { error: adjustError, guard: adjustGuard } = useGuard();

const due = computed(() => finance.dueRecurring);
const upcoming = computed(() => finance.recurring.filter(r => !r.finished && !due.value.includes(r)));
const finished = computed(() => finance.recurring.filter(r => r.finished));
const title = r => (r.type === 'transfer' ? `Transferencia a ${r.to_account_name}` : r.payee || r.category_name || 'Sin nombre');

watch(adjusting, r => {
    adjustError.value = '';
    if (r) Object.assign(adjust, { amount: r.amount, date: r.next_date });
});

// Tras registrar u omitir cambian los saldos, los movimientos y el contador de la barra lateral.
const run = (fn, done) =>
    guard(async () => {
        busy.value = true;
        try {
            await fn();
            await finance.changed();
            toast(done);
        } finally {
            busy.value = false;
        }
    });
const register = r => run(() => api.confirmRecurring(r.id), `${title(r)}: registrado`);
const skip = r => run(() => api.skipRecurring(r.id), `${title(r)}: omitido esta vez`);
const confirmAdjusted = () =>
    adjustGuard(async () => {
        if (!adjust.amount || adjust.amount <= 0) throw new Error('Indica un importe mayor que cero, por ejemplo 25.000 o 1.250,50');
        await api.confirmRecurring(adjusting.value.id, { amount: adjust.amount, date: adjust.date });
        await finance.changed();
        toast('Movimiento registrado');
        adjusting.value = null;
    });
</script>

<style scoped lang="scss">
@use '../../styles/tokens' as *;

.group h2 {
    display: flex;
    gap: var(--s-2);
    align-items: center;
    font-size: 14px;
    margin: var(--s-5) 0 var(--s-2);
}
.count {
    min-width: 18px;
    padding: 0 6px;
    border-radius: 999px;
    background: var(--accent);
    color: var(--on-accent);
    font-size: 11px;
    line-height: 18px;
    text-align: center;
}

.list {
    list-style: none;
    margin: 0;
    padding: 0;
    @include panel;

    li {
        display: flex;
        align-items: center;
        gap: var(--s-3);
        padding: 10px var(--s-3);
        border-bottom: 1px solid var(--line);

        &:last-child {
            border-bottom: 0;
        }
        &.finished {
            opacity: 0.6;
        }
    }
    .info {
        flex: 1;
        min-width: 0;
        display: flex;
        flex-direction: column;
    }
    .buttons {
        display: flex;
        gap: var(--s-2);
        flex: none;
    }
}

@media (max-width: $breakpoint-compact) {
    .list li {
        flex-wrap: wrap;

        .buttons {
            width: 100%;
        }
    }
}
</style>
