<template>
    <header class="page-head">
        <h1>Movimientos</h1>
        <div class="actions"><button class="primary" :disabled="!finance.activeAccounts.length" @click="finance.compose()">+ Movimiento</button></div>
    </header>
    <TransactionTable />
</template>

<script setup>
import TransactionTable from '../../components/TransactionTable.vue';
import { finance } from '../../store.js';

</script>
