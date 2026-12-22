<?php
declare(strict_types=1);

final class BudgetController
{
    /** `?month=YYYY-MM` (por defecto, el mes actual del servidor). */
    public static function index(): array
    {
        return self::view(Validate::month(Router::query('month') ?? date('Y-m')));
    }

    /** Fija (`amount` ≥ 0) o quita (`amount` null) el límite de una categoría de gasto en un mes. */
    public static function set(array $p, array $in): array
    {
        $month = Validate::month((string) ($in['month'] ?? ''));
        $categoryId = Finance::ownedId($in, 'category_id', 'fi_categories', 'Categoría no encontrada');
        if ($categoryId === null) {
            throw new HttpError(422, "El campo 'category_id' es obligatorio");
        }
        if (Finance::owned('fi_categories', $categoryId)['kind'] !== 'expense') {
            throw new HttpError(422, 'Solo las categorías de gasto tienen presupuesto');
        }
        $uid = Finance::userId();
        if (($in['amount'] ?? null) === null) {
            Db::run('DELETE FROM fi_budgets WHERE user_id = ? AND category_id = ? AND month = ?', [$uid, $categoryId, $month]);
        } else {
            Db::run(
                'INSERT INTO fi_budgets (user_id, category_id, month, amount) VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE amount = VALUES(amount)',
                [$uid, $categoryId, $month, Validate::money($in, 'amount', false)]
            );
        }
        return self::view($month);
    }

    /** Copia los límites de `from` a `to` sin pisar los que `to` ya tenga. */
    public static function copy(array $p, array $in): array
    {
        $from = Validate::month((string) ($in['from'] ?? ''), 'from');
        $to = Validate::month((string) ($in['to'] ?? ''), 'to');
        if ($from === $to) {
            throw new HttpError(422, 'El mes de origen y el de destino deben ser distintos');
        }
        Db::run(
            'INSERT INTO fi_budgets (user_id, category_id, month, amount)
             SELECT src.user_id, src.category_id, ?, src.amount FROM fi_budgets src WHERE src.user_id = ? AND src.month = ?
             ON DUPLICATE KEY UPDATE amount = fi_budgets.amount',
            [$to, Finance::userId(), $from]
        );
        return self::view($to);
    }

    /**
     * Cada categoría de gasto con su límite del mes (`budget`, null si no tiene), lo gastado (`spent`, neto de reembolsos), lo
     * arrastrado de meses anteriores (`carry`, solo si la categoría acumula sobrante) y lo disponible (`available`). Cada categoría
     * se presupuesta por separado: el gasto de una categoría padre no incluye el de sus subcategorías.
     */
    private static function view(string $month): array
    {
        Finance::ensureCategories();
        $uid = Finance::userId();
        $categories = Db::all("SELECT id, parent_id, name, color, rollover, is_archived FROM fi_categories WHERE user_id = ? AND kind = 'expense' ORDER BY position, id", [$uid]);

        $budgets = [];
        $first = $month;
        foreach (Db::all('SELECT category_id, month, amount FROM fi_budgets WHERE user_id = ? AND month <= ?', [$uid, $month]) as $b) {
            $budgets[(int) $b['category_id']][$b['month']] = (int) $b['amount'];
            $first = min($first, $b['month']);
        }

        // Lo gastado desde el primer mes con límite hasta el mes pedido (los meses previos solo importan para arrastrar).
        $spent = [];
        $rows = Db::all(
            "SELECT t.category_id, DATE_FORMAT(t.date, '%Y-%m') AS m, -SUM(t.amount) AS spent
             FROM fi_transactions t JOIN fi_categories c ON c.id = t.category_id AND c.kind = 'expense'
             WHERE t.user_id = ? AND t.transfer_peer_id IS NULL AND t.date >= ? AND t.date < DATE_ADD(?, INTERVAL 1 MONTH)
             GROUP BY t.category_id, m",
            [$uid, "$first-01", "$month-01"]
        );
        foreach ($rows as $r) {
            $spent[(int) $r['category_id']][$r['m']] = (int) $r['spent'];
        }

        $items = [];
        foreach ($categories as $c) {
            $id = (int) $c['id'];
            $budget = $budgets[$id][$month] ?? null;
            $monthSpent = $spent[$id][$month] ?? 0;
            $carry = (int) $c['rollover'] ? self::carry($budgets[$id] ?? [], $spent[$id] ?? [], $month) : 0;
            if ($c['is_archived'] && $budget === null && $monthSpent === 0 && $carry === 0) {
                continue;
            }
            $items[] = [
                'category_id' => $id, 'parent_id' => $c['parent_id'] === null ? null : (int) $c['parent_id'], 'name' => $c['name'], 'color' => $c['color'],
                'rollover' => (int) $c['rollover'], 'is_archived' => (int) $c['is_archived'],
                'budget' => $budget, 'spent' => $monthSpent, 'carry' => $carry,
                'available' => $budget === null && $carry === 0 ? null : ($budget ?? 0) + $carry - $monthSpent,
            ];
        }

        $totals = Db::one(
            "SELECT COALESCE(-SUM(CASE WHEN amount < 0 THEN amount END), 0) AS expense, COALESCE(SUM(CASE WHEN amount > 0 THEN amount END), 0) AS income
             FROM fi_transactions WHERE user_id = ? AND transfer_peer_id IS NULL AND date >= ? AND date < DATE_ADD(?, INTERVAL 1 MONTH)",
            [$uid, "$month-01", "$month-01"]
        );
        $budgeted = array_filter($items, fn ($i) => $i['budget'] !== null);
        return [
            'month' => $month,
            'items' => $items,
            'totals' => [
                'budget' => array_sum(array_column($budgeted, 'budget')),
                'spent_budgeted' => array_sum(array_column($budgeted, 'spent')),
                'expense' => (int) $totals['expense'],
                'income' => (int) $totals['income'],
            ],
        ];
    }

    /**
     * Sobrante (o exceso, si es negativo) que una categoría arrastra al comienzo de `$month`: se acumula mes a mes desde su
     * primer límite, `límite + arrastre - gasto`.
     */
    private static function carry(array $budgets, array $spent, string $month): int
    {
        $before = array_filter(array_keys($budgets), fn ($m) => $m < $month);
        if (!$before) {
            return 0;
        }
        $carry = 0;
        for ($m = new DateTimeImmutable(min($before) . '-01'); $m->format('Y-m') < $month; $m = $m->modify('+1 month')) {
            $key = $m->format('Y-m');
            $carry += ($budgets[$key] ?? 0) - ($spent[$key] ?? 0);
        }
        return $carry;
    }
}
