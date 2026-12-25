<template>
    <header class="page-head">
        <h1>Presupuesto</h1>
        <div class="actions">
            <router-link to="/finanzas/categorias" class="manage">Categorías</router-link>
            <button :disabled="busy" title="Copia los límites del mes anterior a las categorías que aún no tienen uno" @click="copyPrevious">Copiar del mes anterior</button>
        </div>
    </header>

    <div class="months">
        <button class="icon" aria-label="Mes anterior" @click="month = shiftMonth(month, -1)">‹</button>
        <strong class="month-label">{{ monthLabel(month) }}</strong>
        <button class="icon" aria-label="Mes siguiente" @click="month = shiftMonth(month, 1)">›</button>
        <button v-if="month !== currentMonth()" class="link" @click="month = currentMonth()">Ir al mes actual</button>
    </div>
    <p v-if="error" class="error">{{ error }}</p>

    <section v-if="data" class="summary">
        <div>
            <span class="muted">Presupuestado</span>
            <strong class="amount">{{ formatMoney(data.totals.budget) }}</strong>
        </div>
        <div>
            <span class="muted">Gastado en lo presupuestado</span>
            <strong class="amount" :class="{ neg: data.totals.spent_budgeted > data.totals.budget }">{{ formatMoney(data.totals.spent_budgeted) }}</strong>
        </div>
        <div>
            <span class="muted">Ingresos del mes</span>
            <strong class="amount pos">{{ formatMoney(data.totals.income) }}</strong>
        </div>
        <div>
            <span class="muted">Gasto total del mes</span>
            <strong class="amount">{{ formatMoney(data.totals.expense) }}</strong>
        </div>
    </section>

    <table class="grid budget">
        <thead>
            <tr>
                <th>Categoría</th>
                <th class="end">Límite</th>
                <th class="end">Gastado</th>
                <th class="end">Disponible</th>
                <th class="bar-col" />
            </tr>
        </thead>
        <tbody>
            <tr v-for="r in rows" :key="r.category_id" :class="{ child: r.parent_id !== null, archived: r.is_archived }">
                <td class="name">
                    <span class="dot" :style="{ background: r.color }" />{{ r.name }}
                    <small v-if="r.rollover" class="muted" :title="'Acumula el sobrante al mes siguiente'"> ↻ {{ r.carry ? `arrastre ${formatMoney(r.carry)}` : 'acumula' }}</small>
                </td>
                <td class="limit">
                    <MoneyInput v-model="limits[r.category_id]" placeholder="Sin límite" :aria-label="`Límite de ${r.name}`" @change="save(r, $event)" />
                </td>
                <td class="amount spent">{{ formatMoney(r.spent) }}</td>
                <td class="amount left" :class="{ neg: r.available !== null && r.available < 0, pos: r.available !== null && r.available > 0 }">{{ r.available === null ? '—' : formatMoney(r.available) }}</td>
                <td class="bar-col"><ProgressBar v-if="r.budget !== null || r.carry" :value="r.spent" :max="(r.budget ?? 0) + r.carry" :label="`Gastado de ${r.name}`" /></td>
            </tr>
            <tr v-if="data && !rows.length">
                <td colspan="5" class="muted">No hay categorías de gasto. Crea una en «Categorías».</td>
            </tr>
        </tbody>
    </table>
    <p class="muted note">Cada categoría se presupuesta por separado: lo gastado en una categoría padre no incluye sus subcategorías. Un reembolso (ingreso en una categoría de gasto) resta de lo gastado.</p>
</template>

<script setup>
import { computed, reactive, ref, watch } from 'vue';
import MoneyInput from '../../components/MoneyInput.vue';
import ProgressBar from '../../components/ProgressBar.vue';
import { api } from '../../api.js';
import { currentMonth, monthLabel, shiftMonth } from '../../dates.js';
import { formatMoney } from '../../money.js';
import { finance } from '../../store.js';
import { useGuard } from '../../composables/useGuard.js';
import { toast } from '../../composables/useToast.js';

const month = ref(currentMonth());
const data = ref(null);
const limits = reactive({}); // category_id -> centavos (lo que se muestra en el campo)
const busy = ref(false);
const { error, guard } = useGuard();
let seq = 0; // descarta respuestas de otro mes que llegan tarde

// Padres seguidos de sus subcategorías.
const rows = computed(() => {
    const items = data.value?.items ?? [];
    const ids = new Set(items.map(i => i.category_id));
    return items.filter(i => i.parent_id === null || !ids.has(i.parent_id)).flatMap(p => [p, ...items.filter(c => c.parent_id === p.category_id)]);
});

function show(view) {
    data.value = view;
    for (const k of Object.keys(limits)) delete limits[k];
    for (const i of view.items) limits[i.category_id] = i.budget;
}

const load = () => {
    const mine = ++seq;
    const m = month.value;
    return guard(async () => {
        const view = await api.budgets(m);
        if (mine === seq) show(view);
    });
};
watch([month, () => finance.version], load, { immediate: true });

// El campo guarda al salir de él: vacío quita el límite; un texto que no es importe se avisa y se restituye.
const save = (r, event) =>
    guard(async () => {
        const raw = event.target.value.trim();
        const amount = limits[r.category_id];
        if (raw !== '' && amount === null) {
            limits[r.category_id] = r.budget;
            throw new Error('El límite no es un importe válido; usa un formato como 500.000 o 1.250,50');
        }
        if (amount === r.budget) return;
        show(await api.setBudget({ category_id: r.category_id, month: month.value, amount: raw === '' ? null : amount }));
        toast(raw === '' ? `${r.name}: sin límite` : `${r.name}: límite guardado`);
    });

const copyPrevious = () =>
    guard(async () => {
        busy.value = true;
        try {
            show(await api.copyBudgets(shiftMonth(month.value, -1), month.value));
            toast('Límites copiados del mes anterior');
        } finally {
            busy.value = false;
        }
    });
</script>

<style scoped lang="scss">
@use '../../styles/tokens' as *;

.manage {
    align-self: center;
    margin-right: var(--s-2);
}
.months {
    display: flex;
    align-items: center;
    gap: var(--s-2);
    margin-bottom: var(--s-4);

    .month-label {
        min-width: 150px;
        text-align: center;

        &::first-letter {
            text-transform: uppercase;
        }
    }
}

.summary {
    @include panel(var(--radius-panel));
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(170px, 1fr));
    gap: var(--s-4);
    padding: var(--s-4) var(--s-5);
    margin-bottom: var(--s-4);

    div {
        display: flex;
        flex-direction: column;
        gap: 2px;
    }
    strong {
        font-size: 18px;
        text-align: left;
    }
}

.budget {
    tbody tr {
        cursor: default;
    }
    .end {
        text-align: right;
    }
    .child td:first-child {
        padding-left: 32px;
    }
    .archived {
        opacity: 0.6;
    }
    .limit {
        width: 170px;

        input {
            text-align: right;
            padding: 4px 8px;
        }
    }
    .bar-col {
        width: 140px;
    }
}

.note {
    margin-top: var(--s-3);
    font-size: 12px;
}

// En un teléfono cada categoría es un bloque: nombre y límite arriba; gastado y disponible, rotulados, y la barra debajo.
@media (max-width: $breakpoint-compact) {
    .summary {
        display: grid;
        grid-template-columns: 1fr 1fr;
    }
    .budget {
        display: block;
        white-space: normal;

        thead {
            display: none;
        }
        tbody {
            display: block;
        }
        tbody tr {
            display: grid;
            grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
            align-items: center;
            gap: 4px var(--s-3);
            padding: var(--s-2) var(--s-3);
            border-bottom: 1px solid var(--line);
        }
        tbody td {
            display: block;
            padding: 0;
            border: 0;
            text-align: left;
        }
        td.spent,
        td.left {
            font-size: 12px;
        }
        td.spent::before {
            content: 'Gastado ';
            color: var(--muted);
        }
        td.left {
            text-align: right;

            &::before {
                content: 'Disponible ';
                color: var(--muted);
            }
        }
        td.bar-col {
            grid-column: 1 / -1;
            width: auto;
        }
    }
}
</style>
