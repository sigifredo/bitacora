<?php
declare(strict_types=1);

/** Valorizaciones de las cuentas de inversión: lo que vale la inversión en una fecha, frente a lo aportado. */
final class ValuationController
{
    /** Valorizaciones (más recientes primero), lo aportado, el valor actual, la ganancia y, con tasa y vencimiento, la proyección. */
    public static function index(array $p): array
    {
        return self::summary(self::investment((int) $p['id']));
    }

    /** Fija el valor de la inversión en `date`; si ya había uno en esa fecha, lo reemplaza. */
    public static function set(array $p, array $in): array
    {
        $a = self::investment((int) $p['id']);
        $date = Validate::date($in, 'date') ?? throw new HttpError(422, "El campo 'date' es obligatorio");
        $value = Validate::money($in, 'value', false);
        Db::run(
            'INSERT INTO fi_valuations (user_id, account_id, date, value) VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE value = ?',
            [Finance::userId(), $a['id'], $date, $value, $value]
        );
        return self::summary(self::investment($a['id']));
    }

    public static function destroy(array $p): array
    {
        $v = Finance::owned('fi_valuations', (int) $p['id'], 'Valorización no encontrada');
        Db::run('DELETE FROM fi_valuations WHERE id = ? AND user_id = ?', [$v['id'], Finance::userId()]);
        return self::summary(self::investment((int) $v['account_id']));
    }

    private static function investment(int $id): array
    {
        $a = AccountController::find($id);
        if ($a['type'] !== 'investment') {
            throw new HttpError(422, 'La cuenta no es una inversión');
        }
        return $a;
    }

    private static function summary(array $a): array
    {
        $items = Db::all('SELECT id, date, value FROM fi_valuations WHERE account_id = ? AND user_id = ? ORDER BY date DESC', [$a['id'], Finance::userId()]);
        $items = array_map(fn ($v) => ['id' => (int) $v['id'], 'date' => $v['date'], 'value' => (int) $v['value']], $items);
        $today = new DateTimeImmutable(Validate::date(['today' => Router::query('today')], 'today') ?? date('Y-m-d'));
        $projection = null;
        if ($a['rate_ea'] !== null && $a['maturity_date'] !== null && $a['value'] > 0) {
            $days = (int) $today->diff(new DateTimeImmutable($a['maturity_date']))->format('%r%a');
            if ($days > 0) {
                $projection = ['date' => $a['maturity_date'], 'value' => (int) round($a['value'] * (1 + $a['rate_ea'] / 100) ** ($days / 365))];
            }
        }
        return [
            'items' => $items, 'contributed' => $a['balance'], 'value' => $a['value'], 'gain' => $a['gain'],
            'gain_percent' => $a['gain'] !== null && $a['balance'] > 0 ? round($a['gain'] * 100 / $a['balance'], 2) : null,
            'valued_on' => $a['valued_on'], 'projection' => $projection,
        ];
    }
}
