<template>
    <header class="page-head">
        <h1>Metas</h1>
        <div class="actions"><button class="primary" @click="editing = {}">+ Meta</button></div>
    </header>

    <p v-if="!finance.goals.length" class="muted">
        Una meta es algo para lo que estás ahorrando: un fondo de emergencia, un viaje, un equipo. Respáldala con una cuenta de ahorros (su valor es lo ahorrado) o marca con ella los gastos que le aportes, y enlázala a un proyecto si lo hay.
    </p>

    <ul class="goals">
        <li v-for="g in finance.goals" :key="g.id" class="goal">
            <div class="head">
                <span class="dot" :style="{ background: g.color }" />
                <h3>{{ g.name }}</h3>
                <button class="link" @click="editing = g">Editar</button>
            </div>
            <div class="line">
                <strong class="amount">{{ formatMoney(g.saved) }}</strong>
                <span class="muted">de {{ formatMoney(g.target_amount) }} · {{ g.percent }} %</span>
            </div>
            <ProgressBar :value="g.saved" :max="g.target_amount" :label="`Avance de ${g.name}`" />
            <p class="pace" :class="{ late: isLate(g) }">{{ paceText(g) }}</p>
            <p class="links muted">
                <router-link v-if="g.account_id" :to="`/finanzas/cuentas/${g.account_id}`">{{ g.account_name }}</router-link>
                <span v-else>Aportes con movimientos marcados</span>
                <template v-if="g.project_id"> · <router-link :to="`/projects/${g.project_id}`">{{ g.project_name }}</router-link></template>
            </p>
        </li>
    </ul>

    <GoalForm v-if="editing" :goal="editing.id ? editing : null" @close="editing = null" @saved="editing = null" @deleted="editing = null" />
</template>

<script setup>
import { ref } from 'vue';
import GoalForm from '../../components/GoalForm.vue';
import ProgressBar from '../../components/ProgressBar.vue';
import { formatDate, today } from '../../dates.js';
import { formatMoney } from '../../money.js';
import { finance } from '../../store.js';

const editing = ref(null);

const isLate = g => g.remaining > 0 && !!g.target_date && g.target_date < today();
function paceText(g) {
    if (g.remaining === 0) return 'Meta cumplida';
    if (!g.target_date) return `Faltan ${formatMoney(g.remaining)}`;
    if (isLate(g)) return `Venció el ${formatDate(g.target_date, false)}; faltan ${formatMoney(g.remaining)}`;
    const months = g.months_left;
    return `Faltan ${formatMoney(g.remaining)}: ${formatMoney(g.monthly_needed)} al mes durante ${months} ${months === 1 ? 'mes' : 'meses'} (hasta el ${formatDate(g.target_date, false)})`;
}
</script>

<style scoped lang="scss">
@use '../../styles/tokens' as *;

.goals {
    list-style: none;
    margin: 0;
    padding: 0;
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
    gap: var(--s-4);
}
.goal {
    @include panel(var(--radius-panel));
    display: flex;
    flex-direction: column;
    gap: var(--s-2);
    padding: var(--s-4) var(--s-5);

    .head {
        display: flex;
        align-items: center;
        gap: var(--s-2);

        h3 {
            flex: 1;
            margin: 0;
            font-size: 15px;
        }
    }
    .dot {
        width: 10px;
        height: 10px;
        border-radius: 50%;
    }
    .line {
        display: flex;
        align-items: baseline;
        gap: var(--s-2);

        strong {
            font-size: 20px;
            letter-spacing: -0.02em;
        }
    }
    .pace {
        margin: 0;
        font-size: 13px;

        &.late {
            color: var(--danger);
        }
    }
    .links {
        margin: 0;
        font-size: 12px;
    }
}
</style>
