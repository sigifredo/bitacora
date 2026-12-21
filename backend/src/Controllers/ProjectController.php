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

    /**
     * `task_count`/`done_count` cuentan solo las tareas directas del proyecto; `total_*` incluyen las de todos sus
     * descendientes. `tree` es la clausura (raíz, descendiente) del árbol de proyectos.
     */
    private const SELECT_TEMPLATE = 'WITH RECURSIVE tree (root_id, id) AS (
            SELECT id, id FROM projects %s
            UNION ALL
            SELECT tree.root_id, c.id FROM projects c JOIN tree ON c.parent_id = tree.id
        ),
        agg (root_id, task_count, done_count, total_task_count, total_done_count) AS (
            SELECT tree.root_id,
                COUNT(CASE WHEN tree.id = tree.root_id THEN 1 END),
                COUNT(CASE WHEN tree.id = tree.root_id AND f.is_closed = 1 THEN 1 END),
                COUNT(*),
                COUNT(CASE WHEN f.is_closed = 1 THEN 1 END)
            FROM tree
            JOIN tasks t ON t.project_id = tree.id
            JOIN phases f ON f.id = t.phase_id
            GROUP BY tree.root_id
        )
        SELECT p.*,
            COALESCE(agg.task_count, 0) AS task_count,
            COALESCE(agg.done_count, 0) AS done_count,
            COALESCE(agg.total_task_count, 0) AS total_task_count,
            COALESCE(agg.total_done_count, 0) AS total_done_count
        FROM projects p
        LEFT JOIN agg ON agg.root_id = p.id';

    /** Con `$single` el CTE parte solo del proyecto pedido (dos parámetros `id`) en lugar de todo el árbol. */
    private static function select(bool $single = false): string
    {
        return sprintf(self::SELECT_TEMPLATE, $single ? 'WHERE id = ?' : '') . ($single ? ' WHERE p.id = ?' : '');
    }

    public static function index(): array
    {
        return Db::all(self::select() . ' ORDER BY p.parent_id, p.position, p.name');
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
        $current = self::find($id);
        // PUT parcial: los campos ausentes conservan su valor y un `null` explícito vacía los que admiten nulo.
        $data = self::validated($in + array_intersect_key($current, array_flip(['parent_id', 'name', 'description', 'status', 'start_date', 'due_date'])));
        if ($data['parent_id'] !== null) {
            self::find($data['parent_id']);
            if (self::isDescendantOrSelf($data['parent_id'], $id)) {
                throw new HttpError(422, 'Un proyecto no puede ser hijo de sí mismo ni de sus descendientes');
            }
        }
        Db::transaction(function () use ($id, $current, $data) {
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
        self::find($id);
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

    public static function find(int $id): array
    {
        $row = Db::one(self::select(true), [$id, $id]);
        if (!$row) {
            throw new HttpError(404, 'Proyecto no encontrado');
        }
        return $row;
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

    private static function isDescendantOrSelf(int $candidate, int $ancestor): bool
    {
        for ($cur = $candidate, $guard = 0; $cur !== null && $guard < 1000; $guard++) {
            if ($cur === $ancestor) {
                return true;
            }
            $row = Db::one('SELECT parent_id FROM projects WHERE id = ?', [$cur]);
            $cur = $row && $row['parent_id'] !== null ? (int) $row['parent_id'] : null;
        }
        return false;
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
