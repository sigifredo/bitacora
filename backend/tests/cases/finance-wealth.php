<?php
declare(strict_types=1);

return [
    'metas: con cuenta asociada, lo ahorrado es el valor de la cuenta y el ritmo mensual sale de la fecha objetivo' => function () {
        $c = Suite::member();
        $a = Suite::account($c, ['type' => 'savings', 'opening_balance' => 200000]);
        $r = $c->post('/api/finance/goals', ['name' => 'Fondo', 'target_amount' => 1000000, 'target_date' => '2026-12-31', 'account_id' => $a['id']]);
        Suite::status(200, $r);
        $g = $r['body'];
        Suite::same([200000, 800000, 20, null], [$g['saved'], $g['remaining'], $g['percent'], $g['project_id']], 'avance');
        $list = $c->get('/api/finance/goals?today=2026-07-01')['body'];
        Suite::same(1, count($list), 'una meta');
        Suite::same([6, 133334], [$list[0]['months_left'], $list[0]['monthly_needed']], '800000 en 6 meses, redondeado hacia arriba');
        Suite::transaction($c, $a['id'], ['type' => 'income', 'amount' => 900000]);
        $done = $c->get('/api/finance/goals?today=2026-07-01')['body'][0];
        Suite::same([1100000, 0, 100, 0], [$done['saved'], $done['remaining'], $done['percent'], $done['monthly_needed']], 'meta cumplida: el avance se topa en 100');
    },
    'metas: sin cuenta, lo aportado son los gastos marcados con la meta' => function () {
        $c = Suite::member();
        $a = Suite::account($c);
        $project = Suite::project(Suite::client());
        $g = $c->post('/api/finance/goals', ['name' => 'Viaje', 'target_amount' => 500000, 'project_id' => $project['id']])['body'];
        Suite::same([0, null], [$g['saved'], $g['monthly_needed']], 'sin aportes ni fecha');
        Suite::transaction($c, $a['id'], ['amount' => 100000, 'goal_id' => $g['id']]);
        Suite::transaction($c, $a['id'], ['amount' => 50000, 'goal_id' => $g['id']]);
        Suite::transaction($c, $a['id'], ['type' => 'income', 'amount' => 30000, 'goal_id' => $g['id']]);
        $now = $c->get('/api/finance/goals')['body'][0];
        Suite::same([120000, $project['name']], [$now['saved'], $now['project_name']], 'aportes netos y proyecto enlazado');
        Suite::status(200, $c->delete("/api/finance/goals/{$g['id']}"), 'borrar');
        Suite::same(0, count($c->get('/api/finance/goals')['body']), 'sin metas');
        Suite::same(3, $c->get("/api/finance/transactions?account_id={$a['id']}")['body']['total'], 'los movimientos se conservan');
    },
    'metas: validación, PUT parcial y aislamiento por usuario' => function () {
        $c = Suite::member();
        $other = Suite::member();
        Suite::status(422, $c->post('/api/finance/goals', ['name' => 'X', 'target_amount' => 0]), 'meta en cero');
        Suite::status(422, $c->post('/api/finance/goals', ['name' => 'X', 'target_amount' => 10.5]), 'decimal');
        Suite::status(422, $c->post('/api/finance/goals', ['target_amount' => 100]), 'sin nombre');
        Suite::status(404, $c->post('/api/finance/goals', ['name' => 'X', 'target_amount' => 100, 'account_id' => Suite::account($other)['id']]), 'cuenta ajena');
        $g = $c->post('/api/finance/goals', ['name' => 'Moto', 'target_amount' => 100, 'target_date' => '2027-01-01', 'color' => '#112233'])['body'];
        $p = $c->put("/api/finance/goals/{$g['id']}", ['target_amount' => 300]);
        Suite::status(200, $p);
        Suite::same(['Moto', 300, '2027-01-01', '#112233'], [$p['body']['name'], $p['body']['target_amount'], $p['body']['target_date'], $p['body']['color']], 'parcial');
        Suite::same(null, $c->put("/api/finance/goals/{$g['id']}", ['target_date' => null])['body']['target_date'], 'null vacía la fecha');
        Suite::status(404, $other->put("/api/finance/goals/{$g['id']}", ['name' => 'Mía']), 'editar ajena');
        Suite::status(404, $other->delete("/api/finance/goals/{$g['id']}"), 'borrar ajena');
        Suite::same([], $other->get('/api/finance/goals')['body'], 'no la ve');
        Suite::status(404, $other->post('/api/finance/transactions', ['type' => 'expense', 'account_id' => Suite::account($other)['id'], 'date' => '2026-03-10', 'amount' => 1, 'goal_id' => $g['id']]), 'movimiento con meta ajena');
    },
    'préstamos: la tabla de amortización suma el capital desembolsado y cierra en cero' => function () {
        $c = Suite::member();
        $zero = Suite::account($c, ['type' => 'loan', 'principal' => 120000000, 'rate_ea' => 0, 'term_months' => 12, 'start_date' => '2026-01-31', 'opening_balance' => -120000000]);
        $s = $c->get("/api/finance/accounts/{$zero['id']}/schedule");
        Suite::status(200, $s);
        $rows = $s['body']['rows'];
        Suite::same([12, 10000000, 0], [count($rows), $s['body']['payment'], $s['body']['total_interest']], 'sin interés la cuota es el capital entre el plazo');
        Suite::same(['2026-02-28', '2026-03-31', '2026-12-31'], [$rows[0]['date'], $rows[1]['date'], $rows[10]['date']], 'vencimientos con el día ajustado al fin de mes');
        $a = Suite::account($c, ['type' => 'loan', 'principal' => 50000000, 'rate_ea' => 24.5, 'term_months' => 36, 'start_date' => '2026-01-10', 'opening_balance' => -50000000]);
        $rows = $c->get("/api/finance/accounts/{$a['id']}/schedule")['body']['rows'];
        Suite::same([50000000, 0], [array_sum(array_column($rows, 'capital')), end($rows)['balance']], 'capital total y saldo final');
        Suite::true($rows[0]['interest'] > $rows[35]['interest'], 'los intereses bajan con el saldo');
        $m = (1 + 24.5 / 100) ** (1 / 12) - 1;
        Suite::same((int) round(50000000 * $m), $rows[0]['interest'], 'primer interés = saldo por la tasa mensual equivalente');
        $half = array_sum(array_column(array_slice($rows, 0, 35), 'payment'));
        Suite::true(abs($half / 35 - $rows[0]['payment']) < 1, 'cuota fija salvo el ajuste de la última');
    },
    'préstamos: sin datos de crédito o en otro tipo de cuenta se rechaza' => function () {
        $c = Suite::member();
        $bare = Suite::account($c, ['type' => 'loan', 'opening_balance' => -1000]);
        Suite::status(422, $c->get("/api/finance/accounts/{$bare['id']}/schedule"), 'sin monto, plazo ni fecha');
        $plain = Suite::account($c);
        Suite::status(422, $c->get("/api/finance/accounts/{$plain['id']}/schedule"), 'no es préstamo');
        Suite::status(422, $c->post("/api/finance/accounts/{$plain['id']}/payment", ['from_account_id' => $bare['id']]), 'pagar a una cuenta corriente');
        Suite::status(404, Suite::member()->get("/api/finance/accounts/{$bare['id']}/schedule"), 'de otro usuario');
    },
    'préstamos: pagar la cuota crea la transferencia de capital y el gasto de intereses, y avanza la tabla' => function () {
        $c = Suite::member();
        $loan = Suite::account($c, ['type' => 'loan', 'principal' => 120000000, 'rate_ea' => 12, 'term_months' => 12, 'start_date' => '2026-01-15', 'opening_balance' => -120000000]);
        $bank = Suite::account($c, ['opening_balance' => 500000000]);
        $first = $c->get("/api/finance/accounts/{$loan['id']}/schedule")['body'];
        Suite::same([1, 0], [$first['next']['n'], $first['paid_count']], 'la primera cuota es la pendiente');
        $r = $c->post("/api/finance/accounts/{$loan['id']}/payment", ['from_account_id' => $bank['id'], 'date' => '2026-02-15']);
        Suite::status(200, $r);
        $n1 = $first['next'];
        Suite::same([2, 1], [$r['body']['next']['n'], $r['body']['paid_count']], 'avanza a la cuota 2');
        Suite::same(120000000 - $n1['capital'], $r['body']['debt'], 'la deuda baja en el capital');
        Suite::same(500000000 - $n1['payment'], Suite::balance($c, $bank['id']), 'la cuenta de origen paga capital más intereses');
        Suite::same(-120000000 + $n1['capital'], Suite::balance($c, $loan['id']), 'saldo del préstamo');
        $tx = $c->get("/api/finance/transactions?account_id={$bank['id']}")['body']['items'];
        $interest = array_values(array_filter($tx, fn ($t) => $t['type'] === 'expense'))[0];
        Suite::same(['Intereses', -$n1['interest'], 'Cuota 1 de 12'], [$interest['category_name'], $interest['amount'], $interest['note']], 'gasto de intereses categorizado');
        $transfer = array_values(array_filter($tx, fn ($t) => $t['type'] === 'transfer'))[0];
        Suite::same([-$n1['capital'], $loan['id']], [$transfer['amount'], $transfer['peer_account_id']], 'transferencia de capital hacia el préstamo');
        $o = $c->post("/api/finance/accounts/{$loan['id']}/payment", ['from_account_id' => $bank['id'], 'capital' => 3000000, 'interest' => 0, 'date' => '2026-03-01']);
        Suite::status(200, $o);
        Suite::same(2, count(array_filter($c->get("/api/finance/transactions?account_id={$bank['id']}")['body']['items'], fn ($t) => $t['type'] === 'transfer')), 'solo capital: sin gasto de intereses nuevo');
        Suite::status(422, $c->post("/api/finance/accounts/{$loan['id']}/payment", ['from_account_id' => $loan['id']]), 'de la misma cuenta');
        Suite::status(404, $c->post("/api/finance/accounts/{$loan['id']}/payment", ['from_account_id' => Suite::account(Suite::member())['id']]), 'cuenta ajena');
        Suite::status(422, $c->post("/api/finance/accounts/{$loan['id']}/payment", ['from_account_id' => $bank['id'], 'capital' => 999999999999]), 'capital mayor que la deuda');
        Suite::status(422, $c->post("/api/finance/accounts/{$loan['id']}/payment", ['from_account_id' => $bank['id'], 'capital' => 10.5]), 'importe decimal');
    },
    'préstamos: pagos simultáneos pagan cuotas distintas y al terminar se rechaza otro' => function () {
        $c = Suite::member();
        $loan = Suite::account($c, ['type' => 'loan', 'principal' => 3000000, 'rate_ea' => 0, 'term_months' => 3, 'start_date' => '2026-01-01', 'opening_balance' => -3000000]);
        $bank = Suite::account($c, ['opening_balance' => 9000000]);
        $res = Suite::parallel($c, array_fill(0, 3, ['POST', "/api/finance/accounts/{$loan['id']}/payment", ['from_account_id' => $bank['id'], 'date' => '2026-04-01']]));
        Suite::same([200, 200, 200], array_column($res, 'status'), 'las tres se aceptan');
        Suite::same(0, Suite::balance($c, $loan['id']), 'deuda saldada exactamente');
        Suite::same(6000000, Suite::balance($c, $bank['id']), 'se pagó una sola vez cada cuota');
        $again = $c->post("/api/finance/accounts/{$loan['id']}/payment", ['from_account_id' => $bank['id']]);
        Suite::status(422, $again, 'ya está pagado');
        $s = $c->get("/api/finance/accounts/{$loan['id']}/schedule")['body'];
        Suite::same([3, null], [$s['paid_count'], $s['next']], 'tabla completa');
    },
    'inversiones: el valor es la última valorización más lo movido después, y la ganancia lo compara con lo aportado' => function () {
        $c = Suite::member();
        $inv = Suite::account($c, ['type' => 'investment', 'opening_balance' => 1000000, 'opening_date' => '2026-01-01', 'rate_ea' => 10, 'maturity_date' => '2027-06-01']);
        Suite::same([1000000, null], [$inv['value'], $inv['gain']], 'sin valorizar vale lo aportado');
        $r = $c->put("/api/finance/accounts/{$inv['id']}/valuations", ['date' => '2026-02-01', 'value' => 1100000]);
        Suite::status(200, $r);
        Suite::same([1000000, 1100000, 100000, '2026-02-01'], [$r['body']['contributed'], $r['body']['value'], $r['body']['gain'], $r['body']['valued_on']], 'ganancia');
        Suite::true(abs($r['body']['gain_percent'] - 10) < 0.001, 'rentabilidad del 10 %');
        Suite::transaction($c, $inv['id'], ['type' => 'income', 'amount' => 200000, 'date' => '2026-03-01']);
        $acc = $c->get("/api/finance/accounts/{$inv['id']}")['body'];
        Suite::same([1200000, 1300000, 100000], [$acc['balance'], $acc['value'], $acc['gain']], 'un aporte posterior suma al valor y al aportado');
        Suite::transaction($c, $inv['id'], ['type' => 'income', 'amount' => 5000, 'date' => '2026-01-20']);
        Suite::same(1305000 - 5000, $c->get("/api/finance/accounts/{$inv['id']}")['body']['value'], 'un movimiento anterior a la valorización ya está en ella');
        $up = $c->put("/api/finance/accounts/{$inv['id']}/valuations", ['date' => '2026-02-01', 'value' => 1150000]);
        Suite::same([1, 1150000], [count($up['body']['items']), $up['body']['items'][0]['value']], 'misma fecha reemplaza');
        $c->put("/api/finance/accounts/{$inv['id']}/valuations", ['date' => '2026-04-01', 'value' => 1400000]);
        $list = $c->get("/api/finance/accounts/{$inv['id']}/valuations?today=2026-05-01")['body'];
        Suite::same(['2026-04-01', '2026-02-01'], array_column($list['items'], 'date'), 'más recientes primero');
        Suite::same([1400000, '2027-06-01'], [$list['value'], $list['projection']['date']], 'valor actual y proyección al vencimiento');
        Suite::same((int) round(1400000 * 1.1 ** (396 / 365)), $list['projection']['value'], 'proyección con la tasa efectiva anual');
        $del = $c->delete('/api/finance/valuations/' . $list['items'][0]['id']);
        Suite::status(200, $del);
        Suite::same(1150000 + 200000, $del['body']['value'], 'al borrar la última vuelve la anterior');
    },
    'inversiones: validación y aislamiento de las valorizaciones' => function () {
        $c = Suite::member();
        $other = Suite::member();
        $plain = Suite::account($c);
        $inv = Suite::account($c, ['type' => 'investment', 'opening_balance' => 100]);
        Suite::status(422, $c->put("/api/finance/accounts/{$plain['id']}/valuations", ['date' => '2026-02-01', 'value' => 1]), 'no es inversión');
        Suite::status(422, $c->put("/api/finance/accounts/{$inv['id']}/valuations", ['value' => 1]), 'sin fecha');
        Suite::status(422, $c->put("/api/finance/accounts/{$inv['id']}/valuations", ['date' => '2026-02-01', 'value' => -5]), 'valor negativo');
        Suite::status(422, $c->put("/api/finance/accounts/{$inv['id']}/valuations", ['date' => '2026-02-01', 'value' => 10.5]), 'decimal');
        Suite::status(404, $other->put("/api/finance/accounts/{$inv['id']}/valuations", ['date' => '2026-02-01', 'value' => 1]), 'cuenta ajena');
        Suite::status(404, $other->get("/api/finance/accounts/{$inv['id']}/valuations"), 'leer ajena');
        $v = $c->put("/api/finance/accounts/{$inv['id']}/valuations", ['date' => '2026-02-01', 'value' => 50])['body']['items'][0];
        Suite::status(404, $other->delete("/api/finance/valuations/{$v['id']}"), 'borrar ajena');
        Suite::status(200, $c->put("/api/finance/accounts/{$inv['id']}", ['type' => 'savings']), 'cambiar de tipo');
        Suite::same(100, $c->get("/api/finance/accounts/{$inv['id']}")['body']['value'], 'fuera de inversión se ignoran las valorizaciones');
    },
    'inversiones: el patrimonio por mes usa las valorizaciones' => function () {
        $c = Suite::member();
        $inv = Suite::account($c, ['type' => 'investment', 'opening_balance' => 1000, 'opening_date' => '2026-01-01']);
        $c->put("/api/finance/accounts/{$inv['id']}/valuations", ['date' => '2026-02-15', 'value' => 1500]);
        Suite::transaction($c, $inv['id'], ['type' => 'income', 'amount' => 300, 'date' => '2026-03-05']);
        $c->put("/api/finance/accounts/{$inv['id']}/valuations", ['date' => '2026-04-10', 'value' => 2000]);
        $r = $c->get('/api/finance/reports/networth?from=2026-01&to=2026-04');
        Suite::status(200, $r);
        Suite::same([1000, 1500, 1800, 2000], array_column($r['body']['months'], 'value'), 'patrimonio mes a mes');
        $now = array_sum(array_column(array_filter($c->get('/api/finance/accounts')['body'], fn ($x) => !$x['is_archived']), 'value'));
        Suite::same(2000, $now, 'el valor actual de la cuenta');
    },
];
