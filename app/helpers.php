<?php
declare(strict_types=1);

use BA\Auth;
use BA\Csrf;
use BA\Env;
use BA\Settings;

/** Escapa texto para HTML. */
function e(mixed $v): string
{
    return htmlspecialchars((string) ($v ?? ''), ENT_QUOTES | ENT_SUBSTITUTE, 'UTF-8');
}

/** Endereço base do site (sem barra no fim). */
function base_url(): string
{
    static $base = null;
    if ($base !== null) {
        return $base;
    }
    $env = rtrim((string) Env::get('APP_URL', ''), '/');
    if ($env !== '') {
        return $base = $env;
    }
    $https = (!empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off') || (($_SERVER['HTTP_X_FORWARDED_PROTO'] ?? '') === 'https');
    $host = $_SERVER['HTTP_HOST'] ?? 'localhost';
    $dir = rtrim(str_replace('\\', '/', dirname($_SERVER['SCRIPT_NAME'] ?? '/')), '/');
    return $base = ($https ? 'https' : 'http') . '://' . $host . $dir;
}

/** Caminho do site a partir da raiz (funciona também se o site ficar numa subpasta). */
function url(string $path = '/', array $query = []): string
{
    static $prefix = null;
    if ($prefix === null) {
        $prefix = rtrim((string) parse_url(base_url(), PHP_URL_PATH), '/');
    }
    $q = $query ? '?' . http_build_query(array_filter($query, static fn($v) => $v !== null && $v !== '')) : '';
    return $prefix . '/' . ltrim($path, '/') . ($q === '?' ? '' : $q);
}

function abs_url(string $path = '/', array $query = []): string
{
    $origin = preg_replace('#^(https?://[^/]+).*$#', '$1', base_url());
    return $origin . url($path, $query);
}

/** Arquivo estático com versão (o navegador baixa de novo quando o arquivo muda). */
function asset(string $path): string
{
    $file = BA_ROOT . '/assets/' . ltrim($path, '/');
    $v = is_file($file) ? (string) filemtime($file) : BA_VERSION;
    return url('assets/' . ltrim($path, '/')) . '?v=' . $v;
}

function redirect(string $to, int $code = 302): never
{
    if (!preg_match('#^https?://#', $to)) {
        $to = str_starts_with($to, '/') && !str_starts_with($to, url('/')) ? url($to) : $to;
    }
    header('Location: ' . $to, true, $code);
    exit;
}

/** Volta para uma página interna do site (nunca para outro domínio). */
function safe_next(?string $next, string $fallback = '/'): string
{
    $next = (string) $next;
    if ($next === '' || !str_starts_with($next, '/') || str_starts_with($next, '//') || str_contains($next, "\\")) {
        return $fallback;
    }
    return $next;
}

function json_out(mixed $data, int $status = 200, array $headers = []): never
{
    http_response_code($status);
    header('Content-Type: application/json; charset=utf-8');
    header('Cache-Control: no-store');
    foreach ($headers as $k => $v) {
        header("$k: $v");
    }
    echo json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

function json_error(string $message, int $status = 400): never
{
    json_out(['error' => $message], $status);
}

function is_api_request(): bool
{
    $uri = $_SERVER['REQUEST_URI'] ?? '';
    return str_contains($uri, '/api/') || (($_SERVER['HTTP_ACCEPT'] ?? '') === 'application/json');
}

function is_post(): bool
{
    return ($_SERVER['REQUEST_METHOD'] ?? 'GET') === 'POST';
}

/** Lê campo do formulário (POST) já sem espaços nas pontas. */
function input(string $key, string $default = ''): string
{
    $v = $_POST[$key] ?? $default;
    return is_string($v) ? trim($v) : $default;
}

function query(string $key, string $default = ''): string
{
    $v = $_GET[$key] ?? $default;
    return is_string($v) ? trim($v) : $default;
}

/** Corpo JSON de um pedido do JavaScript do site. */
function json_body(): array
{
    static $body = null;
    if ($body !== null) {
        return $body;
    }
    $raw = file_get_contents('php://input', false, null, 0, 262144) ?: '';
    $data = json_decode($raw, true);
    return $body = is_array($data) ? $data : [];
}

function flash(string $type, string $message): void
{
    $_SESSION['_flash'][] = ['type' => $type, 'message' => $message];
}

function take_flashes(): array
{
    $f = $_SESSION['_flash'] ?? [];
    unset($_SESSION['_flash']);
    return $f;
}

/** Guarda os campos do formulário para reabrir preenchido depois de um erro. */
function remember_old(array $fields): void
{
    $_SESSION['_old'] = array_intersect_key($_POST, array_flip($fields));
}

function old(string $key, string $default = ''): string
{
    $v = $_SESSION['_old'][$key] ?? $default;
    return is_string($v) ? $v : $default;
}

function clear_old(): void
{
    unset($_SESSION['_old']);
}

function csrf_field(): string
{
    return '<input type="hidden" name="_csrf" value="' . e(Csrf::token()) . '">';
}

function now_utc(): string
{
    return gmdate('Y-m-d H:i:s');
}

function app_tz(): DateTimeZone
{
    static $tz = null;
    return $tz ??= new DateTimeZone((string) Env::get('APP_TIMEZONE', 'America/Sao_Paulo'));
}

/** Data do banco (UTC) no fuso do site. */
function local_time(?string $utc, string $format = 'd/m/Y H:i'): string
{
    if (!$utc) {
        return '';
    }
    try {
        $d = new DateTimeImmutable($utc, new DateTimeZone('UTC'));
        return $d->setTimezone(app_tz())->format($format);
    } catch (Throwable) {
        return '';
    }
}

/** "agora", "há 5 min", "há 2 h", "ontem", "12/03". */
function time_ago(?string $utc): string
{
    if (!$utc) {
        return '';
    }
    $t = strtotime($utc . ' UTC');
    if (!$t) {
        return '';
    }
    $s = time() - $t;
    return match (true) {
        $s < 60 => 'agora',
        $s < 3600 => 'há ' . intdiv($s, 60) . ' min',
        $s < 86400 => 'há ' . intdiv($s, 3600) . ' h',
        $s < 172800 => 'ontem',
        $s < 604800 => 'há ' . intdiv($s, 86400) . ' dias',
        default => local_time($utc, 'd/m/Y'),
    };
}

function client_ip(): string
{
    // Atrás do proxy do cPanel/Cloudflare o IP real vem nestes cabeçalhos (só se o .env permitir).
    if (Env::bool('TRUST_PROXY', false)) {
        foreach (['HTTP_CF_CONNECTING_IP', 'HTTP_X_REAL_IP', 'HTTP_X_FORWARDED_FOR'] as $h) {
            if (!empty($_SERVER[$h])) {
                $ip = trim(explode(',', (string) $_SERVER[$h])[0]);
                if (filter_var($ip, FILTER_VALIDATE_IP)) {
                    return $ip;
                }
            }
        }
    }
    return (string) ($_SERVER['REMOTE_ADDR'] ?? '0.0.0.0');
}

/** Texto aleatório seguro (letras e números). */
function random_code(int $len, string $alphabet = 'abcdefghijklmnopqrstuvwxyz0123456789'): string
{
    $out = '';
    $max = strlen($alphabet) - 1;
    for ($i = 0; $i < $len; $i++) {
        $out .= $alphabet[random_int(0, $max)];
    }
    return $out;
}

/** Tira acentos e deixa minúsculo (para comparar nomes). */
function fold(?string $s): string
{
    $s = (string) $s;
    if (class_exists(Normalizer::class)) {
        $s = (string) Normalizer::normalize($s, Normalizer::FORM_D);
        $s = (string) preg_replace('/\p{Mn}+/u', '', $s);
    } else {
        $s = strtr($s, ['á'=>'a','à'=>'a','ã'=>'a','â'=>'a','é'=>'e','ê'=>'e','í'=>'i','ó'=>'o','õ'=>'o','ô'=>'o','ú'=>'u','ç'=>'c','Á'=>'a','É'=>'e','Í'=>'i','Ó'=>'o','Ú'=>'u','Ç'=>'c']);
    }
    return trim((string) preg_replace('/\s+/', ' ', mb_strtolower($s)));
}

function str_limit(string $s, int $max): string
{
    return mb_strlen($s) > $max ? rtrim(mb_substr($s, 0, $max - 1)) . '…' : $s;
}

/** Imagem do TMDB num tamanho menor (a API manda a original, de vários MB). */
function tmdb_img(?string $url, string $size = 'w342'): string
{
    $url = (string) $url;
    if ($url === '') {
        return '';
    }
    return (string) preg_replace('#^https://image\.tmdb\.org/t/p/(?:original|w\d{2,4})/#', "https://image.tmdb.org/t/p/$size/", $url);
}

/** Link externo seguro (só http/https). */
function safe_link(?string $u): string
{
    $u = trim((string) $u);
    return preg_match('#^https?://[^\s"\'<>]+$#i', $u) ? $u : '';
}

function title_of(?array $titles): string
{
    $t = $titles ?? [];
    foreach (['BR', 'US', 'JP'] as $k) {
        if (!empty($t[$k]) && is_string($t[$k])) {
            return $t[$k];
        }
    }
    return 'Sem título';
}

/** "Dub | Leg" do card. */
function audio_short(?string $audio): string
{
    $a = mb_strtolower((string) $audio);
    $dub = str_contains($a, 'dub');
    $leg = str_contains($a, 'leg') || str_contains($a, 'sub');
    return $dub && $leg ? 'Dub | Leg' : ($dub ? 'Dub' : ($leg ? 'Leg' : ''));
}

function lang_label(string $audio): string
{
    $a = mb_strtolower($audio);
    return str_starts_with($a, 'dub') ? 'Dublado' : (str_starts_with($a, 'leg') || str_starts_with($a, 'sub') ? 'Legendado' : 'Original');
}

function year_of(?string $date): string
{
    return $date ? substr($date, 0, 4) : '';
}

function runtime_text(mixed $min): string
{
    $m = is_numeric($min) ? (int) $min : 0;
    if ($m <= 0) {
        return '24 min';
    }
    return $m >= 60 ? intdiv($m, 60) . ' h' . ($m % 60 ? ' ' . ($m % 60) . ' min' : '') : $m . ' min';
}

/** Duração da API ("1h 59min", "24min", 24) em minutos. */
function runtime_minutes(mixed $v): ?int
{
    if (is_int($v) || is_float($v)) {
        return (int) $v;
    }
    $v = (string) $v;
    if ($v === '') {
        return null;
    }
    $h = preg_match('/(\d+)\s*h/i', $v, $m1) ? (int) $m1[1] : 0;
    $m = preg_match('/(\d+)\s*min/i', $v, $m2) ? (int) $m2[1] : 0;
    $total = $h * 60 + $m;
    return $total ?: (ctype_digit(trim($v)) ? (int) $v : null);
}

function money(float|int|string $v): string
{
    return 'R$ ' . number_format((float) $v, 2, ',', '.');
}

function setting(string $name, mixed $default = null): mixed
{
    return Settings::get($name, $default);
}

function user(): ?array
{
    return Auth::user();
}

function is_vip(?array $u = null): bool
{
    $u ??= Auth::user();
    return $u !== null && !empty($u['vip_until']) && strtotime($u['vip_until'] . ' UTC') > time();
}

/** Iniciais para o avatar sem foto. */
function initials(string $name): string
{
    $parts = preg_split('/\s+/', trim($name)) ?: [];
    $out = '';
    foreach (array_slice($parts, 0, 2) as $p) {
        $out .= mb_strtoupper(mb_substr($p, 0, 1));
    }
    return $out ?: '?';
}

function avatar_html(?string $url, string $name, string $class = 'avatar'): string
{
    $url = safe_link($url) ?: (str_starts_with((string) $url, '/') ? (string) $url : '');
    if ($url !== '') {
        return '<img class="' . e($class) . '" src="' . e($url) . '" alt="" loading="lazy" decoding="async">';
    }
    return '<span class="' . e($class) . ' avatar-empty" aria-hidden="true">' . e(initials($name)) . '</span>';
}

function verified_badge(bool $on): string
{
    return $on ? '<svg class="verified" viewBox="0 0 24 24" aria-label="Verificado" role="img"><path fill="currentColor" d="M12 1.5l2.6 2 3.2-.3.9 3.1 2.8 1.6-1 3.1 1 3.1-2.8 1.6-.9 3.1-3.2-.3-2.6 2-2.6-2-3.2.3-.9-3.1-2.8-1.6 1-3.1-1-3.1 2.8-1.6.9-3.1 3.2.3z"/><path fill="#fff" d="M10.6 15.6l-3.2-3.2 1.4-1.4 1.8 1.8 4.6-4.6 1.4 1.4z"/></svg>' : '';
}

/** Mostra só parte do e-mail (privacidade). */
function mask_email(string $email): string
{
    [$name, $domain] = array_pad(explode('@', $email, 2), 2, '');
    if ($domain === '') {
        return '***';
    }
    $keep = mb_substr($name, 0, min(2, mb_strlen($name)));
    return $keep . str_repeat('•', max(3, mb_strlen($name) - 2)) . '@' . $domain;
}

function error_page_html(int $code, string $title, string $text, string $detail = ''): string
{
    $home = function_exists('url') ? url('/') : '/';
    $css = is_file(BA_ROOT . '/assets/css/site.css') ? asset('css/site.css') : '';
    return '<!doctype html><html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>' . e($title) . ' — Better Anime</title>'
        . ($css ? '<link rel="stylesheet" href="' . e($css) . '">' : '')
        . '</head><body class="error-body"><main class="error-page"><p class="error-code">' . $code . '</p><h1>' . e($title) . '</h1><p>' . e($text) . '</p>'
        . ($detail ? '<pre class="error-detail">' . e($detail) . '</pre>' : '')
        . '<a class="btn btn-primary" href="' . e($home) . '">Voltar para o início</a></main></body></html>';
}

function abort(int $code, string $title = '', string $text = ''): never
{
    http_response_code($code);
    if (is_api_request()) {
        json_error($title ?: 'Erro ' . $code, $code);
    }
    $title = $title ?: ($code === 404 ? 'Página não encontrada' : ($code === 403 ? 'Sem permissão' : 'Erro'));
    $text = $text ?: ($code === 404 ? 'Não encontramos o que você procurou. Ele pode ter sido removido.' : 'Você não pode abrir esta página.');
    if (class_exists(BA\View::class) && BA\View::canRenderLayout()) {
        echo BA\View::render('pages/error', ['code' => $code, 'title' => $title, 'text' => $text], $title);
    } else {
        echo error_page_html($code, $title, $text);
    }
    exit;
}
