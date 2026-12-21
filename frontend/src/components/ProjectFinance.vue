<template>
    <section class="project-finance">
        <p v-if="error" class="error">{{ error }}</p>
        <p v-if="!finance.activeAccounts.length" class="muted">Aún no tienes cuentas: crea una en <router-link to="/finanzas">Finanzas</router-link> para registrar lo que cuesta este proyecto.</p>
        <template v-else>
            <div class="stats">
                <div><span class="muted">Gastos</span><strong class="amount">{{ formatMoney(costs?.expense ?? 0) }}</strong></div>
                <div><span class="muted">Ingresos</span><strong class="amount" :class="{ pos: costs?.income > 0 }">{{ formatMoney(costs?.income ?? 0) }}</strong></div>
                <div>
                    <span class="muted">Neto</span>
                    <strong class="amount" :class="{ neg: net < 0, pos: net > 0 }">{{ formatMoney(net) }}</strong>
                </div>
                <div><span class="muted">Movimientos</span><strong>{{ costs?.count ?? 0 }}</strong></div>
                <button class="primary" @click="finance.compose(null, projectId)">+ Movimiento</button>
            </div>
            <p class="muted note">
                Solo ves lo que tú registraste en este proyecto{{ withChildren ? ' y sus subproyectos' : '' }}: las finanzas de cada persona son privadas, aunque el proyecto sea compartido. Las transferencias no cuentan.
            </p>
            <TransactionTable :project-id="projectId" include-children />
        </template>
    </section>
</template>

<script setup>
import { computed, ref, watch } from 'vue';
import TransactionTable from './TransactionTable.vue';
import { api } from '../api.js';
import { formatMoney } from '../money.js';
import { finance } from '../store.js';
import { useGuard } from '../composables/useGuard.js';

const props = defineProps({ projectId: { type: Number, required: true }, withChildren: Boolean });
const costs = ref(null);
const { error, guard } = useGuard();

const net = computed(() => (costs.value?.income ?? 0) - (costs.value?.expense ?? 0));

// Un cambio financiero (un movimiento nuevo desde esta pestaña, por ejemplo) recalcula los totales.
watch(
    () => [props.projectId, finance.version],
    () =>
        guard(async () => {
            const id = props.projectId;
            const c = await api.projectCosts(id);
            if (props.projectId === id) costs.value = c;
        }),
    { immediate: true }
);
</script>

<style scoped lang="scss">
@use '../styles/tokens' as *;

.stats {
    @include panel(var(--radius-panel));
    display: flex;
    flex-wrap: wrap;
    align-items: flex-end;
    gap: var(--s-5);
    padding: var(--s-4) var(--s-5);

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
    button {
        margin-left: auto;
    }
}
.note {
    margin: var(--s-3) 0 var(--s-4);
    font-size: 12px;
}
</style>
