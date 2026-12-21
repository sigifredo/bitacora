<?php
declare(strict_types=1);

final class LoanController
{
    /**
     * Tabla de amortización de un préstamo y cuánto se ha pagado. Las cuotas pagadas se deducen de la deuda: el capital amortizado
     * (monto desembolsado menos deuda actual) cubre las primeras cuotas de la tabla original; un abono extra adelanta las siguientes.
     */
    public static function schedule(array $p): array
    {
        return self::state(self::loan((int) $p['id']));
    }

    /**
     * Paga la siguiente cuota: una transferencia por el capital desde `from_account_id` hacia el préstamo y un gasto por los intereses
     * (categoría «Intereses»). `capital` e `interest` son opcionales y se toman de la tabla; `date` y `note` también.
     */
    public static function pay(array $p, array $in): array
    {
        $loan = self::loan((int) $p['id']);
        $from = Finance::ownedId($in, 'from_account_id', 'fi_accounts', 'Cuenta de origen no encontrada');
        if ($from === null || $from === $loan['id']) {
            throw new HttpError(422, "El campo 'from_account_id' debe ser otra cuenta del usuario");
        }
        $date = Validate::date($in, 'date') ?? date('Y-m-d');
        $note = Validate::string($in, 'note', false, 500);
        $capital = array_key_exists('capital', $in) ? Validate::money($in, 'capital', false) : null;
        $interest = array_key_exists('interest', $in) ? Validate::money($in, 'interest', false) : null;
        Finance::ensureCategories();
        $category = Db::one(
            "SELECT id FROM fi_categories WHERE user_id = ? AND kind = 'expense' AND parent_id IS NULL AND name = 'Intereses' ORDER BY id LIMIT 1",
            [Finance::userId()]
        );
        Db::transaction(function () use ($loan, $from, $date, $note, $capital, $interest, $category) {
            // El bloqueo va primero: dos pagos simultáneos no pueden calcular la misma cuota.
            Finance::lockUser();
            $state = self::state(self::loan($loan['id']));
            $next = $state['next'] ?? throw new HttpError(422, 'El préstamo ya está pagado');
            $capital ??= $next['capital'];
            $interest ??= $next['interest'];
            if ($capital > $state['debt']) {
                throw new HttpError(422, 'El abono a capital supera la deuda');
            }
            if ($capital + $interest === 0) {
                throw new HttpError(422, 'La cuota debe tener algún importe');
            }
            $note ??= "Cuota {$next['n']} de " . count($state['rows']);
            $base = ['date' => $date, 'note' => $note, 'project_id' => null, 'goal_id' => null, 'category_id' => null, 'payee' => null];
            if ($capital > 0) {
                TransactionController::create(['type' => 'transfer', 'account_id' => $from, 'to_account_id' => $loan['id'], 'amount' => $capital] + $base);
            }
            if ($interest > 0) {
                TransactionController::create(['type' => 'expense', 'account_id' => $from, 'to_account_id' => null, 'amount' => $interest,
                    'category_id' => $category['id'] ?? null, 'payee' => $loan['name']] + array_diff_key($base, ['category_id' => 1, 'payee' => 1]));
            }
        });
        return self::state(self::loan($loan['id']));
    }

    private static function loan(int $id): array
    {
        $a = AccountController::find($id);
        if ($a['type'] !== 'loan') {
            throw new HttpError(422, 'La cuenta no es un préstamo');
        }
        return $a;
    }

    /** Estado del préstamo `$a` (una fila de `find` o `index`): tabla de cuotas, deuda, cuotas pagadas y la próxima (`next`, null si ya está saldado). */
    public static function state(array $a): array
    {
        if (!$a['principal'] || !$a['term_months'] || !$a['start_date']) {
            throw new HttpError(422, 'Indica el monto desembolsado, el plazo y la fecha de inicio del préstamo («Editar cuenta»)');
        }
        $rows = Loan::schedule($a['principal'], $a['rate_ea'] ?? 0.0, $a['term_months'], $a['start_date']);
        $debt = max(0, -$a['balance']);
        $amortized = max(0, $a['principal'] - $debt);
        $cumulative = 0;
        $next = null;
        $paidCount = 0;
        foreach ($rows as &$row) {
            $cumulative += $row['capital'];
            $row['paid'] = $debt === 0 || $cumulative <= $amortized + max(100, intdiv($row['capital'], 100));
            if ($row['paid']) {
                $paidCount++;
            } elseif ($next === null) {
                $next = $row;
            }
        }
        unset($row);
        return [
            'payment' => $rows[0]['payment'], 'debt' => $debt, 'paid_count' => $paidCount, 'next' => $next, 'rows' => $rows,
            'total_interest' => array_sum(array_column($rows, 'interest')),
        ];
    }
}
