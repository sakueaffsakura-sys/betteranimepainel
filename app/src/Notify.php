<?php
declare(strict_types=1);

namespace BA;

/** Avisos (sino do site e central do app). user_id NULL = para todos. */
final class Notify
{
    public static function send(?int $userId, string $about, string $message, string $kind = 'geral', string $link = '', ?int $from = null, ?string $publishAt = null): int
    {
        return (int) Db::insert('notifications', [
            'user_id' => $userId,
            'about' => mb_substr($about, 0, 120),
            'message' => mb_substr($message, 0, 4000),
            'kind' => $kind,
            'link' => mb_substr($link, 0, 500),
            'from_user' => $from,
            'publish_at' => $publishAt ?? now_utc(),
            'created_by' => Auth::id(),
        ]);
    }

    public static function listFor(array $u, int $limit = 30): array
    {
        return Db::all('SELECT n.*, f.name AS from_name, f.avatar_url AS from_avatar FROM notifications n LEFT JOIN users f ON f.id = n.from_user
            WHERE (n.user_id = :u OR (n.user_id IS NULL AND n.publish_at >= :since)) AND n.publish_at <= UTC_TIMESTAMP()
            ORDER BY n.publish_at DESC LIMIT ' . max(1, min(100, $limit)), ['u' => $u['id'], 'since' => gmdate('Y-m-d H:i:s', strtotime($u['created_at'] . ' UTC') - 86400 * 14)]);
    }

    public static function unread(array $u): int
    {
        $since = $u['notif_read_at'] ?: gmdate('Y-m-d H:i:s', strtotime($u['created_at'] . ' UTC') - 86400 * 14);
        return (int) Db::value('SELECT COUNT(*) FROM notifications WHERE (user_id = :u OR user_id IS NULL) AND publish_at > :s AND publish_at <= UTC_TIMESTAMP()', ['u' => $u['id'], 's' => $since]);
    }

    public static function markRead(int $userId): void
    {
        Db::exec('UPDATE users SET notif_read_at = UTC_TIMESTAMP() WHERE id = :u', ['u' => $userId]);
    }
}
