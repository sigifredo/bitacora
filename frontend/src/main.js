import '@fontsource-variable/instrument-sans';
import '@fontsource-variable/geist-mono';
import './styles/main.scss';
import { createApp, watch } from 'vue';
import { createRouter, createWebHistory } from 'vue-router';
import App from './App.vue';
import DashboardView from './views/DashboardView.vue';
import HomeView from './views/HomeView.vue';
import LoginView from './views/LoginView.vue';
import ProjectView from './views/ProjectView.vue';
import UsersView from './views/UsersView.vue';
import AccountView from './views/finance/AccountView.vue';
import BudgetView from './views/finance/BudgetView.vue';
import GoalsView from './views/finance/GoalsView.vue';
import ReportsView from './views/finance/ReportsView.vue';
import RecurringView from './views/finance/RecurringView.vue';
import CategoriesView from './views/finance/CategoriesView.vue';
import FinanceView from './views/finance/FinanceView.vue';
import TransactionsView from './views/finance/TransactionsView.vue';
import { auth } from './store.js';

const router = createRouter({
    history: createWebHistory(import.meta.env.BASE_URL),
    routes: [
        { path: '/login', component: LoginView, meta: { public: true } },
        { path: '/', component: DashboardView },
        { path: '/pendientes', component: HomeView },
        { path: '/projects/:id(\\d+)', component: ProjectView, props: true },
        { path: '/finanzas', component: FinanceView },
        { path: '/finanzas/movimientos', component: TransactionsView },
        { path: '/finanzas/cuentas/:id(\\d+)', component: AccountView, props: true },
        { path: '/finanzas/presupuesto', component: BudgetView },
        { path: '/finanzas/recurrentes', component: RecurringView },
        { path: '/finanzas/reportes', component: ReportsView },
        { path: '/finanzas/metas', component: GoalsView },
        { path: '/finanzas/categorias', component: CategoriesView },
        { path: '/users', component: UsersView, meta: { admin: true } },
    ],
});

router.beforeEach(async (to) => {
    if (!auth.ready) await auth.init();
    if (!auth.user && !to.meta.public) return { path: '/login', query: { next: to.fullPath } };
    if (auth.user && to.path === '/login') return '/';
    if (to.meta.admin && !auth.isAdmin) return '/';
});

// Si la sesión expira a mitad de uso, volver al login.
watch(
    () => auth.user,
    (user) => {
        if (!user && router.currentRoute.value.path !== '/login') router.push('/login');
    }
);

createApp(App).use(router).mount('#app');
