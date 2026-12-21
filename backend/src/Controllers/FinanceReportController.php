<?php
declare(strict_types=1);

final class FinanceReportController
{
    private const MAX_MONTHS = 60;

    /** `?from=YYYY-MM&to=YYYY-MM`: ingresos y gastos de cada mes (sin contar transferencias), con ceros en los meses sin movimientos. */
    public static function cashflow(): array
    {
        [$from, $to, $months] = self::range();
        $rows = Db::all(
            "SELECT DATE_FORMAT(date, '%Y-%m') AS m,
                COALESCE(SUM(CASE WHEN amount > 0 THEN amount END), 0) AS income,
                COALESCE(-SUM(CASE WHEN amount < 0 THEN amount END), 0) AS expense
             FROM fi_transactions
             WHERE user_id = ? AND transfer_peer_id IS NULL AND date >= ? AND date < DATE_ADD(?, INTERVAL 1 MONTH)
             GROUP BY m",
            [Finance::userId(), "$from-01", "$to-01"]
        );
        $byMonth = array_column($rows, null, 'm');
        return ['months' => array_map(fn ($m) => [
            'month' => $m, 'income' => (int) ($byMonth[$m]['income'] ?? 0), 'expense' => (int) ($byMonth[$m]['expense'] ?? 0),
        ], $months)];
    }

    /** `?from=YYYY-MM&to=YYYY-MM`: gasto neto por categoría de gasto (los hijos suman a su categoría padre) y sin categoría. */
    public static function categories(): array
    {
        [$from, $to] = self::range();
        $rows = Db::all(
            "SELECT t.category_id, c.parent_id, c.name, c.color, -SUM(t.amount) AS spent
             FROM fi_transactions t JOIN fi_categories c ON c.id = t.category_id AND c.kind = 'expense'
             WHERE t.user_id = ? AND t.transfer_peer_id IS NULL AND t.date >= ? AND t.date < DATE_ADD(?, INTERVAL 1 MONTH)
             GROUP BY t.category_id, c.parent_id, c.name, c.color HAVING spent <> 0",
            [Finance::userId(), "$from-01", "$to-01"]
        );
        $names = array_column(Db::all('SELECT id, name, color FROM fi_categories WHERE user_id = ?', [Finance::userId()]), null, 'id');
        $groups = [];
        foreach ($rows as $r) {
            $own = (int) $r['spent'];
            $leaf = ['category_id' => (int) $r['category_id'], 'name' => $r['name'], 'color' => $r['color'], 'spent' => $own];
            $parentId = $r['parent_id'] === null ? (int) $r['category_id'] : (int) $r['parent_id'];
            $groups[$parentId] ??= ['category_id' => $parentId, 'name' => $names[$parentId]['name'], 'color' => $names[$parentId]['color'], 'spent' => 0, 'own' => 0, 'children' => []];
            $groups[$parentId]['spent'] += $own;
            if ($r['parent_id'] === null) {
                $groups[$parentId]['own'] = $own;
            } else {
                $groups[$parentId]['children'][] = $leaf;
            }
        }
        $items = array_values($groups);
        usort($items, fn ($a, $b) => $b['spent'] <=> $a['spent']);
        foreach ($items as &$item) {
            usort($item['children'], fn ($a, $b) => $b['spent'] <=> $a['spent']);
        }
        unset($item);
        $uncategorized = (int) Db::one(
            "SELECT COALESCE(-SUM(CASE WHEN amount < 0 THEN amount END), 0) AS s FROM fi_transactions
             WHERE user_id = ? AND transfer_peer_id IS NULL AND category_id IS NULL AND date >= ? AND date < DATE_ADD(?, INTERVAL 1 MONTH)",
            [Finance::userId(), "$from-01", "$to-01"]
        )['s'];
        return ['items' => $items, 'uncategorized' => $uncategorized, 'total' => array_sum(array_column($items, 'spent')) + $uncategorized];
    }

    /**
     * `?from=YYYY-MM&to=YYYY-MM`: patrimonio neto al cierre de cada mes, con las cuentas no archivadas que ya estaban abiertas
     * (`opening_date` hasta el fin de ese mes): saldo inicial más los movimientos acumulados.
     */
    public static function networth(): array
    {
        [, , $months] = self::range();
        $uid = Finance::userId();
        $accounts = Db::all('SELECT id, type, opening_balance, opening_date FROM fi_accounts WHERE user_id = ? AND is_archived = 0', [$uid]);
        $sums = [];
        foreach (Db::all(
            "SELECT t.account_id, DATE_FORMAT(t.date, '%Y-%m') AS m, SUM(t.amount) AS s
             FROM fi_transactions t JOIN fi_accounts a ON a.id = t.account_id AND a.is_archived = 0
             WHERE t.user_id = ? AND t.date < DATE_ADD(?, INTERVAL 1 MONTH) GROUP BY t.account_id, m",
            [$uid, end($months) . '-01']
        ) as $r) {
            $sums[(int) $r['account_id']][$r['m']] = (int) $r['s'];
        }
        // Una inversión con valorizaciones vale, a fin de mes, su última valorización de entonces más lo movido después de ella.
        $valuations = [];
        foreach (Db::all('SELECT v.account_id, v.date, v.value FROM fi_valuations v JOIN fi_accounts a ON a.id = v.account_id AND a.is_archived = 0 WHERE v.user_id = ? ORDER BY v.date', [$uid]) as $v) {
            $valuations[(int) $v['account_id']][] = $v;
        }
        $moves = [];
        if ($valuations) {
            foreach (Db::all('SELECT account_id, date, amount FROM fi_transactions WHERE user_id = ? AND account_id IN (' . implode(',', array_keys($valuations)) . ')', [$uid]) as $t) {
                $moves[(int) $t['account_id']][] = $t;
            }
        }
        $out = [];
        foreach ($months as $month) {
            $last = (new DateTimeImmutable("$month-01"))->modify('last day of this month')->format('Y-m-d');
            $total = 0;
            foreach ($accounts as $a) {
                $id = (int) $a['id'];
                if ($a['opening_date'] > $last) {
                    continue;
                }
                $known = null;
                foreach ($valuations[$id] ?? [] as $v) {
                    if ($a['type'] === 'investment' && $v['date'] <= $last) {
                        $known = $v;
                    }
                }
                if ($known !== null) {
                    $total += (int) $known['value'];
                    foreach ($moves[$id] ?? [] as $t) {
                        if ($t['date'] > $known['date'] && $t['date'] <= $last) {
                            $total += (int) $t['amount'];
                        }
                    }
                    continue;
                }
                $total += (int) $a['opening_balance'];
                foreach ($sums[$id] ?? [] as $m => $s) {
                    if ($m <= $month) {
                        $total += $s;
                    }
                }
            }
            $out[] = ['month' => $month, 'value' => $total];
        }
        return ['months' => $out];
    }

    /** Lo que el usuario ha registrado contra un proyecto (y, con `?include_children=1`, sus subproyectos): gastos, ingresos y cantidad. */
    public static function projectCosts(array $p): array
    {
        $id = (int) $p['id'];
        ProjectController::find($id);
        $ids = [$id];
        if (Router::query('include_children')) {
            $ids = array_map('intval', array_column(Db::all(
                'WITH RECURSIVE tree (id) AS (SELECT id FROM projects WHERE id = ? UNION ALL SELECT c.id FROM projects c JOIN tree ON c.parent_id = tree.id) SELECT id FROM tree',
                [$id]
            ), 'id'));
        }
        $in = implode(',', array_fill(0, count($ids), '?'));
        $row = Db::one(
            "SELECT COUNT(*) AS n, COALESCE(-SUM(CASE WHEN amount < 0 THEN amount END), 0) AS expense, COALESCE(SUM(CASE WHEN amount > 0 THEN amount END), 0) AS income
             FROM fi_transactions WHERE user_id = ? AND transfer_peer_id IS NULL AND project_id IN ($in)",
            [Finance::userId(), ...$ids]
        );
        return ['count' => (int) $row['n'], 'expense' => (int) $row['expense'], 'income' => (int) $row['income']];
    }

    /** @return array{0: string, 1: string, 2: array<int, string>} desde, hasta y la lista de meses entre ambos */
    private static function range(): array
    {
        $from = Validate::month(Router::query('from') ?? '', 'from');
        $to = Validate::month(Router::query('to') ?? '', 'to');
        if ($from > $to) {
            throw new HttpError(422, "El mes 'from' no puede ser posterior a 'to'");
        }
        $months = [];
        for ($m = new DateTimeImmutable("$from-01"); $m->format('Y-m') <= $to; $m = $m->modify('+1 month')) {
            $months[] = $m->format('Y-m');
            if (count($months) > self::MAX_MONTHS) {
                throw new HttpError(422, 'El rango no puede superar ' . self::MAX_MONTHS . ' meses');
            }
        }
        return [$from, $to, $months];
    }
}
