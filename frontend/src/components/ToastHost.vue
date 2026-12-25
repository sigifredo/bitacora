<template>
    <div class="toasts" role="status" aria-live="polite">
        <div v-for="t in toasts" :key="t.id" class="toast" :class="{ failed: t.error }" @mouseenter="hold(t.id)" @mouseleave="release(t.id)" @focusin="hold(t.id)" @focusout="release(t.id)">
            <span>{{ t.message }}</span>
            <button v-if="t.action" type="button" class="link" @click="run(t)">{{ t.action }}</button>
            <button type="button" class="icon" aria-label="Cerrar aviso" @click="dismiss(t.id)">×</button>
        </div>
    </div>
</template>

<script setup>
import { dismiss, hold, release, toasts } from '../composables/useToast.js';

function run(t) {
    dismiss(t.id);
    t.onAction?.();
}
</script>

<style scoped lang="scss">
@use '../styles/tokens' as *;

.toasts {
    position: fixed;
    left: 50%;
    bottom: var(--s-4);
    transform: translateX(-50%);
    z-index: 30;
    display: flex;
    flex-direction: column;
    gap: var(--s-2);
    width: min(440px, calc(100vw - 24px));
    pointer-events: none;
}

.toast {
    @include panel(var(--radius-card));
    display: flex;
    align-items: center;
    gap: var(--s-3);
    padding: var(--s-2) var(--s-3);
    box-shadow: var(--shadow-pop);
    pointer-events: auto;

    span {
        flex: 1;
    }
    &.failed {
        color: var(--danger);
        border-color: var(--danger);
    }
    .icon {
        border: 0;
        background: none;
    }
}
</style>
