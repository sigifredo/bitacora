import js from '@eslint/js';
import globals from 'globals';
import vue from 'eslint-plugin-vue';

// Solo reglas de corrección (variables sin usar, errores de plantilla, etc.): el formato lo decide .prettierrc.json y el código
// existente mezcla estilos, así que no se activa ninguna regla de estilo.
export default [
    { ignores: ['dist/**'] },
    js.configs.recommended,
    ...vue.configs['flat/essential'],
    {
        languageOptions: {
            globals: { ...globals.browser, __APP_VERSION__: 'readonly' },
        },
        rules: {
            'no-unused-vars': ['error', { argsIgnorePattern: '^_', caughtErrors: 'none' }],
            // Modal y Sparkline son nombres de una palabra; renombrarlos no aporta nada.
            'vue/multi-word-component-names': 'off',
        },
    },
    {
        // Configuración de Vite: corre en Node.
        files: ['vite.config.js', 'eslint.config.js'],
        languageOptions: { globals: globals.node },
    },
];
