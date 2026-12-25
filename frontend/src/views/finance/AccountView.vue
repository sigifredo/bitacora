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
            <span class="muted">{{ account.type === 'investment' ? 'Valor' : 'Saldo' }}</span>
            <strong class="amount" :class="{ neg: account.value < 0 }">{{ formatMoney(account.value) }}</strong>
            <small v-if="account.type === 'investment'" class="muted">
                Aportado {{ formatMoney(account.balance) }}<template v-if="account.valued_on"> · valorizada el {{ formatDate(account.valued_on, false) }}</template><template v-else> · sin valorizar: registra su valor abajo</template>
            </small>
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
                <div><dt>Último corte</dt><dd>{{ formatDate(card.statement_date) }} · debías {{ formatMoney(card.statement_balance) }}</dd></div>
                <div><dt>Abonos desde el corte</dt><dd>{{ formatMoney(card.payments_since) }}</dd></div>
                <div>
                    <dt>Por pagar</dt>
                    <dd>
                        <strong class="amount" :class="{ neg: late }">{{ formatMoney(card.due_amount) }}</strong>
                        <template v-if="card.payment_date && card.due_amount > 0"> · {{ dueText }}</template>
                    </dd>
                </div>
                <div><dt>Próximo corte</dt><dd>{{ formatDate(card.next_statement_date) }}</dd></div>
            </dl>
            <p v-else class="muted">Indica el día de corte y el de pago de la tarjeta («Editar cuenta») para ver cuánto debes pagar y cuándo.</p>
        </section>
        <section v-if="account.type === 'loan'" class="panel-block loan">
            <p v-if="loanError" class="muted">{{ loanError }}</p>
            <template v-else-if="loan">
                <div class="usage">
                    <div class="line"><span>Deuda</span><strong class="amount">{{ formatMoney(loan.debt) }}</strong></div>
                    <ProgressBar :value="Math.max(0, account.principal - loan.debt)" :max="account.principal" label="Capital pagado" />
                    <small class="muted">{{ loan.paid_count }} de {{ loan.rows.length }} cuotas pagadas · intereses de toda la vida del préstamo {{ formatMoney(loan.total_interest) }}</small>
                </div>
                <div class="next">
                    <template v-if="loan.next">
                        <span class="muted">Cuota {{ loan.next.n }} de {{ loan.rows.length }} · {{ formatDate(loan.next.date, false) }} ({{ whenText(loan.next.date) }})</span>
                        <strong class="amount" :class="{ neg: daysUntil(loan.next.date) < 0 }">{{ formatMoney(loan.next.payment) }}</strong>
                        <small class="muted">capital {{ formatMoney(loan.next.capital) }} · intereses {{ formatMoney(loan.next.interest) }}</small>
                        <button class="primary" @click="paying = true">Pagar cuota</button>
                    </template>
                    <p v-else class="muted">Préstamo pagado por completo.</p>
                </div>
                <details class="schedule">
                    <summary>Tabla de amortización</summary>
                    <table>
                        <thead><tr><th>#</th><th>Vence</th><th class="num">Cuota</th><th class="num">Capital</th><th class="num">Intereses</th><th class="num">Deuda</th></tr></thead>
                        <tbody>
                            <tr v-for="r in loan.rows" :key="r.n" :class="{ paid: r.paid, current: loan.next?.n === r.n }">
                                <td>{{ r.n }}</td><td>{{ formatDate(r.date, false) }}</td><td class="num">{{ formatMoney(r.payment) }}</td><td class="num">{{ formatMoney(r.capital) }}</td>
                                <td class="num">{{ formatMoney(r.interest) }}</td><td class="num">{{ formatMoney(r.balance) }}</td>
                            </tr>
                        </tbody>
                    </table>
                    <p class="muted note">La tabla es la original del préstamo; un abono extra a capital adelanta las cuotas siguientes.</p>
                </details>
            </template>
        </section>
        <section v-if="account.type === 'investment'" class="panel-block invest">
            <div v-if="valuation" class="stats">
                <div><span class="muted">Aportado</span><strong class="amount">{{ formatMoney(valuation.contributed) }}</strong></div>
                <div><span class="muted">Valor</span><strong class="amount">{{ formatMoney(valuation.value) }}</strong></div>
                <div v-if="valuation.gain !== null">
                    <span class="muted">Ganancia</span>
                    <strong class="amount" :class="{ pos: valuation.gain > 0, neg: valuation.gain < 0 }">{{ valuation.gain > 0 ? '+' : '' }}{{ formatMoney(valuation.gain) }}</strong>
                    <small v-if="valuation.gain_percent !== null" class="muted">{{ valuation.gain_percent }} % sobre lo aportado</small>
                </div>
                <div v-if="valuation.projection">
                    <span class="muted">Al vencimiento ({{ formatDate(valuation.projection.date, false) }})</span>
                    <strong class="amount">{{ formatMoney(valuation.projection.value) }}</strong>
                    <small class="muted">estimado con la tasa del {{ account.rate_ea }} % EA</small>
                </div>
            </div>
            <LineChart v-if="valuePoints.length > 1" :points="valuePoints" color="var(--chart-net)" name="Valor" :format="formatMoney" label="Valor de la inversión en cada valorización" />
            <form class="valuation-form" @submit.prevent="addValuation">
                <label>Fecha<input v-model="valDate" type="date" required /></label>
                <label>Valor de hoy<MoneyInput v-model="valValue" required /></label>
                <button class="primary" :disabled="valBusy">Registrar valor</button>
            </form>
            <p v-if="valError" class="error">{{ valError }}</p>
            <ul v-if="valuation?.items.length" class="vals">
                <li v-for="v in valuation.items" :key="v.id">
                    <span class="muted">{{ formatDate(v.date) }}</span><span class="amount">{{ formatMoney(v.value) }}</span>
                    <button class="link" @click="removeValuation(v)">Quitar</button>
                </li>
            </ul>
        </section>
        <TransactionTable :account-id="account.id" />
        <LoanPayment v-if="paying && loan?.next" :account="account" :next="loan.next" :total="loan.rows.length" @close="paying = false" @saved="paying = false" />
        <AccountForm v-if="editing" :account="account" @close="editing = false" @saved="editing = false" @deleted="deleted" />
    </template>
    <p v-else-if="error" class="error">{{ error }}</p>
    <p v-else class="muted">Cargando…</p>
</template>

<script setup>
import { computed, ref, watch } from 'vue';
import { useGuard } from '../../composables/useGuard.js';
import { ask } from '../../composables/useConfirm.js';
import { toast } from '../../composables/useToast.js';
import { useRouter } from 'vue-router';
import AccountForm from '../../components/AccountForm.vue';
import LoanPayment from '../../components/LoanPayment.vue';
import MoneyInput from '../../components/MoneyInput.vue';
import ProgressBar from '../../components/ProgressBar.vue';
import LineChart from '../../components/charts/LineChart.vue';
import TransactionTable from '../../components/TransactionTable.vue';
import { api } from '../../api.js';
import { daysUntil, formatDate, monthShort, today } from '../../dates.js';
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
// Préstamo: tabla de amortización y próxima cuota; se recalcula con cada cambio (un pago mueve la deuda).
const loan = ref(null);
const loanError = ref('');
const paying = ref(false);
watch(
    () => [account.value?.id, account.value?.type, account.value?.principal, account.value?.rate_ea, account.value?.term_months, account.value?.start_date, finance.version],
    async () => {
        loan.value = null;
        loanError.value = '';
        if (account.value?.type !== 'loan') return;
        const id = account.value.id;
        try {
            const l = await api.loanSchedule(id);
            if (account.value?.id === id) loan.value = l;
        } catch (e) {
            if (account.value?.id === id) loanError.value = e.message;
        }
    },
    { immediate: true }
);
function whenText(date) {
    const d = daysUntil(date);
    return d === 0 ? 'hoy' : d > 0 ? `en ${d} ${d === 1 ? 'día' : 'días'}` : `vencida hace ${-d} ${d === -1 ? 'día' : 'días'}`;
}

// Inversión: valorizaciones, ganancia frente a lo aportado y proyección al vencimiento.
const valuation = ref(null);
const valDate = ref(today());
const valValue = ref(null);
const valBusy = ref(false);
const { error: valError, guard: valGuard } = useGuard();
watch(
    () => [account.value?.id, account.value?.type, account.value?.rate_ea, account.value?.maturity_date, finance.version],
    async () => {
        valuation.value = null;
        if (account.value?.type !== 'investment') return;
        const id = account.value.id;
        try {
            const v = await api.valuations(id, today());
            if (account.value?.id === id) valuation.value = v;
        } catch {
            valuation.value = null;
        }
    },
    { immediate: true }
);
const valuePoints = computed(() => [...(valuation.value?.items ?? [])].reverse().map(v => ({ label: monthShort(v.date.slice(0, 7), true), value: v.value })));
const addValuation = () =>
    valGuard(async () => {
        if (valValue.value === null || valValue.value < 0) throw new Error('Indica el valor actual de la inversión, por ejemplo 5.250.000');
        valBusy.value = true;
        try {
            await api.setValuation(account.value.id, valDate.value, valValue.value);
            valValue.value = null;
            await finance.changed(['accounts', 'goals']);
            toast('Valor registrado');
        } finally {
            valBusy.value = false;
        }
    });
const removeValuation = v =>
    valGuard(async () => {
        if (!(await ask({ title: 'Quitar valorización', message: `¿Quitar la valorización del ${formatDate(v.date, false)}?`, action: 'Quitar' }))) return;
        await api.deleteValuation(v.id);
        await finance.changed(['accounts', 'goals']);
        toast('Valorización quitada');
    });

const late = computed(() => !!card.value?.payment_date && card.value.due_amount > 0 && daysUntil(card.value.payment_date) < 0);
const dueText = computed(() => {
    const d = daysUntil(card.value.payment_date);
    const when = d === 0 ? 'vence hoy' : d > 0 ? `vence en ${d} ${d === 1 ? 'día' : 'días'}` : `vencido hace ${-d} ${d === -1 ? 'día' : 'días'}`;
    return `${formatDate(card.value.payment_date, false)} (${when})`;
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

.panel-block {
    @include panel(var(--radius-panel));
    display: flex;
    flex-direction: column;
    gap: var(--s-4);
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
    .next {
        display: flex;
        flex-wrap: wrap;
        align-items: baseline;
        gap: var(--s-3);

        strong {
            font-size: 20px;
            letter-spacing: -0.02em;
        }
        button {
            margin-left: auto;
        }
    }
    .schedule {
        summary {
            cursor: pointer;
            color: var(--accent);
        }
        table {
            width: 100%;
            margin-top: var(--s-3);
            border-collapse: collapse;
            font-size: 13px;
        }
        th,
        td {
            padding: 4px 8px;
            text-align: left;
            border-bottom: 1px solid var(--line);
        }
        .num {
            text-align: right;
            font-variant-numeric: tabular-nums;
        }
        tr.paid td {
            color: var(--muted);
        }
        tr.current td {
            font-weight: 600;
        }
        .note {
            margin: var(--s-2) 0 0;
            font-size: 12px;
        }
    }
    .stats {
        display: grid;
        grid-template-columns: repeat(auto-fit, minmax(160px, 1fr));
        gap: var(--s-4);

        div {
            display: flex;
            flex-direction: column;
            gap: 2px;
        }
        strong {
            font-size: 18px;
            letter-spacing: -0.02em;
            text-align: left;
        }
        small {
            font-size: 12px;
        }
    }
    .valuation-form {
        display: flex;
        flex-wrap: wrap;
        align-items: flex-end;
        gap: var(--s-3);

        label {
            margin: 0;
        }
    }
    .vals {
        list-style: none;
        margin: 0;
        padding: 0;
        display: grid;
        gap: 4px;

        li {
            display: grid;
            grid-template-columns: 110px 1fr auto;
            gap: var(--s-2);
            align-items: baseline;
        }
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
