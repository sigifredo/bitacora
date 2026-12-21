<?php
declare(strict_types=1);

final class AccountController
{
    private const TYPES = ['cash', 'checking', 'savings', 'credit_card', 'loan', 'investment', 'other'];

    /** Campos específicos de cada tipo de cuenta; los demás se guardan vacíos. */
    private const EXTRA = [
        'credit_card' => ['credit_limit', 'statement_day', 'payment_day'],
        'loan' => ['principal', 'rate_ea', 'term_months', 'start_date'],
        'investment' => ['rate_ea', 'maturity_date'],
    ];

    /**
     * El saldo es el inicial más todos los movimientos de la cuenta (las deudas son saldos negativos). En una inversión es lo aportado;
     * su valor es la última valorización más lo movido después de ella (ver `present`).
     */
    private const SELECT = 'SELECT a.*, a.opening_balance + COALESCE((SELECT SUM(t.amount) FROM fi_transactions t WHERE t.account_id = a.id), 0) AS balance,
        lv.date AS valued_on, lv.value AS valued_amount,
        (SELECT COALESCE(SUM(t.amount), 0) FROM fi_transactions t WHERE t.account_id = a.id AND t.date > lv.date) AS moved_after_valuation
        FROM fi_accounts a
        LEFT JOIN fi_valuations lv ON lv.account_id = a.id AND a.type = \'investment\'
            AND lv.date = (SELECT MAX(v.date) FROM fi_valuations v WHERE v.account_id = a.id)';

    public static function index(): array
    {
        return array_map([self::class, 'present'], Db::all(
            self::SELECT . ' WHERE a.user_id = ? ORDER BY a.is_archived, a.position, a.id',
            [Finance::userId()]
        ));
    }

    public static function show(array $p): array
    {
        return self::find((int) $p['id']);
    }

    public static function store(array $p, array $in): array
    {
        $uid = Finance::userId();
        $data = self::validate($in);
        $id = Db::transaction(function () use ($uid, $data) {
            Finance::lockUser();
            Db::run(
                'INSERT INTO fi_accounts (user_id, name, type, institution, opening_balance, opening_date, color, is_archived, credit_limit,
                    statement_day, payment_day, principal, rate_ea, term_months, start_date, maturity_date, position)
                 VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)',
                [$uid, ...array_values($data), Db::nextPosition('fi_accounts', 'user_id = ?', [$uid])]
            );
            return Db::insertId();
        });
        return self::find($id);
    }

    /** PUT parcial: los campos ausentes conservan su valor y un `null` explícito vacía los que admiten nulo. */
    public static function update(array $p, array $in): array
    {
        $id = (int) $p['id'];
        $current = Finance::owned('fi_accounts', $id, 'Cuenta no encontrada');
        $current['rate_ea'] = $current['rate_ea'] === null ? null : (float) $current['rate_ea'];
        $in += array_diff_key($current, array_flip(['id', 'user_id', 'position', 'created_at', 'updated_at']));
        $data = self::validate($in);
        $set = implode(', ', array_map(fn ($k) => "$k = ?", array_keys($data)));
        Db::run("UPDATE fi_accounts SET $set WHERE id = ? AND user_id = ?", [...array_values($data), $id, Finance::userId()]);
        return self::find($id);
    }

    /** Recibe `ids`: la lista completa de cuentas del usuario en el nuevo orden. */
    public static function reorder(array $p, array $in): array
    {
        $ids = $in['ids'] ?? null;
        if (!is_array($ids) || !array_is_list($ids) || array_filter($ids, fn ($id) => !is_int($id))) {
            throw new HttpError(422, "El campo 'ids' debe ser una lista de ids de cuenta");
        }
        $uid = Finance::userId();
        Db::transaction(function () use ($uid, $ids) {
            Finance::lockUser();
            $current = array_map('intval', array_column(Db::all('SELECT id FROM fi_accounts WHERE user_id = ? FOR UPDATE', [$uid]), 'id'));
            if (count(array_unique($ids)) !== count($ids) || count($ids) !== count($current) || array_diff($ids, $current)) {
                throw new HttpError(422, 'La lista de cuentas no coincide con las del usuario');
            }
            Db::renumber('fi_accounts', $ids);
        });
        return self::index();
    }

    /** Borra la cuenta y sus movimientos; la otra pata de cada transferencia también, para no dejar un movimiento huérfano. */
    public static function destroy(array $p): void
    {
        $id = (int) $p['id'];
        Finance::owned('fi_accounts', $id, 'Cuenta no encontrada');
        Db::transaction(function () use ($id) {
            Finance::lockUser();
            Db::run(
                'DELETE FROM fi_transactions WHERE id IN (SELECT peer FROM (SELECT transfer_peer_id AS peer FROM fi_transactions WHERE account_id = ? AND transfer_peer_id IS NOT NULL) x)',
                [$id]
            );
            Db::run('DELETE FROM fi_accounts WHERE id = ? AND user_id = ?', [$id, Finance::userId()]);
        });
    }

    /**
     * Estado de una tarjeta de crédito a `?today=` (por defecto, hoy en el servidor): cupo usado y disponible, último corte con lo
     * que se debía en esa fecha, pagos desde entonces, lo que falta por pagar y la fecha límite de pago.
     */
    public static function card(array $p): array
    {
        $a = self::find((int) $p['id']);
        if ($a['type'] !== 'credit_card') {
            throw new HttpError(422, 'La cuenta no es una tarjeta de crédito');
        }
        return self::cardState($a, Finance::today());
    }

    /** Estado de la tarjeta de crédito `$a` (una fila de `find` o `index`) a la fecha `$today`; ver `card`. */
    public static function cardState(array $a, DateTimeImmutable $today): array
    {
        $used = max(0, -$a['balance']);
        $card = ['used' => $used, 'available' => $a['credit_limit'] === null ? null : $a['credit_limit'] - $used,
            'statement_date' => null, 'next_statement_date' => null, 'statement_balance' => null, 'payments_since' => null,
            'due_amount' => null, 'payment_date' => null, 'days_to_payment' => null];
        if ($a['statement_day'] === null) {
            return $card;
        }
        $cut = self::dayIn($today, $a['statement_day']);
        if ($cut > $today) {
            $cut = self::dayIn($today->modify('first day of previous month'), $a['statement_day']);
        }
        // Lo movido después del corte se resta del saldo actual para obtener la deuda que había en el corte; los abonos posteriores la cubren.
        $after = Db::one(
            'SELECT COALESCE(SUM(amount), 0) AS moved, COALESCE(SUM(CASE WHEN amount > 0 THEN amount END), 0) AS paid
             FROM fi_transactions WHERE account_id = ? AND user_id = ? AND date > ?',
            [$a['id'], Finance::userId(), $cut->format('Y-m-d')]
        );
        $owed = max(0, -($a['balance'] - (int) $after['moved']));
        $paid = (int) $after['paid'];
        $card['statement_date'] = $cut->format('Y-m-d');
        $card['next_statement_date'] = self::dayIn($cut->modify('first day of next month'), $a['statement_day'])->format('Y-m-d');
        $card['statement_balance'] = $owed;
        $card['payments_since'] = $paid;
        $card['due_amount'] = max(0, $owed - $paid);
        if ($a['payment_day'] !== null) {
            $pay = self::dayIn($cut, $a['payment_day']);
            if ($pay <= $cut) {
                $pay = self::dayIn($cut->modify('first day of next month'), $a['payment_day']);
            }
            $card['payment_date'] = $pay->format('Y-m-d');
            $card['days_to_payment'] = (int) $today->diff($pay)->format('%r%a');
        }
        return $card;
    }

    /** El día `$day` del mes de `$month`, ajustado al último día si el mes es más corto. */
    private static function dayIn(DateTimeImmutable $month, int $day): DateTimeImmutable
    {
        return $month->setDate((int) $month->format('Y'), (int) $month->format('m'), min($day, (int) $month->format('t')));
    }

    public static function find(int $id): array
    {
        $row = Db::one(self::SELECT . ' WHERE a.id = ? AND a.user_id = ?', [$id, Finance::userId()]);
        if (!$row) {
            throw new HttpError(404, 'Cuenta no encontrada');
        }
        return self::present($row);
    }

    /** Columnas en el orden del INSERT (sin `user_id` ni `position`). */
    private static function validate(array $in): array
    {
        $type = Validate::enum($in, 'type', self::TYPES, 'checking');
        $allowed = self::EXTRA[$type] ?? [];
        $extra = fn (string $k) => in_array($k, $allowed, true);
        $rate = null;
        if ($extra('rate_ea') && ($in['rate_ea'] ?? null) !== null) {
            $rate = $in['rate_ea'];
            if ((!is_int($rate) && !is_float($rate)) || $rate < 0 || $rate > 1000) {
                throw new HttpError(422, "El campo 'rate_ea' debe ser una tasa entre 0 y 1000");
            }
        }
        $openingDate = Validate::date($in, 'opening_date');
        if ($openingDate === null) {
            throw new HttpError(422, "El campo 'opening_date' es obligatorio");
        }
        return [
            'name' => Validate::string($in, 'name', true, 120),
            'type' => $type,
            'institution' => Validate::string($in, 'institution', false, 120),
            'opening_balance' => Validate::money($in + ['opening_balance' => 0], 'opening_balance'),
            'opening_date' => $openingDate,
            'color' => Validate::color($in, 'color'),
            'is_archived' => empty($in['is_archived']) ? 0 : 1,
            'credit_limit' => $extra('credit_limit') ? Validate::moneyOrNull($in, 'credit_limit') : null,
            'statement_day' => $extra('statement_day') ? Validate::int($in, 'statement_day', 1, 31) : null,
            'payment_day' => $extra('payment_day') ? Validate::int($in, 'payment_day', 1, 31) : null,
            'principal' => $extra('principal') ? Validate::moneyOrNull($in, 'principal') : null,
            'rate_ea' => $rate,
            'term_months' => $extra('term_months') ? Validate::int($in, 'term_months', 1, 1200) : null,
            'start_date' => $extra('start_date') ? Validate::date($in, 'start_date') : null,
            'maturity_date' => $extra('maturity_date') ? Validate::date($in, 'maturity_date') : null,
        ];
    }

    private static function present(array $row): array
    {
        $row['balance'] = (int) $row['balance'];
        $row['is_archived'] = (int) $row['is_archived'];
        $row['rate_ea'] = $row['rate_ea'] === null ? null : (float) $row['rate_ea'];
        // `value` es lo que la cuenta vale hoy: el saldo, o en una inversión valorizada la última valorización más lo movido desde entonces.
        $valued = $row['valued_amount'] !== null;
        $row['value'] = $valued ? (int) $row['valued_amount'] + (int) $row['moved_after_valuation'] : $row['balance'];
        $row['gain'] = $valued ? $row['value'] - $row['balance'] : null;
        unset($row['valued_amount'], $row['moved_after_valuation']);
        return $row;
    }
}
