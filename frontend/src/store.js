import { computed, reactive } from 'vue';
import { api, onUnauthorized } from './api.js';
import { today } from './dates.js';

export const store = reactive({
    projects: [],
    async refresh() {
        this.projects = await api.projects();
    },
    children(parentId) {
        return childrenByParent.value.get(parentId) ?? [];
    },
    byId(id) {
        return projectsById.value.get(Number(id));
    },
    /** Activo él y todos sus ancestros: un subproyecto de uno en pausa también está en pausa. */
    isActive(id) {
        return this.path(id).every(p => p.status === 'active');
    },
    /** Cadena de ancestros desde la raíz hasta el proyecto (incluido). */
    path(id) {
        const out = [];
        for (let p = this.byId(id); p; p = p.parent_id ? this.byId(p.parent_id) : null) out.unshift(p);
        return out;
    },
});

// Índices de la lista plana de proyectos: se reconstruyen una vez por cambio de `store.projects` y no en cada consulta del árbol.
const projectsById = computed(() => new Map(store.projects.map((p) => [p.id, p])));
const childrenByParent = computed(() => {
    const map = new Map();
    for (const p of store.projects) {
        const key = p.parent_id ?? null;
        if (!map.has(key)) map.set(key, []);
        map.get(key).push(p);
    }
    return map;
});

const FINANCE_LOADERS = {
    accounts: () => api.financeAccounts(),
    categories: () => api.financeCategories(),
    recurring: () => api.recurring(),
    goals: () => api.goals(),
};

/** Cuentas y categorías del usuario (privadas). `version` sube con cada cambio financiero para que las vistas abiertas se recarguen. */
export const finance = reactive({
    accounts: [],
    categories: [],
    recurring: [],
    goals: [],
    version: 0,
    /** Formulario global de movimiento: `null` cerrado; `{ accountId, projectId, preset }` abierto (cuenta y proyecto sugeridos, y `preset` = `{ type, toAccountId, amount }` para traerlo ya relleno). */
    composer: null,
    compose(accountId = null, projectId = null, preset = null) {
        this.composer = { accountId, projectId, preset };
    },
    /** Recarga solo las partes pedidas (por defecto, todas) y las aplica juntas. */
    async refresh(parts = Object.keys(FINANCE_LOADERS)) {
        const loaded = await Promise.all(parts.map((part) => FINANCE_LOADERS[part]()));
        parts.forEach((part, i) => (this[part] = loaded[i]));
    },
    /**
     * Tras crear, editar o borrar cualquier dato financiero. `parts` limita lo que se recarga a lo que el cambio puede haber
     * modificado: un movimiento cambia `accounts` (saldos) y `goals` (lo ahorrado); una categoría, `categories` y `recurring`
     * (que lleva su nombre); una meta, `goals`; una recurrente, `recurring`. Sin `parts` se recarga todo.
     */
    async changed(parts) {
        await this.refresh(parts);
        this.version++;
    },
    account(id) {
        return this.accounts.find(a => a.id === Number(id));
    },
    category(id) {
        return this.categories.find(c => c.id === Number(id));
    },
    get activeAccounts() {
        return this.accounts.filter(a => !a.is_archived);
    },
    /** Recurrencias vigentes cuya fecha ya llegó: esperan que se registren u omitan. */
    get dueRecurring() {
        const t = today();
        return this.recurring.filter(r => !r.finished && r.next_date <= t);
    },
    /** Suma del valor de las cuentas no archivadas (las deudas son negativas; una inversión valorizada cuenta por su valor, no por lo aportado). */
    get netWorth() {
        return this.activeAccounts.reduce((sum, a) => sum + a.value, 0);
    },
    clear() {
        this.composer = null;
        this.accounts = [];
        this.categories = [];
        this.recurring = [];
        this.goals = [];
    },
});

/**
 * Formulario global de tarea nueva. `version` sube con cada cambio de tareas hecho fuera de la vista que las muestra
 * (crear desde «+ Nuevo», completar, deshacer), para que las vistas abiertas se recarguen.
 */
export const taskForm = reactive({
    composer: null, // null cerrado; { projectId } abierto, con el proyecto sugerido si lo hay
    version: 0,
    compose(projectId = null) {
        this.composer = { projectId };
    },
});

export const auth = reactive({
    user: null,
    ready: false,
    users: [],
    get isAdmin() {
        return this.user?.role === 'admin';
    },
    /** Con un solo usuario activo, todo lo relativo a responsables se oculta. */
    get multiuser() {
        return this.users.filter(u => u.is_active).length > 1;
    },
    async init() {
        try {
            this.user = await api.me();
        } catch {
            this.user = null;
        }
        this.ready = true;
        if (this.user) await this.loadData();
    },
    async login(username, password) {
        this.user = await api.login(username, password);
        await this.loadData();
    },
    async logout() {
        await api.logout().catch(() => { });
        this.user = null;
        store.projects = [];
        finance.clear();
        taskForm.composer = null;
    },
    async loadData() {
        [store.projects, this.users] = await Promise.all([api.projects(), api.users(), finance.refresh()]);
    },
    async refreshUsers() {
        this.users = await api.users();
    },
});

onUnauthorized(() => (auth.user = null));

export const ROLE = { admin: 'Administrador', member: 'Miembro' };
export const STATUS = {
    active: 'Activo',
    paused: 'En pausa',
    completed: 'Completado',
    archived: 'Archivado',
};
export const ACCOUNT_TYPE = {
    cash: 'Efectivo',
    checking: 'Cuenta corriente',
    savings: 'Cuenta de ahorros',
    credit_card: 'Tarjeta de crédito',
    loan: 'Préstamo',
    investment: 'Inversión',
    other: 'Otra',
};
/** Agrupación de las cuentas en la pantalla de finanzas y la barra lateral. */
export const ACCOUNT_GROUPS = [
    { label: 'Efectivo y bancos', types: ['cash', 'checking', 'savings', 'other'] },
    { label: 'Tarjetas de crédito', types: ['credit_card'] },
    { label: 'Préstamos', types: ['loan'] },
    { label: 'Inversiones', types: ['investment'] },
];
export const FREQUENCY = { weekly: 'Cada semana', biweekly: 'Cada 2 semanas', monthly: 'Cada mes', yearly: 'Cada año' };
export const TX_TYPE = { expense: 'Gasto', income: 'Ingreso', transfer: 'Transferencia' };
export const PRIORITY = { low: 'Baja', normal: 'Normal', high: 'Alta', urgent: 'Urgente' };
