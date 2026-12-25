import { reactive } from 'vue';

/** Avisos breves visibles (los dibuja `ToastHost.vue`, montado en `App.vue`). */
export const toasts = reactive([]);

let nextId = 0;
const timers = new Map();

export function dismiss(id) {
    clearTimeout(timers.get(id));
    timers.delete(id);
    const i = toasts.findIndex(t => t.id === id);
    if (i !== -1) toasts.splice(i, 1);
}

/** Detiene la cuenta atrás de un aviso mientras se apunta o se enfoca. */
export function hold(id) {
    clearTimeout(timers.get(id));
}

export function release(id) {
    const t = toasts.find(x => x.id === id);
    if (!t) return;
    clearTimeout(timers.get(id));
    timers.set(id, setTimeout(() => dismiss(id), t.duration));
}

/**
 * Muestra un aviso. Con `action` (texto) y `onAction` ofrece un botón, por ejemplo «Deshacer», y dura más.
 * `error` lo pinta como fallo.
 */
export function toast(message, { action = '', onAction = null, error = false } = {}) {
    const id = ++nextId;
    toasts.push({ id, message, action, onAction, error, duration: action || error ? 8000 : 3500 });
    // Pocos a la vez: el más antiguo deja su sitio.
    while (toasts.length > 3) dismiss(toasts[0].id);
    release(id);
    return id;
}
