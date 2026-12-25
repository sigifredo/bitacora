<template>
    <header class="page-head">
        <h1>Movimientos</h1>
        <div class="actions"><button class="primary" :disabled="!finance.activeAccounts.length" @click="finance.compose()">+ Movimiento</button></div>
    </header>
    <p v-if="project" class="muted scope">
        Movimientos del proyecto <router-link :to="`/projects/${project.id}`">{{ project.name }}</router-link> · <router-link to="/finanzas/movimientos">Ver todos</router-link>
    </p>
    <TransactionTable :project-id="project?.id ?? null" :initial-period="route.query.periodo === 'mes' ? 'month' : 'all'" />
</template>

<script setup>
import { computed } from 'vue';
import { useRoute } from 'vue-router';
import TransactionTable from '../../components/TransactionTable.vue';
import { finance, store } from '../../store.js';

// `?project_id=N` (desde la ficha de un proyecto) limita la lista a lo registrado contra ese proyecto.
const route = useRoute();
const project = computed(() => (route.query.project_id ? store.byId(route.query.project_id) : null));

</script>
