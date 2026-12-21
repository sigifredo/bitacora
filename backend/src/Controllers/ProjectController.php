<?php
declare(strict_types=1);

final class ProjectController
{
    private const STATUSES = ['active', 'paused', 'completed', 'archived'];

    private const DEFAULT_PHASES = [
        ['Pendiente', '#64748b', 0],
        ['En curso', '#3b82f6', 0],
        ['En revisión', '#f59e0b', 0],
        ['Hecho', '#22c55e', 1],
    ];

    public static function index(): array
    {
        return self::withCounts(Db::all('SELECT * FROM projects ORDER BY parent_id, position, name'));
    }

    public static function show(array $p): array
    {
        return self::find((int) $p['id']);
    }

    public static function store(array $p, array $in): array
    {
        $data = self::validated($in);
        $id = Db::transaction(function () use ($data) {
            $pos = self::nextSiblingPosition($data['parent_id']);
            Db::run(
                'INSERT INTO projects (parent_id, name, description, status, start_date, due_date, position)
                 VALUES (?, ?, ?, ?, ?, ?, ?)',
                [$data['parent_id'], $data['name'], $data['description'], $data['status'],
                    $data['start_date'], $data['due_date'], $pos]
            );
            $id = Db::insertId();
            self::seedPhases($id, $data['parent_id']);
            return $id;
        });
        return self::find($id);
    }

    public static function update(array $p, array $in): array
    {
        $id = (int) $p['id'];
        $requested = is_int($in['parent_id'] ?? null) ? $in['parent_id'] : null;
        Db::transaction(function () use ($id, $in, $requested) {
            // Lo primero de la transacción (MariaDB 11 rechaza bloquear una fila que cambió después de la instantánea): el proyecto y el
            // padre pedido, en orden de id para que dos reubicaciones cruzadas no se interbloqueen. Lo que se lee después ya ve a la otra confirmada.
            $lock = array_values(array_unique(array_filter([$id, $requested])));
            sort($lock);
            $found = array_map('intval', array_column(Db::all(
                'SELECT id FROM projects WHERE id IN (' . implode(',', array_fill(0, count($lock), '?')) . ') ORDER BY id FOR UPDATE',
                $lock
            ), 'id'));
            if (array_diff($lock, $found)) {
                throw new HttpError(404, 'Proyecto no encontrado');
            }
            $current = Db::one('SELECT * FROM projects WHERE id = ?', [$id]);
            // PUT parcial: los campos ausentes conservan su valor y un `null` explícito vacía los que admiten nulo.
            $data = self::validated($in + array_intersect_key($current, array_flip(['parent_id', 'name', 'description', 'status', 'start_date', 'due_date'])));
            if ($data['parent_id'] !== null && in_array($data['parent_id'], self::subtreeIds($id), true)) {
                throw new HttpError(422, 'Un proyecto no puede ser hijo de sí mismo ni de sus descendientes');
            }
            // Al cambiar de padre pasa al final de sus nuevos hermanos; con el mismo padre conserva su posición.
            $pos = $data['parent_id'] === $current['parent_id'] ? (int) $current['position'] : self::nextSiblingPosition($data['parent_id']);
            Db::run(
                'UPDATE projects SET parent_id = ?, name = ?, description = ?, status = ?, start_date = ?, due_date = ?, position = ?
                 WHERE id = ?',
                [$data['parent_id'], $data['name'], $data['description'], $data['status'],
                    $data['start_date'], $data['due_date'], $pos, $id]
            );
        });
        return self::find($id);
    }

    public static function destroy(array $p): void
    {
        $id = (int) $p['id'];
        self::assertExists($id);
        // Por defecto los movimientos del usuario atribuidos al proyecto (y sus subproyectos) se conservan sin proyecto (ON DELETE SET NULL);
        // con `?finance=delete` se eliminan también, solo los del usuario actual y con la otra pata de cada transferencia.
        if (Router::query('finance') === 'delete') {
            $ids = self::subtreeIds($id);
            $in = implode(',', array_fill(0, count($ids), '?'));
            Db::transaction(function () use ($id, $ids, $in) {
                $rows = Db::all("SELECT id, transfer_peer_id FROM fi_transactions WHERE user_id = ? AND project_id IN ($in)", [Finance::userId(), ...$ids]);
                $del = [];
                foreach ($rows as $r) {
                    $del[(int) $r['id']] = true;
                    if ($r['transfer_peer_id'] !== null) {
                        $del[(int) $r['transfer_peer_id']] = true;
                    }
                }
                if ($del) {
                    $keys = array_keys($del);
                    Db::run('DELETE FROM fi_transactions WHERE user_id = ? AND id IN (' . implode(',', array_fill(0, count($keys), '?')) . ')', [Finance::userId(), ...$keys]);
                }
                Db::run('DELETE FROM projects WHERE id = ?', [$id]);
            });
            return;
        }
        Db::run('DELETE FROM projects WHERE id = ?', [$id]);
    }

    /** Ids del proyecto y de todos sus descendientes (el propio proyecto siempre va primero, aunque no exista). */
    public static function subtreeIds(int $id): array
    {
        $ids = array_map('intval', array_column(Db::all(
            'WITH RECURSIVE tree (id) AS (SELECT id FROM projects WHERE id = ? UNION ALL SELECT c.id FROM projects c JOIN tree ON c.parent_id = tree.id) SELECT id FROM tree',
            [$id]
        ), 'id'));
        return $ids ?: [$id];
    }

    /** El proyecto con sus recuentos de tareas (ver `withCounts`); 404 si no existe. */
    public static function find(int $id): array
    {
        $ids = self::subtreeIds($id);
        $rows = Db::all('SELECT * FROM projects WHERE id IN (' . implode(',', array_fill(0, count($ids), '?')) . ')', $ids);
        foreach (self::withCounts($rows) as $row) {
            if ((int) $row['id'] === $id) {
                return $row;
            }
        }
        throw new HttpError(404, 'Proyecto no encontrado');
    }

    /** Solo comprueba que el proyecto existe (404 si no): para quien no necesita sus datos ni sus recuentos. */
    public static function assertExists(int $id): void
    {
        if (!Db::one('SELECT id FROM projects WHERE id = ?', [$id])) {
            throw new HttpError(404, 'Proyecto no encontrado');
        }
    }

    /**
     * Añade a cada proyecto de `$rows` (que debe incluir a todos sus descendientes, o el árbol entero) `task_count`/`done_count`, con
     * las tareas directas, y `total_task_count`/`total_done_count`, que suman también las de sus descendientes. Una tarea cuenta como
     * terminada si su fase está cerrada. Son dos consultas planas y el acumulado se hace en memoria subiendo por `parent_id`.
     */
    private static function withCounts(array $rows): array
    {
        if (!$rows) {
            return [];
        }
        $byId = array_column($rows, null, 'id');
        $marks = implode(',', array_fill(0, count($byId), '?'));
        $own = Db::all(
            "SELECT t.project_id, COUNT(*) AS n, COUNT(CASE WHEN f.is_closed = 1 THEN 1 END) AS done
             FROM tasks t JOIN phases f ON f.id = t.phase_id WHERE t.project_id IN ($marks) GROUP BY t.project_id",
            array_keys($byId)
        );
        $count = array_fill_keys(array_keys($byId), ['own' => [0, 0], 'total' => [0, 0]]);
        foreach ($own as $r) {
            $n = (int) $r['n'];
            $done = (int) $r['done'];
            $count[(int) $r['project_id']]['own'] = [$n, $done];
            // Sube hasta la raíz de lo recibido; el límite evita un bucle si los datos tuvieran un ciclo.
            for ($cur = (int) $r['project_id'], $guard = count($byId); isset($byId[$cur]) && $guard-- > 0; $cur = (int) $byId[$cur]['parent_id']) {
                $count[$cur]['total'][0] += $n;
                $count[$cur]['total'][1] += $done;
            }
        }
        return array_map(fn ($row) => $row + [
            'task_count' => $count[$row['id']]['own'][0],
            'done_count' => $count[$row['id']]['own'][1],
            'total_task_count' => $count[$row['id']]['total'][0],
            'total_done_count' => $count[$row['id']]['total'][1],
        ], $rows);
    }

    /**
     * Posición al final de los hijos de `$parentId` (o de las raíces). Se bloquea al padre, o a las raíces, para que
     * dos operaciones simultáneas no calculen la misma; debe llamarse dentro de una transacción.
     */
    private static function nextSiblingPosition(?int $parentId): int
    {
        if ($parentId === null) {
            Db::all('SELECT id FROM projects WHERE parent_id IS NULL FOR UPDATE');
            return Db::nextPosition('projects', 'parent_id IS NULL');
        }
        if (!Db::one('SELECT id FROM projects WHERE id = ? FOR UPDATE', [$parentId])) {
            throw new HttpError(404, 'Proyecto no encontrado');
        }
        return Db::nextPosition('projects', 'parent_id = ?', [$parentId]);
    }

    private static function validated(array $in): array
    {
        $parent = $in['parent_id'] ?? null;
        if ($parent !== null && $parent !== '' && !is_int($parent)) {
            throw new HttpError(422, "El campo 'parent_id' es inválido");
        }
        return [
            'parent_id' => $parent === '' ? null : $parent,
            'name' => Validate::string($in, 'name', true, 200),
            'description' => Validate::string($in, 'description', false, 65000),
            'status' => Validate::enum($in, 'status', self::STATUSES, 'active'),
            'start_date' => Validate::date($in, 'start_date'),
            'due_date' => Validate::date($in, 'due_date'),
        ];
    }

    /** Un subproyecto hereda las fases del padre; un proyecto raíz recibe las predeterminadas. */
    private static function seedPhases(int $projectId, ?int $parentId): void
    {
        $phases = $parentId !== null
            ? array_map(
                fn ($r) => [$r['name'], $r['color'], (int) $r['is_closed']],
                Db::all('SELECT name, color, is_closed FROM phases WHERE project_id = ? ORDER BY position', [$parentId])
            )
            : self::DEFAULT_PHASES;
        if (!$phases) {
            $phases = self::DEFAULT_PHASES;
        }
        foreach ($phases as $i => [$name, $color, $closed]) {
            Db::run(
                'INSERT INTO phases (project_id, name, color, position, is_closed) VALUES (?, ?, ?, ?, ?)',
                [$projectId, $name, $color, $i, $closed]
            );
        }
    }
}
