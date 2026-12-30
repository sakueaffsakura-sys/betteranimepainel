<?php
declare(strict_types=1);

namespace BA;

/** Comentários dos episódios (respostas, spoiler, curtidas). */
final class Comments
{
    public static function forEpisode(string $key, ?int $viewer): array
    {
        $rows = Db::all('SELECT c.id, c.parent_id, c.body, c.spoiler, c.like_count, c.created_at, c.user_id, u.name, u.avatar_url, u.verified, u.username,
                (s.user_id IS NOT NULL OR u.is_admin = 1) AS staff' . ($viewer ? ', (l.user_id IS NOT NULL) AS liked' : ', 0 AS liked') . '
            FROM episode_comments c JOIN users u ON u.id = c.user_id LEFT JOIN staff_members s ON s.user_id = c.user_id'
            . ($viewer ? ' LEFT JOIN comment_likes l ON l.comment_id = c.id AND l.user_id = :v' : '') . '
            WHERE c.episode_key = :k AND c.hidden = 0' . ($viewer ? ' AND c.user_id NOT IN (SELECT blocked FROM user_blocks WHERE blocker = :v2)' : '') . '
            ORDER BY c.created_at ASC LIMIT 500', $viewer ? ['k' => $key, 'v' => $viewer, 'v2' => $viewer] : ['k' => $key]);
        $byId = [];
        $roots = [];
        foreach ($rows as $r) {
            $r['replies'] = [];
            $byId[$r['id']] = $r;
        }
        foreach ($byId as $id => $r) {
            if ($r['parent_id'] && isset($byId[$r['parent_id']])) {
                $byId[$r['parent_id']]['replies'][] = &$byId[$id];
            }
        }
        foreach ($byId as $id => $r) {
            if (!$r['parent_id'] || !isset($byId[$r['parent_id']])) {
                $roots[] = &$byId[$id];
            }
        }
        return array_reverse($roots); // mais novos primeiro (respostas em ordem)
    }

    public static function post(array $u, string $key, string $animeId, string $body, ?int $parent, bool $spoiler): array
    {
        if (!Settings::get('comments_open')) {
            return ['ok' => false, 'error' => 'Os comentários estão fechados no momento.'];
        }
        $body = Moderation::text($body, 1000);
        if (mb_strlen($body) < 2) {
            return ['ok' => false, 'error' => 'Escreva um comentário.'];
        }
        if (!RateLimit::hit('comment:' . $u['id'], 6, 60)) {
            return ['ok' => false, 'error' => 'Calma! Espere um pouco antes de comentar de novo.'];
        }
        if ($parent && !Db::value('SELECT 1 FROM episode_comments WHERE id = :p AND episode_key = :k', ['p' => $parent, 'k' => $key])) {
            $parent = null;
        }
        $id = (int) Db::insert('episode_comments', [
            'episode_key' => $key, 'anime_id' => $animeId, 'user_id' => $u['id'], 'parent_id' => $parent,
            'body' => Moderation::clean($body), 'spoiler' => $spoiler ? 1 : 0,
        ]);
        if ($parent) {
            $owner = (int) Db::value('SELECT user_id FROM episode_comments WHERE id = :p', ['p' => $parent]);
            if ($owner && $owner !== (int) $u['id']) {
                Notify::send($owner, 'Nova resposta', $u['name'] . ' respondeu ao seu comentário.', 'comentario', $_SERVER['HTTP_REFERER'] ?? '', (int) $u['id']);
            }
        }
        return ['ok' => true, 'id' => $id];
    }

    public static function toggleLike(int $userId, int $commentId): array
    {
        if (!Db::value('SELECT 1 FROM episode_comments WHERE id = :c', ['c' => $commentId])) {
            return ['ok' => false, 'error' => 'Comentário não encontrado.'];
        }
        $had = Db::exec('DELETE FROM comment_likes WHERE comment_id = :c AND user_id = :u', ['c' => $commentId, 'u' => $userId]);
        if (!$had) {
            Db::exec('INSERT IGNORE INTO comment_likes (comment_id, user_id) VALUES (:c, :u)', ['c' => $commentId, 'u' => $userId]);
        }
        Db::exec('UPDATE episode_comments SET like_count = (SELECT COUNT(*) FROM comment_likes WHERE comment_id = :c) WHERE id = :c2', ['c' => $commentId, 'c2' => $commentId]);
        return ['ok' => true, 'liked' => !$had, 'count' => (int) Db::value('SELECT like_count FROM episode_comments WHERE id = :c', ['c' => $commentId])];
    }

    public static function delete(array $u, int $commentId): bool
    {
        $c = Db::one('SELECT user_id FROM episode_comments WHERE id = :c', ['c' => $commentId]);
        if (!$c || ((int) $c['user_id'] !== (int) $u['id'] && !Auth::can('comentarios'))) {
            return false;
        }
        Db::exec('DELETE FROM episode_comments WHERE id = :c OR parent_id = :c2', ['c' => $commentId, 'c2' => $commentId]);
        if ((int) $c['user_id'] !== (int) $u['id']) {
            Audit::log('comentario.apagar', '#' . $commentId);
        }
        return true;
    }
}
