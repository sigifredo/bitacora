<template>
    <Modal v-if="confirmation" :title="confirmation.title" :guard="false" @close="answer(null)">
        <p v-if="confirmation.message" class="pre">{{ confirmation.message }}</p>
        <footer>
            <button type="button" autofocus @click="answer(null)">{{ confirmation.cancelLabel }}</button>
            <button v-for="a in confirmation.actions" :key="a.label" type="button" :class="a.kind" @click="answer(a.value)">{{ a.label }}</button>
        </footer>
    </Modal>
</template>

<script setup>
import Modal from './Modal.vue';
import { answer, confirmation } from '../composables/useConfirm.js';
</script>
