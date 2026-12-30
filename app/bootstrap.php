<?php
declare(strict_types=1);

if (defined('BA_ROOT')) {
    return; // já carregado (ex.: /cron chamado pelo index.php)
}

/*
 * Better Anime — inicialização comum (site, painel, API e cron).
 * Lê o .env, liga o banco sob demanda, configura erros, fuso e sessão.
 */

define('BA_ROOT', dirname(__DIR__));
define('BA_APP', __DIR__);
define('BA_STORAGE', BA_ROOT . '/storage');
define('BA_VERSION', '1.0.0');

if (PHP_VERSION_ID < 80100) {
    http_response_code(500);
    exit('O Better Anime precisa do PHP 8.1 ou mais novo (este servidor tem ' . PHP_VERSION . '). Troque a versão no cPanel em "Selecionar versão do PHP".');
}

spl_autoload_register(static function (string $class): void {
    if (!str_starts_with($class, 'BA\\')) {
        return;
    }
    $file = BA_APP . '/src/' . str_replace('\\', '/', substr($class, 3)) . '.php';
    if (is_file($file)) {
        require $file;
    }
});

require BA_APP . '/helpers.php';

BA\Env::load(BA_ROOT . '/.env');

$debug = BA\Env::bool('APP_DEBUG', false);
error_reporting(E_ALL);
ini_set('display_errors', $debug ? '1' : '0');
ini_set('log_errors', '1');
@mkdir(BA_STORAGE . '/logs', 0750, true);
ini_set('error_log', BA_STORAGE . '/logs/php-' . gmdate('Y-m') . '.log');

date_default_timezone_set('UTC'); // o banco guarda UTC; a tela converte com local_time()
mb_internal_encoding('UTF-8');

set_exception_handler(static function (Throwable $e) use ($debug): void {
    error_log('[BA] ' . get_class($e) . ': ' . $e->getMessage() . ' em ' . $e->getFile() . ':' . $e->getLine() . "\n" . $e->getTraceAsString());
    if (PHP_SAPI === 'cli') {
        fwrite(STDERR, $e->getMessage() . "\n");
        exit(1);
    }
    if (!headers_sent()) {
        http_response_code(500);
    }
    if (is_api_request()) {
        if (!headers_sent()) {
            header('Content-Type: application/json; charset=utf-8');
        }
        echo json_encode(['error' => 'Erro interno. Tente de novo em instantes.'] + ($debug ? ['debug' => $e->getMessage()] : []));
        return;
    }
    $msg = $debug ? $e->getMessage() . ' (' . basename($e->getFile()) . ':' . $e->getLine() . ')' : '';
    echo error_page_html(500, 'Algo deu errado', 'Tivemos um problema para abrir esta página. Tente de novo em instantes.', $msg);
});
