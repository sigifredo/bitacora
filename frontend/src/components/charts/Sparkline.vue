<template>
    <svg :width="width" :height="height" role="img" :aria-label="label">
        <path v-if="values.length > 1" :d="d" :stroke="color" class="line" />
        <circle v-if="values.length" :cx="last[0]" :cy="last[1]" r="6" class="ring" />
        <circle v-if="values.length" :cx="last[0]" :cy="last[1]" r="4" :fill="color" />
    </svg>
</template>

<script setup>
import { computed } from 'vue';

// Tendencia mínima de una serie: la última cifra lleva el punto (con anillo del color de la superficie).
const props = defineProps({ values: Array, color: String, label: String, width: { type: Number, default: 120 }, height: { type: Number, default: 36 } });
const pad = 6;
const coords = computed(() => {
    const lo = Math.min(...props.values);
    const hi = Math.max(...props.values);
    const span = hi - lo || 1;
    const n = props.values.length;
    return props.values.map((v, i) => [pad + (n === 1 ? (props.width - 2 * pad) / 2 : (i * (props.width - 2 * pad)) / (n - 1)), pad + (props.height - 2 * pad) * (1 - (v - lo) / span)]);
});
const d = computed(() => coords.value.map(([x, y], i) => `${i ? 'L' : 'M'}${x.toFixed(1)},${y.toFixed(1)}`).join(' '));
const last = computed(() => coords.value.at(-1));
</script>

<style scoped lang="scss">
svg {
    display: block;
    overflow: visible;
}
.line {
    fill: none;
    stroke-width: 2;
    stroke-linejoin: round;
    stroke-linecap: round;
}
.ring {
    fill: var(--panel);
}
</style>
