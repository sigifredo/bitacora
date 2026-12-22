<?php
declare(strict_types=1);

final class Router
{
    /** Tamaño máximo del cuerpo de una petición (bytes); una descripción de 65 000 emojis escapada como JSON ocupa unos 780 KB. */
    private const MAX_BODY = 2_097_152;

    /** @var array<int, array{string, string, callable}> */
    private array $routes = [];

    public function add(string $method, string $pattern, callable $handler): void
    {
        $regex = '#^' . preg_replace('#\{(\w+)\}#', '(?P<$1>[^/]+)', $pattern) . '$#';
        $this->routes[] = [$method, $regex, $handler];
    }

    public function dispatch(string $method, string $path): void
    {
        $allowed = [];
        foreach ($this->routes as [$m, $regex, $handler]) {
            if (!preg_match($regex, $path, $matches)) {
                continue;
            }
            if ($m !== $method) {
                $allowed[] = $m;
                continue;
            }
            $params = array_filter($matches, 'is_string', ARRAY_FILTER_USE_KEY);
            $result = $handler($params, self::body());
            self::json($result === null ? ['ok' => true] : $result);
            return;
        }
        if ($allowed) {
            header('Allow: ' . implode(', ', array_unique($allowed)));
            throw new HttpError(405, 'Método no permitido');
        }
        throw new HttpError(404, 'Ruta no encontrada');
    }

    /** Parámetro de la cadena de consulta (`?clave=valor`), o null si no viene o no es un texto. */
    public static function query(string $key): ?string
    {
        return isset($_GET[$key]) && is_string($_GET[$key]) ? $_GET[$key] : null;
    }

    public static function body(): array
    {
        $raw = file_get_contents('php://input', false, null, 0, self::MAX_BODY + 1);
        if ($raw === false || $raw === '') {
            return [];
        }
        if (strlen($raw) > self::MAX_BODY) {
            throw new HttpError(413, 'Petición demasiado grande');
        }
        $data = json_decode($raw, true);
        if (!is_array($data)) {
            throw new HttpError(400, 'JSON inválido');
        }
        return $data;
    }

    /** Se codifica antes de emitir nada: si falla, el llamador responde un 500 limpio en lugar de un cuerpo vacío con el estado ya enviado. */
    public static function json(mixed $data, int $status = 200): void
    {
        $body = json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES | JSON_INVALID_UTF8_SUBSTITUTE | JSON_THROW_ON_ERROR);
        http_response_code($status);
        header('Content-Type: application/json; charset=utf-8');
        echo $body;
    }
}
