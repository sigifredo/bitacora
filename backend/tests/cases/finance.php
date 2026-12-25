<?php
declare(strict_types=1);

return [
    'finanzas: el saldo es el inicial más los movimientos' => function () {
        $c = Suite::client();
        $a = Suite::account($c, ['opening_balance' => 50000]);
        Suite::same(50000, $a['balance'], 'saldo inicial');
        Suite::transaction($c, $a['id'], ['type' => 'expense', 'amount' => 12000]);
        Suite::transaction($c, $a['id'], ['type' => 'income', 'amount' => 3000]);
        Suite::same(41000, Suite::balance($c, $a['id']), 'saldo tras gasto e ingreso');
    },
    'finanzas: las categorías predeterminadas se siembran una sola vez' => function () {
        $c = Suite::member();
        $first = $c->get('/api/finance/categories');
        Suite::status(200, $first);
        Suite::true(count($first['body']) >= 10, 'hay categorías sembradas');
        Suite::same(count($first['body']), count($c->get('/api/finance/categories')['body']), 'no se duplican');
    },
    'finanzas: las categorías predeterminadas incluyen Viajes (gasto) y Pasantía (ingreso)' => function () {
        $rows = Suite::member()->get('/api/finance/categories')['body'];
        $kinds = array_column($rows, 'kind', 'name');
        Suite::same('expense', $kinds['Viajes'] ?? null, 'Viajes es de gasto');
        Suite::same('income', $kinds['Pasantía'] ?? null, 'Pasantía es de ingreso');
    },
    'finanzas: las categorías predeterminadas traen Alimentación con sus subcategorías e Intereses en el primer nivel' => function () {
        $byName = array_column(Suite::member()->get('/api/finance/categories')['body'], null, 'name');
        $food = $byName['Alimentación']['id'] ?? null;
        Suite::true($food !== null, 'existe Alimentación');
        Suite::same($food, $byName['Mercado']['parent_id'] ?? null, 'Mercado dentro de Alimentación');
        Suite::same($food, $byName['Restaurantes y domicilios']['parent_id'] ?? null, 'Restaurantes dentro de Alimentación');
        Suite::same($food, $byName['Mecato']['parent_id'] ?? null, 'Mecato dentro de Alimentación');
        foreach (['Hogar', 'Equipos y materiales', 'Ropa y cuidado personal', 'Regalos y familia', 'Intereses'] as $name) {
            Suite::true(array_key_exists($name, $byName) && $byName[$name]['parent_id'] === null, "$name en el primer nivel");
        }
    },
    'finanzas: los datos son privados por usuario, también para el administrador' => function () {
        $admin = Suite::client();
        $m = Suite::member();
        $a = Suite::account($m, ['opening_balance' => 100]);
        $t = Suite::transaction($m, $a['id']);
        Suite::status(404, $admin->get("/api/finance/accounts/{$a['id']}"), 'cuenta ajena');
        Suite::status(404, $admin->put("/api/finance/accounts/{$a['id']}", ['name' => 'X']), 'editar cuenta ajena');
        Suite::status(404, $admin->delete("/api/finance/accounts/{$a['id']}"), 'borrar cuenta ajena');
        Suite::status(404, $admin->get("/api/finance/transactions/{$t['id']}"), 'movimiento ajeno');
        Suite::status(404, $admin->put("/api/finance/transactions/{$t['id']}", ['note' => 'x']), 'editar movimiento ajeno');
        Suite::status(404, $admin->delete("/api/finance/transactions/{$t['id']}"), 'borrar movimiento ajeno');
        $ids = array_column($admin->get('/api/finance/accounts')['body'], 'id');
        Suite::true(!in_array($a['id'], $ids, true), 'la lista no incluye cuentas ajenas');
        $list = $admin->get("/api/finance/transactions?account_id={$a['id']}");
        Suite::same(0, $list['body']['total'], 'filtrar por cuenta ajena no devuelve nada');
        Suite::status(200, $m->get("/api/finance/transactions/{$t['id']}"), 'el dueño sí lo ve');
    },
    'finanzas: no se pueden referenciar cuentas ni categorías ajenas' => function () {
        $admin = Suite::client();
        $m = Suite::member();
        $mine = Suite::account($admin);
        $theirs = Suite::account($m);
        $theirCat = $m->get('/api/finance/categories')['body'][0];
        Suite::status(404, $admin->post('/api/finance/transactions', ['type' => 'expense', 'account_id' => $theirs['id'], 'date' => '2026-03-10', 'amount' => 1]), 'cuenta ajena');
        Suite::status(404, $admin->post('/api/finance/transactions', ['type' => 'expense', 'account_id' => $mine['id'], 'category_id' => $theirCat['id'], 'date' => '2026-03-10', 'amount' => 1]), 'categoría ajena');
        Suite::status(404, $admin->post('/api/finance/transactions', ['type' => 'transfer', 'account_id' => $mine['id'], 'to_account_id' => $theirs['id'], 'date' => '2026-03-10', 'amount' => 1]), 'destino ajeno');
        $t = Suite::transaction($admin, $mine['id']);
        Suite::status(404, $admin->put("/api/finance/transactions/{$t['id']}", ['account_id' => $theirs['id']]), 'mover a cuenta ajena');
        Suite::same($mine['id'], $admin->get("/api/finance/transactions/{$t['id']}")['body']['account_id'], 'sigue en su cuenta');
    },
    'finanzas: los importes son enteros positivos en centavos' => function () {
        $c = Suite::client();
        $a = Suite::account($c);
        foreach ([0, -5, 10.5, '100', null] as $bad) {
            Suite::status(422, $c->post('/api/finance/transactions', ['type' => 'expense', 'account_id' => $a['id'], 'date' => '2026-03-10', 'amount' => $bad]), 'importe ' . json_encode($bad));
        }
        Suite::status(422, $c->post('/api/finance/transactions', ['type' => 'otro', 'account_id' => $a['id'], 'date' => '2026-03-10', 'amount' => 1]), 'tipo inválido');
        Suite::status(422, $c->post('/api/finance/transactions', ['type' => 'expense', 'account_id' => $a['id'], 'date' => '10/03/2026', 'amount' => 1]), 'fecha inválida');
        Suite::status(422, $c->post('/api/finance/accounts', ['name' => 'X', 'opening_date' => '2026-01-01', 'opening_balance' => 1.5]), 'saldo inicial decimal');
    },
    'finanzas: una transferencia mueve dinero entre cuentas con dos patas enlazadas' => function () {
        $c = Suite::client();
        $a = Suite::account($c, ['opening_balance' => 10000]);
        $b = Suite::account($c);
        $r = $c->post('/api/finance/transactions', ['type' => 'transfer', 'account_id' => $a['id'], 'to_account_id' => $b['id'], 'date' => '2026-03-10', 'amount' => 4000, 'note' => 'ahorro']);
        Suite::status(200, $r);
        Suite::same([-4000, 'transfer', $b['name']], [$r['body']['amount'], $r['body']['type'], $r['body']['peer_account_name']], 'pata de salida');
        Suite::same(6000, Suite::balance($c, $a['id']), 'origen');
        Suite::same(4000, Suite::balance($c, $b['id']), 'destino');
        $legs = $c->get("/api/finance/transactions?account_id={$b['id']}")['body']['items'];
        Suite::same([1, 'transfer', $r['body']['id']], [count($legs), $legs[0]['type'], $legs[0]['transfer_peer_id']], 'pata de entrada enlazada');
        Suite::same(0, $c->get("/api/finance/transactions?account_id={$b['id']}")['body']['income'], 'una transferencia no es ingreso');
    },
    'finanzas: editar y borrar una transferencia actúa sobre las dos patas' => function () {
        $c = Suite::client();
        $a = Suite::account($c, ['opening_balance' => 10000]);
        $b = Suite::account($c);
        $t = $c->post('/api/finance/transactions', ['type' => 'transfer', 'account_id' => $a['id'], 'to_account_id' => $b['id'], 'date' => '2026-03-10', 'amount' => 4000])['body'];
        // Editar desde la pata de entrada: el importe y la fecha cambian en ambas.
        Suite::status(200, $c->put("/api/finance/transactions/{$t['transfer_peer_id']}", ['amount' => 1500, 'date' => '2026-03-11']));
        Suite::same(8500, Suite::balance($c, $a['id']), 'origen tras editar');
        Suite::same(1500, Suite::balance($c, $b['id']), 'destino tras editar');
        Suite::same('2026-03-11', $c->get("/api/finance/transactions/{$t['id']}")['body']['date'], 'fecha en la otra pata');
        Suite::status(422, $c->put("/api/finance/transactions/{$t['id']}", ['type' => 'expense']), 'no pasa a gasto');
        Suite::status(200, $c->delete("/api/finance/transactions/{$t['id']}"));
        Suite::status(404, $c->get("/api/finance/transactions/{$t['transfer_peer_id']}"), 'la otra pata desaparece');
        Suite::same([10000, 0], [Suite::balance($c, $a['id']), Suite::balance($c, $b['id'])], 'saldos restituidos');
    },
    'finanzas: transferir a la misma cuenta es inválido' => function () {
        $c = Suite::client();
        $a = Suite::account($c);
        Suite::status(422, $c->post('/api/finance/transactions', ['type' => 'transfer', 'account_id' => $a['id'], 'to_account_id' => $a['id'], 'date' => '2026-03-10', 'amount' => 1]));
        Suite::status(422, $c->post('/api/finance/transactions', ['type' => 'transfer', 'account_id' => $a['id'], 'date' => '2026-03-10', 'amount' => 1]), 'sin destino');
    },
    'finanzas: put parcial de un movimiento conserva los campos no enviados' => function () {
        $c = Suite::client();
        $a = Suite::account($c);
        $cat = $c->get('/api/finance/categories')['body'][0];
        $t = Suite::transaction($c, $a['id'], ['amount' => 7000, 'category_id' => $cat['id'], 'payee' => 'Tienda', 'note' => 'nota']);
        $r = $c->put("/api/finance/transactions/{$t['id']}", ['payee' => 'Otra']);
        Suite::status(200, $r);
        foreach (['amount', 'type', 'category_id', 'note', 'date', 'account_id'] as $f) {
            Suite::same($t[$f], $r['body'][$f], $f);
        }
        Suite::same('Otra', $r['body']['payee'], 'payee');
        $r = $c->put("/api/finance/transactions/{$t['id']}", ['category_id' => null, 'note' => null, 'type' => 'income']);
        Suite::same([null, null, 7000], [$r['body']['category_id'], $r['body']['note'], $r['body']['amount']], 'vaciados y signo');
        Suite::same('income', $r['body']['type'], 'ahora es ingreso');
    },
    'finanzas: put parcial de una cuenta y campos propios de cada tipo' => function () {
        $c = Suite::client();
        $a = Suite::account($c, ['type' => 'credit_card', 'credit_limit' => 500000, 'statement_day' => 15, 'payment_day' => 2, 'institution' => 'Banco']);
        Suite::same([500000, 15, 2], [$a['credit_limit'], $a['statement_day'], $a['payment_day']], 'datos de tarjeta');
        $r = $c->put("/api/finance/accounts/{$a['id']}", ['name' => 'Renombrada']);
        Suite::status(200, $r);
        Suite::same([500000, 15, 'Banco', 'credit_card'], [$r['body']['credit_limit'], $r['body']['statement_day'], $r['body']['institution'], $r['body']['type']], 'conserva');
        $r = $c->put("/api/finance/accounts/{$a['id']}", ['type' => 'savings']);
        Suite::same([null, null, null], [$r['body']['credit_limit'], $r['body']['statement_day'], $r['body']['payment_day']], 'otro tipo anula los campos de tarjeta');
        $loan = Suite::account($c, ['type' => 'loan', 'principal' => 1000000, 'rate_ea' => 18.5, 'term_months' => 24, 'start_date' => '2026-01-15']);
        $r = $c->put("/api/finance/accounts/{$loan['id']}", ['name' => 'Préstamo']);
        Suite::same([1000000, 18.5, 24], [$r['body']['principal'], $r['body']['rate_ea'], $r['body']['term_months']], 'el préstamo sobrevive a un put parcial');
        Suite::status(422, $c->put("/api/finance/accounts/{$a['id']}", ['name' => '']), 'nombre vacío');
        Suite::status(422, $c->post('/api/finance/accounts', ['name' => 'T', 'type' => 'credit_card', 'opening_date' => '2026-01-01', 'statement_day' => 40]), 'día inválido');
    },
    'finanzas: filtros y totales de movimientos' => function () {
        $c = Suite::client();
        $a = Suite::account($c);
        $b = Suite::account($c);
        Suite::transaction($c, $a['id'], ['amount' => 1000, 'date' => '2026-02-05', 'payee' => 'Éxito']);
        Suite::transaction($c, $a['id'], ['amount' => 2500, 'date' => '2026-03-05', 'payee' => 'Rappi', 'note' => '50% descuento']);
        Suite::transaction($c, $a['id'], ['type' => 'income', 'amount' => 9000, 'date' => '2026-03-20']);
        $c->post('/api/finance/transactions', ['type' => 'transfer', 'account_id' => $a['id'], 'to_account_id' => $b['id'], 'date' => '2026-03-21', 'amount' => 700]);
        $all = $c->get("/api/finance/transactions?account_id={$a['id']}")['body'];
        Suite::same([4, 9000, -3500], [$all['total'], $all['income'], $all['expense']], 'totales sin contar transferencias');
        Suite::same('2026-03-21', $all['items'][0]['date'], 'más recientes primero');
        $march = $c->get("/api/finance/transactions?account_id={$a['id']}&from=2026-03-01&to=2026-03-31&type=expense")['body'];
        Suite::same(1, $march['total'], 'marzo, gastos');
        Suite::same(1, $c->get("/api/finance/transactions?account_id={$a['id']}&q=rappi")['body']['total'], 'búsqueda por beneficiario');
        Suite::same(1, $c->get("/api/finance/transactions?account_id={$a['id']}&q=" . urlencode('50%'))['body']['total'], 'el % de la búsqueda es literal');
        Suite::same(1, $c->get("/api/finance/transactions?account_id={$b['id']}&type=transfer")['body']['total'], 'solo transferencias');
        Suite::same(2, count($c->get("/api/finance/transactions?account_id={$a['id']}&limit=2")['body']['items']), 'límite');
        Suite::status(422, $c->get('/api/finance/transactions?type=nada'), 'tipo de filtro inválido');
        Suite::status(422, $c->get('/api/finance/transactions?account_id=abc'), 'id de filtro inválido');
    },
    'finanzas: borrar una cuenta borra sus movimientos y la otra pata de sus transferencias' => function () {
        $c = Suite::client();
        $a = Suite::account($c, ['opening_balance' => 1000]);
        $b = Suite::account($c);
        Suite::transaction($c, $a['id']);
        $t = $c->post('/api/finance/transactions', ['type' => 'transfer', 'account_id' => $a['id'], 'to_account_id' => $b['id'], 'date' => '2026-03-10', 'amount' => 300])['body'];
        Suite::status(200, $c->delete("/api/finance/accounts/{$a['id']}"));
        Suite::status(404, $c->get("/api/finance/transactions/{$t['id']}"), 'pata de la cuenta borrada');
        Suite::status(404, $c->get("/api/finance/transactions/{$t['transfer_peer_id']}"), 'pata de la otra cuenta');
        Suite::same(0, Suite::balance($c, $b['id']), 'la otra cuenta queda como estaba');
    },
    'finanzas: categorías, un solo nivel y tipo coherente' => function () {
        $c = Suite::member();
        $cats = $c->get('/api/finance/categories')['body'];
        $expense = array_values(array_filter($cats, fn ($x) => $x['kind'] === 'expense'))[0];
        $income = array_values(array_filter($cats, fn ($x) => $x['kind'] === 'income'))[0];
        $sub = $c->post('/api/finance/categories', ['name' => 'Gasolina', 'kind' => 'expense', 'parent_id' => $expense['id']]);
        Suite::status(200, $sub);
        Suite::status(422, $c->post('/api/finance/categories', ['name' => 'Nieta', 'parent_id' => $sub['body']['id']]), 'dos niveles');
        Suite::status(422, $c->post('/api/finance/categories', ['name' => 'Mal tipo', 'kind' => 'income', 'parent_id' => $expense['id']]), 'tipo distinto del padre');
        Suite::status(422, $c->put("/api/finance/categories/{$expense['id']}", ['parent_id' => $expense['id']]), 'ella misma como padre');
        Suite::status(422, $c->put("/api/finance/categories/{$expense['id']}", ['parent_id' => $income['id']]), 'padre de otro tipo y con hijos');
        $r = $c->put("/api/finance/categories/{$sub['body']['id']}", ['kind' => 'income', 'name' => 'Renombrada']);
        Suite::same(['expense', 'Renombrada'], [$r['body']['kind'], $r['body']['name']], 'el tipo no cambia');
    },
    'finanzas: borrar una categoría deja sus movimientos sin categoría' => function () {
        $c = Suite::member();
        $a = Suite::account($c);
        $cat = $c->post('/api/finance/categories', ['name' => 'Temporal', 'kind' => 'expense'])['body'];
        $t = Suite::transaction($c, $a['id'], ['category_id' => $cat['id']]);
        Suite::status(200, $c->delete("/api/finance/categories/{$cat['id']}"));
        Suite::same(null, $c->get("/api/finance/transactions/{$t['id']}")['body']['category_id'], 'sin categoría');
    },
    'finanzas: la posición de las cuentas no se repite con altas simultáneas' => function () {
        $c = Suite::member();
        $reqs = array_map(fn ($i) => ['POST', '/api/finance/accounts', ['name' => "C$i", 'opening_date' => '2026-01-01']], range(1, 8));
        foreach (Suite::parallel($c, $reqs) as $r) {
            Suite::status(200, $r, 'alta simultánea');
        }
        $positions = array_column($c->get('/api/finance/accounts')['body'], 'position');
        sort($positions);
        Suite::same(range(0, 7), $positions, 'posiciones consecutivas y sin repetir');
    },
    'finanzas: reordenar cuentas exige la lista completa' => function () {
        $c = Suite::member();
        $a = Suite::account($c);
        $b = Suite::account($c);
        $r = $c->put('/api/finance/accounts/order', ['ids' => [$b['id'], $a['id']]]);
        Suite::status(200, $r);
        Suite::same([$b['id'], $a['id']], array_column($r['body'], 'id'), 'nuevo orden');
        Suite::status(422, $c->put('/api/finance/accounts/order', ['ids' => [$a['id']]]), 'faltan cuentas');
        Suite::status(422, $c->put('/api/finance/accounts/order', ['ids' => [$a['id'], $a['id']]]), 'duplicadas');
    },
    'finanzas: exigen sesión y la cabecera anti-CSRF' => function () {
        Suite::status(401, Suite::anonymous()->get('/api/finance/accounts'), 'sin sesión');
        Suite::status(401, Suite::anonymous()->get('/api/finance/transactions'), 'sin sesión');
        $c = Suite::client();
        Suite::status(403, $c->request('POST', '/api/finance/accounts', ['name' => 'X', 'opening_date' => '2026-01-01'], []), 'sin cabecera');
    },
    'finanzas: borrar un usuario borra sus finanzas' => function () {
        $admin = Suite::client();
        $u = 'borrable' . random_int(100000, 999999);
        $created = $admin->post('/api/users', ['username' => $u, 'name' => 'B', 'email' => "$u@example.com", 'password' => 'clave-segura-1']);
        Suite::status(200, $created);
        $m = Suite::anonymous();
        Suite::status(200, $m->post('/api/auth/login', ['username' => $u, 'password' => 'clave-segura-1']));
        Suite::transaction($m, Suite::account($m)['id']);
        Suite::status(200, $admin->delete("/api/users/{$created['body']['id']}"));
    },
];
