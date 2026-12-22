import js from '@eslint/js';
import globals from 'globals';
import vue from 'eslint-plugin-vue';

// Solo reglas de corrección (variables sin usar, errores de plantilla, etc.), ninguna de estilo: el formato lo decide .prettierrc.json.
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
            // Admite los componentes de una sola palabra (Modal, Sparkline).
            'vue/multi-word-component-names': 'off',
        },
    },
    {
        // Configuración de Vite: corre en Node.
        files: ['vite.config.js', 'eslint.config.js'],
        languageOptions: { globals: globals.node },
    },
];
