# Bitácora

Gestor de proyectos y finanzas personales: proyectos con subproyectos ilimitados, tareas con lista de verificación, fases de kanban configurables por proyecto, vistas de tablero y tabla, usuarios con roles, finanzas privadas de cada usuario y un tablero de inicio que reúne finanzas, tareas y proyectos. La interfaz es adaptable a pantallas estrechas, sigue el modo claro u oscuro del sistema y está en español. Una app nativa de Android (Kotlin + Jetpack Compose) usa la misma API.

Las finanzas incluyen cuentas (efectivo, corriente, ahorros, tarjeta de crédito, préstamo, inversión y otras), categorías, movimientos y transferencias, presupuesto mensual, recurrentes, metas de ahorro, reportes y el costo de cada proyecto. La moneda es el peso colombiano (COP).

PHP 8.3 (API REST sin dependencias, sin Composer y sin sintaxis exclusiva de 8.4) + Vue 3 (Vite, pnpm) + MariaDB. Versión vigente: ver `backend/VERSION` (la app de Android tiene la suya en `android/VERSION`).

## Puesta en marcha

```bash
# 1. Extensiones de PHP para MariaDB y cadenas multibyte (ajustar la versión a la instalada)
sudo apt install php8.4-mysql php8.4-mbstring

# 2. Base de datos
sudo mariadb -e "CREATE DATABASE bitacora_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
  CREATE USER 'bitacora'@'localhost' IDENTIFIED BY 'cambiar';
  GRANT ALL ON bitacora_db.* TO 'bitacora'@'localhost';"
cp backend/.env.example backend/.env   # ajustar DB_PASS (opcionales: SESSION_LIFETIME, LOGIN_MAX_PER_LOGIN, LOGIN_MAX_PER_IP)
mariadb bitacora_db < backend/database/schema.sql
php backend/bin/create-user.php tuusuario tu@correo.com "Tu nombre completo" admin   # imprime la contraseña generada

# 3. API (puerto 8000) y frontend (puerto 5173, proxy /api)
php -S 127.0.0.1:8000 -t backend/public backend/public/index.php
cd frontend && pnpm install
API_TARGET=http://127.0.0.1:8000 API_PREFIX= pnpm dev   # sin variables, el proxy apunta a Apache en http://localhost/bitacora/index.php
```

## Despliegue en Apache

El mismo build sirve en la raíz de un dominio o subdominio y en una carpeta. Apache usa `backend/public` como raíz del sitio (o de la carpeta), y `index.php` sirve la API (`/api/*`) y el `index.html` de la SPA para cualquier otra ruta.

```bash
# Raíz de dominio/subdominio
pnpm --dir frontend build
# Carpeta (p. ej. https://host/bitacora/): el prefijo se fija al compilar
VITE_BASE=/bitacora/ pnpm --dir frontend build

cp -r frontend/dist/* backend/public/      # junto a index.php y .htaccess
```

Requisitos de Apache: `mod_rewrite`, `mod_headers` (cabeceras de seguridad y `X-Robots-Tag`; si falta se ignoran sin romper el sitio), `AllowOverride FileInfo` (o `All`) sobre el directorio, y `FollowSymLinks` si la carpeta es un enlace simbólico a `backend/public`. El prefijo del backend se deduce de `SCRIPT_NAME`; la cookie de sesión se limita a esa carpeta. `backend/.env` queda fuera de la raíz pública. El `.htaccess` incluye una `Content-Security-Policy` restrictiva (solo recursos propios): si se añade un CDN o un script en línea hay que ampliarla. La aplicación indica a los buscadores que no la indexen.

## Pruebas

```bash
php backend/tests/run.php [filtro]   # pruebas de integración de la API (unos 30 s)
```

Las pruebas usan una base de datos aparte (`BITACORA_TEST_DB`, por defecto `project_admin`) que se recrea desde `backend/database/schema.sql` en cada ejecución; el usuario de la base debe poder crearla o tener permisos sobre ella, y el runner se niega a usar `DB_NAME`. El frontend se comprueba con `cd frontend && pnpm build`.

## App de Android

Cliente nativo en `android/` (Android 16 o superior) de la misma API. Se compila abriendo la carpeta con Android Studio (JDK 17+, SDK 36) o con `cd android && gradle assembleDebug`. Se conecta a `https://bitacora.sigifredo.dev`; para usar otro servidor se compila con `-PserverUrl=…` (en el emulador, `http://10.0.2.2:8000`). El APK de release se firma con `android/keystore.properties` (fuera de git). Detalle en [`android/README.md`](android/README.md).

## Modelo

- `projects`: árbol por `parent_id` (profundidad ilimitada).
- `phases`: columnas del kanban, propias de cada proyecto (nombre, color, orden, `is_closed`). Un subproyecto hereda una copia de las fases del padre al crearse.
- `tasks`: pertenecen a un proyecto y a una fase de ese mismo proyecto; `position` ordena dentro de la fase; admiten lista de verificación (`checklist`). `tasks.assignee_id` es el responsable (pasa a NULL si se elimina el usuario).
- Progreso: una fase con `is_closed = 1` cuenta como trabajo terminado; el progreso de un proyecto incluye las tareas de sus subproyectos.
- `users`: cuentas con rol `admin` o `member`; no hay pertenencia a proyectos, cualquier usuario autenticado ve y edita todo. Sesión por cookie PHP con vigencia `SESSION_LIFETIME`; cambiar la contraseña cierra las demás sesiones (`session_version`). Las peticiones que modifican datos exigen la cabecera `X-Requested-With: fetch`. El login limita los intentos fallidos (`login_attempts`, respuesta 429).
- Finanzas (tablas `fi_*`): cuentas, categorías, movimientos, presupuestos, recurrentes, metas y valorizaciones, todo privado de cada usuario, también frente a un administrador. Los importes son enteros en centavos con signo y el saldo de una cuenta se calcula, no se guarda. Un movimiento se puede atribuir a un proyecto.
- Los `PUT` son parciales: los campos ausentes conservan su valor y un `null` explícito vacía los que admiten nulo.
- `backend/database/schema.sql` crea el esquema completo en una base vacía (no hay migraciones). Detalle de tablas y reglas en [`docs/base-de-datos.md`](docs/base-de-datos.md).

## Más documentación

- [`docs/iniciar-backend.md`](docs/iniciar-backend.md): instalación del backend en una máquina local, con Apache o con el servidor embebido de PHP.
- [`docs/despliegue-cpanel.md`](docs/despliegue-cpanel.md): instalación en un hosting con cPanel y generación de los zips de despliegue.
- [`docs/base-de-datos.md`](docs/base-de-datos.md): tablas y reglas de la base de datos.
- [`docs/sistema-de-diseno.md`](docs/sistema-de-diseno.md): identidad, color, tipografía, componentes y gráficos de la web y de Android.
- [`android/README.md`](android/README.md): compilación, uso y alcance de la app de Android.
- [`CHANGELOG.md`](CHANGELOG.md): historial de versiones (la vigente está en `backend/VERSION`). El de la app de Android está en [`android/CHANGELOG.md`](android/CHANGELOG.md).
