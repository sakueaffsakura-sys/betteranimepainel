<?php
declare(strict_types=1);

namespace BA;

/** TMDB: capas que faltam e importação de obras no painel (chave na aba Catálogo). */
final class Tmdb
{
    private static function call(string $path, array $params = []): ?array
    {
        $key = trim((string) Settings::get('tmdb_key', ''));
        if ($key === '') {
            return null;
        }
        $headers = ['Accept' => 'application/json'];
        if (strlen($key) > 40) {
            $headers['Authorization'] = 'Bearer ' . $key;
        } else {
            $params['api_key'] = $key;
        }
        $params += ['language' => 'pt-BR'];
        $r = Http::get('https://api.themoviedb.org/3' . $path . '?' . http_build_query($params), ['headers' => $headers, 'timeout' => 6]);
        if ($r['status'] !== 200) {
            return null;
        }
        $j = json_decode($r['body'], true);
        return is_array($j) ? $j : null;
    }

    public static function configured(): bool
    {
        return Settings::has('tmdb_key');
    }

    /** Capa e fundo pelo nome (só aceita resultado do gênero Animação). Guardado por 24 h (1 h se não achou). */
    public static function art(string $title): ?array
    {
        $title = trim($title);
        if ($title === '' || !self::configured()) {
            return null;
        }
        $k = 'tmdbart:' . fold($title);
        $hit = Cache::read($k);
        if ($hit !== null && $hit[1] < ($hit[0]['poster'] ? 86400 : 3600)) {
            return $hit[0];
        }
        $art = ['poster' => null, 'backdrop' => null];
        foreach (['tv', 'movie'] as $kind) {
            $j = self::call('/search/' . $kind, ['query' => $title, 'include_adult' => 'false']);
            foreach ($j['results'] ?? [] as $x) {
                if (!empty($x['poster_path']) && in_array(16, $x['genre_ids'] ?? [], true)) {
                    $art = [
                        'poster' => 'https://image.tmdb.org/t/p/w500' . $x['poster_path'],
                        'backdrop' => !empty($x['backdrop_path']) ? 'https://image.tmdb.org/t/p/w1280' . $x['backdrop_path'] : null,
                    ];
                    break 2;
                }
            }
        }
        Cache::put($k, $art);
        return $art;
    }

    /** Busca no painel: lista resumida (tv e filmes). */
    public static function search(string $q): array
    {
        $out = [];
        foreach (['tv', 'movie'] as $kind) {
            $j = self::call('/search/' . $kind, ['query' => $q, 'include_adult' => 'false']);
            foreach (array_slice($j['results'] ?? [], 0, 10) as $x) {
                $out[] = [
                    'tmdb_id' => (int) $x['id'],
                    'kind' => $kind,
                    'title' => $x['name'] ?? $x['title'] ?? '',
                    'original' => $x['original_name'] ?? $x['original_title'] ?? '',
                    'year' => substr((string) ($x['first_air_date'] ?? $x['release_date'] ?? ''), 0, 4),
                    'poster' => !empty($x['poster_path']) ? 'https://image.tmdb.org/t/p/w342' . $x['poster_path'] : '',
                    'anime' => in_array(16, $x['genre_ids'] ?? [], true),
                ];
            }
        }
        return $out;
    }

    /** Detalhes para preencher o cadastro da obra própria. */
    public static function details(string $kind, int $id): ?array
    {
        $kind = $kind === 'movie' ? 'movie' : 'tv';
        $j = self::call("/$kind/$id", ['append_to_response' => 'videos,content_ratings,release_dates']);
        if (!$j) {
            return null;
        }
        $trailer = '';
        foreach ($j['videos']['results'] ?? [] as $v) {
            if (($v['site'] ?? '') === 'YouTube' && in_array($v['type'] ?? '', ['Trailer', 'Teaser'], true)) {
                $trailer = 'https://www.youtube.com/watch?v=' . $v['key'];
                break;
            }
        }
        $runtime = $kind === 'movie' ? ($j['runtime'] ?? null) : (($j['episode_run_time'][0] ?? null));
        return [
            'title' => $j['name'] ?? $j['title'] ?? '',
            'title_alt' => $j['original_name'] ?? $j['original_title'] ?? '',
            'format' => $kind === 'movie' ? 'movie' : 'series',
            'synopsis' => $j['overview'] ?? '',
            'genres' => array_map(static fn($g) => $g['name'], $j['genres'] ?? []),
            'year' => (int) substr((string) ($j['first_air_date'] ?? $j['release_date'] ?? ''), 0, 4) ?: null,
            'status' => in_array($j['status'] ?? '', ['Returning Series', 'In Production'], true) ? 'Em lançamento' : 'Completo',
            'runtime' => $runtime ? (int) $runtime : null,
            'poster_url' => !empty($j['poster_path']) ? 'https://image.tmdb.org/t/p/w500' . $j['poster_path'] : '',
            'backdrop_url' => !empty($j['backdrop_path']) ? 'https://image.tmdb.org/t/p/w1280' . $j['backdrop_path'] : '',
            'trailer_url' => $trailer,
            'tmdb_id' => (int) $j['id'],
            'seasons' => array_map(static fn($s) => ['number' => (int) $s['season_number'], 'episodes' => (int) $s['episode_count']], array_values(array_filter($j['seasons'] ?? [], static fn($s) => (int) ($s['season_number'] ?? 0) > 0))),
        ];
    }
}
