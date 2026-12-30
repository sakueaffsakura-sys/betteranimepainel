<?php
declare(strict_types=1);

/*
 * Better Anime — entrada única do site, do painel (/admin) e da API (/api).
 * O .htaccess manda todos os endereços para cá.
 */

if (!is_file(__DIR__ . '/.env')) {
    header('Location: instalar.php');
    exit;
}

require __DIR__ . '/app/bootstrap.php';
require BA_APP . '/icons.php';

use BA\Auth;
use BA\Router;
use BA\Session;
use BA\Settings;
use BA\View;

$path = (string) parse_url($_SERVER['REQUEST_URI'] ?? '/', PHP_URL_PATH);
$prefix = rtrim((string) parse_url(base_url(), PHP_URL_PATH), '/');
if ($prefix !== '' && str_starts_with($path, $prefix)) {
    $path = substr($path, strlen($prefix)) ?: '/';
}
$method = $_SERVER['REQUEST_METHOD'] ?? 'GET';

// Cabeçalhos de segurança.
header('X-Content-Type-Options: nosniff');
header('Referrer-Policy: strict-origin-when-cross-origin');
header('Permissions-Policy: camera=(), geolocation=(), microphone=(self)');
if (!str_starts_with($path, '/api/pcloud/')) {
    header('X-Frame-Options: SAMEORIGIN');
}

// Vídeo do pCloud: sem sessão (vários pedaços ao mesmo tempo não podem esperar a sessão uns dos outros).
$noSession = str_starts_with($path, '/api/pcloud/') || $path === '/api/mp/webhook' || $path === '/cron' || str_starts_with($path, '/api/app/');
if (!$noSession) {
    Session::start();
}

$router = new Router();
require BA_APP . '/routes/api.php';
require BA_APP . '/routes/admin.php';
require BA_APP . '/routes/account.php';
require BA_APP . '/routes/site.php';

// Dados que toda página usa.
if (!$noSession && !str_starts_with($path, '/api/')) {
    $u = Auth::user();
    View::share('me', $u);
    View::share('path', $path);
    View::markReady();
    // Manutenção: só a equipe navega (login e painel continuam abertos).
    if (Settings::get('maintenance') && !Auth::staff() && !preg_match('#^/(login|sair|admin)#', $path)) {
        http_response_code(503);
        header('Retry-After: 600');
        View::show('pages/maintenance', [], ['title' => 'Manutenção', 'layout' => 'bare']);
    }
}

$router->dispatch($method === 'HEAD' ? 'GET' : $method, $path);
