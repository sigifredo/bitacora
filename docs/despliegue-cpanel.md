# Despliegue en cPanel

Instalación de Bitácora en un subdominio (por ejemplo `tareas.ejemplo.com`) de un hosting con cPanel. Los archivos necesarios están en `deploy/`:

| Archivo | Contenido |
| --- | --- |
| `bitacora-backend-<versión>.zip` | API en PHP (`src/`), `public/index.php` con su `.htaccess`, `VERSION` y `.env.example`; no incluye los SQL, que se importan desde el repositorio |
| `bitacora-frontend-<versión>.zip` | Interfaz compilada (`index.html`, `assets/` e íconos) para la raíz de un dominio o subdominio |

`deploy/` no está en git: los zips se generan con los comandos de la sección [Generar los zips](#generar-los-zips). `<versión>` es el contenido de `backend/VERSION`.

Estructura final en el servidor (`USUARIO` es el usuario de cPanel):

```
/home/USUARIO/bitacora/
    .env                 <- se crea a mano (paso 4), nunca dentro de public
    .env.example
    VERSION
    src/
    storage/sessions/    <- sesiones; la crea la aplicación
    public/              <- raíz web del subdominio
        index.php  .htaccess  index.html  assets/  (e íconos)
```

Solo `public/` es accesible desde Internet. El código, los SQL y las credenciales quedan fuera de la raíz web.

## Requisitos del hosting

- PHP 8.3 o superior (probado con 8.4) con las extensiones `pdo_mysql` y `mbstring`.
- MySQL 8.0 o superior, o MariaDB 10.5 o superior. La consulta de tareas de subproyectos usa `WITH RECURSIVE`, que MySQL 5.7 no tiene.
- `mod_rewrite` y `.htaccess` habilitados (es lo normal en cPanel). `mod_headers` es opcional: con él, el `.htaccess` añade cabeceras de seguridad (CSP, `X-Content-Type-Options`, etc.); sin él se ignoran.
- Certificado SSL (Let's Encrypt/AutoSSL), porque se inicia sesión con contraseña.

## Pasos

### 1. Subir y descomprimir el backend

1. En cPanel, abrir **Administrador de archivos**.
2. Ir a la carpeta personal `/home/USUARIO/` (fuera de `public_html`).
3. Con **Cargar**, subir `bitacora-backend-<versión>.zip`.
4. Seleccionar el zip y **Extraer**. Se crea `/home/USUARIO/bitacora/`.
5. Borrar el zip.

### 2. Subir y descomprimir el frontend

1. Entrar en `/home/USUARIO/bitacora/public/`.
2. Subir `bitacora-frontend-<versión>.zip` y extraerlo ahí mismo. Deben quedar `index.html` y `assets/` junto a `index.php`.
3. Borrar el zip.

El Administrador de archivos oculta los archivos que empiezan por punto. Con **Mostrar archivos ocultos**, en **Configuración** (arriba a la derecha), se ven `.htaccess`, `.env.example` y `.env`.

### 3. Crear la base de datos

1. En cPanel, abrir **Bases de datos MySQL**.
2. Crear una base (por ejemplo `bitacora`). cPanel le antepone el usuario: queda `USUARIO_bitacora`.
3. Crear un usuario de base de datos con una contraseña larga y anotarla.
4. En **Agregar usuario a la base de datos**, asociar ese usuario con esa base y marcar **Todos los privilegios**.

### 4. Configurar `.env`

1. En `/home/USUARIO/bitacora/`, copiar `.env.example` como `.env`.
2. Editarlo con los datos del paso anterior:

```
DB_HOST=localhost
DB_PORT=3306
DB_NAME=USUARIO_bitacora
DB_USER=USUARIO_bitacora
DB_PASS=la_contraseña_del_paso_3
```

Cada línea tiene la forma `CLAVE=valor`. Se ignoran los espacios alrededor de la clave y del valor, y las líneas que empiezan por `#`. Si el valor va entre comillas simples o dobles, las comillas de los extremos se quitan y lo de dentro se conserva tal cual.

### 5. Crear el subdominio

1. En cPanel, abrir **Dominios** (o **Subdominios**, según la versión).
2. Crear el subdominio, por ejemplo `tareas.ejemplo.com`.
3. En **Raíz del documento**, escribir `bitacora/public` (la ruta relativa a la carpeta personal) en lugar de la que propone cPanel (`public_html/tareas`).

### 6. Elegir la versión de PHP

1. En **MultiPHP Manager**, seleccionar el subdominio y asignarle PHP 8.3 o 8.4.
2. En **Seleccionar versión de PHP** (o **MultiPHP INI Editor**, según el hosting), elegir la misma versión y comprobar que estén marcadas las extensiones `pdo_mysql` y `mbstring`.

### 7. Activar HTTPS

En **SSL/TLS Status**, ejecutar **Run AutoSSL** para el subdominio y esperar a que aparezca el candado.

### 8. Crear las tablas

El servidor no necesita shell: todo se hace en **phpMyAdmin**. Con la base de datos vacía del paso 3 seleccionada, en **Importar** se sube `backend/database/schema.sql` (está en el repositorio, en `backend/database/`; no va en el zip porque la aplicación no lo lee). Crea el esquema completo. Si alguna tabla ya existe, la importación falla: la base debe estar vacía antes de repetirla.

### 9. Crear el primer administrador

1. En el equipo local, generar el hash de la contraseña (con comillas simples alrededor de ella):
    ```bash
    php -r "echo password_hash('UnaContraseñaLarga', PASSWORD_BCRYPT, ['cost' => 10]), PHP_EOL;"
    ```
2. Copiar `backend/database/seed-admin.sql` del repositorio, sustituir `TU_USUARIO`, `TU NOMBRE COMPLETO`, `tu@correo.com` y `TU_HASH_BCRYPT`, y ejecutarlo en la pestaña **SQL** de phpMyAdmin (o subirlo con **Importar**).
3. Tras el primer acceso, cambiar la contraseña desde la interfaz (botón **Contraseña**). El SQL con el hash no se guarda en el repositorio ni en el servidor.

### 10. Probar

1. Abrir `https://tareas.ejemplo.com/api/version`. Debe responder `{"version":"<versión>"}`, con el número de `backend/VERSION`.
2. Abrir `https://tareas.ejemplo.com/` y entrar con el usuario (o el correo) y la contraseña.
3. Comprobar que el número de versión aparece en la barra lateral.

## Si algo falla

| Síntoma | Causa probable |
| --- | --- |
| Error 500 en `/api/...` con `could not find driver` en el log | Falta la extensión `pdo_mysql` en esa versión de PHP (paso 6) |
| Error 500 y `Access denied for user` | Datos incorrectos en `.env` o usuario no asociado a la base (pasos 3 y 4) |
| `/api/version` da 404 | La raíz del subdominio no es `bitacora/public` o `.htaccess` no está (pasos 2 y 5) |
| La página carga pero las rutas como `/projects/3` dan 404 al recargar | `.htaccess` no se subió, o `mod_rewrite` está desactivado y debe activarlo el hosting |
| El login responde bien pero la sesión se pierde | Acceso por HTTP en lugar de HTTPS, o por un dominio distinto al configurado |
| Pantalla en blanco | Revisar la consola del navegador. Casi siempre el `index.html` y `assets/` quedaron en una carpeta distinta de `public/` |

Los errores de PHP quedan en `error_log`, dentro de `bitacora/public/` o en **Errores** de cPanel.

## Actualizar el código

El esquema no se actualiza: no hay migraciones. Esta sección solo cubre el código y vale mientras la versión que se instala no cambie `schema.sql` (el `CHANGELOG.md` lo indica).

1. Hacer una copia de seguridad de la base de datos con phpMyAdmin (**Exportar**).
2. Subir y extraer el zip del backend sobre `bitacora/`. El zip no incluye `.env`, así que no se sobrescribe.
3. Subir y extraer el zip del frontend en `bitacora/public/`. Los archivos de `assets/` cambian de nombre con cada build, así que conviene borrar antes la carpeta `assets/` que haya en el servidor.
4. Comprobar `/api/version`.

Opcionalmente, el `.env` admite `SESSION_LIFETIME` (segundos de vigencia de la sesión), `LOGIN_MAX_PER_LOGIN` y `LOGIN_MAX_PER_IP` (ver `.env.example`) y `APP_TIMEZONE`, la zona horaria con la que el servidor calcula «hoy» y el mes actual (por defecto `America/Bogota`, sea cual sea la del `php.ini` del hosting).

## Generar los zips

Desde la raíz del repositorio, con `zip`, `pnpm` y las dependencias del frontend instaladas (`pnpm --dir frontend install`):

```bash
V=$(cat backend/VERSION)
pnpm --dir frontend build
rm -rf deploy/stage && mkdir -p deploy/stage/bitacora/public
cp -r backend/VERSION backend/.env.example backend/src deploy/stage/bitacora/
cp backend/public/index.php backend/public/.htaccess deploy/stage/bitacora/public/
(cd deploy/stage && zip -qr ../bitacora-backend-$V.zip bitacora)
(cd frontend/dist && zip -qr ../../deploy/bitacora-frontend-$V.zip .)
rm -rf deploy/stage
```

## Instalación en una carpeta

La opción recomendada es el subdominio. El zip del frontend está compilado para la raíz de un dominio; servirlo desde una carpeta (por ejemplo `https://ejemplo.com/bitacora/`) exige compilar el frontend con `VITE_BASE=/bitacora/`. Además, `public/index.php` busca `src/`, `VERSION` y `.env` en la carpeta superior a la suya, así que con `public/` en `public_html/bitacora/` esos archivos deben quedar en `public_html/`, dentro de la raíz web, o hay que ajustar la ruta en `index.php`.
