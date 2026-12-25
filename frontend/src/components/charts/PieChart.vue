<template>
    <div class="pie">
        <svg viewBox="-1 -1 2 2" role="img" :aria-label="label">
            <circle v-if="slices.length === 1" r="1" :fill="slices[0].color" @mouseenter="active = slices[0].key" @mouseleave="active = null">
                <title>{{ readout(slices[0]) }}</title>
            </circle>
            <template v-else>
                <path v-for="s in slices" :key="s.key" :d="s.path" :fill="s.color" :class="{ faded: active !== null && active !== s.key }" @mouseenter="active = s.key" @mouseleave="active = null">
                    <title>{{ readout(s) }}</title>
                </path>
            </template>
        </svg>
        <!-- La leyenda lleva nombre, importe y porcentaje: ningún dato depende solo del color. -->
        <ul class="legend">
            <li v-for="it in items" :key="it.key" :class="{ active: active === it.key }" @mouseenter="active = it.key" @mouseleave="active = null">
                <component :is="it.children?.length ? 'button' : 'div'" class="row" :aria-expanded="it.children?.length ? open.has(it.key) : undefined" @click="it.children?.length && toggle(it.key)">
                    <span class="mark" :style="{ background: it.color }" />
                    <span class="name">{{ it.name }}<small v-if="it.children?.length" class="muted"> {{ open.has(it.key) ? '▾' : '▸' }}</small></span>
                    <span class="value">{{ format(it.value) }}<small class="muted"> {{ share(it.value) }}</small></span>
                </component>
                <ul v-if="open.has(it.key)" class="children">
                    <li v-for="c in it.children" :key="c.key">
                        <span class="name">{{ c.name }}</span>
                        <span class="value">{{ format(c.value) }}</span>
                    </li>
                </ul>
            </li>
        </ul>
    </div>
</template>

<script setup>
import { computed, reactive, ref } from 'vue';

// `items`: [{ key, name, value, color, children?: [{ key, name, value }] }] ya ordenados de mayor a menor.
const props = defineProps({ items: { type: Array, required: true }, format: { type: Function, required: true }, label: { type: String, default: undefined } });

const open = reactive(new Set());
const active = ref(null);
const toggle = k => (open.has(k) ? open.delete(k) : open.add(k));

// Una porción no puede ser negativa (reembolsos que superan el gasto): queda en la leyenda, sin porción ni porcentaje.
const total = computed(() => props.items.reduce((s, i) => s + Math.max(0, i.value), 0));
const share = v => {
    if (v <= 0 || !total.value) return '';
    const percent = Math.round((v / total.value) * 100);
    return percent ? `${percent} %` : '< 1 %';
};
const readout = s => `${s.name}: ${props.format(s.value)} (${share(s.value)})`;

// Empiezan a las doce y avanzan como el reloj.
const point = fraction => `${Math.sin(fraction * 2 * Math.PI).toFixed(5)} ${(-Math.cos(fraction * 2 * Math.PI)).toFixed(5)}`;
const slices = computed(() => {
    let done = 0;
    return props.items
        .filter(i => i.value > 0)
        .map(i => {
            const from = done / total.value;
            done += i.value;
            const to = done / total.value;
            return { ...i, path: `M 0 0 L ${point(from)} A 1 1 0 ${to - from > 0.5 ? 1 : 0} 1 ${point(to)} Z` };
        });
});
</script>

<style scoped lang="scss">
@use '../../styles/tokens' as *;

.pie {
    display: flex;
    flex-wrap: wrap;
    gap: var(--s-5);
    align-items: flex-start;
}

svg {
    flex: 0 0 200px;
    width: 200px;
    height: 200px;
    margin: 0 auto;

    // El filete del color de la tarjeta separa porciones vecinas aunque sus colores se parezcan.
    path {
        stroke: var(--panel);
        stroke-width: 2px;
        vector-effect: non-scaling-stroke;
        transition: opacity var(--t-fast) var(--ease);

        &.faded {
            opacity: 0.35;
        }
    }
}

ul {
    list-style: none;
    margin: 0;
    padding: 0;
}

.legend {
    flex: 1 1 220px;
    min-width: 0;
    display: grid;
    gap: 2px;

    > li {
        border-radius: var(--radius-row);

        &.active {
            background: color-mix(in srgb, var(--line) 55%, transparent);
        }
    }
}

.row {
    display: grid;
    grid-template-columns: 10px minmax(0, 1fr) auto;
    align-items: center;
    gap: var(--s-2);
    width: 100%;
    min-height: 0;
    padding: 3px 6px;
    border: 0;
    background: none;
    text-align: left;
    font-weight: 400;
    color: var(--text);
}
button.row {
    cursor: pointer;
}
.mark {
    width: 10px;
    height: 10px;
    border-radius: 2px;
}
.name {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}
.value {
    font-variant-numeric: tabular-nums;
    white-space: nowrap;
    text-align: right;

    small {
        display: inline-block;
        min-width: 40px;
        margin-left: 6px;
        text-align: right;
    }
}
.children li {
    display: flex;
    justify-content: space-between;
    gap: var(--s-3);
    padding: 2px 6px 2px 24px;
    font-size: 13px;

    .value {
        margin-right: 46px;
    }
}
</style>
