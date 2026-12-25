import { reactive } from 'vue';
import { api } from '../api.js';
import { store, taskForm } from '../store.js';
import { toast } from './useToast.js';

/** Tareas que se están completando: su casilla queda deshabilitada mientras tanto. */
export const completing = reactive(new Set());

// Las vistas abiertas se recargan al subir `taskForm.version`, aunque el usuario haya cambiado de pantalla.
async function refresh() {
    await store.refresh();
    taskForm.version++;
}

const report = e => toast(e.message, { error: true });

/**
 * Completa una tarea moviéndola al final de la primera fase cerrada de su proyecto, con «Deshacer» que la devuelve
 * a su fase y a su lugar. Sin fase cerrada no hay adónde moverla: se llama a `open(task)` y se explica.
 */
export async function completeTask(task, { open } = {}) {
    if (completing.has(task.id)) return;
    completing.add(task.id);
    try {
        const [phases, tasks] = await Promise.all([api.phases(task.project_id), api.tasks(task.project_id, false)]);
        const done = phases.find(f => f.is_closed);
        if (!done) {
            toast('Este proyecto no tiene una fase cerrada: márcala en «Configurar fases».', { error: true });
            open?.(task);
            return;
        }
        const current = tasks.find(t => t.id === task.id) ?? task;
        // El índice es el número de tareas que la preceden en su fase (las posiciones pueden tener huecos).
        const index = tasks.filter(t => t.phase_id === current.phase_id && (t.position < current.position || (t.position === current.position && t.id < current.id))).length;
        await api.moveTask(current.id, done.id, 1_000_000);
        toast(`«${current.title}» completada`, {
            action: 'Deshacer',
            onAction: () => api.moveTask(current.id, current.phase_id, index).then(refresh).catch(report),
        });
        await refresh();
    } catch (e) {
        report(e);
    } finally {
        completing.delete(task.id);
    }
}
