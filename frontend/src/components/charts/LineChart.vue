<template>
    <div ref="box" class="chart" @pointerleave="active = null">
        <svg :width="width" :height="height" role="img" :aria-label="label" @pointermove="move" @pointerdown="move">
            <g class="grid">
                <template v-for="t in scale.ticks" :key="t">
                    <line :x1="left" :x2="width - right" :y1="y(t)" :y2="y(t)" :class="{ base: t === 0 }" />
                    <text :x="left - 8" :y="y(t)" dy="0.32em" text-anchor="end">{{ axisLabel(t) }}</text>
                </template>
            </g>
            <path v-if="points.length > 1" :d="area" :fill="color" class="area" />
            <path v-if="points.length > 1" :d="line" :stroke="color" class="line" />
            <line v-if="active !== null" :x1="px(active)" :x2="px(active)" :y1="top" :y2="top + plotH" class="cross" />
            <circle v-if="shown !== null" :cx="px(shown)" :cy="y(points[shown].value)" r="6" class="ring" />
            <circle v-if="shown !== null" :cx="px(shown)" :cy="y(points[shown].value)" r="4" :fill="color" />
            <text v-if="active === null && points.length" :x="px(points.length - 1)" :y="y(points.at(-1).value) - 12" text-anchor="end" class="end">{{ format(points.at(-1).value) }}</text>
            <text v-for="(p, i) in points" v-show="showLabel(i)" :key="p.label" :x="px(i)" :y="height - 6" text-anchor="middle" class="x">{{ p.label }}</text>
            <rect v-for="(p, i) in points" :key="'h' + i" :x="px(i) - step / 2" :y="top" :width="step" :height="plotH" class="hit" tabindex="0" :aria-label="`${p.label}: ${format(p.value)}`" @focus="active = i" @blur="active = null" />
        </svg>
        <div v-if="active !== null" class="tip" :style="{ left: tipX + 'px' }">
            <small class="muted">{{ points[active].label }}</small>
            <div class="row"><i :style="{ background: color }" /><strong>{{ format(points[active].value) }}</strong><span class="muted">{{ name }}</span></div>
        </div>
    </div>
</template>

<script setup>
import { computed, ref } from 'vue';
import { useWidth } from '../../composables/useWidth.js';
import { axisLabel, niceScale } from './scale.js';

// `points`: [{ label, value }] en centavos; una sola serie, sin leyenda (el título dice qué es).
const props = defineProps({ points: Array, color: String, name: String, format: Function, label: String, height: { type: Number, default: 220 } });

const box = ref(null);
const width = useWidth(box);
const active = ref(null);
const left = 48;
const right = 16;
const top = 16;
const bottom = 24;
const plotH = computed(() => props.height - top - bottom);
const values = computed(() => props.points.map(p => p.value));
// El eje incluye el cero cuando hay valores positivos y negativos (o ninguno negativo): el patrimonio puede cruzarlo.
const scale = computed(() => niceScale(Math.min(0, ...values.value), Math.max(0, ...values.value)));
const y = v => top + plotH.value - ((v - scale.value.min) / (scale.value.max - scale.value.min)) * plotH.value;
const step = computed(() => (width.value - left - right) / Math.max(1, props.points.length - 1 || 1));
const px = i => (props.points.length === 1 ? (left + width.value - right) / 2 : left + i * step.value);
const line = computed(() => props.points.map((p, i) => `${i ? 'L' : 'M'}${px(i)},${y(p.value)}`).join(' '));
const area = computed(() => `${line.value} L${px(props.points.length - 1)},${y(0)} L${px(0)},${y(0)} Z`);
const shown = computed(() => active.value ?? (props.points.length ? props.points.length - 1 : null));
const showLabel = i => props.points.length <= 12 || i % Math.ceil(props.points.length / 12) === 0 || i === props.points.length - 1;
const tipX = computed(() => Math.min(Math.max(px(active.value), 70), width.value - 70));

function move(e) {
    const rect = e.currentTarget.getBoundingClientRect();
    const i = Math.round((e.clientX - rect.left - left) / step.value);
    active.value = Math.min(props.points.length - 1, Math.max(0, i));
}
</script>

<style scoped lang="scss">
.chart {
    position: relative;
    font-size: 12px;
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
.area {
    opacity: 0.1;
}
.line {
    fill: none;
    stroke-width: 2;
    stroke-linejoin: round;
    stroke-linecap: round;
}
.cross {
    stroke: var(--line-strong);
    stroke-width: 1;
}
.ring {
    fill: var(--panel);
}
.end {
    fill: var(--text);
    font-size: 12px;
    font-weight: 600;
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
