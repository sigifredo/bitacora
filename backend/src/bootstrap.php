<?php
declare(strict_types=1);

// Arranque común (API, pruebas y scripts de bin/): autoload de clases, `.env` y zona horaria.
// Sin Composer: cada clase vive en `src/{Clase}.php` o `src/Controllers/{Clase}.php`.
spl_autoload_register(static function (string $class): void {
    if (!preg_match('/^\w+$/', $class)) {
        return;
    }
    foreach (['', 'Controllers/'] as $dir) {
        $file = __DIR__ . "/$dir$class.php";
        if (is_file($file)) {
            require_once $file;
            return;
        }
    }
});

Db::loadEnvFile(dirname(__DIR__) . '/.env');

// Las fechas «de hoy» y el mes actual que calcula el servidor salen de esta zona, no de la del php.ini del hosting (casi siempre UTC).
$timezone = Db::env('APP_TIMEZONE', 'America/Bogota');
date_default_timezone_set(in_array($timezone, timezone_identifiers_list(), true) ? $timezone : 'America/Bogota');
unset($timezone);
