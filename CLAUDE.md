# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Bitácora: gestor de proyectos personales (tipo OpenProject): proyectos con subproyectos ilimitados, tareas, fases de kanban configurables, vistas tablero y tabla, usuarios con roles. Incluye una app nativa de Android (cliente de la misma API, en `android/`). PHP 8.3 (versión de producción; el entorno de desarrollo tiene 8.4, no usar sintaxis ni funciones exclusivas de 8.4) sin dependencias (sin Composer) + Vue 3/Vite/SCSS + MariaDB. La documentación de usuario y los textos de la interfaz están en español.

## Comandos

```bash
# Backend (desde la raíz). Configuración en backend/.env (plantilla: backend/.env.example)
mariadb NOMBRE_BD < backend/database/schema.sql   # esquema en una base vacía (no hay migraciones)
php backend/bin/create-user.php <usuario> <email> <nombre completo> [admin|member] [contraseña]
php -S 127.0.0.1:8000 -t backend/public backend/public/index.php

# Frontend (pnpm, no npm)
cd frontend && pnpm install
pnpm dev      # :5173; por defecto el proxy de /api apunta a Apache (http://localhost/bitacora/index.php)
API_TARGET=http://127.0.0.1:8000 API_PREFIX= pnpm dev   # proxy hacia el servidor embebido de PHP
pnpm build

# Android (desde android/; JDK 17+, SDK 36; sin wrapper de Gradle versionado)
gradle assembleDebug     # APK en app/build/outputs/apk/debug/
gradle assembleRelease   # firmado con android/keystore.properties si existe; si no, sin firmar
```

No hay linter configurado. Pruebas de integración de la API: `php backend/tests/run.php [filtro]` (el filtro es un texto del nombre de la prueba). Usan una base aparte (`BITACORA_TEST_DB`, por defecto `project_admin`; se aborta si coincide con `DB_NAME`), que se recrea desde `database/schema.sql` en cada ejecución, y un servidor embebido propio con varios workers. Cada prueba es una closure en `backend/tests/cases/*.php` que devuelve un arreglo `nombre => closure`; `Suite` ofrece aserciones y helpers (`project`, `task`, `phases`) y `Client` un cliente HTTP con cookies. Un cambio de esquema se hace en `schema.sql`, porque las pruebas parten de él. Además: `php -l` por archivo y `pnpm build` (el frontend no tiene pruebas automáticas).

pnpm 11 bloquea scripts de instalación: los builds permitidos (`esbuild`, `@parcel/watcher`) están en `frontend/pnpm-workspace.yaml` (`allowBuilds`). Una dependencia nueva con postinstall hay que añadirla ahí.

## Arquitectura

**Backend** (`backend/`): front controller único `public/index.php` que registra todas las rutas con un `Router` propio (`src/Http.php`, junto con `HttpError` y `Validate`). No hay autoload: `index.php` hace `require_once` explícito de cada clase, así que un controlador nuevo debe añadirse a esa lista. Los controladores son clases con métodos estáticos `(array $params, array $body)` que devuelven arrays (se serializan a JSON) o lanzan `HttpError`. Acceso a datos con `Db` (PDO, sentencias preparadas, `.env` propio cargado por `Db::loadEnvFile`).

Autenticación (`src/Auth.php`): sesión PHP por cookie, que se abre en modo solo lectura (`read_and_close`) para no serializar peticiones concurrentes, salvo en login, logout, cambio de contraseña propia y `PUT /api/users/{id}` (que renuevan la sesión); una ruta que necesite escribir en `$_SESSION` debe añadirse a esa excepción en `index.php`. Cada sesión guarda `user_id`, `session_version` e `issued_at`: `Auth::user()` la rechaza si `users.session_version` cambió (cambio o restablecimiento de contraseña, que llaman a `Auth::renewSession` para conservar la sesión actual) o si pasó `SESSION_LIFETIME`. El login limita los intentos fallidos (`login_attempts`, 429 con `Retry-After`) y verifica siempre un hash del mismo coste, también para usuarios inexistentes: los hashes se crean solo con `Auth::hashPassword` (coste fijo `HASH_COST`) y, si se cambia el coste, hay que regenerar `DECOY_HASH`. En `index.php`, toda ruta salvo login/logout pasa por `Auth::require()`, y toda petición no GET exige la cabecera `X-Requested-With: fetch` (defensa CSRF; el frontend la envía en `api.js`). Los permisos de admin se comprueban dentro de cada controlador con `Auth::requireAdmin()`. No existe pertenencia de usuarios a proyectos: cualquier usuario autenticado ve y edita todo.

Esquema: `database/schema.sql` es la única fuente y se importa una vez en una base vacía (producción, sin shell: phpMyAdmin); no hay migraciones ni ruta de actualización entre versiones. Un cambio de esquema se edita ahí y se anota en `CHANGELOG.md`. El primer administrador de producción sale de `database/seed-admin.sql` (plantilla con hash bcrypt generado en local); `bin/create-user.php` es solo para desarrollo.

Modelo de datos y reglas que cruzan archivos:

- `projects` es un árbol por `parent_id` con `ON DELETE CASCADE`: borrar un proyecto elimina subproyectos, fases y tareas. `ProjectController::update` impide ciclos.
- **Las fases son por proyecto, no globales.** Al crear un subproyecto se copian las fases del padre (`seedPhases`); un proyecto raíz recibe las predeterminadas. Una tarea solo puede estar en una fase de su propio proyecto (`assertPhaseBelongs`).
- **`PUT` es parcial** en tareas, proyectos, fases y usuarios: los campos ausentes conservan su valor y un `null` explícito vacía los que admiten nulo (se implementa como «valores actuales + lo enviado» antes de validar). Los controladores nuevos deben seguir la misma regla.
- Fase con `is_closed = 1` cuenta como trabajo terminado: de ahí salen `done_count`/`task_count` (tareas directas) y `total_done_count`/`total_task_count` (incluye descendientes, vía CTE recursivo) en `ProjectController::SELECT`. La interfaz muestra el progreso total.
- Borrar una fase con tareas exige `?move_to=<fase>` (el controlador renumera `position` en el destino); un proyecto nunca puede quedarse sin fases.
- Las operaciones que calculan o renumeran `position` o borran filas con dependientes van dentro de `Db::transaction(...)` y bloquean la fila padre con `SELECT ... FOR UPDATE` (proyecto para fases, fase para tareas, padre o raíces para proyectos) antes de llamar a `Db::nextPosition`; sin ese bloqueo dos altas simultáneas obtienen la misma posición.
- El orden es explícito con enteros `position` (tareas dentro de su fase, fases dentro del proyecto). `POST /api/tasks/{id}/move` recibe `phase_id` e `index` y renumera toda la fase destino en una transacción.
- `GET /api/projects/{id}/tasks?include_children=1` usa un CTE recursivo para traer las tareas de todos los descendientes.

**Finanzas** (tablas `fi_*`, controladores `AccountController`, `CategoryController` y `TransactionController`, rutas `/api/finance/*`): a diferencia de proyectos y tareas, **todo es privado por usuario**. Cada fila lleva `user_id`; cualquier lectura o escritura de un id pasa por `Finance::owned()` (404 si es de otro, también para un admin) y las referencias del cuerpo (cuenta, categoría, meta) por `Finance::ownedId()`; el `project_id` de un movimiento sí puede ser cualquiera porque los proyectos son compartidos. Los importes son enteros en centavos con signo (`Validate::money` rechaza decimales y texto); el saldo de una cuenta no se guarda, se calcula como `opening_balance` más sus movimientos. Una transferencia son dos filas enlazadas por `transfer_peer_id` que se crean, editan y borran juntas en una transacción, y los totales de ingresos y gastos las excluyen. En la entrada, `type` (`expense|income|transfer`) y un `amount` positivo; la respuesta trae el importe con signo. Las posiciones de cuentas y categorías se calculan bloqueando la fila del usuario (`Finance::lockUser()`).

**Frontend** (`frontend/src/`): SPA con `vue-router`; no hay Pinia. `store.js` exporta dos objetos `reactive` globales: `store` (lista plana de proyectos con helpers `children`/`path`/`byId`, de la que sale el árbol de la barra lateral) y `auth` (usuario actual, lista de usuarios, carga inicial tras login). `api.js` es el único punto de `fetch`; un 401 dispara `onUnauthorized` y `main.js` redirige a `/login`. El guard de rutas en `main.js` carga la sesión una vez (`auth.init`) y protege `/users` con `meta.admin`.

`views/ProjectView.vue` orquesta el proyecto: carga fases y tareas, alterna entre `BoardView` (kanban con drag and drop HTML5 nativo), `TableView` (orden, filtros) y `PhasesSettings`, y abre los modales. Las tareas de un subproyecto vistas desde la tabla del padre se editan navegando a ese subproyecto (cada uno tiene sus propias fases).

Despliegue en raíz o subcarpeta: el frontend toma el prefijo de `VITE_BASE` en el build (`import.meta.env.BASE_URL` alimenta `createWebHistory` y `api.js`); `backend/public/.htaccess` envía todo lo que no sea archivo a `index.php`, que deduce el prefijo de `SCRIPT_NAME`, atiende `/api/*` y sirve `index.html` (copiado del `dist`) para el resto. Un `fetch` o enlace nuevo debe pasar por `BASE_URL`, nunca con `/` absoluto fuera de `api.js`.

El estado financiero vive en el objeto reactivo `finance` de `store.js` (cuentas con saldo y categorías); tras cualquier cambio hay que llamar a `finance.changed()`, que recarga y sube `finance.version` para que las vistas abiertas (`TransactionTable`) se refresquen, y el formulario global de movimiento se abre con `finance.compose(cuentaId?)`. Los importes se muestran y se leen solo con `money.js` (`formatMoney`, `parseMoney`, formato es-CO) y los campos de importe usan `MoneyInput.vue`; nunca flotantes. Las acciones asíncronas de la interfaz que pueden fallar van envueltas en `useGuard` (`composables/useGuard.js`), que expone `error` para mostrarlo y evita promesas rechazadas sin atender; las fechas «de hoy» salen de `dates.js` (hora local), nunca de `toISOString()`. Filtros y ordenamiento de las tablas de tareas viven en `composables/useTaskTable.js` (un único orden de prioridad: ▲ = urgente primero). `ProjectView` aplica los movimientos del tablero de forma optimista y descarta respuestas obsoletas con `latestOnly()`.

Estilos: la capa global vive en `src/styles/` (`main.scss` carga los parciales: tema, base, formularios, badge, layout y las primitivas compartidas `.toolbar`/`.grid`) y todo lo demás en el `<style scoped lang='scss'>` del componente que lo usa, con sus media queries al lado. Variables Sass, mixins y breakpoints están en `styles/_tokens.scss` (sin salida CSS) y cada SFC los carga con `@use '../styles/tokens' as *;`. Los colores son propiedades CSS (`--bg`, `--accent`…) con modo oscuro por `prefers-color-scheme`, no variables Sass; el sistema de diseño (tokens, tipografía, marca, componentes y reglas) está en `docs/sistema-de-diseno.md` y ningún componente debe llevar colores fijos fuera de los tokens, `BrandMark.vue`, la lista de colores de fase de `PhasesSettings.vue` y el color por defecto que el usuario elige para cuentas y categorías. La marca dentro de la interfaz es `components/BrandMark.vue`, no `logo.svg`. El contenido que un componente recibe por slot (los formularios dentro de `Modal`) no hereda el ámbito de este: sus reglas van con `:deep()` o en el componente que lo declara.

**Android** (`android/`, Kotlin + Jetpack Compose, `minSdk`/`targetSdk` 36, paquete `app.bitacora`): cliente de la misma API, sin cambios en el backend; usa la sesión por cookie y la cabecera `X-Requested-With: fetch`. `data/Api.kt` es el único punto de red (OkHttp, `PersistentCookieJar` en SharedPreferences; equivale a `frontend/src/api.js`), `data/Models.kt` define los modelos, `AppViewModel.kt` concentra el estado y las acciones (con su propio `guard` análogo a `useGuard`) y `ui/Screens.kt` / `ui/TaskDialog.kt` la interfaz (inicio con «Pendientes» y árbol de proyectos, tablero por fases con «Mover a» en lugar de arrastrar, tabla de tareas, alta y edición de tareas). Quedan fuera la gestión de fases, proyectos y usuarios. El servidor se indica en el login con su prefijo (en el emulador, `http://10.0.2.2:8000`). Si el backend cambia el contrato de una ruta que usa la app, hay que ajustar también `Api.kt`/`Models.kt`.

**Versiones independientes:** backend y frontend comparten versión (`backend/VERSION`, registro en `CHANGELOG.md`); la app de Android tiene la suya (`android/VERSION`, registro en `android/CHANGELOG.md`) y de ella se deriva `versionCode = mayor*10000 + menor*100 + parche`. `/api/version` devuelve la del backend y la app la muestra en «Acerca de». `keystore.properties`, `*.jks` y `local.properties` están fuera de git: no se versionan.

## Convenciones

- `.prettierrc.json` en la raíz: 4 espacios, comillas simples, `arrowParens: avoid`. Los `.js` ya siguen eso; los `.vue` y el SCSS fueron escritos con 2 espacios y `(p) =>`, así que formatear con Prettier producirá diff amplio en ellos.
- PHP: `declare(strict_types=1)`, comillas simples, PSR-12 aproximado.
