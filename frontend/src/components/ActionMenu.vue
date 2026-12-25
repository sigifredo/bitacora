<template>
    <div ref="root" class="menu" @keydown.esc.stop="close(true)" @keydown.down.prevent="step(1)" @keydown.up.prevent="step(-1)" @focusout="leave">
        <button ref="trigger" type="button" :class="buttonClass" aria-haspopup="menu" :aria-expanded="open" :aria-label="ariaLabel" :title="ariaLabel" @click="toggle">{{ label }}</button>
        <div v-if="open" class="items" :class="align" role="menu">
            <button v-for="i in items" :key="i.label" type="button" role="menuitem" :class="{ danger: i.danger }" :disabled="i.disabled" :title="i.disabled ? i.why : undefined" @click="pick(i)">{{ i.label }}</button>
        </div>
    </div>
</template>

<script setup>
import { nextTick, ref } from 'vue';

defineProps({
    label: { type: String, required: true },
    /** `{ label, action, disabled?, why?, danger? }` */
    items: { type: Array, required: true },
    ariaLabel: { type: String, default: undefined },
    buttonClass: { type: String, default: '' },
    align: { type: String, default: 'start' }, // borde del botón al que se alinea el menú: start | end
});

const open = ref(false);
const root = ref(null);
const trigger = ref(null);
const entries = () => [...root.value.querySelectorAll('[role=menuitem]:not([disabled])')];

async function toggle() {
    open.value = !open.value;
    if (!open.value) return;
    await nextTick();
    entries()[0]?.focus();
}

function close(refocus = false) {
    open.value = false;
    if (refocus) trigger.value.focus();
}

function step(delta) {
    if (!open.value) return;
    const list = entries();
    list[(list.indexOf(document.activeElement) + delta + list.length) % list.length]?.focus();
}

// Cierra al salir del menú con el teclado o al pulsar fuera. Al desmontarse la vista con el foco puesto también llega
// un `focusout`, ya sin `root`.
const leave = e => {
    if (root.value && !root.value.contains(e.relatedTarget)) close();
};

function pick(item) {
    close(true);
    item.action();
}
</script>

<style scoped lang="scss">
@use '../styles/tokens' as *;

.menu {
    position: relative;

    > button {
        width: 100%;
    }
}

.items {
    @include panel(var(--radius-card));
    position: absolute;
    top: calc(100% + 4px);
    z-index: 25;
    min-width: max(100%, 180px);
    padding: var(--s-1);
    box-shadow: var(--shadow-pop);
    display: grid;

    &.start {
        left: 0;
    }
    &.end {
        right: 0;
    }

    button {
        border: 0;
        background: none;
        text-align: left;
        white-space: nowrap;

        &:hover:not(:disabled),
        &:focus-visible {
            background: var(--line);
        }
    }
}
</style>
