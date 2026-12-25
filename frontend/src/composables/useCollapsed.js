import { reactive, ref } from 'vue';

const KEY = 'bitacora.tree.collapsed';

// El almacenamiento puede fallar (modo privado, datos bloqueados): la interfaz funciona igual sin recordar.
function load() {
    try {
        const ids = JSON.parse(localStorage.getItem(KEY) ?? '[]');
        return Array.isArray(ids) ? ids : [];
    } catch {
        return [];
    }
}

function save(set) {
    try {
        localStorage.setItem(KEY, JSON.stringify([...set]));
    } catch {
        // sin persistencia
    }
}

// Un único conjunto compartido por todos los niveles del árbol, recordado entre recargas.
const collapsed = reactive(new Set(load()));

// Si el árbol muestra los proyectos completados y archivados.
const CLOSED_KEY = 'bitacora.tree.closed';
const showClosed = ref(readClosed());

function readClosed() {
    try {
        return localStorage.getItem(CLOSED_KEY) === '1';
    } catch {
        return false;
    }
}

export function useCollapsed() {
    function toggle(id) {
        collapsed.has(id) ? collapsed.delete(id) : collapsed.add(id);
        save(collapsed);
    }
    function toggleClosed() {
        showClosed.value = !showClosed.value;
        try {
            localStorage.setItem(CLOSED_KEY, showClosed.value ? '1' : '0');
        } catch {
            // sin persistencia
        }
    }
    return { collapsed, toggle, showClosed, toggleClosed };
}
