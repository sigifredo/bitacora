import { reactive } from 'vue';
import { api, onUnauthorized } from './api.js';
import { today } from './dates.js';

export const store = reactive({
    projects: [],
    async refresh() {
        this.projects = await api.projects();
    },
    children(parentId) {
        return this.projects.filter((p) => (p.parent_id ?? null) === parentId);
    },
    byId(id) {
        return this.projects.find((p) => p.id === Number(id));
    },
    /** Cadena de ancestros desde la raíz hasta el proyecto (incluido). */
    path(id) {
        const out = [];
        for (let p = this.byId(id); p; p = p.parent_id ? this.byId(p.parent_id) : null) out.unshift(p);
        return out;
    },
});

/** Cuentas y categorías del usuario (privadas). `version` sube con cada cambio financiero para que las vistas abiertas se recarguen. */
export const finance = reactive({
    accounts: [],
    categories: [],
    recurring: [],
    goals: [],
    version: 0,
    /** Formulario global de movimiento: `null` cerrado; `{ accountId, projectId }` abierto (con la cuenta y el proyecto sugeridos, si hay). */
    composer: null,
    compose(accountId = null, projectId = null) {
        this.composer = { accountId, projectId };
    },
    async refresh() {
        [this.accounts, this.categories, this.recurring, this.goals] = await Promise.all([api.financeAccounts(), api.financeCategories(), api.recurring(), api.goals()]);
    },
    /** Tras crear, editar o borrar cualquier dato financiero. */
    async changed() {
        await this.refresh();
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

export const auth = reactive({
    user: null,
    ready: false,
    users: [],
    get isAdmin() {
        return this.user?.role === 'admin';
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
