<?php
declare(strict_types=1);

return [
    'reportes: flujo de caja por mes con ceros, sin transferencias' => function () {
        $c = Suite::member();
        $a = Suite::account($c);
        $b = Suite::account($c);
        Suite::transaction($c, $a['id'], ['type' => 'income', 'amount' => 900000, 'date' => '2026-01-05']);
        Suite::transaction($c, $a['id'], ['amount' => 200000, 'date' => '2026-01-20']);
        Suite::transaction($c, $a['id'], ['amount' => 50000, 'date' => '2026-03-02']);
        $c->post('/api/finance/transactions', ['type' => 'transfer', 'account_id' => $a['id'], 'to_account_id' => $b['id'], 'date' => '2026-01-25', 'amount' => 123456]);
        $r = $c->get('/api/finance/reports/cashflow?from=2026-01&to=2026-04');
        Suite::status(200, $r);
        Suite::same(
            [['2026-01', 900000, 200000], ['2026-02', 0, 0], ['2026-03', 0, 50000], ['2026-04', 0, 0]],
            array_map(fn ($m) => [$m['month'], $m['income'], $m['expense']], $r['body']['months']),
            'meses'
        );
    },
    'reportes: el rango se valida' => function () {
        $c = Suite::member();
        Suite::status(422, $c->get('/api/finance/reports/cashflow'), 'sin rango');
        Suite::status(422, $c->get('/api/finance/reports/cashflow?from=2026-05&to=2026-01'), 'invertido');
        Suite::status(422, $c->get('/api/finance/reports/cashflow?from=2020-01&to=2026-01'), 'demasiado largo');
        Suite::status(422, $c->get('/api/finance/reports/networth?from=2026-1&to=2026-02'), 'formato');
        Suite::status(200, $c->get('/api/finance/reports/cashflow?from=2026-01&to=2026-01'), 'un solo mes');
    },
    'reportes: gasto por categoría suma las subcategorías a su padre y separa lo que no tiene categoría' => function () {
        $c = Suite::member();
        $a = Suite::account($c);
        $parent = array_values(array_filter($c->get('/api/finance/categories')['body'], fn ($x) => $x['kind'] === 'expense' && $x['parent_id'] === null))[0];
        $child = $c->post('/api/finance/categories', ['name' => 'Hija', 'kind' => 'expense', 'parent_id' => $parent['id']])['body'];
        Suite::transaction($c, $a['id'], ['amount' => 30000, 'category_id' => $parent['id']]);
        Suite::transaction($c, $a['id'], ['amount' => 20000, 'category_id' => $child['id']]);
        Suite::transaction($c, $a['id'], ['amount' => 7000]);
        Suite::transaction($c, $a['id'], ['amount' => 99999, 'date' => '2025-01-01', 'category_id' => $parent['id']]);
        $r = $c->get('/api/finance/reports/categories?from=2026-03&to=2026-03');
        Suite::status(200, $r);
        Suite::same(1, count($r['body']['items']), 'un solo grupo');
        $g = $r['body']['items'][0];
        Suite::same([$parent['id'], 50000, 30000, 1, 20000], [$g['category_id'], $g['spent'], $g['own'], count($g['children']), $g['children'][0]['spent']], 'padre con hija');
        Suite::same([7000, 57000], [$r['body']['uncategorized'], $r['body']['total']], 'sin categoría y total');
    },
    'reportes: el patrimonio acumula por mes y respeta la fecha de apertura y las cuentas archivadas' => function () {
        $c = Suite::member();
        $a = Suite::account($c, ['opening_balance' => 100000, 'opening_date' => '2026-01-01']);
        $late = Suite::account($c, ['opening_balance' => 50000, 'opening_date' => '2026-03-01']);
        $old = Suite::account($c, ['opening_balance' => 777, 'opening_date' => '2026-01-01', 'is_archived' => true]);
        Suite::transaction($c, $a['id'], ['type' => 'income', 'amount' => 20000, 'date' => '2026-02-10']);
        Suite::transaction($c, $a['id'], ['amount' => 5000, 'date' => '2026-03-10']);
        Suite::transaction($c, $old['id'], ['amount' => 1, 'date' => '2026-02-10']);
        $r = $c->get('/api/finance/reports/networth?from=2026-01&to=2026-03');
        Suite::status(200, $r);
        Suite::same([100000, 120000, 165000], array_column($r['body']['months'], 'value'), 'patrimonio a fin de cada mes');
        $active = array_filter($c->get('/api/finance/accounts')['body'], fn ($x) => !$x['is_archived']);
        Suite::same(165000, array_sum(array_column($active, 'balance')), 'coincide con la suma de saldos de las cuentas activas');
    },
    'reportes: privados por usuario' => function () {
        $m = Suite::member();
        $other = Suite::member();
        Suite::transaction($m, Suite::account($m)['id'], ['amount' => 1000]);
        $r = $other->get('/api/finance/reports/cashflow?from=2026-03&to=2026-03');
        Suite::same(0, $r['body']['months'][0]['expense'], 'el otro usuario no ve el gasto');
        Suite::same(0, $other->get('/api/finance/reports/categories?from=2026-03&to=2026-03')['body']['total'], 'ni por categoría');
        Suite::same(0, $other->get('/api/finance/reports/networth?from=2026-03&to=2026-03')['body']['months'][0]['value'], 'ni el patrimonio');
    },
    'reportes: costo de un proyecto con y sin subproyectos, solo lo del usuario' => function () {
        $c = Suite::member();
        $other = Suite::member();
        $parent = Suite::project(Suite::client());
        $child = Suite::project(Suite::client(), $parent['id']);
        $a = Suite::account($c);
        $b = Suite::account($other);
        Suite::transaction($c, $a['id'], ['amount' => 40000, 'project_id' => $parent['id']]);
        Suite::transaction($c, $a['id'], ['amount' => 15000, 'project_id' => $child['id']]);
        Suite::transaction($c, $a['id'], ['type' => 'income', 'amount' => 5000, 'project_id' => $parent['id']]);
        Suite::transaction($other, $b['id'], ['amount' => 99999, 'project_id' => $parent['id']]);
        $own = $c->get("/api/finance/projects/{$parent['id']}/costs")['body'];
        Suite::same([2, 40000, 5000], [$own['count'], $own['expense'], $own['income']], 'solo el proyecto');
        $tree = $c->get("/api/finance/projects/{$parent['id']}/costs?include_children=1")['body'];
        Suite::same([3, 55000, 5000], [$tree['count'], $tree['expense'], $tree['income']], 'con subproyectos');
        Suite::status(404, $c->get('/api/finance/projects/99999999/costs'), 'proyecto inexistente');
        $filtered = $c->get("/api/finance/transactions?project_id={$parent['id']}")['body'];
        Suite::same(2, $filtered['total'], 'el filtro de movimientos por proyecto');
        $deep = $c->get("/api/finance/transactions?project_id={$parent['id']}&include_children=1")['body'];
        Suite::same([3, 40000 + 15000, 5000], [$deep['total'], -$deep['expense'], $deep['income']], 'el filtro con subproyectos y sus totales');
        Suite::same(1, $c->get("/api/finance/transactions?project_id={$child['id']}&include_children=1")['body']['total'], 'un subproyecto sin hijos solo trae lo suyo');
        Suite::same(1, $other->get("/api/finance/transactions?project_id={$parent['id']}&include_children=1")['body']['total'], 'el otro usuario solo ve su propio movimiento');
        Suite::status(422, $c->get('/api/finance/transactions?project_id=abc'), 'id inválido');
        Suite::same(0, $c->get('/api/finance/transactions?project_id=99999999&include_children=1')['body']['total'], 'proyecto inexistente: sin movimientos');
    },
    'borrar un proyecto: conserva los movimientos sin proyecto o los elimina solo si se pide, y nunca toca los ajenos' => function () {
        $c = Suite::member();
        $other = Suite::member();
        $keep = Suite::project(Suite::client());
        $drop = Suite::project(Suite::client());
        $child = Suite::project(Suite::client(), $drop['id']);
        $a = Suite::account($c);
        $b = Suite::account($other);
        Suite::transaction($c, $a['id'], ['amount' => 1000, 'project_id' => $keep['id']]);
        Suite::transaction($c, $a['id'], ['amount' => 2000, 'project_id' => $drop['id']]);
        Suite::transaction($c, $a['id'], ['amount' => 3000, 'project_id' => $child['id']]);
        Suite::transaction($other, $b['id'], ['amount' => 9000, 'project_id' => $drop['id']]);
        $before = $c->get("/api/finance/accounts/{$a['id']}")['body']['balance'];
        Suite::status(200, $c->delete("/api/projects/{$keep['id']}"), 'sin finance=delete');
        Suite::same($before, $c->get("/api/finance/accounts/{$a['id']}")['body']['balance'], 'el saldo no cambia al borrar el proyecto');
        Suite::same(3, $c->get('/api/finance/transactions')['body']['total'], 'los movimientos se conservan');
        Suite::status(200, $c->delete("/api/projects/{$drop['id']}?finance=delete"), 'con finance=delete');
        Suite::same(1, $c->get('/api/finance/transactions')['body']['total'], 'se eliminan los del proyecto y su subproyecto');
        Suite::same(1, $other->get('/api/finance/transactions')['body']['total'], 'los del otro usuario siguen');
    },
];
