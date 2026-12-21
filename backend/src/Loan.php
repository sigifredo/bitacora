<?php
declare(strict_types=1);

/** Amortización de un préstamo de cuota fija (sistema francés) con tasa efectiva anual; importes en centavos. */
final class Loan
{
    /**
     * Tabla de cuotas: `n`, `date` (vencimiento), `payment`, `interest`, `capital` y `balance` (deuda tras la cuota). La primera cuota
     * vence un mes después de `$start`, el mismo día (el último del mes si no existe); la última ajusta el capital para saldar la deuda exacta.
     *
     * @return list<array{n: int, date: string, payment: int, interest: int, capital: int, balance: int}>
     */
    public static function schedule(int $principal, float $rateEa, int $months, string $start): array
    {
        $monthly = $rateEa > 0 ? (1 + $rateEa / 100) ** (1 / 12) - 1 : 0.0;
        $fixed = $monthly > 0 ? $principal * $monthly / (1 - (1 + $monthly) ** -$months) : $principal / $months;
        $fixed = (int) round($fixed);
        $first = new DateTimeImmutable($start);
        $balance = $principal;
        $rows = [];
        for ($n = 1; $n <= $months; $n++) {
            $interest = (int) round($balance * $monthly);
            $capital = $n === $months ? $balance : min($balance, max(0, $fixed - $interest));
            $balance -= $capital;
            $rows[] = ['n' => $n, 'date' => self::dueDate($first, $n), 'payment' => $capital + $interest, 'interest' => $interest, 'capital' => $capital, 'balance' => $balance];
        }
        return $rows;
    }

    /** El mismo día del mes `$n` meses después de `$first`, ajustado al último día si el mes es más corto. */
    private static function dueDate(DateTimeImmutable $first, int $n): string
    {
        $month = $first->modify('first day of this month')->modify("+$n months");
        return $month->setDate((int) $month->format('Y'), (int) $month->format('m'), min((int) $first->format('d'), (int) $month->format('t')))->format('Y-m-d');
    }
}
