<?php
declare(strict_types=1);

final class Validate
{
    /** Texto recortado; el límite `$max` se mide en caracteres sobre el valor ya recortado. */
    public static function string(array $in, string $key, bool $required = true, int $max = 255): ?string
    {
        $v = $in[$key] ?? null;
        if ($v !== null && !is_string($v)) {
            throw new HttpError(422, "El campo '$key' es inválido");
        }
        $v = $v === null ? '' : trim($v);
        if ($v === '') {
            if ($required) {
                throw new HttpError(422, "El campo '$key' es obligatorio");
            }
            return null;
        }
        if (mb_strlen($v) > $max) {
            throw new HttpError(422, "El campo '$key' es inválido");
        }
        return $v;
    }

    public static function enum(array $in, string $key, array $allowed, string $default): string
    {
        $v = $in[$key] ?? $default;
        if (!in_array($v, $allowed, true)) {
            throw new HttpError(422, "El campo '$key' es inválido");
        }
        return $v;
    }

    public static function date(array $in, string $key): ?string
    {
        $v = $in[$key] ?? null;
        if ($v === null || $v === '') {
            return null;
        }
        $d = is_string($v) ? DateTime::createFromFormat('Y-m-d', $v) : false;
        if (!$d || $d->format('Y-m-d') !== $v) {
            throw new HttpError(422, "El campo '$key' debe tener formato YYYY-MM-DD");
        }
        return $v;
    }

    public static function color(array $in, string $key, string $default = '#64748b'): string
    {
        $v = $in[$key] ?? $default;
        if (!is_string($v) || !preg_match('/^#[0-9a-fA-F]{6}$/', $v)) {
            throw new HttpError(422, "El campo '$key' debe ser un color #RRGGBB");
        }
        return $v;
    }

    /** Importe en centavos: entero JSON (nunca decimal ni texto), con signo, de hasta 10^13 centavos en valor absoluto. */
    public static function money(array $in, string $key, bool $allowNegative = true): int
    {
        $v = $in[$key] ?? null;
        if (!is_int($v) || abs($v) > 10_000_000_000_000 || (!$allowNegative && $v < 0)) {
            throw new HttpError(422, "El campo '$key' debe ser un importe entero en centavos");
        }
        return $v;
    }

    /** Importe opcional: ausente o null da null. */
    public static function moneyOrNull(array $in, string $key): ?int
    {
        return ($in[$key] ?? null) === null ? null : self::money($in, $key);
    }

    /** Entero entre `$min` y `$max`; ausente o null da null. */
    public static function int(array $in, string $key, int $min, int $max): ?int
    {
        $v = $in[$key] ?? null;
        if ($v === null) {
            return null;
        }
        if (!is_int($v) || $v < $min || $v > $max) {
            throw new HttpError(422, "El campo '$key' debe ser un entero entre $min y $max");
        }
        return $v;
    }

    /** Id de una fila: entero JSON mayor que 0 (nunca texto, que `(int)` convertiría en 0). Ausente o null da null, salvo con `$required`. */
    public static function id(array $in, string $key, bool $required = false): ?int
    {
        $v = $in[$key] ?? null;
        if ($v === null) {
            if ($required) {
                throw new HttpError(422, "El campo '$key' es obligatorio");
            }
            return null;
        }
        if (!is_int($v) || $v < 1) {
            throw new HttpError(422, "El campo '$key' es inválido");
        }
        return $v;
    }

    /** Lista (sin claves) de ids enteros mayores que 0, como la que reciben los reordenamientos; `$what` completa el mensaje de error. */
    public static function idList(array $in, string $key, string $what): array
    {
        $v = $in[$key] ?? null;
        if (!is_array($v) || !array_is_list($v) || array_filter($v, fn ($id) => !is_int($id) || $id < 1)) {
            throw new HttpError(422, "El campo '$key' debe ser una lista de ids de $what");
        }
        return $v;
    }

    /** Mes `YYYY-MM`. */
    public static function month(string $v, string $key = 'month'): string
    {
        if (!preg_match('/^\d{4}-(0[1-9]|1[0-2])$/', $v)) {
            throw new HttpError(422, "El campo '$key' debe tener formato YYYY-MM");
        }
        return $v;
    }
}
