<?php
declare(strict_types=1);

namespace BA;

final class Session
{
    public static function start(): void
    {
        if (session_status() === PHP_SESSION_ACTIVE) {
            return;
        }
        $dir = BA_STORAGE . '/sessions';
        if (!is_dir($dir)) {
            @mkdir($dir, 0700, true);
        }
        if (is_dir($dir) && is_writable($dir)) {
            session_save_path($dir);
        }
        $https = (!empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off') || str_starts_with(base_url(), 'https://');
        session_name('ba_sess');
        session_set_cookie_params([
            'lifetime' => 0,
            'path' => rtrim((string) parse_url(base_url(), PHP_URL_PATH), '/') . '/',
            'secure' => $https,
            'httponly' => true,
            'samesite' => 'Lax',
        ]);
        ini_set('session.use_strict_mode', '1');
        ini_set('session.gc_maxlifetime', (string) (86400 * 2));
        session_start();
    }

    public static function regenerate(): void
    {
        session_regenerate_id(true);
    }
}
