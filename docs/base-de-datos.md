# Base de datos

MariaDB 10.5+ o MySQL 8.0+, `utf8mb4` / `utf8mb4_unicode_ci`, motor InnoDB.

## Cómo se crea

No hay migraciones: `backend/database/schema.sql` es la única fuente del esquema y se instala una vez en una base vacía, sin pasar de una versión a otra. Antes hay que crear la base y su usuario (ver el README o la guía de cPanel). Se importa con **Importar** en phpMyAdmin o con `mysql -u USUARIO -p NOMBRE_BD < backend/database/schema.sql`. Falla si alguna tabla ya existe, a propósito.

El archivo no crea la base, su usuario ni ningún usuario de la aplicación. El primer administrador se crea con `backend/database/seed-admin.sql` (plantilla para phpMyAdmin, sin shell; el hash bcrypt se genera en local) o, en desarrollo, con `php backend/bin/create-user.php`.

Un cambio de esquema se hace editando `schema.sql` (las pruebas de integración parten de él y recrean la base en cada ejecución) y anotándolo en `CHANGELOG.md`. Si algún día hubiera que actualizar una instalación en uso, se escribiría entonces una migración con la versión desplegada como línea base.

## Tablas

- **`projects`**: `id`, `parent_id` (→ `projects`, `ON DELETE CASCADE`), `name`, `description`, `status` (`active|paused|completed|archived`), `start_date`, `due_date`, `position`, `created_at`, `updated_at`.
- **`phases`**: columnas del kanban, propias de cada proyecto. `id`, `project_id` (→ `projects`, cascade), `name`, `color`, `position`, `is_closed` (1 = trabajo terminado).
- **`tasks`**: `id`, `project_id` (→ `projects`, cascade), `phase_id` (→ `phases`, cascade), `title`, `description` (`MEDIUMTEXT`), `checklist` (`MEDIUMTEXT` con JSON `[{"text","done"}]`, NULL si no hay), `priority` (`low|normal|high|urgent`), `assignee_id` (→ `users`, `ON DELETE SET NULL`), `due_date`, `position` (orden dentro de la fase), `created_at`, `updated_at`.
- **`users`**: `id`, `username` (único), `name`, `email` (único), `password_hash`, `role` (`admin|member`), `is_active`, `session_version` (sube al cambiar o restablecer la contraseña; cada sesión debe igualarla), `created_at`, `updated_at`.
- **`login_attempts`**: fallos de login recientes (`ip`, `login`, `attempted_at`); se purgan pasados 15 minutos. Sirve para el bloqueo con 429.

## Finanzas (prefijo `fi_`)

Todo es privado por usuario: cada tabla lleva `user_id` (→ `users`, `ON DELETE CASCADE`) y las consultas siempre filtran por él. Los importes son `BIGINT` en centavos de peso (COP), con signo: negativo es una salida. Las deudas (tarjetas y préstamos) son saldos negativos.

- **`fi_accounts`**: `name`, `type` (`cash|checking|savings|credit_card|loan|investment|other`), `institution`, `opening_balance`, `opening_date`, `color`, `position`, `is_archived`. Campos propios de cada tipo, vacíos en los demás: `credit_limit`, `statement_day`, `payment_day` (tarjeta); `principal`, `rate_ea`, `term_months`, `start_date` (préstamo); `rate_ea`, `maturity_date` (inversión). El saldo no se guarda: es `opening_balance` más la suma de sus movimientos.
- **`fi_categories`**: `parent_id` (un solo nivel), `name`, `kind` (`expense|income`), `color`, `rollover`, `position`, `is_archived`.
- **`fi_transactions`**: `account_id`, `date`, `amount`, `category_id`, `payee`, `note`, `transfer_peer_id`, `project_id` (→ `projects`, `SET NULL`), `goal_id`, `recurring_id`. Una transferencia son dos filas (salida negativa y entrada positiva) que se apuntan entre sí con `transfer_peer_id`; los informes de ingresos y gastos las excluyen.
- **`fi_budgets`**: límite mensual por categoría de gasto (`category_id`, `month` como `YYYY-MM`, `amount`), único por categoría y mes. Lo gastado, lo arrastrado y lo disponible se calculan al consultar.
- **`fi_recurring`**: plantilla de un movimiento que se repite (`account_id`, `to_account_id` si es transferencia, `category_id`, `payee`, `amount` con signo en gastos e ingresos y positivo en transferencias, `frequency`, `next_date`, `anchor_day`, `end_date`). `anchor_day` es el día del mes de referencia para que un 31 no se quede en 28 tras febrero. Una recurrencia con `next_date` posterior a `end_date` está terminada. No hay tareas programadas: registrar u omitir adelanta `next_date`.
- **`fi_goals`**: meta de ahorro (`name`, `target_amount`, `target_date`, `account_id`, `project_id`, `color`). Lo ahorrado no se guarda: con `account_id`, es el valor de esa cuenta; sin él, la suma de los gastos de `fi_transactions` marcados con `goal_id` (un ingreso marcado resta). Borrar la meta deja los movimientos sin meta (`SET NULL`).
- **`fi_valuations`**: valor de mercado de una cuenta de inversión en una fecha (`account_id`, `date`, `value`, único por cuenta y fecha). El valor de la cuenta es la última valorización más lo movido después de ella; sin valorizaciones, el saldo. Los campos `principal`, `rate_ea`, `term_months` y `start_date` de un préstamo definen su tabla de amortización de cuota fija, que se calcula al consultar y no se guarda: las cuotas pagadas se deducen de la deuda (`principal` menos la deuda actual).

## Orden de las consultas de tareas

- `GET /api/tasks/pending` (inicio): solo tareas en fases no cerradas; prioridad (`urgent`, `high`, `normal`, `low`), luego `created_at` y `id` ascendente; las más antiguas primero.
- `GET /api/projects/{id}/tasks`: orden del tablero, por `phases.position` y `tasks.position` (orden manual con arrastrar y soltar).
