<?php
declare(strict_types=1);

namespace BA;

/** Perfis "Quem vai assistir" e o perfil escolhido neste aparelho. */
final class Profiles
{
    public const MAX = 5;

    public static function forUser(int $userId): array
    {
        $list = Db::all('SELECT id, user_id, name, avatar_url, position, is_kids, (pin_hash IS NOT NULL) AS has_pin FROM viewer_profiles WHERE user_id = :u ORDER BY position, id', ['u' => $userId]);
        if (!$list) {
            $u = Db::one('SELECT name, avatar_url FROM users WHERE id = :u', ['u' => $userId]);
            self::create($userId, $u['name'] ?? 'Perfil', $u['avatar_url'] ?? '');
            return self::forUser($userId);
        }
        return $list;
    }

    public static function create(int $userId, string $name, string $avatar = '', bool $kids = false): array
    {
        $name = self::cleanName($name);
        $count = (int) Db::value('SELECT COUNT(*) FROM viewer_profiles WHERE user_id = :u', ['u' => $userId]);
        if ($count >= self::MAX) {
            return ['ok' => false, 'error' => 'Cada conta pode ter até ' . self::MAX . ' perfis.'];
        }
        $id = (int) Db::insert('viewer_profiles', ['user_id' => $userId, 'name' => $name, 'avatar_url' => self::cleanAvatar($avatar), 'position' => $count, 'is_kids' => $kids ? 1 : 0]);
        return ['ok' => true, 'id' => $id];
    }

    public static function cleanName(string $name): string
    {
        $name = trim(preg_replace('/\s+/u', ' ', strip_tags($name)) ?? '');
        return mb_substr($name !== '' ? $name : 'Perfil', 0, 30);
    }

    public static function cleanAvatar(string $url): string
    {
        $url = trim($url);
        return safe_link($url) !== '' || str_starts_with($url, url('/uploads/')) ? mb_substr($url, 0, 500) : '';
    }

    public static function get(int $userId, int $profileId): ?array
    {
        return Db::one('SELECT * FROM viewer_profiles WHERE id = :p AND user_id = :u', ['p' => $profileId, 'u' => $userId]);
    }

    /** Perfil atual (o escolhido neste aparelho, ou o primeiro). */
    public static function current(): ?array
    {
        $u = Auth::user();
        if (!$u) {
            return null;
        }
        static $memo = null;
        if ($memo !== null && (int) $memo['user_id'] === (int) $u['id']) {
            return $memo;
        }
        $list = self::forUser((int) $u['id']);
        $chosen = (int) ($_SESSION['profile_id'] ?? 0);
        foreach ($list as $p) {
            if ((int) $p['id'] === $chosen) {
                return $memo = $p;
            }
        }
        // Só um perfil sem PIN: entra direto. Com mais perfis, a tela "Quem vai assistir" pergunta.
        $first = $list[0];
        if (count($list) === 1 && !$first['has_pin']) {
            $_SESSION['profile_id'] = (int) $first['id'];
        }
        return $memo = $first;
    }

    public static function needsPicker(): bool
    {
        $u = Auth::user();
        if (!$u || !empty($_SESSION['profile_id'])) {
            return false;
        }
        $list = self::forUser((int) $u['id']);
        return count($list) > 1 || !empty($list[0]['has_pin']);
    }

    public static function currentId(): ?int
    {
        $p = self::current();
        return $p ? (int) $p['id'] : null;
    }

    public static function choose(int $userId, int $profileId, string $pin = ''): array
    {
        $p = self::get($userId, $profileId);
        if (!$p) {
            return ['ok' => false, 'error' => 'Perfil não encontrado.'];
        }
        if ($p['pin_hash']) {
            if ($p['pin_locked_until'] && strtotime($p['pin_locked_until'] . ' UTC') > time()) {
                return ['ok' => false, 'error' => 'PIN bloqueado por alguns minutos depois de muitos erros.', 'pin' => true];
            }
            if ($pin === '') {
                return ['ok' => false, 'error' => 'Digite o PIN deste perfil.', 'pin' => true];
            }
            if (!password_verify($pin, $p['pin_hash'])) {
                $fails = (int) $p['pin_fails'] + 1;
                Db::exec('UPDATE viewer_profiles SET pin_fails = :f, pin_locked_until = :l WHERE id = :id', [
                    'f' => $fails >= 5 ? 0 : $fails, 'l' => $fails >= 5 ? gmdate('Y-m-d H:i:s', time() + 600) : null, 'id' => $profileId,
                ]);
                return ['ok' => false, 'error' => $fails >= 5 ? 'Muitos erros: PIN bloqueado por 10 minutos.' : 'PIN errado.', 'pin' => true];
            }
            Db::exec('UPDATE viewer_profiles SET pin_fails = 0, pin_locked_until = NULL WHERE id = :id', ['id' => $profileId]);
        }
        $_SESSION['profile_id'] = $profileId;
        return ['ok' => true];
    }

    public static function update(int $userId, int $profileId, array $data): array
    {
        $p = self::get($userId, $profileId);
        if (!$p) {
            return ['ok' => false, 'error' => 'Perfil não encontrado.'];
        }
        $row = [];
        if (isset($data['name'])) {
            $row['name'] = self::cleanName((string) $data['name']);
        }
        if (isset($data['avatar_url'])) {
            $row['avatar_url'] = self::cleanAvatar((string) $data['avatar_url']);
        }
        if (isset($data['is_kids'])) {
            $row['is_kids'] = $data['is_kids'] ? 1 : 0;
        }
        if (array_key_exists('pin', $data)) {
            $pin = (string) $data['pin'];
            if ($pin === '') {
                $row['pin_hash'] = null;
            } elseif (!preg_match('/^\d{4}$/', $pin)) {
                return ['ok' => false, 'error' => 'O PIN tem 4 números.'];
            } else {
                $row['pin_hash'] = password_hash($pin, PASSWORD_DEFAULT);
            }
        }
        if ($row) {
            Db::update('viewer_profiles', $row, 'id = :id', ['id' => $profileId]);
        }
        return ['ok' => true];
    }

    public static function delete(int $userId, int $profileId): array
    {
        $count = (int) Db::value('SELECT COUNT(*) FROM viewer_profiles WHERE user_id = :u', ['u' => $userId]);
        if ($count <= 1) {
            return ['ok' => false, 'error' => 'A conta precisa ter pelo menos um perfil.'];
        }
        Db::exec('DELETE FROM viewer_profiles WHERE id = :p AND user_id = :u', ['p' => $profileId, 'u' => $userId]);
        if ((int) ($_SESSION['profile_id'] ?? 0) === $profileId) {
            unset($_SESSION['profile_id']);
        }
        return ['ok' => true];
    }
}
