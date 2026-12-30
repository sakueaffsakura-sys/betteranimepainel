<?php
declare(strict_types=1);

namespace BA;

/** Proteção contra formulários enviados por outros sites. */
final class Csrf
{
    public static function token(): string
    {
        if (empty($_SESSION['_csrf'])) {
            $_SESSION['_csrf'] = bin2hex(random_bytes(32));
        }
        return $_SESSION['_csrf'];
    }

    public static function valid(?string $token): bool
    {
        return is_string($token) && !empty($_SESSION['_csrf']) && hash_equals($_SESSION['_csrf'], $token);
    }

    /** Confere o token do formulário (campo _csrf) ou do JavaScript (cabeçalho X-CSRF). */
    public static function check(): void
    {
        $t = $_POST['_csrf'] ?? ($_SERVER['HTTP_X_CSRF'] ?? null);
        if (!self::valid(is_string($t) ? $t : null)) {
            if (is_api_request()) {
                json_error('A página ficou aberta por muito tempo. Atualize e tente de novo.', 419);
            }
            flash('error', 'A página ficou aberta por muito tempo. Tente de novo.');
            redirect($_SERVER['HTTP_REFERER'] ?? url('/'));
        }
    }
}
