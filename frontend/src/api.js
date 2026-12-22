import { today } from './dates.js';

// Prefijo de despliegue ('' en la raíz, '/bitacora' en una carpeta). Lo fija VITE_BASE al compilar.
const BASE = import.meta.env.BASE_URL.replace(/\/$/, '');

let unauthorizedHandler = () => { };
export const onUnauthorized = (fn) => (unauthorizedHandler = fn);

async function request(method, url, body) {
    let res;
    try {
        res = await fetch(BASE + url, {
            method,
            headers: { 'X-Requested-With': 'fetch', ...(body ? { 'Content-Type': 'application/json' } : {}) },
            body: body ? JSON.stringify(body) : undefined,
        });
    } catch {
        // Sin conexión, servidor caído o petición cancelada: el mensaje del navegador («Failed to fetch») no le sirve al usuario.
        throw new Error('No se pudo conectar con el servidor');
    }
    // El cuerpo se lee como texto: un fallo de servidor o de proxy suele ser HTML, no JSON.
    const text = await res.text();
    let data = null;
    try {
        data = text ? JSON.parse(text) : null;
    } catch {
        // no es JSON: se trata abajo según el estado de la respuesta
    }
    if (res.status === 401 && !url.startsWith('/api/auth/login')) unauthorizedHandler();
    if (!res.ok) throw new Error(data?.error || `Error ${res.status}`);
    if (data === null) throw new Error('Respuesta inválida del servidor');
    return data;
}

export const api = {
    login: (username, password) => request('POST', '/api/auth/login', { username, password }),
    logout: () => request('POST', '/api/auth/logout'),
    me: () => request('GET', '/api/auth/me'),
    changePassword: (data) => request('PUT', '/api/auth/password', data),

    users: () => request('GET', '/api/users'),
    createUser: (data) => request('POST', '/api/users', data),
    updateUser: (id, data) => request('PUT', `/api/users/${id}`, data),
    deleteUser: (id) => request('DELETE', `/api/users/${id}`),

    projects: () => request('GET', '/api/projects'),
    project: (id) => request('GET', `/api/projects/${id}`),
    createProject: (data) => request('POST', '/api/projects', data),
    updateProject: (id, data) => request('PUT', `/api/projects/${id}`, data),
    deleteProject: (id, deleteFinance = false) => request('DELETE', `/api/projects/${id}${deleteFinance ? '?finance=delete' : ''}`),

    phases: (pid) => request('GET', `/api/projects/${pid}/phases`),
    createPhase: (pid, data) => request('POST', `/api/projects/${pid}/phases`, data),
    updatePhase: (id, data) => request('PUT', `/api/phases/${id}`, data),
    reorderPhases: (pid, ids) => request('PUT', `/api/projects/${pid}/phases/order`, { ids }),
    deletePhase: (id, moveTo) => request('DELETE', `/api/phases/${id}${moveTo ? `?move_to=${moveTo}` : ''}`),

    tasks: (pid, includeChildren = false) => request('GET', `/api/projects/${pid}/tasks${includeChildren ? '?include_children=1' : ''}`),
    pendingTasks: () => request('GET', '/api/tasks/pending'),
    createTask: (pid, data) => request('POST', `/api/projects/${pid}/tasks`, data),
    updateTask: (id, data) => request('PUT', `/api/tasks/${id}`, data),
    moveTask: (id, phaseId, index) => request('POST', `/api/tasks/${id}/move`, { phase_id: phaseId, index }),
    deleteTask: (id) => request('DELETE', `/api/tasks/${id}`),

    financeAccounts: () => request('GET', '/api/finance/accounts'),
    financeAccount: id => request('GET', `/api/finance/accounts/${id}`),
    createFinanceAccount: data => request('POST', '/api/finance/accounts', data),
    updateFinanceAccount: (id, data) => request('PUT', `/api/finance/accounts/${id}`, data),
    deleteFinanceAccount: id => request('DELETE', `/api/finance/accounts/${id}`),
    reorderFinanceAccounts: ids => request('PUT', '/api/finance/accounts/order', { ids }),

    accountCard: (id, today) => request('GET', `/api/finance/accounts/${id}/card?today=${today}`),

    financeCategories: () => request('GET', '/api/finance/categories'),
    createFinanceCategory: data => request('POST', '/api/finance/categories', data),
    updateFinanceCategory: (id, data) => request('PUT', `/api/finance/categories/${id}`, data),
    deleteFinanceCategory: id => request('DELETE', `/api/finance/categories/${id}`),

    reportCashflow: (from, to) => request('GET', `/api/finance/reports/cashflow?from=${from}&to=${to}`),
    reportCategories: (from, to) => request('GET', `/api/finance/reports/categories?from=${from}&to=${to}`),
    reportNetworth: (from, to) => request('GET', `/api/finance/reports/networth?from=${from}&to=${to}`),
    projectCosts: id => request('GET', `/api/finance/projects/${id}/costs?include_children=1`),

    budgets: month => request('GET', `/api/finance/budgets?month=${month}`),
    setBudget: data => request('PUT', '/api/finance/budgets', data),
    copyBudgets: (from, to) => request('POST', '/api/finance/budgets/copy', { from, to }),

    goals: () => request('GET', `/api/finance/goals?today=${today()}`),
    createGoal: data => request('POST', '/api/finance/goals', data),
    updateGoal: (id, data) => request('PUT', `/api/finance/goals/${id}`, data),
    deleteGoal: id => request('DELETE', `/api/finance/goals/${id}`),

    upcoming: () => request('GET', `/api/finance/upcoming?today=${today()}`),
    loanSchedule: id => request('GET', `/api/finance/accounts/${id}/schedule`),
    payLoan: (id, data) => request('POST', `/api/finance/accounts/${id}/payment`, data),
    valuations: (id, today) => request('GET', `/api/finance/accounts/${id}/valuations?today=${today}`),
    setValuation: (id, date, value) => request('PUT', `/api/finance/accounts/${id}/valuations`, { date, value }),
    deleteValuation: id => request('DELETE', `/api/finance/valuations/${id}`),

    recurring: () => request('GET', '/api/finance/recurring'),
    createRecurring: data => request('POST', '/api/finance/recurring', data),
    updateRecurring: (id, data) => request('PUT', `/api/finance/recurring/${id}`, data),
    deleteRecurring: id => request('DELETE', `/api/finance/recurring/${id}`),
    confirmRecurring: (id, data = {}) => request('POST', `/api/finance/recurring/${id}/confirm`, data),
    skipRecurring: id => request('POST', `/api/finance/recurring/${id}/skip`),

    transactions: (params = {}) => {
        const q = new URLSearchParams(Object.entries(params).filter(([, v]) => v !== '' && v !== null && v !== undefined));
        return request('GET', `/api/finance/transactions${q.size ? `?${q}` : ''}`);
    },
    createTransaction: data => request('POST', '/api/finance/transactions', data),
    updateTransaction: (id, data) => request('PUT', `/api/finance/transactions/${id}`, data),
    deleteTransaction: id => request('DELETE', `/api/finance/transactions/${id}`),
};
