<template>
    <template v-if="account">
        <header class="page-head">
            <div>
                <h1>{{ account.name }}</h1>
                <p class="muted">{{ ACCOUNT_TYPE[account.type] }}<template v-if="account.institution"> · {{ account.institution }}</template></p>
            </div>
            <div class="actions">
                <button @click="editing = true">Editar cuenta</button>
                <button class="primary" @click="finance.compose(account.id)">+ Movimiento</button>
            </div>
        </header>
        <section class="balance">
            <span class="muted">Saldo</span>
            <strong class="amount" :class="{ neg: account.balance < 0 }">{{ formatMoney(account.balance) }}</strong>
            <small v-if="account.type === 'credit_card' && account.credit_limit" class="muted">
                Cupo {{ formatMoney(account.credit_limit) }} · disponible {{ formatMoney(account.credit_limit + account.balance) }}
                <template v-if="account.statement_day"> · corte el {{ account.statement_day }}</template>
                <template v-if="account.payment_day"> · pago el {{ account.payment_day }}</template>
            </small>
        </section>
        <section v-if="card" class="card-panel">
            <div class="usage">
                <div class="line"><span>Usado</span><strong class="amount">{{ formatMoney(card.used) }}</strong></div>
                <ProgressBar v-if="account.credit_limit" :value="card.used" :max="account.credit_limit" label="Cupo usado" />
                <small v-if="card.available !== null" class="muted">Disponible {{ formatMoney(card.available) }} de {{ formatMoney(account.credit_limit) }}</small>
            </div>
            <dl v-if="card.statement_date" class="statement">
                <div><dt>Último corte</dt><dd>{{ card.statement_date }} · debías {{ formatMoney(card.statement_balance) }}</dd></div>
                <div><dt>Abonos desde el corte</dt><dd>{{ formatMoney(card.payments_since) }}</dd></div>
                <div>
                    <dt>Por pagar</dt>
                    <dd>
                        <strong class="amount" :class="{ neg: late }">{{ formatMoney(card.due_amount) }}</strong>
                        <template v-if="card.payment_date && card.due_amount > 0"> · {{ dueText }}</template>
                    </dd>
                </div>
                <div><dt>Próximo corte</dt><dd>{{ card.next_statement_date }}</dd></div>
            </dl>
            <p v-else class="muted">Indica el día de corte y el de pago de la tarjeta («Editar cuenta») para ver cuánto debes pagar y cuándo.</p>
        </section>
        <TransactionTable :account-id="account.id" />
        <AccountForm v-if="editing" :account="account" @close="editing = false" @saved="editing = false" @deleted="deleted" />
    </template>
    <p v-else-if="error" class="error">{{ error }}</p>
    <p v-else class="muted">Cargando…</p>
</template>

<script setup>
import { computed, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import AccountForm from '../../components/AccountForm.vue';
import ProgressBar from '../../components/ProgressBar.vue';
import TransactionTable from '../../components/TransactionTable.vue';
import { api } from '../../api.js';
import { daysUntil, today } from '../../dates.js';
import { formatMoney } from '../../money.js';
import { ACCOUNT_TYPE, finance } from '../../store.js';

const props = defineProps({ id: String });
const router = useRouter();
const editing = ref(false);
const account = computed(() => finance.account(props.id));
const error = computed(() => (finance.accounts.length && !account.value ? 'La cuenta no existe.' : ''));

const deleted = () => router.push('/finanzas');

// Estado de la tarjeta (cupo, corte, pagos): solo para tarjetas de crédito; se recalcula con cada cambio financiero.
const card = ref(null);
watch(
    () => [account.value?.id, account.value?.type, account.value?.statement_day, account.value?.payment_day, finance.version],
    async () => {
        card.value = null;
        if (account.value?.type !== 'credit_card') return;
        const id = account.value.id;
        try {
            const c = await api.accountCard(id, today());
            if (account.value?.id === id) card.value = c;
        } catch {
            card.value = null;
        }
    },
    { immediate: true }
);
const late = computed(() => !!card.value?.payment_date && card.value.due_amount > 0 && daysUntil(card.value.payment_date) < 0);
const dueText = computed(() => {
    const d = daysUntil(card.value.payment_date);
    const when = d === 0 ? 'vence hoy' : d > 0 ? `vence en ${d} ${d === 1 ? 'día' : 'días'}` : `vencido hace ${-d} ${d === -1 ? 'día' : 'días'}`;
    return `${card.value.payment_date} (${when})`;
});
</script>

<style scoped lang="scss">
@use '../../styles/tokens' as *;

.balance {
    @include panel(var(--radius-panel));
    display: flex;
    flex-direction: column;
    gap: 2px;
    padding: var(--s-4) var(--s-5);
    margin-bottom: var(--s-4);

    strong {
        font-size: 24px;
        letter-spacing: -0.02em;
        text-align: left;
    }
}

.card-panel {
    @include panel(var(--radius-panel));
    display: grid;
    grid-template-columns: minmax(200px, 1fr) minmax(260px, 2fr);
    gap: var(--s-5);
    padding: var(--s-4) var(--s-5);
    margin-bottom: var(--s-4);

    .usage {
        display: flex;
        flex-direction: column;
        gap: var(--s-2);
    }
    .line {
        display: flex;
        justify-content: space-between;
    }
    .statement {
        margin: 0;
        display: grid;
        gap: var(--s-2);

        div {
            display: flex;
            justify-content: space-between;
            gap: var(--s-3);
        }
        dt {
            color: var(--muted);
            font-size: 12px;
            font-weight: 500;
        }
        dd {
            margin: 0;
            text-align: right;
        }
    }
}

@media (max-width: $breakpoint-compact) {
    .card-panel {
        grid-template-columns: 1fr;
    }
}
</style>
