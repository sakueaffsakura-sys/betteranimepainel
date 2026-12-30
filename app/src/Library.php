<?php
declare(strict_types=1);

namespace BA;

/** Minha lista (favoritos, completos), continue assistindo e progresso — por perfil. */
final class Library
{
    public static function toggle(int $profileId, string $list, string $animeId, string $title, string $image): bool
    {
        $list = $list === 'done' ? 'done' : 'fav';
        $has = Db::value('SELECT 1 FROM favorites WHERE profile_id = :p AND list = :l AND anime_id = :a', ['p' => $profileId, 'l' => $list, 'a' => $animeId]);
        if ($has) {
            Db::exec('DELETE FROM favorites WHERE profile_id = :p AND list = :l AND anime_id = :a', ['p' => $profileId, 'l' => $list, 'a' => $animeId]);
            return false;
        }
        $count = (int) Db::value('SELECT COUNT(*) FROM favorites WHERE profile_id = :p AND list = :l', ['p' => $profileId, 'l' => $list]);
        if ($count >= 2000) {
            throw new \RuntimeException('Sua lista chegou ao limite de 2000 títulos.');
        }
        Db::insert('favorites', ['profile_id' => $profileId, 'list' => $list, 'anime_id' => $animeId, 'title' => mb_substr($title, 0, 255), 'image' => mb_substr($image, 0, 500)]);
        return true;
    }

    public static function has(?int $profileId, string $list, string $animeId): bool
    {
        if (!$profileId) {
            return false;
        }
        return (bool) Db::value('SELECT 1 FROM favorites WHERE profile_id = :p AND list = :l AND anime_id = :a', ['p' => $profileId, 'l' => $list, 'a' => $animeId]);
    }

    public static function lists(int $profileId): array
    {
        $out = ['fav' => [], 'done' => []];
        foreach (Db::all('SELECT * FROM favorites WHERE profile_id = :p ORDER BY created_at DESC', ['p' => $profileId]) as $r) {
            $out[$r['list']][] = $r;
        }
        return $out;
    }

    /** Ids das obras da lista (para marcar o coração nos cards). */
    public static function favIds(?int $profileId): array
    {
        if (!$profileId) {
            return [];
        }
        static $memo = [];
        return $memo[$profileId] ??= array_flip(array_column(Db::all("SELECT anime_id FROM favorites WHERE profile_id = :p AND list = 'fav'", ['p' => $profileId]), 'anime_id'));
    }

    public static function saveProgress(int $profileId, array $d): void
    {
        $pos = max(0, (int) ($d['position'] ?? 0));
        $dur = max(0, (int) ($d['duration'] ?? 0));
        $episodeId = (string) $d['episode_id'];
        $animeId = (string) $d['anime_id'];
        Db::exec('INSERT INTO watch_progress (profile_id, episode_id, anime_id, position, duration, updated_at) VALUES (:p, :e, :a, :pos, :dur, UTC_TIMESTAMP())
                  ON DUPLICATE KEY UPDATE position = VALUES(position), duration = GREATEST(duration, VALUES(duration)), updated_at = UTC_TIMESTAMP()', [
            'p' => $profileId, 'e' => $episodeId, 'a' => $animeId, 'pos' => $pos, 'dur' => $dur,
        ]);
        Db::exec('INSERT INTO watch_history (profile_id, anime_id, anime_title, image, episode_id, episode_label, season, number, lang, position, duration, hidden, updated_at)
                  VALUES (:p, :a, :t, :i, :e, :l, :s, :n, :lang, :pos, :dur, 0, UTC_TIMESTAMP())
                  ON DUPLICATE KEY UPDATE anime_title = VALUES(anime_title), image = IF(VALUES(image) = \'\', image, VALUES(image)), episode_id = VALUES(episode_id),
                  episode_label = VALUES(episode_label), season = VALUES(season), number = VALUES(number), lang = VALUES(lang), position = VALUES(position),
                  duration = VALUES(duration), hidden = 0, updated_at = UTC_TIMESTAMP()', [
            'p' => $profileId, 'a' => $animeId, 't' => mb_substr((string) ($d['anime_title'] ?? ''), 0, 255), 'i' => mb_substr((string) ($d['image'] ?? ''), 0, 500),
            'e' => $episodeId, 'l' => mb_substr((string) ($d['episode_label'] ?? ''), 0, 120), 's' => (int) ($d['season'] ?? 1), 'n' => (int) ($d['number'] ?? 1),
            'lang' => mb_substr((string) ($d['lang'] ?? ''), 0, 20), 'pos' => $pos, 'dur' => $dur,
        ]);
    }

    public static function progress(?int $profileId, string $episodeId): ?array
    {
        if (!$profileId) {
            return null;
        }
        return Db::one('SELECT position, duration FROM watch_progress WHERE profile_id = :p AND episode_id = :e', ['p' => $profileId, 'e' => $episodeId]);
    }

    /** Episódios vistos da obra: episode_id → [posição, duração]. */
    public static function animeProgress(?int $profileId, string $animeId): array
    {
        if (!$profileId) {
            return [];
        }
        $out = [];
        foreach (Db::all('SELECT episode_id, position, duration FROM watch_progress WHERE profile_id = :p AND anime_id = :a', ['p' => $profileId, 'a' => $animeId]) as $r) {
            $out[$r['episode_id']] = $r;
        }
        return $out;
    }

    public static function continueList(int $profileId, int $limit = 20): array
    {
        return Db::all('SELECT * FROM watch_history WHERE profile_id = :p AND hidden = 0 ORDER BY updated_at DESC LIMIT ' . max(1, min(100, $limit)), ['p' => $profileId]);
    }

    public static function hideContinue(int $profileId, string $animeId): void
    {
        Db::exec('UPDATE watch_history SET hidden = 1 WHERE profile_id = :p AND anime_id = :a', ['p' => $profileId, 'a' => $animeId]);
    }

    public static function clearHistory(int $profileId): void
    {
        Db::exec('DELETE FROM watch_history WHERE profile_id = :p', ['p' => $profileId]);
        Db::exec('DELETE FROM watch_progress WHERE profile_id = :p', ['p' => $profileId]);
    }
}
