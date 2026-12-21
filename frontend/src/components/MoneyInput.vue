<template>
    <input v-model="text" inputmode="decimal" autocomplete="off" :placeholder="placeholder" :required="required" :aria-invalid="invalid" @input="onInput" @blur="onBlur" />
</template>

<script setup>
import { computed, ref, watch } from 'vue';
import { formatPlain, parseMoney } from '../money.js';

// `modelValue` son centavos (o null si está vacío o es inválido); el texto sigue el formato es-CO («1.234.567,50»).
const props = defineProps({ modelValue: { type: Number, default: null }, required: Boolean, placeholder: { type: String, default: '0' } });
const emit = defineEmits(['update:modelValue']);

const text = ref(props.modelValue === null ? '' : formatPlain(props.modelValue));
const invalid = computed(() => text.value.trim() !== '' && parseMoney(text.value) === null);

// Un cambio desde fuera (otro registro cargado en el formulario) reemplaza el texto; lo que se teclea aquí no.
watch(
    () => props.modelValue,
    v => {
        if (v !== parseMoney(text.value)) text.value = v === null ? '' : formatPlain(v);
    }
);

const onInput = () => emit('update:modelValue', parseMoney(text.value));
const onBlur = () => {
    const v = parseMoney(text.value);
    if (v !== null) text.value = formatPlain(v);
};
</script>
