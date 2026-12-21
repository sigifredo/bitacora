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
        <TransactionTable :account-id="account.id" />
        <AccountForm v-if="editing" :account="account" @close="editing = false" @saved="editing = false" @deleted="deleted" />
    </template>
    <p v-else-if="error" class="error">{{ error }}</p>
    <p v-else class="muted">Cargando…</p>
</template>

<script setup>
import { computed, ref } from 'vue';
import { useRouter } from 'vue-router';
import AccountForm from '../../components/AccountForm.vue';
import TransactionTable from '../../components/TransactionTable.vue';
import { formatMoney } from '../../money.js';
import { ACCOUNT_TYPE, finance } from '../../store.js';

const props = defineProps({ id: String });
const router = useRouter();
const editing = ref(false);
const account = computed(() => finance.account(props.id));
const error = computed(() => (finance.accounts.length && !account.value ? 'La cuenta no existe.' : ''));

const deleted = () => router.push('/finanzas');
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
</style>
