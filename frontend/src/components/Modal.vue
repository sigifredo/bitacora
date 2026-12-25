<template>
    <div class="overlay" @mousedown.self="requestClose">
        <div ref="dialog" class="modal" :class="{ wide }" role="dialog" aria-modal="true" :aria-labelledby="titleId" tabindex="-1" @keydown.tab="trapFocus" @input="dirty = true" @change="dirty = true">
            <header>
                <h3 :id="titleId">{{ title }}</h3>
                <button class="icon" aria-label="Cerrar" @click="requestClose">×</button>
            </header>
            <slot />
        </div>
    </div>
</template>

<script>
// Modales abiertos, el último es el que responde a Esc.
const open = [];
</script>

<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref, useId } from 'vue';
import { ask } from '../composables/useConfirm.js';

// `guard`: antes de cerrar por el fondo, Esc o × pide confirmación si se tocó algún campo. Los botones «Cancelar»
// de cada formulario cierran sin preguntar: ya son una decisión explícita.
const props = defineProps({ title: String, wide: Boolean, guard: { type: Boolean, default: true } });
const emit = defineEmits(['close']);

const dirty = ref(false);
// Para cambios que no pasan por un campo (quitar un elemento de una lista) y para «guardar y añadir otro».
defineExpose({ markDirty: () => (dirty.value = true), markClean: () => (dirty.value = false) });

async function requestClose() {
    if (props.guard && dirty.value && !(await ask({ title: '¿Descartar los cambios?', message: 'Lo que escribiste se perderá.', action: 'Descartar', cancelLabel: 'Seguir editando' }))) return;
    emit('close');
}

const titleId = useId();
const dialog = ref(null);
const token = {};
let opener = null;

const FOCUSABLE = 'a[href], button:not([disabled]), input:not([disabled]):not([type=hidden]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';
const focusable = () => [...dialog.value.querySelectorAll(FOCUSABLE)].filter(el => el.offsetParent !== null);

// Esc cierra aunque el foco esté fuera del modal (en el overlay no hay foco que reciba el evento).
function onEscape(e) {
    if (e.key === 'Escape' && open[open.length - 1] === token) requestClose();
}

// Tab y Shift+Tab cíclicos dentro del modal.
function trapFocus(e) {
    const items = focusable();
    if (!items.length) return e.preventDefault();
    const first = items[0];
    const last = items[items.length - 1];
    if (e.shiftKey && (document.activeElement === first || document.activeElement === dialog.value)) {
        e.preventDefault();
        last.focus();
    } else if (!e.shiftKey && document.activeElement === last) {
        e.preventDefault();
        first.focus();
    }
}

onMounted(async () => {
    opener = document.activeElement;
    open.push(token);
    document.addEventListener('keydown', onEscape);
    await nextTick();
    // Primero el control marcado con `autofocus`; si no hay, el primer campo, el primer control tras el botón de
    // cerrar o el propio diálogo. Van por separado: un solo selector devolvería el primero en el documento.
    (dialog.value.querySelector('[autofocus]') ?? dialog.value.querySelector('input:not([type=hidden]), select, textarea') ?? focusable()[1] ?? dialog.value).focus();
});

onBeforeUnmount(() => {
    document.removeEventListener('keydown', onEscape);
    open.splice(open.indexOf(token), 1);
    if (opener && document.contains(opener)) opener.focus();
});
</script>

<style scoped lang="scss">
@use '../styles/tokens' as *;

.overlay {
    position: fixed;
    inset: 0;
    background: var(--overlay);
    display: flex;
    align-items: flex-start;
    justify-content: center;
    padding-top: 8vh;
    z-index: 22; // sobre la barra superior y el cajón del modo estrecho
}

// El contenido llega por el slot y pertenece al componente que abre el modal: de ahí los :deep.
.modal {
    background: var(--panel);
    border: 1px solid var(--line);
    border-radius: var(--radius-modal);
    box-shadow: var(--shadow-pop);
    width: min(560px, 94vw);
    padding: 20px 22px;
    max-height: 84vh;
    overflow-y: auto;

    h3 {
        margin: 0;
        font-size: 18px;
        line-height: 24px;
        letter-spacing: -0.01em;
    }
    > header {
        display: flex;
        justify-content: space-between;
        align-items: center;
        margin-bottom: 12px;
    }
    :deep(footer) {
        display: flex;
        gap: 8px;
        justify-content: flex-end;
        margin-top: 8px;
    }
    :deep(.row) {
        display: flex;
        gap: 12px;

        > * {
            flex: 1;
        }
    }
}

@media (max-width: $breakpoint-compact) {
    .overlay {
        padding-top: 0;
    }
    .modal {
        width: 100vw;
        max-height: 100dvh;
        min-height: 100dvh;
        border: 0;
        border-radius: 0;
        box-shadow: none;
        padding: 14px;

        :deep(.row) {
            flex-direction: column;
            gap: 0;
        }
    }
}
</style>
