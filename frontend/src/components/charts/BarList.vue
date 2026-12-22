<template>
    <ul class="bars">
        <template v-for="it in items" :key="it.key">
            <li :class="{ open: open.has(it.key) }">
                <component :is="it.children?.length ? 'button' : 'div'" class="row" :aria-expanded="it.children?.length ? open.has(it.key) : undefined" @click="it.children?.length && toggle(it.key)">
                    <span class="name">{{ it.name }}<small v-if="it.children?.length" class="muted"> {{ open.has(it.key) ? '▾' : '▸' }}</small></span>
                    <span class="track"><i :style="{ width: pct(it.value) + '%', background: color }" /></span>
                    <span class="value">{{ format(it.value) }}<small class="muted"> {{ share(it.value) }}</small></span>
                </component>
            </li>
            <li v-for="c in open.has(it.key) ? it.children : []" :key="c.key" class="child">
                <div class="row">
                    <span class="name">{{ c.name }}</span>
                    <span class="track"><i :style="{ width: pct(c.value) + '%', background: color }" /></span>
                    <span class="value">{{ format(c.value) }}</span>
                </div>
            </li>
        </template>
    </ul>
</template>

<script setup>
import { computed, reactive } from 'vue';

// `items`: [{ key, name, value, children?: [{ key, name, value }] }] ya ordenados de mayor a menor; una sola tonalidad.
const props = defineProps({ items: Array, color: String, format: Function });
const open = reactive(new Set());
const max = computed(() => Math.max(1, ...props.items.map(i => i.value)));
const total = computed(() => props.items.reduce((s, i) => s + i.value, 0));
const pct = v => Math.max(0, (v / max.value) * 100);
const share = v => (total.value ? `${Math.round((v / total.value) * 100)} %` : '');
const toggle = k => (open.has(k) ? open.delete(k) : open.add(k));
</script>

<style scoped lang="scss">
.bars {
    list-style: none;
    margin: 0;
    padding: 0;
    display: grid;
    gap: 6px;
}
.row {
    display: grid;
    grid-template-columns: minmax(90px, 30%) 1fr auto;
    align-items: center;
    gap: var(--s-3);
    width: 100%;
    padding: 2px 0;
    border: 0;
    background: none;
    text-align: left;
    font: inherit;
    color: var(--text);
}
button.row {
    cursor: pointer;
}
.name {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}
.track {
    display: block;
    height: 10px;

    i {
        display: block;
        height: 100%;
        min-width: 2px;
        border-radius: 0 4px 4px 0;
    }
}
.value {
    font-variant-numeric: tabular-nums;
    white-space: nowrap;
    text-align: right;

    small {
        display: inline-block;
        min-width: 38px;
        margin-left: 6px;
        text-align: right;
    }
}
.child {
    padding-left: 18px;
    font-size: 13px;

    .track i {
        opacity: 0.7;
    }
}
</style>
