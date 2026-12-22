<?php
declare(strict_types=1);

final class RecurringController
{
    private const FREQUENCIES = ['weekly', 'biweekly', 'monthly', 'yearly'];
    private const TYPES = ['expense', 'income', 'transfer'];

    private const SELECT = 'SELECT r.*, a.name AS account_name, ta.name AS to_account_name, c.name AS category_name, c.color AS category_color
        FROM fi_recurring r JOIN fi_accounts a ON a.id = r.account_id
        LEFT JOIN fi_accounts ta ON ta.id = r.to_account_id
        LEFT JOIN fi_categories c ON c.id = r.category_id';

    public static function index(): array
    {
        return array_map([self::class, 'present'], Db::all(self::SELECT . ' WHERE r.user_id = ? ORDER BY r.next_date, r.id', [Finance::userId()]));
    }

    /** `type` (expense|income|transfer), `amount` positivo, `frequency`, `next_date` y, en una transferencia, `to_account_id`. */
    public static function store(array $p, array $in): array
    {
        $d = self::validate($in);
        Db::run(
            'INSERT INTO fi_recurring (user_id, account_id, to_account_id, category_id, payee, amount, frequency, next_date, anchor_day, end_date) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)',
            [Finance::userId(), $d['account_id'], $d['to_account_id'], $d['category_id'], $d['payee'], self::signed($d), $d['frequency'], $d['next_date'], (int) substr($d['next_date'], 8, 2), $d['end_date']]
        );
        return self::find(Db::insertId());
    }

    /** PUT parcial. Cambiar `next_date` fija también el día de referencia de los meses (para no arrastrar un 31 a 28). */
    public static function update(array $p, array $in): array
    {
        $id = (int) $p['id'];
        $row = Finance::owned('fi_recurring', $id, 'Recurrencia no encontrada');
        // El rango de fechas solo se revisa si la petición toca alguna: editar el nombre de una recurrencia terminada es válido.
        $d = self::validate($in + self::asInput($row), array_key_exists('next_date', $in) || array_key_exists('end_date', $in));
        $anchor = array_key_exists('next_date', $in) ? (int) substr($d['next_date'], 8, 2) : (int) $row['anchor_day'];
        Db::run(
            'UPDATE fi_recurring SET account_id = ?, to_account_id = ?, category_id = ?, payee = ?, amount = ?, frequency = ?, next_date = ?, anchor_day = ?, end_date = ? WHERE id = ? AND user_id = ?',
            [$d['account_id'], $d['to_account_id'], $d['category_id'], $d['payee'], self::signed($d), $d['frequency'], $d['next_date'], $anchor, $d['end_date'], $id, Finance::userId()]
        );
        return self::find($id);
    }

    public static function destroy(array $p): void
    {
        $id = (int) $p['id'];
        Finance::owned('fi_recurring', $id, 'Recurrencia no encontrada');
        Db::run('DELETE FROM fi_recurring WHERE id = ? AND user_id = ?', [$id, Finance::userId()]);
    }

    /**
     * Registra el movimiento de la recurrencia y la adelanta a su siguiente fecha. Cuerpo opcional: `date` (por defecto, la fecha
     * prevista) y `amount` (por defecto, el de la plantilla) para ajustar esta vez, por ejemplo una factura de servicios distinta.
     */
    public static function confirm(array $p, array $in): array
    {
        $id = (int) $p['id'];
        $txId = Db::transaction(function () use ($id, $in) {
            $row = self::lock($id);
            $d = self::asInput($row);
            $d['date'] = Validate::date($in, 'date') ?? $row['next_date'];
            if (array_key_exists('amount', $in)) {
                $d['amount'] = Validate::money($in, 'amount', false);
                if ($d['amount'] === 0) {
                    throw new HttpError(422, "El campo 'amount' debe ser mayor que cero");
                }
            }
            $d += ['project_id' => null, 'goal_id' => null, 'note' => null, 'recurring_id' => $id];
            $txId = TransactionController::create($d);
            Db::run('UPDATE fi_recurring SET next_date = ? WHERE id = ?', [self::advance($row), $id]);
            return $txId;
        });
        return ['transaction' => TransactionController::find($txId), 'recurring' => self::find($id)];
    }

    /** Salta la ocurrencia sin registrar nada. */
    public static function skip(array $p): array
    {
        $id = (int) $p['id'];
        Db::transaction(function () use ($id) {
            $row = self::lock($id);
            Db::run('UPDATE fi_recurring SET next_date = ? WHERE id = ?', [self::advance($row), $id]);
        });
        return self::find($id);
    }

    public static function find(int $id): array
    {
        $row = Db::one(self::SELECT . ' WHERE r.id = ? AND r.user_id = ?', [$id, Finance::userId()]);
        if (!$row) {
            throw new HttpError(404, 'Recurrencia no encontrada');
        }
        return self::present($row);
    }

    /** Siguiente fecha tras la prevista: semanal y quincenal suman días; mensual y anual conservan el día de referencia (ajustado al fin de mes). */
    public static function advance(array $row): string
    {
        $date = new DateTimeImmutable($row['next_date']);
        return match ($row['frequency']) {
            'weekly' => $date->modify('+7 days')->format('Y-m-d'),
            'biweekly' => $date->modify('+14 days')->format('Y-m-d'),
            default => self::clampDay($date->modify('first day of ' . ($row['frequency'] === 'monthly' ? 'next month' : 'next year')), (int) $row['anchor_day']),
        };
    }

    private static function clampDay(DateTimeImmutable $firstOfMonth, int $day): string
    {
        return $firstOfMonth->setDate((int) $firstOfMonth->format('Y'), (int) $firstOfMonth->format('m'), min($day, (int) $firstOfMonth->format('t')))->format('Y-m-d');
    }

    /** Fila bloqueada de una recurrencia vigente. */
    private static function lock(int $id): array
    {
        // Primera lectura de la transacción: MariaDB 11 rechaza bloquear una fila que cambió después de la instantánea.
        $row = Db::one('SELECT * FROM fi_recurring WHERE id = ? AND user_id = ? FOR UPDATE', [$id, Finance::userId()]);
        if (!$row) {
            throw new HttpError(404, 'Recurrencia no encontrada');
        }
        if ($row['end_date'] !== null && $row['next_date'] > $row['end_date']) {
            throw new HttpError(422, 'La recurrencia ya terminó');
        }
        return $row;
    }

    /** Fila existente en la forma de la entrada (tipo y monto positivo), para completar un PUT parcial. */
    private static function asInput(array $row): array
    {
        return [
            'type' => $row['to_account_id'] !== null ? 'transfer' : ((int) $row['amount'] < 0 ? 'expense' : 'income'),
            'account_id' => (int) $row['account_id'],
            'to_account_id' => $row['to_account_id'] === null ? null : (int) $row['to_account_id'],
            'category_id' => $row['category_id'] === null ? null : (int) $row['category_id'],
            'payee' => $row['payee'],
            'amount' => abs((int) $row['amount']),
            'frequency' => $row['frequency'],
            'next_date' => $row['next_date'],
            'end_date' => $row['end_date'],
        ];
    }

    private static function validate(array $in, bool $checkRange = true): array
    {
        $type = Validate::enum($in, 'type', self::TYPES, '');
        $amount = Validate::money($in, 'amount', false);
        if ($amount === 0) {
            throw new HttpError(422, "El campo 'amount' debe ser mayor que cero");
        }
        $next = Validate::date($in, 'next_date');
        if ($next === null) {
            throw new HttpError(422, "El campo 'next_date' es obligatorio");
        }
        $accountId = Finance::ownedId($in, 'account_id', 'fi_accounts', 'Cuenta no encontrada');
        if ($accountId === null) {
            throw new HttpError(422, "El campo 'account_id' es obligatorio");
        }
        $d = [
            'type' => $type, 'account_id' => $accountId, 'to_account_id' => null, 'category_id' => null, 'payee' => null, 'amount' => $amount,
            'frequency' => Validate::enum($in, 'frequency', self::FREQUENCIES, 'monthly'), 'next_date' => $next, 'end_date' => Validate::date($in, 'end_date'),
        ];
        if ($checkRange && $d['end_date'] !== null && $d['end_date'] < $next) {
            throw new HttpError(422, "El campo 'end_date' no puede ser anterior a 'next_date'");
        }
        if ($type === 'transfer') {
            $to = Finance::ownedId($in, 'to_account_id', 'fi_accounts', 'Cuenta de destino no encontrada');
            if ($to === null || $to === $accountId) {
                throw new HttpError(422, "El campo 'to_account_id' debe ser otra cuenta del usuario");
            }
            $d['to_account_id'] = $to;
            return $d;
        }
        $d['category_id'] = Finance::ownedId($in, 'category_id', 'fi_categories', 'Categoría no encontrada');
        $d['payee'] = Validate::string($in, 'payee', false, 160);
        return $d;
    }

    /** Importe guardado: con signo en gastos e ingresos; positivo en transferencias (el destino ya indica el sentido). */
    private static function signed(array $d): int
    {
        return $d['type'] === 'transfer' ? $d['amount'] : Finance::signed($d['type'], $d['amount']);
    }

    private static function present(array $row): array
    {
        $isTransfer = $row['to_account_id'] !== null;
        $row['type'] = $isTransfer ? 'transfer' : ((int) $row['amount'] < 0 ? 'expense' : 'income');
        $row['amount'] = abs((int) $row['amount']);
        $row['finished'] = $row['end_date'] !== null && $row['next_date'] > $row['end_date'];
        return $row;
    }
}
