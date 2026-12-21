<template>
    <div ref="box" class="chart" @pointerleave="active = null">
        <div v-if="series.length > 1" class="legend">
            <span v-for="s in series" :key="s.name"><i :style="{ background: s.color }" />{{ s.name }}</span>
        </div>
        <svg :width="width" :height="height" role="img" :aria-label="label">
            <g class="grid">
                <template v-for="t in scale.ticks" :key="t">
                    <line :x1="left" :x2="width" :y1="y(t)" :y2="y(t)" :class="{ base: t === 0 }" />
                    <text :x="left - 8" :y="y(t)" dy="0.32em" text-anchor="end">{{ axisLabel(t) }}</text>
                </template>
            </g>
            <g v-for="(it, i) in items" :key="it.label">
                <rect v-if="active === i" :x="slotX(i)" :y="top" :width="slot" :height="plotH" class="lift" />
                <path v-for="(v, k) in it.values" :key="k" :d="bar(i, k, v)" :fill="series[k].color" />
                <text v-if="showLabel(i)" :x="slotX(i) + slot / 2" :y="height - 6" text-anchor="middle" class="x">{{ it.label }}</text>
                <rect
                    :x="slotX(i)" :y="top" :width="slot" :height="plotH" class="hit" tabindex="0"
                    :aria-label="`${it.label}: ${series.map((s, k) => `${s.name} ${format(it.values[k])}`).join(', ')}`"
                    @pointerenter="active = i" @pointermove="active = i" @focus="active = i" @blur="active = null"
                />
            </g>
        </svg>
        <div v-if="active !== null" class="tip" :style="{ left: tipX + 'px' }">
            <small class="muted">{{ items[active].label }}</small>
            <div v-for="(s, k) in series" :key="s.name" class="row">
                <i :style="{ background: s.color }" /><strong>{{ format(items[active].values[k]) }}</strong><span class="muted">{{ s.name }}</span>
            </div>
        </div>
    </div>
</template>

<script setup>
import { computed, ref } from 'vue';
import { useWidth } from '../../composables/useWidth.js';
import { axisLabel, columnPath, niceScale } from './scale.js';

// `items`: [{ label, values: [una por serie] }]; `series`: [{ name, color }]. Los importes van en centavos.
const props = defineProps({ items: Array, series: Array, format: Function, label: String, height: { type: Number, default: 220 } });

const box = ref(null);
const width = useWidth(box);
const active = ref(null);
const left = 48;
const top = 8;
const bottom = 24;
const plotH = computed(() => props.height - top - bottom);
const slot = computed(() => (width.value - left) / Math.max(1, props.items.length));
const scale = computed(() => niceScale(0, Math.max(0, ...props.items.flatMap(i => i.values))));
const y = v => top + plotH.value - ((v - scale.value.min) / (scale.value.max - scale.value.min)) * plotH.value;
const slotX = i => left + i * slot.value;
// Cada barra mide hasta 24 px; entre barras de un mismo grupo hay 2 px de aire.
const barW = computed(() => Math.min(24, (slot.value * 0.7 - 2 * (props.series.length - 1)) / props.series.length));
const bar = (i, k, v) => {
    const groupW = barW.value * props.series.length + 2 * (props.series.length - 1);
    const x = slotX(i) + (slot.value - groupW) / 2 + k * (barW.value + 2);
    const h = y(0) - y(v);
    return h > 0 ? columnPath(x, y(v), barW.value, h) : '';
};
const showLabel = i => props.items.length <= 12 || i % Math.ceil(props.items.length / 12) === 0;
const tipX = computed(() => Math.min(Math.max(slotX(active.value) + slot.value / 2, 70), width.value - 70));
</script>

<style scoped lang="scss">
.chart {
    position: relative;
    font-size: 12px;
}
.legend {
    display: flex;
    gap: var(--s-4);
    margin-bottom: var(--s-2);
    color: var(--muted);

    i {
        display: inline-block;
        width: 10px;
        height: 10px;
        border-radius: 2px;
        margin-right: 6px;
    }
}
svg {
    display: block;
    overflow: visible;
}
.grid line {
    stroke: var(--line);
    stroke-width: 1;

    &.base {
        stroke: var(--line-strong);
    }
}
.grid text,
.x {
    fill: var(--muted);
    font-size: 11px;
}
.lift {
    fill: var(--text);
    opacity: 0.05;
}
.hit {
    fill: transparent;
    outline: none;

    &:focus-visible {
        stroke: var(--accent);
        stroke-width: 2;
    }
}
.tip {
    position: absolute;
    top: 0;
    transform: translateX(-50%);
    pointer-events: none;
    background: var(--panel);
    border: 1px solid var(--line);
    border-radius: var(--radius-control);
    box-shadow: var(--shadow-pop);
    padding: 6px 10px;
    z-index: 2;
    white-space: nowrap;

    .row {
        display: flex;
        align-items: center;
        gap: 6px;
    }
    i {
        display: inline-block;
        width: 10px;
        height: 3px;
        border-radius: 2px;
    }
    strong {
        font-variant-numeric: tabular-nums;
    }
}
</style>
