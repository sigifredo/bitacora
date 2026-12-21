<?php
declare(strict_types=1);

final class TransactionController
{
    private const TYPES = ['expense', 'income', 'transfer'];
    private const MAX_LIMIT = 500;

    private const SELECT = 'SELECT t.*, a.name AS account_name, c.name AS category_name, c.color AS category_color, p.name AS project_name,
        pa.id AS peer_account_id, pa.name AS peer_account_name
        FROM fi_transactions t
        JOIN fi_accounts a ON a.id = t.account_id
        LEFT JOIN fi_categories c ON c.id = t.category_id
        LEFT JOIN projects p ON p.id = t.project_id
        LEFT JOIN fi_transactions pt ON pt.id = t.transfer_peer_id
        LEFT JOIN fi_accounts pa ON pa.id = pt.account_id';

    /**
     * Filtros de la cadena de consulta: `account_id`, `category_id`, `project_id` (con `include_children=1`, también sus subproyectos), `type` (expense|income|transfer), `from`, `to`,
     * `q` (beneficiario o nota), `limit` y `offset`. Devuelve `items` (más recientes primero), `total` y, sin contar transferencias,
     * `income` y `expense` de todo el conjunto filtrado.
     */
    public static function index(): array
    {
        [$where, $params] = self::filters();
        $limit = min(self::MAX_LIMIT, max(1, (int) (Router::query('limit') ?? 200)));
        $offset = max(0, (int) (Router::query('offset') ?? 0));
        $items = Db::all(self::SELECT . " WHERE $where ORDER BY t.date DESC, t.id DESC LIMIT $limit OFFSET $offset", $params);
        $sums = Db::one(
            "SELECT COUNT(*) AS total,
                COALESCE(SUM(CASE WHEN t.transfer_peer_id IS NULL AND t.amount > 0 THEN t.amount END), 0) AS income,
                COALESCE(SUM(CASE WHEN t.transfer_peer_id IS NULL AND t.amount < 0 THEN t.amount END), 0) AS expense
             FROM fi_transactions t WHERE $where",
            $params
        );
        return [
            'items' => array_map([self::class, 'present'], $items),
            'total' => (int) $sums['total'],
            'income' => (int) $sums['income'],
            'expense' => (int) $sums['expense'],
        ];
    }

    public static function show(array $p): array
    {
        return self::find((int) $p['id']);
    }

    /** `type` (expense|income|transfer), `amount` positivo en centavos y, en una transferencia, `to_account_id`. */
    public static function store(array $p, array $in): array
    {
        return self::find(self::create(self::validate($in)));
    }

    /**
     * Inserta un movimiento ya validado (`type`, `amount` positivo, `account_id`, `to_account_id`, `date`, etc.; opcional `recurring_id`).
     * Devuelve el id del movimiento (en una transferencia, el de la pata de salida).
     */
    public static function create(array $data): int
    {
        return Db::transaction(fn () => $data['type'] === 'transfer' ? self::insertTransfer($data) : self::insertSingle($data));
    }

    /** PUT parcial: los campos ausentes conservan su valor. El tipo puede pasar de gasto a ingreso, pero no entrar ni salir de «transferencia». */
    public static function update(array $p, array $in): array
    {
        $id = (int) $p['id'];
        $uid = Finance::userId();
        // Las filas se bloquean antes de cualquier otra lectura de la transacción (MariaDB 11 rechaza bloquear una fila que cambió
        // después de la instantánea) y en orden de id, para que dos ediciones cruzadas de una transferencia no se interbloqueen.
        $peerId = Finance::owned('fi_transactions', $id, 'Movimiento no encontrado')['transfer_peer_id'];
        $lockIds = array_unique(array_filter([$id, $peerId === null ? null : (int) $peerId]));
        sort($lockIds);
        Db::transaction(function () use ($id, $uid, $in, $peerId, $lockIds) {
            $rows = [];
            foreach ($lockIds as $lockId) {
                $rows[$lockId] = Db::one('SELECT * FROM fi_transactions WHERE id = ? AND user_id = ? FOR UPDATE', [$lockId, $uid]);
            }
            $row = $rows[$id] ?? null;
            $peer = $peerId === null ? null : ($rows[(int) $peerId] ?? null);
            if (!$row || ($peerId !== null && !$peer)) {
                throw new HttpError(404, 'Movimiento no encontrado');
            }
            $current = self::asInput($row, $peer);
            if (isset($in['type']) && ($in['type'] === 'transfer') !== ($current['type'] === 'transfer')) {
                throw new HttpError(422, 'Una transferencia no se convierte en gasto o ingreso (ni al revés): elimínala y créala de nuevo');
            }
            $data = self::validate($in + $current);
            if ($data['type'] === 'transfer') {
                $out = (int) $row['amount'] < 0 ? $row : $peer;
                $in2 = (int) $row['amount'] < 0 ? $peer : $row;
                self::updateLeg((int) $out['id'], $data['account_id'], -$data['amount'], $data);
                self::updateLeg((int) $in2['id'], $data['to_account_id'], $data['amount'], $data);
            } else {
                self::updateLeg($id, $data['account_id'], $data['type'] === 'expense' ? -$data['amount'] : $data['amount'], $data);
            }
        });
        return self::find($id);
    }

    /** Eliminar una transferencia elimina sus dos patas. */
    public static function destroy(array $p): void
    {
        $id = (int) $p['id'];
        $row = Finance::owned('fi_transactions', $id, 'Movimiento no encontrado');
        Db::run(
            'DELETE FROM fi_transactions WHERE user_id = ? AND id IN (?, ?)',
            [Finance::userId(), $id, $row['transfer_peer_id'] ?? $id]
        );
    }

    public static function find(int $id): array
    {
        $row = Db::one(self::SELECT . ' WHERE t.id = ? AND t.user_id = ?', [$id, Finance::userId()]);
        if (!$row) {
            throw new HttpError(404, 'Movimiento no encontrado');
        }
        return self::present($row);
    }

    /** @return array{0: string, 1: array} condición SQL (con alias `t`) y parámetros */
    private static function filters(): array
    {
        $where = ['t.user_id = ?'];
        $params = [Finance::userId()];
        foreach (['account_id' => 't.account_id', 'category_id' => 't.category_id'] as $key => $column) {
            $v = Router::query($key);
            if ($v !== null && $v !== '') {
                if (!ctype_digit($v)) {
                    throw new HttpError(422, "El parámetro '$key' es inválido");
                }
                $where[] = "$column = ?";
                $params[] = (int) $v;
            }
        }
        $project = Router::query('project_id');
        if ($project !== null && $project !== '') {
            if (!ctype_digit($project)) {
                throw new HttpError(422, "El parámetro 'project_id' es inválido");
            }
            // Con `include_children=1` entran también los subproyectos; sigue siendo solo lo registrado por el usuario.
            $ids = Router::query('include_children') ? ProjectController::subtreeIds((int) $project) : [(int) $project];
            $where[] = 't.project_id IN (' . implode(',', array_fill(0, count($ids), '?')) . ')';
            array_push($params, ...$ids);
        }
        foreach (['from' => '>=', 'to' => '<='] as $key => $op) {
            $date = Validate::date([$key => Router::query($key)], $key);
            if ($date !== null) {
                $where[] = "t.date $op ?";
                $params[] = $date;
            }
        }
        $type = Router::query('type');
        if ($type !== null && $type !== '') {
            $where[] = match ($type) {
                'expense' => 't.transfer_peer_id IS NULL AND t.amount < 0',
                'income' => 't.transfer_peer_id IS NULL AND t.amount > 0',
                'transfer' => 't.transfer_peer_id IS NOT NULL',
                default => throw new HttpError(422, "El parámetro 'type' es inválido"),
            };
        }
        $q = Router::query('q');
        if ($q !== null && trim($q) !== '') {
            $like = '%' . addcslashes(trim($q), '\\%_') . '%';
            $where[] = '(t.payee LIKE ? OR t.note LIKE ?)';
            array_push($params, $like, $like);
        }
        return [implode(' AND ', $where), $params];
    }

    /** Valores de una fila existente en la forma de la entrada (tipo y monto positivo), para completar un PUT parcial. */
    private static function asInput(array $row, ?array $peer): array
    {
        $isTransfer = $peer !== null;
        $out = $isTransfer && (int) $row['amount'] > 0 ? $peer : $row;
        $in = $isTransfer && (int) $row['amount'] > 0 ? $row : ($peer ?? $row);
        return [
            'type' => $isTransfer ? 'transfer' : ((int) $row['amount'] < 0 ? 'expense' : 'income'),
            'account_id' => (int) $out['account_id'],
            'to_account_id' => $isTransfer ? (int) $in['account_id'] : null,
            'date' => $row['date'],
            'amount' => abs((int) $row['amount']),
            'category_id' => $row['category_id'] === null ? null : (int) $row['category_id'],
            'payee' => $row['payee'],
            'note' => $row['note'],
            'project_id' => $row['project_id'] === null ? null : (int) $row['project_id'],
            'goal_id' => $row['goal_id'] === null ? null : (int) $row['goal_id'],
        ];
    }

    private static function validate(array $in): array
    {
        $type = Validate::enum($in, 'type', self::TYPES, '');
        $amount = Validate::money($in, 'amount', false);
        if ($amount === 0) {
            throw new HttpError(422, "El campo 'amount' debe ser mayor que cero");
        }
        $date = Validate::date($in, 'date');
        if ($date === null) {
            throw new HttpError(422, "El campo 'date' es obligatorio");
        }
        $accountId = Finance::ownedId($in, 'account_id', 'fi_accounts', 'Cuenta no encontrada');
        if ($accountId === null) {
            throw new HttpError(422, "El campo 'account_id' es obligatorio");
        }
        $projectId = Finance::projectId($in);
        $data = [
            'type' => $type, 'account_id' => $accountId, 'to_account_id' => null, 'date' => $date, 'amount' => $amount,
            'category_id' => null, 'payee' => null, 'note' => Validate::string($in, 'note', false, 500),
            'project_id' => $projectId, 'goal_id' => null,
        ];
        if ($type === 'transfer') {
            $to = Finance::ownedId($in, 'to_account_id', 'fi_accounts', 'Cuenta de destino no encontrada');
            if ($to === null || $to === $accountId) {
                throw new HttpError(422, "El campo 'to_account_id' debe ser otra cuenta del usuario");
            }
            $data['to_account_id'] = $to;
            return $data;
        }
        $data['category_id'] = Finance::ownedId($in, 'category_id', 'fi_categories', 'Categoría no encontrada');
        $data['payee'] = Validate::string($in, 'payee', false, 160);
        $data['goal_id'] = Finance::ownedId($in, 'goal_id', 'fi_goals', 'Meta no encontrada');
        return $data;
    }

    private static function insertSingle(array $d): int
    {
        Db::run(
            'INSERT INTO fi_transactions (user_id, account_id, date, amount, category_id, payee, note, project_id, goal_id, recurring_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)',
            [Finance::userId(), $d['account_id'], $d['date'], $d['type'] === 'expense' ? -$d['amount'] : $d['amount'], $d['category_id'], $d['payee'], $d['note'], $d['project_id'], $d['goal_id'], $d['recurring_id'] ?? null]
        );
        return Db::insertId();
    }

    /** Devuelve el id de la pata de salida. */
    private static function insertTransfer(array $d): int
    {
        $sql = 'INSERT INTO fi_transactions (user_id, account_id, date, amount, note, project_id, recurring_id) VALUES (?, ?, ?, ?, ?, ?, ?)';
        $uid = Finance::userId();
        $recurring = $d['recurring_id'] ?? null;
        Db::run($sql, [$uid, $d['account_id'], $d['date'], -$d['amount'], $d['note'], $d['project_id'], $recurring]);
        $out = Db::insertId();
        Db::run($sql, [$uid, $d['to_account_id'], $d['date'], $d['amount'], $d['note'], $d['project_id'], $recurring]);
        $in = Db::insertId();
        Db::run('UPDATE fi_transactions SET transfer_peer_id = ? WHERE id = ?', [$in, $out]);
        Db::run('UPDATE fi_transactions SET transfer_peer_id = ? WHERE id = ?', [$out, $in]);
        return $out;
    }

    private static function updateLeg(int $id, int $accountId, int $signedAmount, array $d): void
    {
        Db::run(
            'UPDATE fi_transactions SET account_id = ?, date = ?, amount = ?, category_id = ?, payee = ?, note = ?, project_id = ?, goal_id = ?
             WHERE id = ? AND user_id = ?',
            [$accountId, $d['date'], $signedAmount, $d['category_id'], $d['payee'], $d['note'], $d['project_id'], $d['goal_id'], $id, Finance::userId()]
        );
    }

    private static function present(array $row): array
    {
        $row['amount'] = (int) $row['amount'];
        $row['type'] = $row['transfer_peer_id'] !== null ? 'transfer' : ($row['amount'] < 0 ? 'expense' : 'income');
        return $row;
    }
}
