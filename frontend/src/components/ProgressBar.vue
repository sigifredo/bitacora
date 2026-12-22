<template>
    <div class="bar" role="progressbar" :aria-valuenow="Math.round(pct)" aria-valuemin="0" aria-valuemax="100" :aria-label="label">
        <div :class="{ over }" :style="{ width: pct + '%' }" />
    </div>
</template>

<script setup>
import { computed } from 'vue';

// `value` de `max`; si lo supera, la barra se llena y se marca en --danger.
const props = defineProps({ value: { type: Number, default: 0 }, max: { type: Number, default: 0 }, label: { type: String, default: 'Avance' } });
const over = computed(() => props.max > 0 && props.value > props.max);
const pct = computed(() => (props.max > 0 ? Math.min(100, Math.max(0, (props.value / props.max) * 100)) : props.value > 0 ? 100 : 0));
</script>

<style scoped lang="scss">
.bar {
    height: 6px;
    background: var(--line);
    border-radius: 3px;
    overflow: hidden;

    div {
        height: 100%;
        background: var(--accent);
        border-radius: 3px;

        &.over {
            background: var(--danger);
        }
    }
}
</style>
