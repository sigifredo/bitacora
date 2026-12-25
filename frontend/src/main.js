import '@fontsource-variable/instrument-sans';
import '@fontsource-variable/geist-mono';
import './styles/main.scss';
import { createApp, watch } from 'vue';
import { createRouter, createWebHistory } from 'vue-router';
import App from './App.vue';
import DashboardView from './views/DashboardView.vue';
import LoginView from './views/LoginView.vue';
import { auth } from './store.js';

const router = createRouter({
    history: createWebHistory(import.meta.env.BASE_URL),
    routes: [
        { path: '/login', component: LoginView, meta: { public: true } },
        { path: '/', component: DashboardView },
        { path: '/tareas', component: () => import('./views/HomeView.vue') },
        { path: '/pendientes', redirect: to => ({ path: '/tareas', query: to.query }) },
        { path: '/projects/:id(\\d+)', component: () => import('./views/ProjectView.vue'), props: true },
        {
            path: '/finanzas',
            component: () => import('./views/finance/FinanceLayout.vue'),
            children: [
                { path: '', component: () => import('./views/finance/FinanceView.vue') },
                { path: 'movimientos', component: () => import('./views/finance/TransactionsView.vue') },
                { path: 'cuentas/:id(\\d+)', component: () => import('./views/finance/AccountView.vue'), props: true },
                { path: 'presupuesto', component: () => import('./views/finance/BudgetView.vue') },
                { path: 'recurrentes', component: () => import('./views/finance/RecurringView.vue') },
                { path: 'reportes', component: () => import('./views/finance/ReportsView.vue') },
                { path: 'metas', component: () => import('./views/finance/GoalsView.vue') },
                { path: 'categorias', component: () => import('./views/finance/CategoriesView.vue') },
            ],
        },
        { path: '/users', component: () => import('./views/UsersView.vue'), meta: { admin: true } },
    ],
});

router.beforeEach(async (to) => {
    if (!auth.ready) await auth.init();
    if (!auth.user && !to.meta.public) return { path: '/login', query: { next: to.fullPath } };
    if (auth.user && to.path === '/login') return '/';
    if (to.meta.admin && !auth.isAdmin) return '/';
});

// Las vistas se descargan al visitarlas. Tras un despliegue, una pestaña abierta pide chunks con nombres que ya no existen:
// se recarga la página una vez para traer el index.html nuevo (la marca evita un bucle si el chunk falta de verdad).
const RELOADED = 'chunk-reloaded';
router.onError((error, to) => {
    const missing = /dynamically imported module|Importing a module script failed|error loading dynamically/i.test(error?.message ?? '');
    if (!missing || sessionStorage.getItem(RELOADED)) throw error;
    sessionStorage.setItem(RELOADED, '1');
    location.assign(router.resolve(to.fullPath).href);
});
router.afterEach(() => sessionStorage.removeItem(RELOADED));

// Si la sesión expira a mitad de uso, volver al login.
watch(
    () => auth.user,
    (user) => {
        if (!user && router.currentRoute.value.path !== '/login') router.push('/login');
    }
);

createApp(App).use(router).mount('#app');
