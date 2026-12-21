<template>
    <section class="chart-card">
        <header>
            <div>
                <h3>{{ title }}</h3>
                <p v-if="subtitle" class="muted">{{ subtitle }}</p>
            </div>
            <button v-if="$slots.table" class="link" :aria-pressed="table" @click="table = !table">{{ table ? 'Ver gráfico' : 'Ver como tabla' }}</button>
        </header>
        <slot v-if="!table" />
        <slot v-else name="table" />
    </section>
</template>

<script setup>
import { ref } from 'vue';

defineProps({ title: String, subtitle: String });
const table = ref(false);
</script>

<style scoped lang="scss">
@use '../../styles/tokens' as *;

.chart-card {
    @include panel(var(--radius-panel));
    padding: var(--s-4) var(--s-5);
    min-width: 0;

    header {
        display: flex;
        justify-content: space-between;
        align-items: flex-start;
        gap: var(--s-3);
        margin-bottom: var(--s-3);
    }
    h3 {
        margin: 0;
        font-size: 14px;
    }
    p {
        margin: 2px 0 0;
        font-size: 12px;
    }
    :deep(table) {
        width: 100%;
        border-collapse: collapse;
        font-size: 13px;

        th {
            text-align: left;
            font-size: 12px;
            color: var(--muted);
            font-weight: 600;
        }
        th,
        td {
            padding: 4px 8px 4px 0;
            border-bottom: 1px solid var(--line);
        }
        td.num,
        th.num {
            text-align: right;
            font-variant-numeric: tabular-nums;
        }
    }
}
</style>
