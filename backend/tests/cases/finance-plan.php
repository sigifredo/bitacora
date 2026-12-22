<?php
declare(strict_types=1);

/** Primera categoría de gasto del usuario (se siembran al primer acceso). */
function fiExpenseCategory(Client $c, int $index = 0): array
{
    return array_values(array_filter($c->get('/api/finance/categories')['body'], fn ($x) => $x['kind'] === 'expense' && $x['parent_id'] === null))[$index];
}

function fiBudgetItem(array $view, int $categoryId): array
{
    return array_values(array_filter($view['items'], fn ($i) => $i['category_id'] === $categoryId))[0];
}

return [
    'presupuesto: límite por categoría y mes, con lo gastado y lo disponible' => function () {
        $c = Suite::member();
        $a = Suite::account($c);
        $cat = fiExpenseCategory($c);
        Suite::transaction($c, $a['id'], ['amount' => 30000, 'category_id' => $cat['id'], 'date' => '2026-03-10']);
        Suite::transaction($c, $a['id'], ['amount' => 5000, 'category_id' => $cat['id'], 'date' => '2026-04-02']);
        $r = $c->put('/api/finance/budgets', ['category_id' => $cat['id'], 'month' => '2026-03', 'amount' => 100000]);
        Suite::status(200, $r);
        $item = fiBudgetItem($r['body'], $cat['id']);
        Suite::same([100000, 30000, 0, 70000], [$item['budget'], $item['spent'], $item['carry'], $item['available']], 'marzo');
        $april = fiBudgetItem($c->get('/api/finance/budgets?month=2026-04')['body'], $cat['id']);
        Suite::same([null, 5000, null], [$april['budget'], $april['spent'], $april['available']], 'abril sin límite');
        Suite::same(100000, $r['body']['totals']['budget'], 'total presupuestado');
        Suite::same(30000, $r['body']['totals']['expense'], 'gasto del mes');
        $r = $c->put('/api/finance/budgets', ['category_id' => $cat['id'], 'month' => '2026-03', 'amount' => null]);
        Suite::same(null, fiBudgetItem($r['body'], $cat['id'])['budget'], 'límite quitado');
    },
    'presupuesto: los reembolsos restan, las transferencias no cuentan' => function () {
        $c = Suite::member();
        $a = Suite::account($c);
        $b = Suite::account($c);
        $cat = fiExpenseCategory($c);
        Suite::transaction($c, $a['id'], ['amount' => 50000, 'category_id' => $cat['id']]);
        Suite::transaction($c, $a['id'], ['type' => 'income', 'amount' => 10000, 'category_id' => $cat['id']]);
        $c->post('/api/finance/transactions', ['type' => 'transfer', 'account_id' => $a['id'], 'to_account_id' => $b['id'], 'date' => '2026-03-10', 'amount' => 999]);
        $view = $c->get('/api/finance/budgets?month=2026-03')['body'];
        Suite::same(40000, fiBudgetItem($view, $cat['id'])['spent'], 'gasto neto de reembolso');
        Suite::same([50000, 10000], [$view['totals']['expense'], $view['totals']['income']], 'totales brutos del mes, sin transferencias');
    },
    'presupuesto: la categoría con arrastre acumula el sobrante y el exceso' => function () {
        $c = Suite::member();
        $a = Suite::account($c);
        [$keep, $plain] = [fiExpenseCategory($c, 0), fiExpenseCategory($c, 1)];
        Suite::status(200, $c->put("/api/finance/categories/{$keep['id']}", ['rollover' => true]));
        foreach ([$keep, $plain] as $cat) {
            foreach (['2026-01', '2026-02'] as $m) {
                $c->put('/api/finance/budgets', ['category_id' => $cat['id'], 'month' => $m, 'amount' => 100000]);
            }
            Suite::transaction($c, $a['id'], ['amount' => 40000, 'category_id' => $cat['id'], 'date' => '2026-01-15']);
        }
        $view = $c->get('/api/finance/budgets?month=2026-02')['body'];
        $with = fiBudgetItem($view, $keep['id']);
        Suite::same([60000, 160000], [$with['carry'], $with['available']], 'con arrastre: sobran 60.000 de enero');
        $without = fiBudgetItem($view, $plain['id']);
        Suite::same([0, 100000], [$without['carry'], $without['available']], 'sin arrastre');
        // Un gasto mayor que el límite arrastra un exceso negativo.
        Suite::transaction($c, $a['id'], ['amount' => 130000, 'category_id' => $keep['id'], 'date' => '2026-02-20']);
        $c->put('/api/finance/budgets', ['category_id' => $keep['id'], 'month' => '2026-03', 'amount' => 100000]);
        $march = fiBudgetItem($c->get('/api/finance/budgets?month=2026-03')['body'], $keep['id']);
        Suite::same([30000, 130000], [$march['carry'], $march['available']], 'marzo arrastra 60.000 + 100.000 - 130.000');
    },
    'presupuesto: copiar el mes anterior no pisa lo que ya existe' => function () {
        $c = Suite::member();
        [$x, $y] = [fiExpenseCategory($c, 0), fiExpenseCategory($c, 1)];
        $c->put('/api/finance/budgets', ['category_id' => $x['id'], 'month' => '2026-05', 'amount' => 1000]);
        $c->put('/api/finance/budgets', ['category_id' => $y['id'], 'month' => '2026-05', 'amount' => 2000]);
        $c->put('/api/finance/budgets', ['category_id' => $x['id'], 'month' => '2026-06', 'amount' => 7777]);
        $r = $c->post('/api/finance/budgets/copy', ['from' => '2026-05', 'to' => '2026-06']);
        Suite::status(200, $r);
        Suite::same([7777, 2000], [fiBudgetItem($r['body'], $x['id'])['budget'], fiBudgetItem($r['body'], $y['id'])['budget']], 'junio');
        Suite::status(422, $c->post('/api/finance/budgets/copy', ['from' => '2026-05', 'to' => '2026-05']), 'mismo mes');
    },
    'presupuesto: validaciones y privacidad' => function () {
        $c = Suite::member();
        $other = Suite::member();
        $cat = fiExpenseCategory($c);
        $income = array_values(array_filter($c->get('/api/finance/categories')['body'], fn ($x) => $x['kind'] === 'income'))[0];
        Suite::status(404, $other->put('/api/finance/budgets', ['category_id' => $cat['id'], 'month' => '2026-03', 'amount' => 1]), 'categoría ajena');
        Suite::status(422, $c->put('/api/finance/budgets', ['category_id' => $income['id'], 'month' => '2026-03', 'amount' => 1]), 'categoría de ingreso');
        Suite::status(422, $c->put('/api/finance/budgets', ['category_id' => $cat['id'], 'month' => '2026-13', 'amount' => 1]), 'mes inválido');
        Suite::status(422, $c->put('/api/finance/budgets', ['category_id' => $cat['id'], 'month' => '2026-03', 'amount' => -5]), 'negativo');
        Suite::status(422, $c->put('/api/finance/budgets', ['category_id' => $cat['id'], 'month' => '2026-03', 'amount' => 1.5]), 'decimal');
        Suite::status(422, $c->get('/api/finance/budgets?month=marzo'), 'mes con texto');
        $c->put('/api/finance/budgets', ['category_id' => $cat['id'], 'month' => '2026-03', 'amount' => 5]);
        Suite::same([], array_filter($other->get('/api/finance/budgets?month=2026-03')['body']['items'], fn ($i) => $i['budget'] !== null), 'el otro usuario no ve límites ajenos');
    },
    'recurrentes: confirmar registra el movimiento y adelanta la fecha conservando el día' => function () {
        $c = Suite::member();
        $a = Suite::account($c);
        $r = $c->post('/api/finance/recurring', ['type' => 'expense', 'account_id' => $a['id'], 'amount' => 50000, 'payee' => 'Arriendo', 'frequency' => 'monthly', 'next_date' => '2026-01-31']);
        Suite::status(200, $r);
        $id = $r['body']['id'];
        Suite::same(['expense', 50000, false], [$r['body']['type'], $r['body']['amount'], $r['body']['finished']], 'forma de la respuesta');
        $first = $c->post("/api/finance/recurring/$id/confirm", []);
        Suite::status(200, $first);
        Suite::same([-50000, $id, '2026-01-31', 'Arriendo'], [$first['body']['transaction']['amount'], $first['body']['transaction']['recurring_id'], $first['body']['transaction']['date'], $first['body']['transaction']['payee']], 'movimiento');
        Suite::same('2026-02-28', $first['body']['recurring']['next_date'], 'febrero se ajusta al fin de mes');
        $second = $c->post("/api/finance/recurring/$id/confirm", ['amount' => 61000, 'date' => '2026-03-02']);
        Suite::same([-61000, '2026-03-02'], [$second['body']['transaction']['amount'], $second['body']['transaction']['date']], 'importe y fecha ajustados');
        Suite::same('2026-03-31', $second['body']['recurring']['next_date'], 'marzo vuelve al 31');
        Suite::same(-111000, -Suite::balance($c, $a['id']) * -1, 'saldo');
    },
    'recurrentes: omitir adelanta sin registrar y cada frecuencia suma lo suyo' => function () {
        $c = Suite::member();
        $a = Suite::account($c);
        $expected = ['weekly' => '2026-03-08', 'biweekly' => '2026-03-15', 'monthly' => '2026-04-01', 'yearly' => '2027-03-01'];
        foreach ($expected as $freq => $next) {
            $id = $c->post('/api/finance/recurring', ['type' => 'income', 'account_id' => $a['id'], 'amount' => 1, 'frequency' => $freq, 'next_date' => '2026-03-01'])['body']['id'];
            Suite::same($next, $c->post("/api/finance/recurring/$id/skip")['body']['next_date'], $freq);
        }
        Suite::same(0, $c->get("/api/finance/transactions?account_id={$a['id']}")['body']['total'], 'omitir no registra nada');
    },
    'recurrentes: una transferencia recurrente crea las dos patas' => function () {
        $c = Suite::member();
        $a = Suite::account($c, ['opening_balance' => 100000]);
        $b = Suite::account($c);
        $id = $c->post('/api/finance/recurring', ['type' => 'transfer', 'account_id' => $a['id'], 'to_account_id' => $b['id'], 'amount' => 25000, 'frequency' => 'monthly', 'next_date' => '2026-03-05'])['body']['id'];
        $r = $c->post("/api/finance/recurring/$id/confirm", []);
        Suite::status(200, $r);
        Suite::same('transfer', $r['body']['transaction']['type'], 'tipo');
        Suite::same([75000, 25000], [Suite::balance($c, $a['id']), Suite::balance($c, $b['id'])], 'saldos');
        Suite::same($id, $c->get("/api/finance/transactions/{$r['body']['transaction']['transfer_peer_id']}")['body']['recurring_id'], 'la otra pata también apunta a la recurrencia');
    },
    'recurrentes: terminada no se confirma; put parcial y día de referencia' => function () {
        $c = Suite::member();
        $a = Suite::account($c);
        $id = $c->post('/api/finance/recurring', ['type' => 'expense', 'account_id' => $a['id'], 'amount' => 100, 'frequency' => 'monthly', 'next_date' => '2026-03-10', 'end_date' => '2026-03-31'])['body']['id'];
        Suite::status(200, $c->post("/api/finance/recurring/$id/confirm", []));
        $done = $c->get('/api/finance/recurring')['body'];
        Suite::same(true, array_values(array_filter($done, fn ($x) => $x['id'] === $id))[0]['finished'], 'terminada');
        Suite::status(422, $c->post("/api/finance/recurring/$id/confirm", []), 'ya terminó');
        Suite::status(422, $c->post("/api/finance/recurring/$id/skip"), 'ya terminó (omitir)');
        $r = $c->put("/api/finance/recurring/$id", ['payee' => 'Nuevo']);
        Suite::same([100, 'expense', '2026-04-10', '2026-03-31'], [$r['body']['amount'], $r['body']['type'], $r['body']['next_date'], $r['body']['end_date']], 'put parcial conserva');
        $r = $c->put("/api/finance/recurring/$id", ['next_date' => '2026-04-30', 'end_date' => null]);
        Suite::status(200, $r);
        Suite::same('2026-05-30', $c->post("/api/finance/recurring/$id/skip")['body']['next_date'], 'el día de referencia pasa a 30');
    },
    'recurrentes: validaciones y privacidad' => function () {
        $c = Suite::member();
        $other = Suite::member();
        $a = Suite::account($c);
        $base = ['type' => 'expense', 'account_id' => $a['id'], 'amount' => 100, 'frequency' => 'monthly', 'next_date' => '2026-03-10'];
        Suite::status(422, $c->post('/api/finance/recurring', ['amount' => 0] + $base), 'importe cero');
        Suite::status(422, $c->post('/api/finance/recurring', ['frequency' => 'diaria'] + $base), 'frecuencia');
        Suite::status(422, $c->post('/api/finance/recurring', ['end_date' => '2026-01-01'] + $base), 'fin anterior al inicio');
        Suite::status(422, $c->post('/api/finance/recurring', ['next_date' => null] + $base), 'sin fecha');
        Suite::status(404, $other->post('/api/finance/recurring', $base), 'cuenta ajena');
        $id = $c->post('/api/finance/recurring', $base)['body']['id'];
        Suite::status(404, $other->post("/api/finance/recurring/$id/confirm", []), 'confirmar ajena');
        Suite::status(404, $other->put("/api/finance/recurring/$id", ['amount' => 1]), 'editar ajena');
        Suite::status(404, $other->delete("/api/finance/recurring/$id"), 'borrar ajena');
        Suite::same([], $other->get('/api/finance/recurring')['body'], 'no la ve en su lista');
        Suite::status(200, $c->delete("/api/finance/recurring/$id"));
    },
    'recurrentes: confirmar dos veces a la vez avanza dos ocurrencias, no repite una' => function () {
        $c = Suite::member();
        $a = Suite::account($c);
        $id = $c->post('/api/finance/recurring', ['type' => 'expense', 'account_id' => $a['id'], 'amount' => 100, 'frequency' => 'monthly', 'next_date' => '2026-03-10'])['body']['id'];
        foreach (Suite::parallel($c, [['POST', "/api/finance/recurring/$id/confirm", []], ['POST', "/api/finance/recurring/$id/confirm", []]]) as $r) {
            Suite::status(200, $r);
        }
        $dates = array_column($c->get("/api/finance/transactions?account_id={$a['id']}")['body']['items'], 'date');
        sort($dates);
        Suite::same(['2026-03-10', '2026-04-10'], $dates, 'dos ocurrencias distintas');
    },
    'tarjeta: cupo, corte, pagos desde el corte y fecha límite' => function () {
        $c = Suite::member();
        $card = Suite::account($c, ['type' => 'credit_card', 'credit_limit' => 1000000, 'statement_day' => 10, 'payment_day' => 25]);
        $bank = Suite::account($c, ['opening_balance' => 500000]);
        Suite::transaction($c, $card['id'], ['amount' => 200000, 'date' => '2026-02-05']);
        Suite::transaction($c, $card['id'], ['amount' => 50000, 'date' => '2026-02-15']);
        $r = $c->get("/api/finance/accounts/{$card['id']}/card?today=2026-02-20");
        Suite::status(200, $r);
        $k = $r['body'];
        Suite::same([250000, 750000], [$k['used'], $k['available']], 'cupo');
        Suite::same(['2026-02-10', '2026-03-10', 200000, 0, 200000], [$k['statement_date'], $k['next_statement_date'], $k['statement_balance'], $k['payments_since'], $k['due_amount']], 'corte');
        Suite::same(['2026-02-25', 5], [$k['payment_date'], $k['days_to_payment']], 'pago');
        $c->post('/api/finance/transactions', ['type' => 'transfer', 'account_id' => $bank['id'], 'to_account_id' => $card['id'], 'date' => '2026-02-18', 'amount' => 80000]);
        $k = $c->get("/api/finance/accounts/{$card['id']}/card?today=2026-02-20")['body'];
        Suite::same([80000, 120000, 170000], [$k['payments_since'], $k['due_amount'], $k['used']], 'tras un abono');
        // El día del corte todavía no ha pasado: el último corte es el del mes anterior.
        $k = $c->get("/api/finance/accounts/{$card['id']}/card?today=2026-02-09")['body'];
        Suite::same(['2026-01-10', '2026-02-10'], [$k['statement_date'], $k['next_statement_date']], 'antes del corte');
        Suite::status(422, $c->get("/api/finance/accounts/{$bank['id']}/card"), 'no es tarjeta');
        Suite::status(404, Suite::member()->get("/api/finance/accounts/{$card['id']}/card"), 'tarjeta ajena');
        Suite::status(422, $c->get("/api/finance/accounts/{$card['id']}/card?today=ayer"), 'fecha inválida');
    },
    'próximos pagos: una sola petición trae la próxima cuota de cada préstamo y el estado de cada tarjeta' => function () {
        $c = Suite::member();
        $card = Suite::account($c, ['type' => 'credit_card', 'credit_limit' => 1000000, 'statement_day' => 10, 'payment_day' => 25]);
        $archived = Suite::account($c, ['type' => 'credit_card', 'credit_limit' => 500000, 'statement_day' => 5, 'is_archived' => true]);
        $loan = Suite::account($c, ['type' => 'loan', 'principal' => 12000000, 'rate_ea' => 12, 'term_months' => 12, 'start_date' => '2026-01-15', 'opening_balance' => -12000000]);
        $bare = Suite::account($c, ['type' => 'loan', 'opening_balance' => -1000]);
        Suite::account($c);
        Suite::transaction($c, $card['id'], ['amount' => 200000, 'date' => '2026-02-05']);
        $r = $c->get('/api/finance/upcoming?today=2026-02-20');
        Suite::status(200, $r);
        Suite::same([$card['id']], array_column($r['body']['cards'], 'account_id'), 'solo la tarjeta activa');
        Suite::same([$loan['id']], array_column($r['body']['loans'], 'account_id'), 'solo el préstamo con tabla de cuotas');
        $own = $c->get("/api/finance/accounts/{$card['id']}/card?today=2026-02-20")['body'];
        Suite::same($own, array_diff_key($r['body']['cards'][0], ['account_id' => 1]), 'la tarjeta coincide con su endpoint');
        $schedule = $c->get("/api/finance/accounts/{$loan['id']}/schedule")['body'];
        Suite::same([$schedule['next'], 12], [$r['body']['loans'][0]['next'], $r['body']['loans'][0]['total']], 'el préstamo coincide con su tabla');
        Suite::status(422, $c->get('/api/finance/upcoming?today=ayer'), 'fecha inválida');
        Suite::same(['loans' => [], 'cards' => []], Suite::member()->get('/api/finance/upcoming')['body'], 'un usuario sin cuentas no ve las ajenas');
        Suite::status(401, Suite::anonymous()->get('/api/finance/upcoming'), 'sin sesión');
    },
];
