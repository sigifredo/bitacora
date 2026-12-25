import { shallowRef } from 'vue';

/** Confirmación pendiente (`null` si no hay ninguna). La dibuja `ConfirmDialog.vue`, montado en `App.vue`. */
export const confirmation = shallowRef(null);

/**
 * Pide elegir una de varias acciones. Resuelve con el `value` elegido, o con `null` si se cancela (botón, Esc, fondo
 * o ×): cancelar nunca ejecuta nada.
 * @param options.actions lista de `{ value, label, kind }`; `kind` es la clase del botón (`primary`, `danger`, `danger solid`)
 */
export function choose({ title, message, actions, cancelLabel = 'Cancelar' }) {
    return new Promise(resolve => {
        confirmation.value?.resolve(null);
        confirmation.value = { title, message, actions, cancelLabel, resolve };
    });
}

/** Confirmación de una sola acción; resuelve `true` o `false`. */
export async function ask({ title, message, action = 'Eliminar', kind = 'danger solid', cancelLabel }) {
    return (await choose({ title, message, cancelLabel, actions: [{ value: true, label: action, kind }] })) === true;
}

export function answer(value) {
    const current = confirmation.value;
    confirmation.value = null;
    current?.resolve(value);
}
