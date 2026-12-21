<?php
declare(strict_types=1);

/** Lo que el tablero y «Tareas pendientes» piden de las cuentas, en una sola petición en vez de una por préstamo y por tarjeta. */
final class UpcomingController
{
    /**
     * `loans`: la próxima cuota de cada préstamo con cuota pendiente (`account_id`, `next` y `total` de cuotas); `cards`: el estado de cada
     * tarjeta de crédito (`account_id` más los campos de `AccountController::card`). Solo cuentas no archivadas; `?today=` fija la fecha.
     */
    public static function index(): array
    {
        $today = Finance::today();
        $loans = [];
        $cards = [];
        foreach (AccountController::index() as $a) {
            if ($a['is_archived']) {
                continue;
            }
            if ($a['type'] === 'loan') {
                try {
                    $state = LoanController::state($a);
                } catch (HttpError) {
                    continue; // sin monto, plazo o fecha de inicio no hay tabla de cuotas: se omite
                }
                if ($state['next'] !== null) {
                    $loans[] = ['account_id' => $a['id'], 'next' => $state['next'], 'total' => count($state['rows'])];
                }
            } elseif ($a['type'] === 'credit_card') {
                $cards[] = ['account_id' => $a['id']] + AccountController::cardState($a, $today);
            }
        }
        return ['loans' => $loans, 'cards' => $cards];
    }
}
