<?php
declare(strict_types=1);

final class CategoryController
{
    private const KINDS = ['expense', 'income'];

    public static function index(): array
    {
        Finance::ensureCategories();
        return array_map([self::class, 'present'], Db::all(
            'SELECT * FROM fi_categories WHERE user_id = ? ORDER BY is_archived, kind, position, id',
            [Finance::userId()]
        ));
    }

    public static function store(array $p, array $in): array
    {
        $uid = Finance::userId();
        $parent = self::parent($in);
        $data = self::validate($in, $parent);
        $id = Db::transaction(function () use ($uid, $parent, $data) {
            Finance::lockUser();
            Db::run(
                'INSERT INTO fi_categories (user_id, parent_id, name, kind, color, rollover, is_archived, position) VALUES (?, ?, ?, ?, ?, ?, ?, ?)',
                [$uid, $parent['id'] ?? null, ...array_values($data), Db::nextPosition('fi_categories', 'user_id = ? AND kind = ?', [$uid, $data['kind']])]
            );
            return Db::insertId();
        });
        return self::find($id);
    }

    /** PUT parcial. El tipo (gasto o ingreso) no cambia una vez creada la categoría. */
    public static function update(array $p, array $in): array
    {
        $id = (int) $p['id'];
        $current = Finance::owned('fi_categories', $id, 'Categoría no encontrada');
        $in['kind'] = $current['kind'];
        $in += array_intersect_key($current, array_flip(['name', 'color', 'rollover', 'is_archived']));
        $parentId = array_key_exists('parent_id', $in) ? self::parent($in) : (Db::one('SELECT * FROM fi_categories WHERE id = ?', [$current['parent_id']]) ?: null);
        if ($parentId && (int) $parentId['id'] === $id) {
            throw new HttpError(422, 'Una categoría no puede ser su propia categoría padre');
        }
        if ($parentId && Db::one('SELECT id FROM fi_categories WHERE parent_id = ? LIMIT 1', [$id])) {
            throw new HttpError(422, 'Una categoría con subcategorías no puede pasar a ser subcategoría');
        }
        $data = self::validate($in, $parentId);
        Db::run(
            'UPDATE fi_categories SET parent_id = ?, name = ?, color = ?, rollover = ?, is_archived = ? WHERE id = ? AND user_id = ?',
            [$parentId['id'] ?? null, $data['name'], $data['color'], $data['rollover'], $data['is_archived'], $id, Finance::userId()]
        );
        return self::find($id);
    }

    /** Los movimientos de la categoría borrada quedan sin categoría (y sus subcategorías se borran con ella). */
    public static function destroy(array $p): void
    {
        $id = (int) $p['id'];
        Finance::owned('fi_categories', $id, 'Categoría no encontrada');
        Db::run('DELETE FROM fi_categories WHERE id = ? AND user_id = ?', [$id, Finance::userId()]);
    }

    public static function find(int $id): array
    {
        return self::present(Finance::owned('fi_categories', $id, 'Categoría no encontrada'));
    }

    /** La categoría padre (del mismo usuario y de primer nivel) o null. */
    private static function parent(array $in): ?array
    {
        $id = Finance::ownedId($in, 'parent_id', 'fi_categories', 'Categoría padre no encontrada');
        if ($id === null) {
            return null;
        }
        $parent = Finance::owned('fi_categories', $id);
        if ($parent['parent_id'] !== null) {
            throw new HttpError(422, 'Las categorías admiten un solo nivel de subcategorías');
        }
        return $parent;
    }

    /** @return array{name: string, kind: string, color: string, rollover: int, is_archived: int} */
    private static function validate(array $in, ?array $parent): array
    {
        $kind = Validate::enum($in, 'kind', self::KINDS, 'expense');
        if ($parent && $parent['kind'] !== $kind) {
            throw new HttpError(422, 'La subcategoría debe ser del mismo tipo que su categoría padre');
        }
        return [
            'name' => Validate::string($in, 'name', true, 100),
            'kind' => $kind,
            'color' => Validate::color($in, 'color'),
            'rollover' => empty($in['rollover']) ? 0 : 1,
            'is_archived' => empty($in['is_archived']) ? 0 : 1,
        ];
    }

    private static function present(array $row): array
    {
        foreach (['rollover', 'is_archived'] as $k) {
            $row[$k] = (int) $row[$k];
        }
        return $row;
    }
}
