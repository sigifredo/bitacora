<?php
declare(strict_types=1);

final class GoalController
{
    /**
     * Lo ahorrado de una meta con cuenta asociada es el valor de esa cuenta (nunca negativo); sin cuenta, lo aportado con movimientos de
     * gasto marcados con la meta (un ingreso marcado lo resta). `?today=` fija la fecha de referencia del ritmo mensual.
     */
    public static function index(): array
    {
        return self::load(null);
    }

    public static function store(array $p, array $in): array
    {
        $d = self::validate($in);
        Db::run(
            'INSERT INTO fi_goals (user_id, name, target_amount, target_date, account_id, project_id, color) VALUES (?, ?, ?, ?, ?, ?, ?)',
            [Finance::userId(), ...array_values($d)]
        );
        return self::find(Db::insertId());
    }

    /** PUT parcial: los campos ausentes conservan su valor y un `null` explícito vacía los que admiten nulo. */
    public static function update(array $p, array $in): array
    {
        $id = (int) $p['id'];
        $current = Finance::owned('fi_goals', $id, 'Meta no encontrada');
        $d = self::validate($in + array_diff_key($current, array_flip(['id', 'user_id', 'created_at'])));
        $set = implode(', ', array_map(fn ($k) => "$k = ?", array_keys($d)));
        Db::run("UPDATE fi_goals SET $set WHERE id = ? AND user_id = ?", [...array_values($d), $id, Finance::userId()]);
        return self::find($id);
    }

    /** Los movimientos marcados con la meta se conservan, sin meta. */
    public static function destroy(array $p): void
    {
        $id = (int) $p['id'];
        Finance::owned('fi_goals', $id, 'Meta no encontrada');
        Db::run('DELETE FROM fi_goals WHERE id = ? AND user_id = ?', [$id, Finance::userId()]);
    }

    private static function find(int $id): array
    {
        return self::load($id)[0] ?? throw new HttpError(404, 'Meta no encontrada');
    }

    /** Las metas del usuario con su avance; con `$only`, solo esa (y solo se consulta su cuenta, no todas). */
    private static function load(?int $only): array
    {
        $today = Finance::today();
        $uid = Finance::userId();
        $rows = Db::all(
            'SELECT g.*, a.name AS account_name, p.name AS project_name FROM fi_goals g
             LEFT JOIN fi_accounts a ON a.id = g.account_id LEFT JOIN projects p ON p.id = g.project_id
             WHERE g.user_id = ?' . ($only === null ? '' : ' AND g.id = ?') . ' ORDER BY g.id',
            $only === null ? [$uid] : [$uid, $only]
        );
        if ($only === null) {
            $values = array_column(AccountController::index(), 'value', 'id');
        } else {
            $values = [];
            foreach ($rows as $g) {
                if ($g['account_id'] !== null) {
                    $values[(int) $g['account_id']] = AccountController::find((int) $g['account_id'])['value'];
                }
            }
        }
        $tagged = array_column(Db::all(
            'SELECT goal_id, -SUM(amount) AS saved FROM fi_transactions WHERE user_id = ? AND goal_id IS NOT NULL'
            . ($only === null ? '' : ' AND goal_id = ?') . ' GROUP BY goal_id',
            $only === null ? [$uid] : [$uid, $only]
        ), 'saved', 'goal_id');
        return array_map(fn ($g) => self::present($g, $values, $tagged, $today), $rows);
    }

    /** Columnas en el orden del INSERT (sin `user_id`). */
    private static function validate(array $in): array
    {
        $target = Validate::money($in, 'target_amount', false);
        if ($target === 0) {
            throw new HttpError(422, "El campo 'target_amount' debe ser mayor que cero");
        }
        return [
            'name' => Validate::string($in, 'name', true, 120),
            'target_amount' => $target,
            'target_date' => Validate::date($in, 'target_date'),
            'account_id' => Finance::ownedId($in, 'account_id', 'fi_accounts', 'Cuenta no encontrada'),
            'project_id' => Finance::projectId($in),
            'color' => Validate::color($in, 'color'),
        ];
    }

    private static function present(array $g, array $values, array $tagged, DateTimeImmutable $today): array
    {
        $saved = $g['account_id'] !== null ? max(0, (int) ($values[(int) $g['account_id']] ?? 0)) : max(0, (int) ($tagged[$g['id']] ?? 0));
        $target = (int) $g['target_amount'];
        $remaining = max(0, $target - $saved);
        $monthsLeft = null;
        $monthly = null;
        if ($g['target_date'] !== null) {
            $diff = $today->diff(new DateTimeImmutable($g['target_date']));
            $monthsLeft = $diff->invert ? 0 : $diff->y * 12 + $diff->m + ($diff->d > 0 ? 1 : 0);
            $monthly = $remaining > 0 ? intdiv($remaining + max(1, $monthsLeft) - 1, max(1, $monthsLeft)) : 0;
        }
        return [
            'id' => (int) $g['id'], 'name' => $g['name'], 'target_amount' => $target, 'target_date' => $g['target_date'],
            'account_id' => $g['account_id'] === null ? null : (int) $g['account_id'], 'account_name' => $g['account_name'],
            'project_id' => $g['project_id'] === null ? null : (int) $g['project_id'], 'project_name' => $g['project_name'],
            'color' => $g['color'], 'saved' => $saved, 'remaining' => $remaining,
            'percent' => min(100, intdiv($saved * 100, $target)), 'months_left' => $monthsLeft, 'monthly_needed' => $monthly,
        ];
    }
}
