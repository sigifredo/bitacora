-- Bitácora: esquema completo, única fuente de verdad de la base de datos.
-- Para una base de datos VACÍA, en MariaDB 10.5+ o MySQL 8.0+. No crea la base ni el usuario de la base
-- ni ningún usuario de la aplicación (ver seed-admin.sql). Importar con phpMyAdmin (Importar) o:
-- mysql -u USUARIO -p NOMBRE_BD < schema.sql
-- Falla si alguna tabla ya existe, a propósito: no hay actualizaciones entre versiones.

SET NAMES utf8mb4;

CREATE TABLE projects (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  parent_id INT UNSIGNED NULL,
  name VARCHAR(200) NOT NULL,
  description MEDIUMTEXT NULL,
  status ENUM('active','paused','completed','archived') NOT NULL DEFAULT 'active',
  start_date DATE NULL,
  due_date DATE NULL,
  position INT NOT NULL DEFAULT 0,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT fk_projects_parent FOREIGN KEY (parent_id) REFERENCES projects (id) ON DELETE CASCADE,
  INDEX idx_projects_parent (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE phases (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  project_id INT UNSIGNED NOT NULL,
  name VARCHAR(100) NOT NULL,
  color CHAR(7) NOT NULL DEFAULT '#64748b',
  position INT NOT NULL DEFAULT 0,
  is_closed TINYINT(1) NOT NULL DEFAULT 0,
  CONSTRAINT fk_phases_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
  INDEX idx_phases_project (project_id, position)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE users (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(40) NOT NULL,
  name VARCHAR(120) NOT NULL,
  email VARCHAR(190) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  role ENUM('admin','member') NOT NULL DEFAULT 'member',
  is_active TINYINT(1) NOT NULL DEFAULT 1,
  session_version INT UNSIGNED NOT NULL DEFAULT 0,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uq_users_email (email),
  UNIQUE KEY uq_users_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE tasks (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  project_id INT UNSIGNED NOT NULL,
  phase_id INT UNSIGNED NOT NULL,
  title VARCHAR(250) NOT NULL,
  description MEDIUMTEXT NULL,
  checklist MEDIUMTEXT NULL,
  priority ENUM('low','normal','high','urgent') NOT NULL DEFAULT 'normal',
  assignee_id INT UNSIGNED NULL,
  due_date DATE NULL,
  position INT NOT NULL DEFAULT 0,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT fk_tasks_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
  CONSTRAINT fk_tasks_phase FOREIGN KEY (phase_id) REFERENCES phases (id) ON DELETE CASCADE,
  CONSTRAINT fk_tasks_assignee FOREIGN KEY (assignee_id) REFERENCES users (id) ON DELETE SET NULL,
  INDEX idx_tasks_phase (phase_id, position),
  INDEX idx_tasks_project (project_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE login_attempts (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  ip VARCHAR(45) NOT NULL,
  login VARCHAR(190) NOT NULL,
  attempted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_login_attempts_ip (ip, attempted_at),
  INDEX idx_login_attempts_login (login, attempted_at),
  INDEX idx_login_attempts_time (attempted_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Finanzas personales (módulo FI). Todo es privado por usuario: cada fila lleva user_id y borrar el usuario borra sus datos.
-- Importes en centavos (BIGINT con signo: negativo = salida). Moneda única: COP.

CREATE TABLE fi_accounts (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id INT UNSIGNED NOT NULL,
  name VARCHAR(120) NOT NULL,
  type ENUM('cash','checking','savings','credit_card','loan','investment','other') NOT NULL DEFAULT 'checking',
  institution VARCHAR(120) NULL,
  opening_balance BIGINT NOT NULL DEFAULT 0,
  opening_date DATE NOT NULL,
  color CHAR(7) NOT NULL DEFAULT '#64748b',
  position INT NOT NULL DEFAULT 0,
  is_archived TINYINT(1) NOT NULL DEFAULT 0,
  credit_limit BIGINT NULL,
  statement_day TINYINT UNSIGNED NULL,
  payment_day TINYINT UNSIGNED NULL,
  principal BIGINT NULL,
  rate_ea DECIMAL(7,4) NULL,
  term_months SMALLINT UNSIGNED NULL,
  start_date DATE NULL,
  maturity_date DATE NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT fk_fi_accounts_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  INDEX idx_fi_accounts_user (user_id, position)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE fi_categories (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id INT UNSIGNED NOT NULL,
  parent_id INT UNSIGNED NULL,
  name VARCHAR(100) NOT NULL,
  kind ENUM('expense','income') NOT NULL DEFAULT 'expense',
  color CHAR(7) NOT NULL DEFAULT '#64748b',
  rollover TINYINT(1) NOT NULL DEFAULT 0,
  position INT NOT NULL DEFAULT 0,
  is_archived TINYINT(1) NOT NULL DEFAULT 0,
  CONSTRAINT fk_fi_categories_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_fi_categories_parent FOREIGN KEY (parent_id) REFERENCES fi_categories (id) ON DELETE CASCADE,
  INDEX idx_fi_categories_user (user_id, kind, position)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE fi_goals (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id INT UNSIGNED NOT NULL,
  name VARCHAR(120) NOT NULL,
  target_amount BIGINT NOT NULL,
  target_date DATE NULL,
  account_id INT UNSIGNED NULL,
  project_id INT UNSIGNED NULL,
  color CHAR(7) NOT NULL DEFAULT '#64748b',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_fi_goals_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_fi_goals_account FOREIGN KEY (account_id) REFERENCES fi_accounts (id) ON DELETE SET NULL,
  CONSTRAINT fk_fi_goals_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE SET NULL,
  INDEX idx_fi_goals_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE fi_recurring (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id INT UNSIGNED NOT NULL,
  account_id INT UNSIGNED NOT NULL,
  to_account_id INT UNSIGNED NULL,
  category_id INT UNSIGNED NULL,
  payee VARCHAR(160) NULL,
  amount BIGINT NOT NULL,
  frequency ENUM('weekly','biweekly','monthly','yearly') NOT NULL DEFAULT 'monthly',
  next_date DATE NOT NULL,
  anchor_day TINYINT UNSIGNED NOT NULL,
  end_date DATE NULL,
  CONSTRAINT fk_fi_recurring_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_fi_recurring_account FOREIGN KEY (account_id) REFERENCES fi_accounts (id) ON DELETE CASCADE,
  CONSTRAINT fk_fi_recurring_to FOREIGN KEY (to_account_id) REFERENCES fi_accounts (id) ON DELETE CASCADE,
  CONSTRAINT fk_fi_recurring_category FOREIGN KEY (category_id) REFERENCES fi_categories (id) ON DELETE SET NULL,
  INDEX idx_fi_recurring_user (user_id, next_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE fi_transactions (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id INT UNSIGNED NOT NULL,
  account_id INT UNSIGNED NOT NULL,
  date DATE NOT NULL,
  amount BIGINT NOT NULL,
  category_id INT UNSIGNED NULL,
  payee VARCHAR(160) NULL,
  note VARCHAR(500) NULL,
  transfer_peer_id INT UNSIGNED NULL,
  project_id INT UNSIGNED NULL,
  goal_id INT UNSIGNED NULL,
  recurring_id INT UNSIGNED NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT fk_fi_tx_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_fi_tx_account FOREIGN KEY (account_id) REFERENCES fi_accounts (id) ON DELETE CASCADE,
  CONSTRAINT fk_fi_tx_category FOREIGN KEY (category_id) REFERENCES fi_categories (id) ON DELETE SET NULL,
  CONSTRAINT fk_fi_tx_peer FOREIGN KEY (transfer_peer_id) REFERENCES fi_transactions (id) ON DELETE SET NULL,
  CONSTRAINT fk_fi_tx_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE SET NULL,
  CONSTRAINT fk_fi_tx_goal FOREIGN KEY (goal_id) REFERENCES fi_goals (id) ON DELETE SET NULL,
  CONSTRAINT fk_fi_tx_recurring FOREIGN KEY (recurring_id) REFERENCES fi_recurring (id) ON DELETE SET NULL,
  INDEX idx_fi_tx_user_date (user_id, date),
  INDEX idx_fi_tx_account_date (account_id, date),
  INDEX idx_fi_tx_category_date (category_id, date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE fi_budgets (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id INT UNSIGNED NOT NULL,
  category_id INT UNSIGNED NOT NULL,
  month CHAR(7) NOT NULL,
  amount BIGINT NOT NULL,
  CONSTRAINT fk_fi_budgets_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_fi_budgets_category FOREIGN KEY (category_id) REFERENCES fi_categories (id) ON DELETE CASCADE,
  UNIQUE KEY uq_fi_budgets (category_id, month)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE fi_valuations (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id INT UNSIGNED NOT NULL,
  account_id INT UNSIGNED NOT NULL,
  date DATE NOT NULL,
  value BIGINT NOT NULL,
  CONSTRAINT fk_fi_val_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_fi_val_account FOREIGN KEY (account_id) REFERENCES fi_accounts (id) ON DELETE CASCADE,
  UNIQUE KEY uq_fi_valuations (account_id, date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
