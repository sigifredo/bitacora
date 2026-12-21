# Iniciar el backend en esta máquina

Guía para dejar el backend de Bitácora funcionando en local (Debian, PHP, MariaDB y Apache del sistema), desde cero. Para producción en cPanel ver [`despliegue-cpanel.md`](despliegue-cpanel.md).

## 1. Requisitos

Comprueba que están instalados PHP con las extensiones `pdo_mysql`, `mbstring`, `curl`, `json` y `session`, y el servidor MariaDB.

```bash
php -v                                   # 8.3 o superior (producción usa 8.3: no uses sintaxis exclusiva de 8.4)
php -m | grep -i -E "pdo_mysql|mbstring|curl"
systemctl is-active mariadb              # debe responder: active
```

Si falta algo:

```bash
sudo apt update
sudo apt install php-cli php-mysql php-mbstring php-curl mariadb-server
sudo systemctl enable --now mariadb
```

## 2. Crear la base de datos y su usuario

El usuario `root` de MariaDB entra por el socket del sistema, así que se usa `sudo`. Cambia `CLAVE_SEGURA` por una contraseña propia.

```bash
sudo mariadb <<'SQL'
CREATE DATABASE bitacora_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'bitacora'@'localhost' IDENTIFIED BY 'CLAVE_SEGURA';
GRANT ALL PRIVILEGES ON bitacora_db.* TO 'bitacora'@'localhost';
SQL
```

Para correr las pruebas de integración hace falta además una base aparte (por defecto `project_admin`, o la que indiques en `BITACORA_TEST_DB`). Las pruebas la recrean en cada ejecución, así que el usuario necesita todos los permisos sobre ella:

```bash
sudo mariadb -e "GRANT ALL PRIVILEGES ON \`project_admin\`.* TO 'bitacora'@'localhost';"
```

## 3. Configurar `backend/.env`

Desde la raíz del repositorio:

```bash
cp backend/.env.example backend/.env
```

Edita `backend/.env` y pon `DB_PASS` con la contraseña del paso anterior. `DB_HOST`, `DB_PORT`, `DB_NAME` y `DB_USER` ya traen los valores por defecto (`127.0.0.1`, `3306`, `bitacora_db`, `bitacora`). Opcionales: `SESSION_LIFETIME`, `LOGIN_MAX_PER_LOGIN` y `LOGIN_MAX_PER_IP`. El archivo `.env` está fuera de git.

## 4. Cargar el esquema

No hay migraciones: el esquema se importa una sola vez en una base vacía y falla si alguna tabla ya existe.

```bash
mariadb -u bitacora -p bitacora_db < backend/database/schema.sql
```

Si tu base ya tenía el esquema anterior a las finanzas (tablas `projects`, `phases`, `tasks`, `users`, `login_attempts`) y no quieres perder datos, carga solo el bloque nuevo, que es independiente (sus tablas `fi_*` solo dependen de `users` y `projects`):

```bash
sed -n '/^-- Finanzas personales/,$p' backend/database/schema.sql | mariadb -u bitacora -p bitacora_db
```

Si cargaste el bloque de finanzas antes de la versión 0.11.0, a `fi_recurring` le falta la columna `anchor_day`; con la tabla vacía basta: `mariadb -u bitacora -p bitacora_db -e "ALTER TABLE fi_recurring ADD COLUMN anchor_day TINYINT UNSIGNED NOT NULL AFTER next_date;"`.

Si no te importan los datos de desarrollo, es más simple borrar y recrear la base (`DROP DATABASE bitacora_db;` y repetir los pasos 2 y 4).

## 5. Crear el primer usuario administrador

```bash
php backend/bin/create-user.php tuusuario tu@correo.com "Tu nombre completo" admin
```

Sin contraseña como último argumento, el script genera una y la imprime: guárdala. Sirve solo para desarrollo; en producción se usa `backend/database/seed-admin.sql`.

## 6. Publicar el backend con Apache

Apache 2.4 con `mod_php` (ya instalado en esta máquina) sirve el backend desde `/var/www/html/bitacora_backend/`, que es un enlace simbólico a `backend/public`. Solo `public/` queda expuesto: `src/`, `database/` y `.env` están fuera de la raíz web. `index.php` deduce el prefijo (`/bitacora_backend`) de `SCRIPT_NAME`, así que no hay que configurar nada más en el código.

### 6.1. Módulos y extensiones

```bash
sudo apt install apache2 libapache2-mod-php php-mysql php-mbstring php-curl
sudo a2enmod rewrite headers
```

`mod_php` usa su propia configuración (`/etc/php/8.4/apache2/`), distinta de la de la consola: si `php -m` muestra `pdo_mysql` pero la API responde error 500, comprueba `ls /etc/php/8.4/apache2/conf.d | grep pdo_mysql`.

### 6.2. Enlace simbólico

```bash
sudo ln -s /home/raziel/proyectos/bitacora/backend/public /var/www/html/bitacora_backend
```

### 6.3. Permisos

Apache corre como `www-data` y debe poder atravesar tu carpeta personal y leer el backend. En esta máquina `/home/raziel` ya concede a `www-data` permiso de paso (`getfacl /home/raziel` muestra `user:www-data:--x`); si no, se añade con `sudo setfacl -m u:www-data:x /home/raziel`. Después, lectura sobre el backend y el `.env`:

```bash
setfacl -R -m u:www-data:rX backend
setfacl -m u:www-data:r backend/.env
```

Las sesiones se guardan por defecto en `backend/storage/sessions`, que `www-data` no puede crear dentro de tu carpeta. Lo más simple es darles un directorio propio fuera del repositorio:

```bash
sudo install -d -o www-data -g www-data -m 700 /var/lib/bitacora/sessions
```

y añadir a `backend/.env`:

```
SESSION_PATH=/var/lib/bitacora/sessions
```

### 6.4. Configuración de Apache

Un `.htaccess` (en `/var/www/html` o en `public/`) no sirve para este paso: Apache solo lo lee si el servidor le da permiso con `AllowOverride`, y `/var/www/` lo tiene en `None`, así que ignora todos los `.htaccess` de esa carpeta, incluido el que ya trae `backend/public/` (reescritura de rutas y cabeceras de seguridad). Ese permiso solo se concede en la configuración del servidor, una única vez. `Options` (`FollowSymLinks` incluido) y `Require all granted` ya se heredan de `/var/www/`, así que basta con esto en `/etc/apache2/conf-available/bitacora.conf`:

```apache
# Bitácora: se aplica el .htaccess de backend/public (publicado como enlace simbólico en /var/www/html).
<Directory /var/www/html/bitacora_backend>
    AllowOverride All
</Directory>
```

Activa y recarga:

```bash
sudo a2enconf bitacora
sudo apache2ctl configtest
sudo systemctl reload apache2
```

Alternativa en una línea, sin archivo nuevo: cambiar `AllowOverride None` por `AllowOverride All` en el bloque `<Directory /var/www/>` de `/etc/apache2/apache2.conf`. Funciona, pero abre los `.htaccess` de todo `/var/www/`, incluidos otros sitios; por eso la guía prefiere el bloque acotado a esta carpeta.

### 6.5. Comprobar

```bash
curl -s http://localhost/bitacora_backend/api/version                 # con reescritura (usa el .htaccess)
curl -s http://localhost/bitacora_backend/index.php/api/version       # sin reescritura; si esta funciona y la anterior no, falta AllowOverride o mod_rewrite
```

Ambas deben devolver la versión del backend (`{"version":"0.10.0"}`). Los errores de PHP y de Apache están en `sudo tail -f /var/log/apache2/error.log`. Tras cambiar `.env` no hace falta reiniciar: se lee en cada petición. Tras cambiar el código tampoco: PHP lo recarga solo.

### 6.6. Frontend en desarrollo

El proxy de `pnpm dev` apunta por defecto a `http://localhost/bitacora/index.php`. Con el nombre de carpeta de esta guía hay que indicar el prefijo:

```bash
cd frontend && pnpm install && API_PREFIX=/bitacora_backend/index.php pnpm dev
```

y se abre en `http://localhost:5173`. Si prefieres no pasar la variable cada vez, nombra el enlace `/var/www/html/bitacora` en lugar de `bitacora_backend` (y ajusta la ruta del `<Directory>`).

### 6.7. Frontend compilado dentro de Apache (opcional)

Para servir también la interfaz desde Apache, en `http://localhost/bitacora_backend/`, compílala con ese prefijo y copia el resultado a `backend/public/`:

```bash
cd frontend && VITE_BASE=/bitacora_backend/ pnpm build && cp -r dist/* ../backend/public/
```

`index.html` y `assets/` copiados no están ignorados por git: no los incluyas en un commit. Mientras desarrollas, `pnpm dev` es más cómodo.

## 7. Alternativa sin Apache: servidor embebido de PHP

Útil para probar rápido o para la app de Android en el emulador (`http://10.0.2.2:8000`). Servidor en el puerto 8000, con varios procesos para que las peticiones concurrentes no se encolen:

```bash
PHP_CLI_SERVER_WORKERS=4 php -S 127.0.0.1:8000 -t backend/public backend/public/index.php
curl -s http://127.0.0.1:8000/api/version
```

El frontend se conecta con `API_TARGET=http://127.0.0.1:8000 API_PREFIX= pnpm dev`. Para dejarlo como servicio de usuario de systemd (arranque automático y reinicio si cae), crea `~/.config/systemd/user/bitacora-backend.service`:

```ini
[Unit]
Description=Bitácora backend (PHP embebido)
After=network.target mariadb.service

[Service]
WorkingDirectory=/home/raziel/proyectos/bitacora
Environment=PHP_CLI_SERVER_WORKERS=4
ExecStart=/usr/bin/php -S 127.0.0.1:8000 -t backend/public backend/public/index.php
Restart=on-failure

[Install]
WantedBy=default.target
```

```bash
systemctl --user daemon-reload
systemctl --user enable --now bitacora-backend
journalctl --user -u bitacora-backend -f      # registros en vivo
```

Para que siga corriendo aunque cierres la sesión: `sudo loginctl enable-linger $USER`. Si lo usas a la vez que Apache, el servidor embebido corre como tu usuario y no puede escribir en el `SESSION_PATH` de `www-data`: añade a la unidad `Environment=SESSION_PATH=/home/raziel/.cache/bitacora/sessions` (una variable de entorno tiene prioridad sobre el `.env`).

## 8. Pruebas

```bash
php backend/tests/run.php            # todas
php backend/tests/run.php finanzas   # solo las que contengan «finanzas» en su nombre
```

Usan la base de pruebas (nunca la de `DB_NAME`) y su propio servidor embebido en un puerto libre, así que pueden correr con el servicio levantado.

## Problemas frecuentes

- `SQLSTATE[HY000] [1045] Access denied`: la contraseña de `backend/.env` no coincide con la del usuario `bitacora`.
- `SQLSTATE[HY000] [2002]`: MariaDB no está corriendo (`sudo systemctl start mariadb`) o `DB_HOST`/`DB_PORT` no son los correctos.
- `Table '...' already exists` al importar: la base no estaba vacía (ver el paso 4).
- `Table 'bitacora_db.fi_accounts' doesn't exist` en `/api/finance/...`: falta el bloque de finanzas del esquema (ver el paso 4).
- Puerto 8000 ocupado (servidor embebido): cambia el puerto en el comando (y `API_TARGET` del frontend), o busca el proceso con `ss -ltnp | grep 8000`.
- Apache: `403 Forbidden` en `/bitacora_backend/`: falta el permiso de paso de `www-data` sobre tu carpeta personal o de lectura sobre `backend/public` (paso 6.3).
- Apache: `404` en `/bitacora_backend/api/version` pero `/bitacora_backend/index.php/api/version` funciona: no se aplica el `.htaccess` (falta `AllowOverride All`, `a2enmod rewrite` o recargar Apache).
- Apache: error 500 y en `error.log` aparece `Failed to open stream: Permission denied` sobre `.env`: falta el `setfacl` del paso 6.3.
- Apache: el login responde bien pero la sesión se pierde: `SESSION_PATH` no existe o no es escribible por `www-data`; el aviso queda en `error.log` («No se pudo crear el directorio de sesiones»). Entrar por `http://` y no `https://` es válido en local.
