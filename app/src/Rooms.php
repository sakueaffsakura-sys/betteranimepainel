<?php
declare(strict_types=1);

namespace BA;

/**
 * Assistir junto: o dono controla o vídeo; quem entra segue o dono.
 * Hospedagem compartilhada não tem WebSocket, então o site pergunta o estado a cada ~1,5 s (leve: uma linha do banco).
 */
final class Rooms
{
    public const LIVE_SECONDS = 180; // dono visto há menos de 3 min = "Ao vivo"

    public static function create(array $u, array $d): array
    {
        if (!Settings::get('rooms_open')) {
            return ['ok' => false, 'error' => 'As salas estão desligadas no momento.'];
        }
        if (!RateLimit::hit('room:new:' . $u['id'], 10, 3600)) {
            return ['ok' => false, 'error' => 'Você criou muitas salas. Tente de novo mais tarde.'];
        }
        $id = random_code(16, 'abcdefghjkmnpqrstuvwxyz23456789');
        // Uma sala por dono: a antiga fecha.
        Db::exec('DELETE FROM watch_rooms WHERE owner_id = :u', ['u' => $u['id']]);
        Db::insert('watch_rooms', [
            'id' => $id,
            'owner_id' => $u['id'],
            'title' => Moderation::clean(Moderation::text((string) ($d['title'] ?? ''), 120)) ?: 'Sala de ' . $u['name'],
            'anime_id' => (string) $d['anime_id'],
            'anime_title' => mb_substr((string) ($d['anime_title'] ?? ''), 0, 255),
            'poster' => safe_link((string) ($d['poster'] ?? '')),
            'backdrop' => safe_link((string) ($d['backdrop'] ?? '')),
            'episode_id' => (string) $d['episode_id'],
            'episode_label' => mb_substr((string) ($d['episode_label'] ?? ''), 0, 120),
            'lang' => mb_substr((string) ($d['lang'] ?? ''), 0, 20),
            'movie' => !empty($d['movie']) ? 1 : 0,
            'is_public' => !empty($d['is_public']) ? 1 : 0,
        ]);
        self::join($id, (int) $u['id']);
        self::system($id, (int) $u['id'], $u['name'] . ' abriu a sala.');
        return ['ok' => true, 'id' => $id];
    }

    public static function get(string $id): ?array
    {
        if (!preg_match('/^[a-z0-9]{16}$/', $id)) {
            return null;
        }
        return Db::one('SELECT r.*, u.name AS owner_name, u.avatar_url AS owner_avatar, u.verified AS owner_verified FROM watch_rooms r JOIN users u ON u.id = r.owner_id WHERE r.id = :id', ['id' => $id]);
    }

    public static function join(string $id, int $userId): void
    {
        Db::exec('INSERT INTO watch_room_members (room_id, user_id, seen_at) VALUES (:r, :u, UTC_TIMESTAMP()) ON DUPLICATE KEY UPDATE seen_at = UTC_TIMESTAMP()', ['r' => $id, 'u' => $userId]);
        Db::exec('UPDATE users SET current_room = :r WHERE id = :u', ['r' => $id, 'u' => $userId]);
    }

    public static function system(string $id, int $userId, string $text): void
    {
        Db::insert('watch_room_messages', ['room_id' => $id, 'user_id' => $userId, 'body' => mb_substr($text, 0, 500), 'kind' => 'sistema']);
    }

    /** Estado da sala + mensagens novas + quem está (chamado a cada ~1,5 s). */
    public static function poll(array $room, int $userId, int $afterMsg): array
    {
        $owner = (int) $room['owner_id'] === $userId;
        // atualiza "visto" no máximo a cada 15 s
        Db::exec('UPDATE watch_room_members SET seen_at = UTC_TIMESTAMP() WHERE room_id = :r AND user_id = :u AND seen_at < UTC_TIMESTAMP() - INTERVAL 15 SECOND', ['r' => $room['id'], 'u' => $userId]);
        if ($owner) {
            Db::exec('UPDATE watch_rooms SET owner_seen_at = UTC_TIMESTAMP() WHERE id = :r AND owner_seen_at < UTC_TIMESTAMP() - INTERVAL 15 SECOND', ['r' => $room['id']]);
        }
        $msgs = Db::all('SELECT m.id, m.body, m.kind, m.created_at, m.user_id, u.name, u.avatar_url, u.verified FROM watch_room_messages m JOIN users u ON u.id = m.user_id
                         WHERE m.room_id = :r AND m.id > :a ORDER BY m.id DESC LIMIT 60', ['r' => $room['id'], 'a' => $afterMsg]);
        $members = Db::all('SELECT u.id, u.name, u.avatar_url, u.verified FROM watch_room_members m JOIN users u ON u.id = m.user_id
                            WHERE m.room_id = :r AND m.seen_at > UTC_TIMESTAMP() - INTERVAL 60 SECOND ORDER BY m.seen_at DESC LIMIT 50', ['r' => $room['id']]);
        return [
            'state' => self::state($room),
            'messages' => array_reverse(array_map(static fn($m) => [
                'id' => (int) $m['id'], 'body' => $m['body'], 'kind' => $m['kind'], 'at' => $m['created_at'],
                'user' => ['id' => (int) $m['user_id'], 'name' => $m['name'], 'avatar' => $m['avatar_url'], 'verified' => (bool) $m['verified']],
            ], $msgs)),
            'members' => array_map(static fn($m) => ['id' => (int) $m['id'], 'name' => $m['name'], 'avatar' => $m['avatar_url'], 'verified' => (bool) $m['verified']], $members),
            'owner_online' => strtotime($room['owner_seen_at'] . ' UTC') > time() - 60,
        ];
    }

    /** Posição atual calculada (se está tocando, soma o tempo desde a última mudança). */
    public static function state(array $room): array
    {
        $at = (float) (new \DateTimeImmutable($room['state_at'], new \DateTimeZone('UTC')))->format('U.u');
        $now = microtime(true);
        $pos = (float) $room['position'] + ((int) $room['playing'] ? max(0, $now - $at) : 0);
        return [
            'episode_id' => $room['episode_id'],
            'episode_label' => $room['episode_label'],
            'lang' => $room['lang'],
            'playing' => (bool) $room['playing'],
            'position' => round($pos, 2),
            'server_time' => round($now, 3),
        ];
    }

    public static function setState(array $room, array $d): void
    {
        $row = [
            'playing' => !empty($d['playing']) ? 1 : 0,
            'position' => max(0, min(86400, (float) ($d['position'] ?? 0))),
            'state_at' => gmdate('Y-m-d H:i:s') . substr(sprintf('%.3f', fmod(microtime(true), 1)), 1),
            'owner_seen_at' => now_utc(),
        ];
        if (!empty($d['episode_id']) && preg_match('/^[A-Za-z0-9_-]{1,120}$/', (string) $d['episode_id'])) {
            $row['episode_id'] = (string) $d['episode_id'];
            $row['episode_label'] = mb_substr((string) ($d['episode_label'] ?? ''), 0, 120);
        }
        if (isset($d['lang'])) {
            $row['lang'] = mb_substr((string) $d['lang'], 0, 20);
        }
        Db::update('watch_rooms', $row, 'id = :id', ['id' => $room['id']]);
    }

    public static function say(array $room, array $u, string $text): array
    {
        $text = Moderation::clean(Moderation::text($text, 500));
        if ($text === '') {
            return ['ok' => false, 'error' => 'Escreva uma mensagem.'];
        }
        if (!RateLimit::hit('roommsg:' . $u['id'], 20, 30)) {
            return ['ok' => false, 'error' => 'Muitas mensagens seguidas. Espere um pouco.'];
        }
        Db::insert('watch_room_messages', ['room_id' => $room['id'], 'user_id' => $u['id'], 'body' => $text]);
        return ['ok' => true];
    }

    public static function publicList(int $limit = 24): array
    {
        return Db::all('SELECT r.*, u.name AS owner_name, u.avatar_url AS owner_avatar, u.verified AS owner_verified,
                (SELECT COUNT(*) FROM watch_room_members m WHERE m.room_id = r.id AND m.seen_at > UTC_TIMESTAMP() - INTERVAL 90 SECOND) AS viewers
            FROM watch_rooms r JOIN users u ON u.id = r.owner_id
            WHERE r.is_public = 1 AND r.owner_seen_at > UTC_TIMESTAMP() - INTERVAL ' . self::LIVE_SECONDS . ' SECOND
            ORDER BY viewers DESC, r.owner_seen_at DESC LIMIT ' . max(1, min(60, $limit)));
    }

    public static function mine(int $userId): array
    {
        return Db::all('SELECT r.*, u.name AS owner_name, u.avatar_url AS owner_avatar, u.verified AS owner_verified, 0 AS viewers FROM watch_rooms r JOIN users u ON u.id = r.owner_id
                        WHERE r.owner_id = :u OR r.id IN (SELECT room_id FROM watch_room_members WHERE user_id = :u2) ORDER BY r.created_at DESC LIMIT 20', ['u' => $userId, 'u2' => $userId]);
    }

    public static function close(array $room): void
    {
        Db::exec('DELETE FROM watch_rooms WHERE id = :id', ['id' => $room['id']]);
        Db::exec('UPDATE users SET current_room = NULL WHERE current_room = :id', ['id' => $room['id']]);
    }

    /** Cron: fecha salas 12 h depois de o dono sair. */
    public static function cleanup(): int
    {
        $n = Db::exec('DELETE FROM watch_rooms WHERE owner_seen_at < UTC_TIMESTAMP() - INTERVAL 12 HOUR');
        Db::exec('UPDATE users SET current_room = NULL WHERE current_room IS NOT NULL AND current_room NOT IN (SELECT id FROM watch_rooms)');
        return $n;
    }
}
