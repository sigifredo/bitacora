<template>
    <header class="page-head">
        <h1>Finanzas</h1>
        <div class="actions">
            <button @click="editing = {}">+ Cuenta</button>
            <button class="primary" :disabled="!finance.activeAccounts.length" @click="finance.compose()">+ Movimiento</button>
        </div>
    </header>

    <section class="worth">
        <span class="muted">Patrimonio neto</span>
        <strong class="amount" :class="{ neg: finance.netWorth < 0 }">{{ formatMoney(finance.netWorth) }}</strong>
        <small class="muted">Suma del valor de las cuentas activas (una inversión, por su última valorización); las deudas restan.</small>
    </section>

    <p v-if="!finance.accounts.length" class="muted">Aún no hay cuentas. Crea la primera con «+ Cuenta» (una cuenta de ahorros, tu efectivo o una tarjeta) y luego registra movimientos.</p>

    <section v-for="g in groups" :key="g.label" class="group">
        <h2>
            {{ g.label }} <span class="amount total" :class="{ neg: g.total < 0 }">{{ formatMoney(g.total) }}</span>
        </h2>
        <ul class="accounts">
            <li v-for="a in g.accounts" :key="a.id">
                <router-link :to="`/finanzas/cuentas/${a.id}`" class="account">
                    <span class="dot" :style="{ background: a.color }" />
                    <span class="name">{{ a.name }} <small class="muted">{{ a.institution || ACCOUNT_TYPE[a.type] }}</small></span>
                    <span v-if="a.type === 'credit_card' && a.credit_limit" class="muted avail">disponible {{ formatMoney(a.credit_limit + a.balance) }}</span>
                    <span class="amount" :class="{ neg: a.value < 0 }">{{ formatMoney(a.value) }}</span>
                </router-link>
                <button class="link edit" @click="editing = a">Editar</button>
            </li>
        </ul>
    </section>

    <section v-if="archived.length" class="group">
        <h2>Archivadas</h2>
        <ul class="accounts">
            <li v-for="a in archived" :key="a.id">
                <router-link :to="`/finanzas/cuentas/${a.id}`" class="account archived">
                    <span class="dot" :style="{ background: a.color }" />
                    <span class="name">{{ a.name }}</span>
                    <span class="amount">{{ formatMoney(a.value) }}</span>
                </router-link>
                <button class="link edit" @click="editing = a">Editar</button>
            </li>
        </ul>
    </section>

    <AccountForm v-if="editing" :account="editing.id ? editing : null" @close="editing = null" @saved="editing = null" @deleted="editing = null" />
</template>

<script setup>
import { computed, ref } from 'vue';
import AccountForm from '../../components/AccountForm.vue';
import { formatMoney } from '../../money.js';
import { ACCOUNT_GROUPS, ACCOUNT_TYPE, finance } from '../../store.js';

const editing = ref(null);

const groups = computed(() =>
    ACCOUNT_GROUPS.map(g => {
        const accounts = finance.activeAccounts.filter(a => g.types.includes(a.type));
        return { label: g.label, accounts, total: accounts.reduce((s, a) => s + a.value, 0) };
    }).filter(g => g.accounts.length)
);
const archived = computed(() => finance.accounts.filter(a => a.is_archived));
</script>

<style scoped lang="scss">
@use '../../styles/tokens' as *;

.worth {
    @include panel(var(--radius-panel));
    display: flex;
    flex-direction: column;
    gap: 2px;
    padding: var(--s-4) var(--s-5);
    margin-bottom: var(--s-5);

    strong {
        font-size: 28px;
        letter-spacing: -0.02em;
        text-align: left;
    }
}

.group h2 {
    display: flex;
    justify-content: space-between;
    font-size: 14px;
    margin: var(--s-5) 0 var(--s-2);
}
.total {
    font-weight: 500;
    font-size: 14px;
}

.accounts {
    list-style: none;
    margin: 0;
    padding: 0;
    @include panel;

    li {
        display: flex;
        align-items: center;
        border-bottom: 1px solid var(--line);

        &:last-child {
            border-bottom: 0;
        }
    }
}

.account {
    flex: 1;
    min-width: 0;
    display: flex;
    align-items: center;
    gap: var(--s-3);
    padding: 10px var(--s-3);
    color: var(--text);

    &:hover {
        @include tint(7%);
        text-decoration: none;
    }
    &.archived {
        opacity: 0.6;
    }
    .name {
        flex: 1;
        min-width: 0;
        overflow: hidden;
        text-overflow: ellipsis;
        white-space: nowrap;
    }
    .dot {
        flex: none;
        width: 9px;
        height: 9px;
        border-radius: 50%;
    }
}

.edit {
    flex: none;
    padding: 0 var(--s-3);
}

@media (max-width: $breakpoint-compact) {
    .avail {
        display: none;
    }
}
</style>
