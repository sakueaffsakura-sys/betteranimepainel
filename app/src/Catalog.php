<?php
declare(strict_types=1);

namespace BA;

/**
 * Catálogo: lê a API de catálogo (com cache em arquivo) e aplica as regras do painel:
 *  - obras bloqueadas somem das listas e não abrem;
 *  - obras próprias (custom_animes, id "ba_...") entram nas listas, na busca e abrem como as da API;
 *  - episódios lançados no painel (episode_media) entram em "Últimos Lançamentos".
 * Se a API cair, a Home mostra ao menos as obras e os lançamentos do painel.
 */
final class Catalog
{
    public const NOT_FOUND = 404;

    private const TTL = ['/episode' => 30, '/home' => 120, '/animes/lancamentos' => 300];
    private const MANUAL_MAX = 24;
    private const MANUAL_PER_ANIME = 4;

    private static ?array $rules = null;

    // ------------------------------------------------------------ API

    /** Pedido à API (com cache). Devolve [status, dados]. */
    private static function api(string $path, array $params = []): array
    {
        if (!isset($params['v']) && !preg_match('#^/animes(/filmes)?$#', $path)) {
            $params['v'] = '3';
        }
        ksort($params);
        $base = rtrim((string) Settings::get('catalog_api'), '/');
        $target = $base . $path . ($params ? '?' . http_build_query($params) : '');
        $ttl = 600;
        foreach (self::TTL as $p => $t) {
            if (str_starts_with($path, $p)) {
                $ttl = $t;
                break;
            }
        }
        $key = 'api:' . $target;
        $hit = Cache::read($key);
        if ($hit !== null && $hit[1] < $ttl) {
            return $hit[0];
        }
        $r = Http::get($target, ['headers' => ['Accept' => 'application/json'], 'ua' => 'BetterAnime/web', 'timeout' => 8]);
        if ($r['status'] === 200 || $r['status'] === 404) {
            $data = json_decode($r['body'], true);
            $out = [$r['status'], is_array($data) ? $data : null];
            if ($r['status'] === 404 || $out[1] !== null) {
                Cache::put($key, $out);
            }
            return $out;
        }
        // A API não respondeu: usa a cópia antiga, se tiver (até 1 dia).
        if ($hit !== null && $hit[1] < 86400) {
            return $hit[0];
        }
        return [$r['status'] ?: 502, null];
    }

    // ------------------------------------------------------------ regras do painel

    private static function rules(): array
    {
        if (self::$rules !== null) {
            return self::$rules;
        }
        return self::$rules = Cache::remember('catalog:rules', 60, static function (): array {
            $ids = [];
            $titles = [];
            foreach (Db::all('SELECT anime_id, title, titles FROM blocked_animes') as $b) {
                $ids[$b['anime_id']] = true;
                foreach (array_merge([$b['title']], json_decode((string) $b['titles'], true) ?: []) as $t) {
                    if (fold($t) !== '') {
                        $titles[fold($t)] = true;
                    }
                }
            }
            $custom = [];
            foreach (Db::all('SELECT * FROM custom_animes WHERE visible = 1 ORDER BY created_at DESC LIMIT 1000') as $c) {
                if (!isset($ids[$c['id']])) {
                    $c['genres'] = json_decode((string) $c['genres'], true) ?: [];
                    $custom[$c['id']] = $c;
                }
            }
            $eps = [];
            foreach (Db::all("SELECT anime_id, season, number, audio, title FROM episode_media WHERE anime_id LIKE 'ba\\_%' ORDER BY season, number") as $m) {
                $k = $m['season'] . ':' . $m['number'];
                $eps[$m['anime_id']][$k] ??= ['season' => (int) $m['season'], 'number' => (int) $m['number'], 'title' => $m['title'], 'audios' => []];
                $eps[$m['anime_id']][$k]['audios'][$m['audio']] = true;
            }
            $days = max(1, (int) Settings::get('manual_release_days'));
            $recent = Db::all('SELECT anime_id, anime_title, season, number, audio, episode_id, created_at FROM episode_media WHERE created_at > UTC_TIMESTAMP() - INTERVAL ' . $days . ' DAY ORDER BY created_at DESC LIMIT 200');
            return ['ids' => $ids, 'titles' => $titles, 'custom' => $custom, 'eps' => array_map('array_values', $eps), 'recent' => $recent];
        });
    }

    public static function flushRules(): void
    {
        self::$rules = null;
        Cache::forget('catalog:rules');
    }

    private static function titleList(array $it): array
    {
        $t = $it['titles'] ?? [];
        return array_values(array_filter([$t['BR'] ?? null, $t['US'] ?? null, $t['JP'] ?? null], 'is_string'));
    }

    public static function isBlockedId(string $id): bool
    {
        return isset(self::rules()['ids'][$id]);
    }

    private static function blockedByTitle(array $it): bool
    {
        $r = self::rules();
        foreach (self::titleList($it) as $t) {
            if (isset($r['titles'][fold($t)])) {
                return true;
            }
        }
        return false;
    }

    private static function blockedItem(array $it): bool
    {
        return self::isBlockedId((string) ($it['id'] ?? '')) || self::blockedByTitle($it);
    }

    private static function keep(mixed $list, bool $byTitleOnly = false): array
    {
        if (!is_array($list)) {
            return [];
        }
        return array_values(array_filter($list, static fn($it) => is_array($it) && !($byTitleOnly ? self::blockedByTitle($it) : self::blockedItem($it))));
    }

    private static function epId(string $c, int $s, int $n): string
    {
        return "{$c}_{$s}_{$n}";
    }

    private static function audioLabel(array $audios): string
    {
        $dub = isset($audios['dublado']);
        $leg = isset($audios['legendado']);
        return $dub && $leg ? 'Dublado & Legendado' : ($dub ? 'Dublado' : 'Legendado');
    }

    private static function runtimeApi(?int $m): ?string
    {
        if (!$m) {
            return null;
        }
        return $m >= 60 ? intdiv($m, 60) . 'h' . ($m % 60 ? ' ' . ($m % 60) . 'min' : '') : $m . 'min';
    }

    public static function customItem(array $c): array
    {
        $eps = self::rules()['eps'][$c['id']] ?? [];
        return [
            'id' => $c['id'],
            'titles' => ['BR' => $c['title'], 'JP' => $c['title_alt'] ?: null, 'US' => null],
            'audio' => $c['audio'],
            'poster_src' => $c['poster_url'] ?: null,
            'backdrop_src' => $c['backdrop_url'] ?: ($c['poster_url'] ?: null),
            'status' => $c['status'],
            'published_at' => $c['year'] ? $c['year'] . '-01-01' : null,
            'created_at' => $c['created_at'],
            'synopsis' => $c['synopsis'],
            'genres' => $c['genres'] ?? [],
            'runtime' => self::runtimeApi($c['runtime'] ? (int) $c['runtime'] : null),
            'episodes_count' => count($eps),
            'format' => $c['format'] === 'movie' ? 'movie' : 'tv',
            'custom' => true,
        ];
    }

    // ------------------------------------------------------------ lançamentos do painel

    private static function apiAnimeHero(string $id): ?array
    {
        return Cache::remember('hero:' . $id, 6 * 3600, static function () use ($id): ?array {
            [$st, $j] = self::api('/anime/' . rawurlencode($id));
            return $st === 200 ? ($j['data']['hero'] ?? null) : ['_none' => true];
        }) ?: null;
    }

    private static function manualReleases(array $existing): array
    {
        $r = self::rules();
        $seen = [];
        foreach ($existing as $it) {
            $seen[(string) ($it['id'] ?? '')] = true;
        }
        $groups = [];
        $perAnime = [];
        foreach ($r['recent'] as $m) {
            if (self::isBlockedId($m['anime_id'])) {
                continue;
            }
            $own = str_starts_with($m['anime_id'], 'ba_');
            if ($own && !isset($r['custom'][$m['anime_id']])) {
                continue;
            }
            $id = $own ? self::epId($m['anime_id'], (int) $m['season'], (int) $m['number']) : (string) $m['episode_id'];
            if ($id === '' || isset($seen[$id])) {
                continue;
            }
            if (isset($groups[$id])) {
                $groups[$id]['audios'][$m['audio']] = true;
                continue;
            }
            $n = $perAnime[$m['anime_id']] ?? 0;
            if ($n >= self::MANUAL_PER_ANIME) {
                continue;
            }
            $perAnime[$m['anime_id']] = $n + 1;
            $groups[$id] = ['row' => $m, 'audios' => [$m['audio'] => true]];
            if (count($groups) >= self::MANUAL_MAX) {
                break;
            }
        }
        $out = [];
        foreach ($groups as $id => $g) {
            $row = $g['row'];
            $c = $r['custom'][$row['anime_id']] ?? null;
            $base = $c ? self::customItem($c) : self::apiAnimeHero($row['anime_id']);
            if ($base && isset($base['_none'])) {
                $base = null;
            }
            if (!$c && $base && self::blockedItem($base)) {
                continue;
            }
            $art = empty($base['poster_src']) ? Tmdb::art((string) ($base['titles']['BR'] ?? $row['anime_title'])) : null;
            $out[] = [
                'id' => $id,
                'titles' => $base['titles'] ?? ['BR' => $row['anime_title'] ?: null, 'JP' => null, 'US' => null],
                'audio' => self::audioLabel($g['audios']),
                'poster_src' => $base['poster_src'] ?? ($art['poster'] ?? null),
                'backdrop_src' => $base['backdrop_src'] ?? ($base['poster_src'] ?? ($art['backdrop'] ?? ($art['poster'] ?? null))),
                'still_src' => null,
                'status' => $base['status'] ?? null,
                'season' => (int) $row['season'],
                'number' => (int) $row['number'],
                'created_at' => $row['created_at'],
                'anime_id' => $row['anime_id'],
                'manual' => true,
            ];
        }
        usort($out, static fn($a, $b) => strcmp((string) $b['created_at'], (string) $a['created_at']));
        return $out;
    }

    private static function ownHome(): array
    {
        $own = array_map([self::class, 'customItem'], array_slice(array_values(self::rules()['custom']), 0, 24));
        return [
            'hero' => array_slice(array_values(array_filter($own, static fn($c) => !empty($c['backdrop_src']))), 0, 6),
            'carousels' => [
                ['key' => 'new-episodes', 'title' => 'Últimos Lançamentos', 'sub' => null, 'items' => self::manualReleases([])],
                ['key' => 'new-animes', 'title' => 'Últimos animes', 'sub' => null, 'items' => $own],
            ],
            'offline' => true,
        ];
    }

    // ------------------------------------------------------------ consultas

    public static function home(): array
    {
        return Cache::remember('page:home', 60, static function (): array {
            [$st, $j] = self::api('/home');
            $d = $st === 200 ? ($j['data'] ?? null) : null;
            if (!is_array($d)) {
                return self::ownHome();
            }
            $hero = $d['hero'] ?? [];
            $hero = isset($hero['items']) ? $hero['items'] : $hero;
            $d['hero'] = self::keep($hero);
            $carousels = [];
            foreach ($d['carousels'] ?? [] as $c) {
                if (!is_array($c) || empty($c['key'])) {
                    continue;
                }
                $c['items'] = self::keep($c['items'] ?? [], $c['key'] === 'new-episodes');
                if ($c['key'] === 'new-episodes') {
                    $manual = self::manualReleases($c['items']);
                    if ($manual) {
                        $all = array_merge($manual, $c['items']);
                        usort($all, static fn($a, $b) => strcmp((string) ($b['created_at'] ?? ''), (string) ($a['created_at'] ?? '')));
                        $c['items'] = array_slice($all, 0, max(count($c['items']), 30));
                    }
                }
                if ($c['key'] === 'new-animes' && self::rules()['custom']) {
                    $own = array_map([self::class, 'customItem'], array_slice(array_values(self::rules()['custom']), 0, 12));
                    $c['items'] = array_slice(array_merge($own, $c['items']), 0, 24);
                }
                $carousels[] = $c;
            }
            $d['carousels'] = $carousels;
            return $d;
        });
    }

    /** kind: animes | filmes | todos. */
    public static function listing(string $kind, int $page, string $genre = '', string $audio = ''): array
    {
        if ($kind === 'todos') {
            $a = self::listing('animes', $page, $genre, $audio);
            $f = self::listing('filmes', $page, $genre, $audio);
            return [
                'data' => array_merge($a['data'], $f['data']),
                'meta' => [
                    'current_page' => $page,
                    'last_page' => max($a['meta']['last_page'], $f['meta']['last_page']),
                    'total' => $a['meta']['total'] + $f['meta']['total'],
                    'genres' => array_values(array_unique(array_merge($a['meta']['genres'], $f['meta']['genres']))),
                ],
            ];
        }
        $path = $kind === 'filmes' ? '/animes/filmes' : '/animes';
        [$st, $j] = self::api($path, array_filter(['page' => $page, 'genre' => $genre, 'audio' => $audio]));
        $data = $st === 200 && is_array($j['data'] ?? null) ? self::keep($j['data']) : [];
        if ($page === 1) {
            $extra = [];
            foreach (self::rules()['custom'] as $c) {
                if ($kind === 'animes' && $c['format'] !== 'series') {
                    continue;
                }
                if ($kind === 'filmes' && $c['format'] !== 'movie') {
                    continue;
                }
                if ($genre !== '' && !in_array(fold($genre), array_map('fold', $c['genres']), true)) {
                    continue;
                }
                if ($audio !== '' && !str_contains(fold($c['audio']), str_starts_with(fold($audio), 'dub') ? 'dub' : 'leg')) {
                    continue;
                }
                $extra[] = self::customItem($c);
            }
            $data = array_merge($extra, $data);
        }
        $meta = $j['meta'] ?? [];
        return [
            'data' => $data,
            'meta' => [
                'current_page' => (int) ($meta['current_page'] ?? $page),
                'last_page' => max(1, (int) ($meta['last_page'] ?? 1)),
                'total' => (int) ($meta['total'] ?? count($data)),
                'genres' => array_values(array_filter($meta['genres'] ?? [], 'is_string')),
            ],
            'offline' => $st !== 200,
        ];
    }

    public static function search(string $q, int $page = 1): array
    {
        $q = mb_substr(trim($q), 0, 80);
        if ($q === '') {
            return ['data' => [], 'meta' => ['current_page' => 1, 'last_page' => 1, 'total' => 0]];
        }
        [$st, $j] = self::api('/animes/pesquisar', ['q' => $q, 'page' => $page]);
        $data = $st === 200 && is_array($j['data'] ?? null) ? self::keep($j['data']) : [];
        if ($page === 1) {
            $fq = fold($q);
            $extra = [];
            foreach (self::rules()['custom'] as $c) {
                if (str_contains(fold($c['title']), $fq) || ($c['title_alt'] && str_contains(fold($c['title_alt']), $fq))) {
                    $extra[] = self::customItem($c);
                }
            }
            $data = array_merge($extra, $data);
        }
        $meta = $j['meta'] ?? [];
        return ['data' => $data, 'meta' => ['current_page' => $page, 'last_page' => max(1, (int) ($meta['last_page'] ?? 1)), 'total' => (int) ($meta['total'] ?? count($data))], 'offline' => $st !== 200];
    }

    /** Calendário: obras com o próximo episódio (next_air). */
    public static function releases(): array
    {
        [$st, $j] = self::api('/animes/lancamentos');
        if ($st !== 200) {
            return [];
        }
        return self::keep($j['data']['animes'] ?? []);
    }

    /** Página da obra. null = não existe ou bloqueada. */
    public static function anime(string $id): ?array
    {
        if (!preg_match('/^[A-Za-z0-9_-]{1,80}$/', $id) || self::isBlockedId($id)) {
            return null;
        }
        $c = self::rules()['custom'][$id] ?? null;
        if ($c) {
            return self::customDetail($c);
        }
        if (str_starts_with($id, 'ba_')) {
            return null;
        }
        [$st, $j] = self::api('/anime/' . $id);
        $d = $st === 200 ? ($j['data'] ?? null) : null;
        if (!is_array($d) || empty($d['hero']) || self::blockedItem($d['hero'])) {
            if ($st !== 200 && $st !== 404) {
                throw new \RuntimeException('O catálogo não respondeu agora.');
            }
            return null;
        }
        $d['recommendations']['items'] = self::keep($d['recommendations']['items'] ?? []);
        $d['relations']['items'] = self::keep($d['relations']['items'] ?? []);
        $d['episodes'] = array_values(array_filter($d['episodes'] ?? [], 'is_array'));
        $d['seasons'] = array_values(array_filter($d['seasons'] ?? [], 'is_array'));
        // Episódios que só existem no painel (a API ainda não tem) entram na lista.
        $media = Db::all('SELECT season, number, audio, title FROM episode_media WHERE anime_id = :a ORDER BY season, number', ['a' => $id]);
        if ($media) {
            $have = [];
            foreach ($d['episodes'] as $e) {
                $have[(int) ($e['season'] ?? 1) . ':' . (int) ($e['number'] ?? 1)] = true;
            }
            foreach ($media as $m) {
                $k = $m['season'] . ':' . $m['number'];
                if (isset($have[$k])) {
                    continue;
                }
                $have[$k] = true;
                $d['episodes'][] = [
                    'id' => 'm_' . $id . '_' . $m['season'] . '_' . $m['number'],
                    'title' => $m['title'] ?: 'Episódio ' . $m['number'],
                    'audio' => lang_label($m['audio']),
                    'season' => (int) $m['season'],
                    'number' => (int) $m['number'],
                    'still_src' => null,
                    'panel' => true,
                ];
                if (!in_array((int) $m['season'], array_map(static fn($s) => (int) ($s['number'] ?? 1), $d['seasons']), true)) {
                    $d['seasons'][] = ['number' => (int) $m['season'], 'title' => 'Temporada ' . $m['season']];
                }
            }
        }
        usort($d['episodes'], static fn($a, $b) => [(int) ($a['season'] ?? 1), (int) ($a['number'] ?? 1)] <=> [(int) ($b['season'] ?? 1), (int) ($b['number'] ?? 1)]);
        usort($d['seasons'], static fn($a, $b) => (int) ($a['number'] ?? 1) <=> (int) ($b['number'] ?? 1));
        $d['hero']['runtime_min'] = runtime_minutes($d['hero']['runtime'] ?? null);
        return $d;
    }

    private static function customDetail(array $c): array
    {
        $eps = self::rules()['eps'][$c['id']] ?? [];
        $movie = $c['format'] === 'movie';
        $first = $eps[0] ?? null;
        $seasons = array_values(array_unique(array_map(static fn($e) => $e['season'], $eps)));
        $hero = self::customItem($c) + [
            'trailer' => $c['trailer_url'] ?: null,
            'age_rating' => $c['age_rating'],
            'score' => null,
            'first_episode' => $first ? ['id' => self::epId($c['id'], $first['season'], $first['number']), 'season' => $first['season'], 'number' => $first['number']] : null,
        ];
        $hero['runtime_min'] = $c['runtime'] ? (int) $c['runtime'] : null;
        return [
            'hero' => $hero,
            'seasons' => array_map(static fn($s) => ['number' => $s, 'title' => 'Temporada ' . $s], $seasons),
            'episodes' => array_map(fn($e) => [
                'id' => self::epId($c['id'], $e['season'], $e['number']),
                'title' => $e['title'] ?: ($movie && count($eps) === 1 ? 'Filme' : 'Episódio ' . $e['number']),
                'audio' => self::audioLabel($e['audios']),
                'season' => $e['season'],
                'number' => $e['number'],
                'still_src' => null,
            ], $eps),
            'recommendations' => ['items' => []],
            'relations' => ['items' => []],
            'format' => $movie ? 'movie' : 'tv',
        ];
    }

    /**
     * Episódio: obra, temporada, número e streams da API (os players do painel são juntados em Player::choices).
     * Ids: da API, "ba_xxx_T_N" (obra própria) ou "m_<obra>_T_N" (episódio só do painel numa obra da API).
     */
    public static function episode(string $id): ?array
    {
        if (!preg_match('/^[A-Za-z0-9_-]{1,120}$/', $id)) {
            return null;
        }
        if (preg_match('/^(ba_[a-z0-9]{6,12})_(\d{1,3})_(\d{1,6})$/', $id, $m)) {
            $c = self::rules()['custom'][$m[1]] ?? null;
            if (!$c) {
                return null;
            }
            return ['id' => $id, 'anime_id' => $c['id'], 'season' => (int) $m[2], 'number' => (int) $m[3], 'streams' => [], 'anime' => ['id' => $c['id'], 'titles' => ['BR' => $c['title']], 'poster_src' => $c['poster_url']]];
        }
        if (preg_match('/^m_([A-Za-z0-9_-]{1,80})_(\d{1,3})_(\d{1,6})$/', $id, $m)) {
            if (self::isBlockedId($m[1])) {
                return null;
            }
            return ['id' => $id, 'anime_id' => $m[1], 'season' => (int) $m[2], 'number' => (int) $m[3], 'streams' => [], 'anime' => ['id' => $m[1]]];
        }
        [$st, $j] = self::api('/episode/' . $id);
        $d = $st === 200 ? ($j['data'] ?? null) : null;
        if (!is_array($d)) {
            if ($st !== 404) {
                throw new \RuntimeException('O catálogo não respondeu agora.');
            }
            return null;
        }
        if (!empty($d['anime']) && self::blockedItem($d['anime'])) {
            return null;
        }
        $d['anime_id'] = (string) ($d['anime']['id'] ?? '');
        $d['season'] = (int) ($d['season'] ?? 1);
        $d['number'] = (int) ($d['number'] ?? 1);
        $d['streams'] = array_values(array_filter($d['streams'] ?? [], static fn($s) => is_array($s) && empty($s['is_offline']) && str_starts_with((string) ($s['url'] ?? ''), 'https://')));
        return $d;
    }

    // ------------------------------------------------------------ qualidades do vídeo

    private static function allowedVideo(string $u): bool
    {
        $p = parse_url($u);
        if (!$p || ($p['scheme'] ?? '') !== 'https' || isset($p['port']) || isset($p['user'])) {
            return false;
        }
        $host = strtolower((string) ($p['host'] ?? ''));
        foreach ((array) Settings::get('catalog_video_hosts') as $h) {
            $h = strtolower(trim((string) $h));
            if ($h !== '' && ($host === $h || str_ends_with($host, '.' . $h))) {
                return true;
            }
        }
        return false;
    }

    /** Lê a playlist principal (HLS) e devolve as qualidades com o codec de cada uma. */
    public static function variants(string $src): ?array
    {
        if (strlen($src) > 600 || !self::allowedVideo($src)) {
            return null;
        }
        return Cache::remember('variants:' . $src, 60, static function () use ($src): ?array {
            $r = Http::get($src, ['ua' => 'Mozilla/5.0 BetterAnime/web', 'timeout' => 8]);
            $text = substr($r['body'], 0, 65536);
            if ($r['status'] !== 200 || !str_starts_with($text, '#EXTM3U')) {
                return null;
            }
            $lines = preg_split('/\r?\n/', $text) ?: [];
            $list = [];
            foreach ($lines as $i => $line) {
                if (count($list) >= 20 || !str_starts_with($line, '#EXT-X-STREAM-INF:')) {
                    continue;
                }
                $attrs = substr($line, 18);
                preg_match('/RESOLUTION=(\d+)x(\d+)/', $attrs, $res);
                preg_match('/CODECS="([^"]*)"/', $attrs, $cod);
                preg_match('/(?:^|,)BANDWIDTH=(\d+)/', $attrs, $bw);
                $next = '';
                for ($k = $i + 1; $k < count($lines); $k++) {
                    $l = trim($lines[$k]);
                    if ($l !== '' && $l[0] !== '#') {
                        $next = $l;
                        break;
                    }
                }
                if ($next === '') {
                    continue;
                }
                $abs = self::resolveUrl($src, $next);
                if (!self::allowedVideo($abs)) {
                    continue;
                }
                $list[] = ['url' => $abs, 'width' => (int) ($res[1] ?? 0), 'height' => (int) ($res[2] ?? 0), 'codecs' => $cod[1] ?? '', 'bandwidth' => (int) ($bw[1] ?? 0)];
            }
            return $list;
        });
    }

    public static function resolveUrl(string $base, string $ref): string
    {
        if (preg_match('#^https?://#i', $ref)) {
            return $ref;
        }
        $p = parse_url($base);
        $origin = $p['scheme'] . '://' . $p['host'];
        if (str_starts_with($ref, '/')) {
            return $origin . $ref;
        }
        $dir = preg_replace('#/[^/]*$#', '/', $p['path'] ?? '/');
        $path = $dir . $ref;
        $parts = [];
        foreach (explode('/', $path) as $seg) {
            if ($seg === '..') {
                array_pop($parts);
            } elseif ($seg !== '.') {
                $parts[] = $seg;
            }
        }
        return $origin . implode('/', $parts);
    }
}
