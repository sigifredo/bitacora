# Registro de cambios

Cambios relevantes del backend y el frontend (comparten versión). La app de Android tiene su propio registro en [`android/CHANGELOG.md`](android/CHANGELOG.md).
Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/); la versión vigente está en `backend/VERSION`.

## [0.12.0] - 2026-12-25

### Añadido

- «Hoy» (antes «Inicio»): una sola lista «Por atender» con las tareas y los pagos vencidos o de los próximos 7 días, incluidas las tarjetas, y cada fila se resuelve ahí (completar, «Registrar», «Pagar»).
- Completar una tarea con una casilla desde «Hoy» y las tablas, con «Deshacer».
- Botón «+ Nuevo» (movimiento, tarea o proyecto) desde cualquier pantalla; la tarea nueva permite elegir proyecto.
- Avisos al guardar, registrar y eliminar, y diálogos de confirmación propios.
- En Movimientos, periodos rápidos (este mes, mes pasado, todo, entre fechas) y neto junto a ingresos y gastos.
- En Reportes, el gasto por categoría se puede ver como gráfico de torta.
- Categorías de gasto predeterminadas nuevas: «Alimentación» (con «Mercado», «Restaurantes y domicilios» y «Mecato» dentro), «Hogar», «Equipos y materiales», «Ropa y cuidado personal» y «Regalos y familia». Solo se crean a quien todavía no tiene categorías; las cuentas existentes conservan las suyas.

### Cambiado

- La barra lateral queda en Hoy, Tareas, Finanzas y los proyectos; las secciones de finanzas son pestañas, Categorías se abre desde Presupuesto y los proyectos completados o archivados se ocultan del árbol.
- «Tareas pendientes» pasa a «Tareas» (`/tareas`; `/pendientes` redirige) y ya no repite los pagos ni las tarjetas de proyectos. Las tareas de proyectos en pausa o cerrados se ocultan salvo que se pidan.
- El inicio ya no muestra el gráfico de 6 meses ni las metas, que siguen en Reportes y Metas.
- En un proyecto, «Fases» y «+ Subproyecto» van en el menú «⋯», «Eliminar» en el formulario de edición y se quitan la línea de finanzas y el recuento de tareas propias de la cabecera.
- El formulario de movimiento empieza por el importe y pliega nota, meta y proyecto.
- Las fechas se muestran como «24 dic». Con un solo usuario activo no aparece el responsable.
- En Reportes, el gasto por categoría ofrece «Gráfico de barras» y «Gráfico de torta»; desaparece su vista de tabla, que repetía las barras.

### Corregido

- Al eliminar un proyecto con movimientos, cancelar la segunda pregunta ya no elimina el proyecto.
- Cerrar un formulario con cambios por accidente pide confirmación.
- El foco inicial de movimiento y recurrente cae en el importe.
- En teléfonos, el inicio ya no se desborda, Movimientos muestra el importe y Presupuesto el límite.
- En teléfonos, la barra superior ya no tapa el título ni el botón de cerrar de los formularios.

### Notas de actualización

- Sin cambios de esquema respecto a 0.11.0. En el backend basta con subir `src/Finance.php` y `VERSION`; el frontend se sube completo, borrando antes la carpeta `assets/` del servidor.

## [0.11.0] - 2026-12-21

### Añadido

- Categorías predeterminadas «Viajes» (gasto) y «Pasantía» (ingreso): se siembran solo a quien aún no tiene categorías; quien ya las tiene las crea desde «Categorías».
- `GET /api/finance/upcoming`: la próxima cuota de cada préstamo y el estado de cada tarjeta de crédito en una sola petición; el tablero y «Tareas pendientes» dejan de pedirlos uno por uno.
- Variable `APP_TIMEZONE` del `.env` (por defecto `America/Bogota`): zona con la que el servidor calcula «hoy», el mes actual y las fechas por defecto, en lugar de la del `php.ini` del hosting.
- Integración continua en GitHub Actions (sintaxis, PHPStan, pruebas de la API con MariaDB 11, ESLint y build), `pnpm lint` y `backend/phpstan.neon`.

### Cambiado

- En los formularios de movimiento y de recurrente, «Beneficiario» pasa a llamarse «Concepto»; la clave de la API sigue siendo `payee`.
- Las vistas se cargan bajo demanda: el JavaScript inicial baja de 235 KB a 145 KB.
- Los archivos de `assets/` se sirven con caché de un año (`immutable`) e `index.html` con `no-cache`.
- El backend carga sus clases con un autoload (`src/bootstrap.php`) y `Http.php` se separa en `HttpError.php`, `Router.php` y `Validate.php`.
- Los recuentos de tareas de los proyectos se calculan con dos consultas planas en lugar de un CTE de clausura; reordenar tareas, fases y cuentas usa una sola sentencia.
- Tras guardar un movimiento, una categoría, una meta o una recurrente, la interfaz recarga solo las partes de finanzas afectadas.

### Corregido

- `phase_id`, `move_to` e `index` inválidos (texto, 0, negativos) dan 422 en lugar de enviar la tarea a la primera fase.
- Mover un proyecto comprueba el ciclo dentro de la transacción y con el proyecto y el padre bloqueados, de modo que dos reubicaciones simultáneas no pueden crear uno.
- Las metas, el presupuesto y los pagos sin fecha explícita usan la fecha de la zona configurada y no la del sistema; el frontend envía su fecha local al pedir las metas.
- Una respuesta 405 incluye la cabecera `Allow`, un fallo al codificar el JSON responde 500 limpio y un fallo de red muestra «No se pudo conectar con el servidor».

### Notas de actualización

- Sin cambios de esquema respecto a 0.10.0. Una base que viene de 0.9.0 o anterior no tiene las siete tablas `fi_*` del módulo de finanzas: se crean importando el bloque «Finanzas personales» del final de `schema.sql`, o se carga el esquema completo en una base vacía.
- Añadir `APP_TIMEZONE=America/Bogota` al `.env` es opcional (es el valor por defecto). Al subir el backend hay que subir también los archivos nuevos de `src/` (`bootstrap.php`, `HttpError.php`, `Router.php`, `Validate.php` y `Controllers/UpcomingController.php`), borrar `src/Http.php` y reemplazar `public/.htaccess` (ahora fija la caché de `assets/` e `index.html`).

## [0.10.0] - 2026-12-21

### Añadido

- Módulo de finanzas personales, privado por usuario (nadie más lo ve, tampoco un administrador). Cuentas de efectivo, corrientes, de ahorros, tarjetas de crédito, préstamos, inversiones y otras, con saldo inicial y saldo calculado; categorías de gasto e ingreso con un nivel de subcategorías (se siembran unas predeterminadas la primera vez); movimientos de gasto, ingreso y transferencia entre cuentas (dos patas enlazadas que se crean, editan y borran juntas) con concepto, nota y proyecto opcional; filtros por cuenta, tipo, categoría, fechas, proyecto y texto, con totales de ingresos y gastos sin contar transferencias.
- API bajo `/api/finance/accounts`, `/api/finance/categories` y `/api/finance/transactions`. Los importes son enteros en centavos de peso (COP); un importe decimal o en texto se rechaza con 422. Una referencia a una cuenta o categoría de otro usuario responde 404.
- Presupuesto mensual por categoría de gasto: límite por mes, lo gastado (neto de reembolsos y sin contar transferencias), lo disponible y una barra de avance; las categorías pueden acumular el sobrante o el exceso al mes siguiente; «Copiar del mes anterior» rellena los límites que faltan. Cada categoría se presupuesta por separado: el gasto de una categoría padre no incluye el de sus subcategorías.
- Recurrentes: gastos, ingresos y transferencias que se repiten cada semana, 2 semanas, mes o año. Al llegar la fecha aparecen como «por registrar» (con un contador en la barra lateral) y se registran, se ajustan en importe y fecha, o se omiten; no hay tareas programadas, así que nada se crea solo. Las mensuales y anuales conservan el día de referencia (el 31 pasa a 28 en febrero y vuelve a 31 en marzo).
- Tarjetas de crédito: en la vista de la cuenta se muestran el cupo usado y disponible, el último corte con lo que se debía, los abonos desde entonces, lo que falta por pagar y los días para la fecha límite.
- Tablero de inicio (`/`) con el patrimonio neto y su tendencia de 6 meses, ingresos y gastos de los últimos 6 meses, el presupuesto del mes, próximos pagos y recurrentes por registrar, tarjetas de crédito, tareas vencidas o de los próximos 7 días y el progreso de los proyectos activos. Las tareas pendientes pasan a `/pendientes`.
- Reportes (`/finanzas/reportes`) con un periodo de 3, 6, 12 o 24 meses: ingresos y gastos por mes, patrimonio neto al cierre de cada mes y gasto por categoría. Cada gráfico tiene tooltip, navegación con teclado y vista de tabla.
- Metas de ahorro (`/finanzas/metas`): un objetivo con monto y fecha opcional, respaldado por una cuenta (lo ahorrado es lo que vale la cuenta) o por los gastos que marques con la meta al registrarlos, y enlazable a un proyecto. Muestra el avance, lo que falta y cuánto ahorrar al mes hasta la fecha; el tablero muestra las más avanzadas.
- Préstamos: tabla de amortización de cuota fija con la tasa efectiva anual, plazo y fecha de inicio de la cuenta; la próxima cuota, la deuda y las cuotas pagadas se ven en la cuenta, y «Pagar cuota» registra la transferencia de capital desde otra cuenta y el gasto de intereses (con las cifras del banco editables). La próxima cuota aparece en «Próximos pagos» del tablero.
- Inversiones y CDT: valorizaciones por fecha, ganancia frente a lo aportado con su porcentaje, gráfico del valor y proyección al vencimiento con la tasa EA. El patrimonio (resumen, barra lateral, tablero y reporte por mes) cuenta una inversión por su valor y no por lo aportado.
- Rutas `/api/finance/goals`, `/api/finance/accounts/{id}/schedule`, `/payment` y `/valuations`, y `/api/finance/valuations/{id}`. Las cuentas devuelven además `value`, `gain` y `valued_on`.
- En la ficha de un proyecto, una pestaña «Finanzas» con gastos, ingresos y neto de lo que registraste contra él y sus subproyectos, la lista de movimientos y «+ Movimiento» con el proyecto ya elegido; el resto de usuarios no ve tus movimientos aunque el proyecto sea compartido. `GET /api/finance/transactions` acepta `include_children=1` junto con `project_id`.
- Al eliminar un proyecto, si tienes movimientos atribuidos a él o a sus subproyectos, la interfaz pregunta si se eliminan también o se conservan sin proyecto (`DELETE /api/projects/{id}?finance=delete` borra solo los del usuario actual, con la otra pata de cada transferencia; sin el parámetro se conservan y el saldo no cambia).
- «Tareas pendientes» (`/pendientes`) muestra arriba los pagos por registrar: recurrentes y cuotas de préstamos vencidos o de los próximos 7 días.
- Interfaz: sección «Finanzas» en la barra lateral con las cuentas y sus saldos, resumen con patrimonio neto agrupado por tipo de cuenta, vista de cuenta, vista de movimientos, categorías y formulario de movimiento rápido con «Guardar y añadir otro». Nuevos tokens de color `--pos` y de gráficos (`--chart-income`, `--chart-expense`, `--chart-net`); las reglas de gráficos están en el sistema de diseño.
- Guía [`docs/iniciar-backend.md`](docs/iniciar-backend.md) para instalar y arrancar el backend en una máquina local.

### Notas de actualización

- Cambio de esquema: siete tablas nuevas con prefijo `fi_` (`fi_accounts`, `fi_categories`, `fi_goals`, `fi_recurring`, `fi_transactions`, `fi_budgets`, `fi_valuations`). En una base existente basta importar el bloque «Finanzas personales» al final de `schema.sql` (no toca las tablas anteriores); en una base vacía se importa el archivo completo.
- La app de Android no cambia: las rutas existentes siguen igual.

## [0.9.0] - 2026-11-07

### Cambiado

- Rediseño visual. Nueva identidad (isotipo de hoja con la esquina doblada, paleta de papel, tinta y burdeos, con modo oscuro automático y de azul grisáceo), tipografías Instrument Sans y Geist Mono en lugar de Inter y Kalam, radios y espaciado en escala, etiquetas de prioridad y estado por contraste y no por tono, solapa en la tarjeta del tablero con el foco del teclado, marca de verificación en las fases cerradas y seis colores sugeridos para las fases (el color por defecto de una fase nueva pasa a Sepia `#8A7E68`). El sistema completo está en [`docs/sistema-de-diseno.md`](docs/sistema-de-diseno.md).

### Añadido

- Componente `BrandMark.vue`, `logo-mono.svg` y `apple-touch-icon.png`; metaetiquetas `theme-color` para claro y oscuro.

### Notas de actualización

- Sin cambios de esquema ni de API. Los proyectos en estado «Activo» ya no muestran etiqueta de estado. Se retiran las dependencias `@fontsource-variable/inter` y `@fontsource/kalam` y se añaden `@fontsource-variable/instrument-sans` y `@fontsource-variable/geist-mono`; hay que ejecutar `pnpm install` y recompilar.

## [0.8.0] - 2026-10-28

### Cambiado

- La aplicación pasa a llamarse **Bitácora** (título de la pestaña, barra lateral, pantalla de login y documentación). Los identificadores técnicos siguen el nombre sin tilde: base de datos y usuario por defecto `bitacora_db` / `bitacora`, variable `BITACORA_TEST_DB`, carpeta de despliegue `bitacora/`, paquete `bitacora-frontend` y zips `bitacora-backend-*.zip` / `bitacora-frontend-*.zip`.

### Notas de actualización

- Sin cambios de esquema. Un `.env` existente conserva sus valores de `DB_NAME` y `DB_USER`; solo cambian los valores por defecto cuando faltan. Quien use la variable `CASIOPEA_TEST_DB` debe renombrarla a `BITACORA_TEST_DB`.
- Si el despliegue está en una carpeta (`/casiopea/`), hay que recompilar con el nuevo `VITE_BASE` y la carpeta del hosting puede conservar su nombre mientras la raíz del documento y el prefijo coincidan.
- El estado plegado del árbol de la barra lateral (clave de `localStorage`) se reinicia una vez.

## [0.7.1] - 2026-10-15

### Corregido

- La sesión se cerraba a los 25 a 55 minutos del login aunque `SESSION_LIFETIME` fuera de 7 días. Las sesiones vivían en el directorio compartido de PHP, que el servidor purga con el `gc_maxlifetime` de su `php.ini` (24 min por defecto, ignora el `ini_set` de la aplicación), y con `read_and_close` el archivo no se renueva. Ahora se guardan en `storage/sessions/` junto a `src/` (fuera de la raíz web, creado en la primera petición) o en `SESSION_PATH` si se define, con GC propio acorde a `SESSION_LIFETIME`.

### Notas de actualización

- Sin cambios de esquema. Las sesiones abiertas antes de actualizar se pierden una vez (hay que volver a entrar). La carpeta `casiopea/` del hosting debe permitir crear `storage/` al usuario de PHP; si no, se registra un aviso en `error_log` y se usa el directorio predeterminado.

## [0.7.0] - 2026-10-13

### Añadido

- Página principal: filtro por fase en la lista de tareas pendientes. Filtra por nombre de fase (las fases son por proyecto y su nombre se repite entre proyectos) y se combina con los filtros de proyecto, responsable y búsqueda.

### Notas de actualización

- Sin cambios de backend ni de esquema. Basta con sustituir el frontend; la versión se sube porque `backend/VERSION` es la única fuente que también usa la interfaz.

## [0.6.2] - 2026-10-11

### Cambiado

- Frontend: los estilos pasan de un único `src/style.scss` a una capa global en `src/styles/` (tema, base, formularios, insignias, cabecera de página y las primitivas compartidas `.toolbar` y `.grid`) y un bloque `<style scoped lang="scss">` en cada componente, con sus media queries al lado. Variables Sass, mixins y puntos de corte salen de `styles/_tokens.scss`. Sin cambios visuales ni de comportamiento.

### Notas de actualización

- Sin cambios de backend ni de esquema. Basta con sustituir el frontend; la versión se sube porque `backend/VERSION` es la única fuente que también usa la interfaz.

## [0.6.1] - 2026-10-11

### Añadido

- `Strict-Transport-Security` (`max-age=31536000`, sin `includeSubDomains`) en `backend/public/.htaccess`, solo en respuestas sobre HTTPS.
- Tope de 2 MiB para el cuerpo de las peticiones: por encima responde 413. Cubre con holgura el mayor campo legítimo (descripción de 65 000 caracteres multibyte).

### Cambiado

- `POST /api/auth/login` y `PUT /api/auth/password` responden 422 si `password` o `current_password` no son texto. Antes se convertían a la cadena `Array` con un warning de PHP que, con `display_errors` activo, podía mostrar rutas del servidor.
- Las sesiones se inician con `session.use_strict_mode`: PHP rechaza ids de sesión que el servidor no emitió.
- El logout expira también la cookie de sesión en el navegador, además de destruir la sesión en el servidor.
- `.htaccess` elimina la cabecera `X-Powered-By`. Como el resto de cabeceras, requiere `mod_headers`.

### Notas de actualización

- Sin cambios de esquema. Basta con sustituir el backend y el frontend. Tras desplegar, comprobar con `curl -sI https://<dominio>/api/version` que aparece `Strict-Transport-Security` y no `X-Powered-By`.

## [0.6.0] - 2026-10-10

### Añadido

- Diseño adaptable (solo frontend): hasta 860 px la barra lateral pasa a ser un cajón que se abre desde una barra superior con el botón ☰ y se cierra al navegar, al pulsar el fondo o al abrir un modal; cerrado no recibe foco de teclado.
- Hasta 600 px: campos a 16 px (evita el zoom automático de iOS) y botones de 36 px de alto; cabecera, pestañas y filtros se reparten en varias líneas; el tablero muestra una columna casi a ancho completo con ajuste del desplazamiento horizontal; las tablas se desplazan en horizontal en lugar de desbordar la página; la portada usa una columna; las filas de configuración de fases se parten; los modales ocupan toda la pantalla y apilan sus campos.

### Notas de actualización

- Sin cambios de backend ni de esquema: no hay migraciones nuevas. La versión se sube porque `backend/VERSION` es la única fuente que también usa el frontend.

## [0.5.0] - 2026-10-10

### Añadido

- Pruebas de integración de la API (`php backend/tests/run.php`): levantan el servidor embebido contra una base de datos aparte (`CASIOPEA_TEST_DB`, por defecto `project_admin`; nunca la de `DB_NAME`), recrean el esquema desde `database/schema.sql` y cubren autenticación, proyectos, fases, tareas, usuarios, progreso agregado, PUT parcial, límite de login y concurrencia de sesión.
- Límite de intentos de login: tras 8 fallos del mismo nombre o 20 de la misma IP en 15 minutos, `POST /api/auth/login` responde 429 con `Retry-After`. Se cuenta también cuando el usuario no existe. Umbrales ajustables con `LOGIN_MAX_PER_LOGIN` y `LOGIN_MAX_PER_IP`. Nueva tabla `login_attempts` (migración `005_login_attempts.sql`, reflejada en `schema.sql`).
- Cambiar la contraseña (propia o restablecida por un administrador) cierra las demás sesiones abiertas del usuario: nueva columna `users.session_version` (migración `006_session_version.sql`, reflejada en `schema.sql`) que cada sesión debe igualar. La sesión que cambia la contraseña regenera su id y sigue activa.
- `total_task_count` y `total_done_count` en los proyectos: tareas propias y de todos sus descendientes.
- Frontend: composable `useGuard` (errores de acciones asíncronas mostrados en pantalla) y `dates.js` (fecha local y tareas vencidas).

### Cambiado

- `backend/public/.htaccess` añade `X-Content-Type-Options`, `Referrer-Policy`, `X-Frame-Options` y una `Content-Security-Policy` restrictiva (solo recursos propios; la interfaz no usa scripts ni estilos en línea). Requiere `mod_headers`; si no está, las cabeceras se ignoran sin romper el sitio. Validada en un navegador real: sin violaciones. Si se añade un CDN o un script en línea, hay que ampliar la política.
- El progreso de un proyecto (portada, cabecera, chips de subproyectos) incluye las tareas de sus subproyectos; la cabecera muestra además el recuento propio. `task_count` y `done_count` siguen siendo solo las tareas directas. El cálculo usa un único CTE recursivo en lugar de dos subconsultas por fila.
- `PUT` de tareas, proyectos, fases y usuarios es parcial: los campos ausentes conservan su valor y un `null` explícito vacía los que admiten nulo. Antes, omitir `description`, `priority`, `parent_id` o `is_closed` los reiniciaba. La asignación a un usuario desactivado solo se valida si la petición cambia el responsable.
- Las contraseñas se hashean con bcrypt de coste fijo (`Auth::hashPassword`, coste 10, el valor por defecto de PHP 8.3) en lugar de `PASSWORD_DEFAULT`; los hashes con otro coste se actualizan al iniciar sesión.
- La tabla de tareas del proyecto y la de la portada comparten lógica (`composables/useTaskTable.js`) y un único orden de prioridad: en la tabla del proyecto, ▲ en «Prioridad» ahora muestra primero las urgentes (antes las bajas).
- La sesión PHP se cierra tras leerla salvo en login y logout, de modo que las peticiones concurrentes de un mismo usuario ya no se serializan.

### Corregido

- El árbol de proyectos de la barra lateral ya no pierde los colapsados al recargar la página (se recuerdan en `localStorage`, con respaldo si el navegador lo bloquea) ni al cambiar de nivel: un solo conjunto compartido por todos los niveles.
- `api.js` convertía cualquier respuesta que no fuera JSON en `{}`: un HTML de proxy con código 200 se tomaba por datos válidos y rompía la pantalla. Ahora se informa «Respuesta inválida del servidor» (o `Error <código>` si la respuesta falló).
- `TaskModal` no actualizaba su formulario si recibía otra tarea con el modal abierto.
- El `colspan` de «Sin tareas» se calculaba a mano en cada tabla; ahora sale de la definición de columnas, que también genera las cabeceras.
- `bin/create-user.php` mostraba una traza de PDO si el usuario o el correo ya existían; ahora da un mensaje claro y sale con código 1.
- Dos altas simultáneas del mismo usuario o correo podían responder 500; ahora la segunda responde 422 (violación de clave única capturada).
- Las contraseñas de más de 72 bytes se truncaban sin avisar (límite de bcrypt); ahora se rechazan con 422.
- `Validate::string` medía el largo antes de recortar los espacios, así que rechazaba textos válidos con espacios alrededor.
- `Db::loadEnvFile` no interpretaba comillas: un valor `DB_PASS="con espacios"` conservaba las comillas.
- `PhaseController::destroy` y `TaskController::index` leían `$_GET` directamente; ahora usan `Router::query()`.
- Accesibilidad: tarjetas, filas y cabeceras de orden se pueden operar con el teclado (`Tab`, `Enter`, `Espacio`; las cabeceras exponen `aria-sort`); el foco de teclado es visible; los botones de icono tienen nombre accesible; los modales llevan `role="dialog"`, atrapan el foco, devuelven el foco a quien los abrió y se cierran con `Esc` aunque no tengan el foco.
- Sin arrastrar: las tarjetas tienen botones «Mover a la fase anterior/siguiente» (visibles al pasar el ratón, al enfocar y siempre en pantallas táctiles) y las fases tienen flechas para subir y bajar.
- Eliminar una fase con tareas elige la fase destino con un selector en un modal en lugar de `prompt()` y `confirm()` con numeración manual.
- Mover una tarjeta en el tablero esperaba tres peticiones GET y la tarjeta «saltaba» al terminar. Ahora se actualiza al instante, se restaura si el servidor la rechaza y solo se refrescan los recuentos de progreso. Guardar o eliminar una tarea tampoco vuelve a pedir las fases.
- Al alternar rápido la vista o «Incluir subproyectos», una respuesta lenta podía pisar a una más reciente; ahora solo se aplica la última petición.
- Condiciones de carrera al calcular `position`: dos altas simultáneas de fases, tareas o proyectos obtenían la misma posición, y borrar una fase podía perder tareas creadas a la vez. Ahora las operaciones que ordenan o borran se ejecutan en transacciones (`Db::transaction`, con rollback automático) que bloquean la fila padre. Mover un proyecto a otro padre lo coloca al final de sus nuevos hermanos en lugar de conservar la posición del grupo anterior.
- `projects.description`, `tasks.description` y `tasks.checklist` eran `TEXT` (65 535 bytes) mientras la validación contaba caracteres: con texto multibyte una descripción o un checklist completo daban error 500. Pasan a `MEDIUMTEXT` (migración `007_mediumtext.sql`).
- La cookie de sesión no tenía vigencia ni `Secure`: ahora dura `SESSION_LIFETIME` (7 días por defecto, también aplicado en el servidor) y lleva `Secure` cuando la petición llega por HTTPS (directo o con `X-Forwarded-Proto`). **Las sesiones abiertas antes de esta versión se cierran una vez**: hay que volver a iniciar sesión.
- El login filtraba por tiempo si un usuario existía: el hash señuelo era de coste 10 y los reales de coste 12 (PHP 8.4).
- `PUT /api/projects/{id}/phases/order` aceptaba ids duplicados (corrompía las posiciones) y respondía 500 si `ids` no era una lista; ahora responde 422.
- Las tareas vencidas se calculaban con la fecha UTC y desde las 19:00 en Colombia se marcaban mal; ahora se usa la fecha local.
- Un error al mover una tarea, eliminar una tarea o un proyecto, o abrir una tarea desde la portada no se mostraba al usuario.
- Eliminar un subproyecto llevaba a la portada en lugar de a su proyecto padre.

## [0.4.0] - 2026-10-10

### Añadido

- Tipografía alojada localmente (sin CDN de terceros): Inter (variable) como fuente de la interfaz, mediante `@fontsource-variable/inter`, y Kalam (700) para el nombre «Casiopea» en la barra lateral y en la pantalla de login, mediante `@fontsource/kalam`. `system-ui` queda como respaldo.

## [0.3.3] - 2026-10-10

### Añadido

- Logo de la tortuga como favicon, en la barra lateral y en la pantalla de login (`frontend/public/logo.svg`).

### Cambiado

- Los componentes Vue del frontend se reformatean y reorganizan (indentación de 4 espacios, comillas simples, atributos en varias líneas) y el paquete del frontend pasa a llamarse `casiopea-frontend`.
- Los identificadores técnicos pasan a llamarse como la aplicación: base de datos `casiopea_db`, usuario de base de datos `casiopea`, carpeta de despliegue `casiopea/` y zips `casiopea-backend-*.zip` / `casiopea-frontend-*.zip`. Quien tenga una instalación con los nombres anteriores debe actualizar `DB_NAME` y `DB_USER` en su `.env` o mantener los valores antiguos.
- Documentación: la guía de cPanel usa `database/schema.sql` para instalar en una base vacía (el `instalar-esquema.sql` anterior no incluía la migración 004), explica cómo generar los zips y actualiza las versiones de ejemplo; `docs/base-de-datos.md` y el README describen los dos caminos de creación del esquema (migraciones o `schema.sql`).

## [0.3.2] - 2026-10-09

### Cambiado

- Las tareas pendientes se ordenan por prioridad (urgente, alta, normal, baja) y, dentro de cada prioridad, por fecha de creación (las más antiguas primero). Es el orden por defecto de `GET /api/tasks/pending` y de la tabla de inicio.

## [0.3.1] - 2026-10-09

### Cambiado

- Al crear una tarea, el responsable por defecto es quien la crea (se puede cambiar o dejar sin asignar). Si la API recibe una tarea nueva sin `assignee_id`, también se asigna a quien la crea.
- El título «Casiopea» del formulario de login queda centrado.

## [0.3.0] - 2026-10-09

### Añadido

- **Checklist** en las tareas: lista de elementos con casilla, que se gestiona aparte de la descripción en el modal de edición. El tablero muestra el avance (`☑ 2/5`). Se guarda en la nueva columna `tasks.checklist` (JSON, migración `004_task_checklist.sql`).

### Cambiado

- La aplicación pasa a llamarse **Casiopea** (título de la pestaña, barra lateral, pantalla de login y documentación).

## [0.2.0] - 2026-10-09

### Añadido

- Pantalla de inicio con la tabla de **tareas pendientes de todos los proyectos** (fase no cerrada), con búsqueda, filtros por proyecto y responsable, y orden por columna (por defecto, las más antiguas primero) y columna «Creada». Las fechas vencidas se resaltan; al hacer clic en una fila se abre el modal de edición de la tarea, igual que en el proyecto.
- Enlace «Tareas pendientes» al inicio de la barra lateral.
- Endpoint `GET /api/tasks/pending`, ordenado por fecha de creación ascendente.
- Este archivo `CHANGELOG.md`.
- `backend/database/schema.sql`: esquema completo importable en una base vacía, y `docs/base-de-datos.md` con la documentación de la base de datos.

### Cambiado

- La portada ya no es solo la cuadrícula de proyectos: esta pasa a una sección «Proyectos» bajo la tabla.

## [0.1.0] - 2026-10-08

### Añadido

- Gestor de proyectos con subproyectos ilimitados, tareas, fases de kanban configurables por proyecto, vistas de tablero y tabla.
- Autenticación, gestión de usuarios con roles y responsable de tarea.
- Despliegue en raíz o subcarpeta, versión visible en la interfaz y guía de despliegue en cPanel.
