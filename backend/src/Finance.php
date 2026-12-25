<?php
declare(strict_types=1);

/** Ayudantes comunes del módulo de finanzas: todo dato financiero pertenece a un único usuario. */
final class Finance
{
    private const TABLES = ['fi_accounts', 'fi_categories', 'fi_transactions', 'fi_goals', 'fi_recurring', 'fi_valuations'];

    /**
     * Categorías predeterminadas que se siembran la primera vez que un usuario entra a finanzas: [nombre, tipo, color, padre].
     * El padre va antes que sus hijas. «Intereses» queda en el primer nivel: el pago de cuotas la busca ahí por su nombre.
     */
    private const DEFAULT_CATEGORIES = [
        ['Vivienda', 'expense', '#8a7e68'], ['Servicios', 'expense', '#b08a2e'], ['Hogar', 'expense', '#5384a8'],
        ['Alimentación', 'expense', '#5b8a4a'],
        ['Mercado', 'expense', '#5b8a4a', 'Alimentación'], ['Restaurantes y domicilios', 'expense', '#8a8f2e', 'Alimentación'],
        ['Mecato', 'expense', '#b9722f', 'Alimentación'],
        ['Transporte', 'expense', '#3f78a8'], ['Salud', 'expense', '#c2371b'], ['Educación', 'expense', '#6a5aa8'],
        ['Equipos y materiales', 'expense', '#5566c0'], ['Ropa y cuidado personal', 'expense', '#ad68a2'],
        ['Regalos y familia', 'expense', '#c95d6f'],
        ['Entretenimiento', 'expense', '#a8517a'], ['Viajes', 'expense', '#c2783b'], ['Suscripciones', 'expense', '#2f8f8a'],
        ['Impuestos y GMF', 'expense', '#7a6f60'], ['Intereses', 'expense', '#9b5a3c'],
        ['Salario', 'income', '#3f8a5a'], ['Honorarios', 'income', '#4a8a7a'], ['Pasantía', 'income', '#8a5a8a'], ['Rendimientos', 'income', '#5a7aa8'],
        ['Otros ingresos', 'income', '#7a8a4a'],
    ];

    public static function userId(): int
    {
        return (int) Auth::require()['id'];
    }

    /** Fecha de referencia de la petición: `?today=YYYY-MM-DD` si el cliente manda la suya (hora local) o, si no, la de hoy en la zona del servidor. */
    public static function today(): DateTimeImmutable
    {
        return new DateTimeImmutable(Validate::date(['today' => Router::query('today')], 'today') ?? date('Y-m-d'));
    }

    /** Importe guardado de un movimiento: negativo en un gasto, positivo en un ingreso (`$amount` llega siempre positivo). */
    public static function signed(string $type, int $amount): int
    {
        return $type === 'expense' ? -$amount : $amount;
    }

    /** Fila de `$table` con ese id que pertenece al usuario actual; 404 si no existe o es de otro (no se distingue). */
    public static function owned(string $table, int $id, string $notFound = 'No encontrado'): array
    {
        if (!in_array($table, self::TABLES, true)) {
            throw new LogicException("Tabla no permitida: $table");
        }
        $row = Db::one("SELECT * FROM $table WHERE id = ? AND user_id = ?", [$id, self::userId()]);
        if (!$row) {
            throw new HttpError(404, $notFound);
        }
        return $row;
    }

    /** Valida que un id opcional sea de una fila del usuario; devuelve el id o null. */
    public static function ownedId(array $in, string $key, string $table, string $notFound): ?int
    {
        $v = $in[$key] ?? null;
        if ($v === null || $v === '') {
            return null;
        }
        if (!is_int($v)) {
            throw new HttpError(422, "El campo '$key' es inválido");
        }
        self::owned($table, $v, $notFound);
        return $v;
    }

    /** El proyecto puede ser cualquiera: los proyectos son compartidos entre usuarios. */
    public static function projectId(array $in): ?int
    {
        $v = $in['project_id'] ?? null;
        if ($v === null || $v === '') {
            return null;
        }
        if (!is_int($v) || !Db::one('SELECT id FROM projects WHERE id = ?', [$v])) {
            throw new HttpError(422, "El campo 'project_id' es inválido");
        }
        return $v;
    }

    /** Bloquea la fila del usuario: serializa los cambios de orden y las siembras de sus datos financieros. */
    public static function lockUser(): void
    {
        Db::one('SELECT id FROM users WHERE id = ? FOR UPDATE', [self::userId()]);
    }

    /** Siembra las categorías predeterminadas si el usuario aún no tiene ninguna. */
    public static function ensureCategories(): void
    {
        $uid = self::userId();
        if (Db::one('SELECT id FROM fi_categories WHERE user_id = ? LIMIT 1', [$uid])) {
            return;
        }
        Db::transaction(function () use ($uid) {
            self::lockUser();
            if (Db::one('SELECT id FROM fi_categories WHERE user_id = ? LIMIT 1', [$uid])) {
                return;
            }
            $position = ['expense' => 0, 'income' => 0];
            $ids = [];
            foreach (self::DEFAULT_CATEGORIES as $category) {
                [$name, $kind, $color] = $category;
                Db::run(
                    'INSERT INTO fi_categories (user_id, parent_id, name, kind, color, position) VALUES (?, ?, ?, ?, ?, ?)',
                    [$uid, isset($category[3]) ? $ids[$category[3]] : null, $name, $kind, $color, $position[$kind]++]
                );
                $ids[$name] = Db::insertId();
            }
        });
    }
}
