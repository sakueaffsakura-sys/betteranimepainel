<?php
declare(strict_types=1);

namespace BA;

/** Login com e-mail e senha, "lembrar de mim", perfil atual e permissões da equipe. */
final class Auth
{
    private static ?array $user = null;
    private static bool $loaded = false;
    private const REMEMBER = 'ba_lembrar';
    private const REMEMBER_DAYS = 60;

    public static function user(): ?array
    {
        if (self::$loaded) {
            return self::$user;
        }
        self::$loaded = true;
        $id = (int) ($_SESSION['uid'] ?? 0);
        if (!$id) {
            $id = self::fromRememberCookie();
        }
        if ($id) {
            $u = Db::one('SELECT * FROM users WHERE id = :id', ['id' => $id]);
            if ($u && ($_SESSION['pwv'] ?? '') !== '' && !hash_equals((string) $_SESSION['pwv'], self::passwordVersion($u))) {
                $u = null; // trocou a senha em outro lugar: sai deste aparelho
            }
            if ($u && self::isBanned($u)) {
                $u = null;
            }
            if (!$u) {
                self::logout();
                return null;
            }
            self::$user = $u;
            // "visto agora" no máximo 1 vez por minuto
            if (!$u['last_seen_at'] || strtotime($u['last_seen_at'] . ' UTC') < time() - 60) {
                Db::exec('UPDATE users SET last_seen_at = UTC_TIMESTAMP() WHERE id = :id', ['id' => $id]);
            }
        }
        return self::$user;
    }

    public static function id(): ?int
    {
        $u = self::user();
        return $u ? (int) $u['id'] : null;
    }

    public static function check(): bool
    {
        return self::user() !== null;
    }

    public static function isBanned(array $u): bool
    {
        return !empty($u['banned_until']) && strtotime($u['banned_until'] . ' UTC') > time();
    }

    private static function passwordVersion(array $u): string
    {
        return substr(hash('sha256', (string) $u['password_hash']), 0, 16);
    }

    public static function login(array $u, bool $remember): void
    {
        Session::regenerate();
        $_SESSION['uid'] = (int) $u['id'];
        $_SESSION['pwv'] = self::passwordVersion($u);
        unset($_SESSION['profile_id']);
        self::$user = $u;
        self::$loaded = true;
        if ($remember) {
            self::issueRemember((int) $u['id']);
        }
    }

    public static function logout(): void
    {
        if (!empty($_COOKIE[self::REMEMBER])) {
            [$sel] = explode(':', (string) $_COOKIE[self::REMEMBER]) + [''];
            if ($sel !== '') {
                Db::exec("DELETE FROM user_tokens WHERE selector = :s AND kind = 'lembrar'", ['s' => $sel]);
            }
            self::setCookie(self::REMEMBER, '', time() - 3600);
        }
        unset($_SESSION['uid'], $_SESSION['pwv'], $_SESSION['profile_id']);
        if (session_status() === PHP_SESSION_ACTIVE) {
            Session::regenerate();
        }
        self::$user = null;
    }

    /** Sai de todos os aparelhos (troca de senha). */
    public static function forgetAllDevices(int $userId): void
    {
        Db::exec("DELETE FROM user_tokens WHERE user_id = :u AND kind = 'lembrar'", ['u' => $userId]);
    }

    private static function issueRemember(int $userId): void
    {
        $selector = bin2hex(random_bytes(12));
        $validator = bin2hex(random_bytes(32));
        Db::insert('user_tokens', [
            'user_id' => $userId,
            'kind' => 'lembrar',
            'selector' => $selector,
            'token_hash' => hash('sha256', $validator),
            'expires_at' => gmdate('Y-m-d H:i:s', time() + 86400 * self::REMEMBER_DAYS),
        ]);
        self::setCookie(self::REMEMBER, $selector . ':' . $validator, time() + 86400 * self::REMEMBER_DAYS);
    }

    private static function fromRememberCookie(): int
    {
        $c = (string) ($_COOKIE[self::REMEMBER] ?? '');
        if (!preg_match('/^([a-f0-9]{24}):([a-f0-9]{64})$/', $c, $m)) {
            return 0;
        }
        $row = Db::one("SELECT * FROM user_tokens WHERE selector = :s AND kind = 'lembrar' AND expires_at > UTC_TIMESTAMP()", ['s' => $m[1]]);
        if (!$row || !hash_equals($row['token_hash'], hash('sha256', $m[2]))) {
            self::setCookie(self::REMEMBER, '', time() - 3600);
            return 0;
        }
        // Troca o token a cada uso (um token roubado para de valer).
        Db::exec('DELETE FROM user_tokens WHERE id = :id', ['id' => $row['id']]);
        $u = Db::one('SELECT * FROM users WHERE id = :id', ['id' => $row['user_id']]);
        if (!$u) {
            return 0;
        }
        Session::regenerate();
        $_SESSION['uid'] = (int) $u['id'];
        $_SESSION['pwv'] = self::passwordVersion($u);
        self::issueRemember((int) $u['id']);
        return (int) $u['id'];
    }

    private static function setCookie(string $name, string $value, int $expires): void
    {
        setcookie($name, $value, [
            'expires' => $expires,
            'path' => rtrim((string) parse_url(base_url(), PHP_URL_PATH), '/') . '/',
            'secure' => str_starts_with(base_url(), 'https://'),
            'httponly' => true,
            'samesite' => 'Lax',
        ]);
        if ($value === '') {
            unset($_COOKIE[$name]);
        }
    }

    public static function attempt(string $email, string $password): array
    {
        $ip = client_ip();
        $email = mb_strtolower(trim($email));
        if (!RateLimit::hit('login:ip:' . $ip, 20, 900) || !RateLimit::hit('login:mail:' . $email, 8, 900)) {
            $wait = max(RateLimit::waitSeconds('login:mail:' . $email), 60);
            return ['ok' => false, 'error' => 'Muitas tentativas. Espere ' . max(1, (int) ceil($wait / 60)) . ' min e tente de novo.'];
        }
        $u = Db::one('SELECT * FROM users WHERE email = :e', ['e' => $email]);
        // Mesmo sem conta, gasta o tempo do password_verify (não dá para descobrir e-mails pelo tempo).
        $hash = $u['password_hash'] ?? '$2y$10$usesomesillystringforsaltyeah.Q8lI2QKkS8oW0YMJ6oCq7cf/Gmy7u';
        if (!password_verify($password, $hash) || !$u) {
            return ['ok' => false, 'error' => 'E-mail ou senha errados.'];
        }
        if (self::isBanned($u)) {
            return ['ok' => false, 'error' => 'Esta conta está suspensa até ' . local_time($u['banned_until']) . ($u['ban_reason'] ? '. Motivo: ' . $u['ban_reason'] : '.')];
        }
        if (password_needs_rehash($u['password_hash'], PASSWORD_DEFAULT)) {
            $u['password_hash'] = password_hash($password, PASSWORD_DEFAULT);
            Db::exec('UPDATE users SET password_hash = :h WHERE id = :id', ['h' => $u['password_hash'], 'id' => $u['id']]);
        }
        RateLimit::clear('login:mail:' . $email);
        return ['ok' => true, 'user' => $u];
    }

    public static function require(): array
    {
        $u = self::user();
        if (!$u) {
            if (is_api_request()) {
                json_error('Entre na sua conta para continuar.', 401);
            }
            flash('info', 'Entre na sua conta para continuar.');
            redirect(url('/login', ['next' => $_SERVER['REQUEST_URI'] ?? '/']));
        }
        return $u;
    }

    public static function refresh(): void
    {
        self::$loaded = false;
        self::$user = null;
    }

    // ------------------------------------------------------------ equipe

    /** Abas do painel. */
    public const TABS = [
        'inicio' => 'Início',
        'usuarios' => 'Usuários',
        'avisos' => 'Avisos',
        'catalogo' => 'Catálogo',
        'midias' => 'Episódios e players',
        'pcloud' => 'pCloud',
        'comentarios' => 'Comentários',
        'denuncias' => 'Denúncias',
        'galeria' => 'Fotos e banners',
        'vip' => 'VIP e pagamentos',
        'parceiros' => 'Parceiros',
        'salas' => 'Salas',
        'aparencia' => 'Aparência do site',
        'app' => 'App e anúncios',
        'equipe' => 'Equipe',
        'registro' => 'Registro',
        'sistema' => 'Sistema e backup',
    ];

    public static function staff(?array $u = null): ?array
    {
        $u ??= self::user();
        if (!$u) {
            return null;
        }
        if ((int) $u['is_admin'] === 1) {
            return ['role' => 'dono', 'tabs' => array_keys(self::TABS)];
        }
        static $cache = [];
        $id = (int) $u['id'];
        if (!array_key_exists($id, $cache)) {
            $row = Db::one('SELECT role, tabs FROM staff_members WHERE user_id = :u', ['u' => $id]);
            $cache[$id] = $row ? ['role' => $row['role'], 'tabs' => array_values(array_intersect(json_decode((string) $row['tabs'], true) ?: [], array_keys(self::TABS)))] : null;
            if ($cache[$id] && !in_array('inicio', $cache[$id]['tabs'], true)) {
                array_unshift($cache[$id]['tabs'], 'inicio');
            }
        }
        return $cache[$id];
    }

    public static function can(string $tab): bool
    {
        $s = self::staff();
        return $s !== null && in_array($tab, $s['tabs'], true);
    }

    public static function requireTab(string $tab): void
    {
        self::require();
        if (!self::can($tab)) {
            abort(403, 'Sem permissão', 'Esta parte do painel não foi liberada para a sua conta.');
        }
    }
}
