<?php
declare(strict_types=1);

/** Páginas públicas do site. */

use BA\Auth;
use BA\Catalog;
use BA\Comments;
use BA\Db;
use BA\Library;
use BA\Player;
use BA\Profiles;
use BA\Rooms;
use BA\Settings;
use BA\View;

/** Pede para escolher o perfil antes de assistir (quando a conta tem mais de um ou PIN). */
$pickProfile = static function (): void {
    if (Profiles::needsPicker()) {
        redirect(url('/perfis', ['next' => $_SERVER['REQUEST_URI'] ?? '/']));
    }
};

$router->get('/', static function () use ($pickProfile): void {
    $pickProfile();
    $home = [];
    try {
        $home = Catalog::home();
    } catch (Throwable $e) {
        error_log('[BA] home: ' . $e->getMessage());
    }
    $pid = Profiles::currentId();
    View::show('pages/home', [
        'home' => $home,
        'continue' => $pid ? Library::continueList($pid, 16) : [],
        'rooms' => Settings::get('rooms_open') ? Rooms::publicList(8) : [],
        'favs' => Library::favIds($pid),
    ], ['title' => '', 'description' => Settings::get('site_description')]);
});

$listing = static function (string $kind, string $title, string $path): void {
    $page = max(1, min(500, (int) query('pagina', '1')));
    $genre = mb_substr(query('genero'), 0, 40);
    $audio = in_array(query('audio'), ['dublado', 'legendado'], true) ? query('audio') : '';
    try {
        $list = Catalog::listing($kind, $page, $genre, $audio);
    } catch (Throwable $e) {
        error_log('[BA] list: ' . $e->getMessage());
        $list = ['data' => [], 'meta' => ['current_page' => 1, 'last_page' => 1, 'total' => 0, 'genres' => []], 'offline' => true];
    }
    View::show('pages/list', [
        'title' => $title, 'path' => $path, 'list' => $list, 'page' => $page, 'genre' => $genre, 'audio' => $audio,
        'favs' => Library::favIds(Profiles::currentId()),
    ], ['title' => $title . ($page > 1 ? " — página $page" : ''), 'description' => "$title dublados e legendados para assistir online no Better Anime."]);
};
$router->get('/animes', static fn() => $listing('animes', 'Animes', '/animes'));
$router->get('/filmes', static fn() => $listing('filmes', 'Filmes', '/filmes'));
$router->get('/todos', static fn() => $listing('todos', 'Todos os títulos', '/todos'));

$router->get('/lancamentos', static function (): void {
    $home = [];
    try {
        $home = Catalog::home();
    } catch (Throwable) {
    }
    $eps = [];
    foreach ($home['carousels'] ?? [] as $c) {
        if (($c['key'] ?? '') === 'new-episodes') {
            $eps = $c['items'];
        }
    }
    View::show('pages/releases', ['episodes' => $eps], ['title' => 'Lançamentos', 'description' => 'Episódios novos e calendário da semana no Better Anime.']);
});

$router->get('/busca', static function (): void {
    $q = mb_substr(query('q'), 0, 80);
    $page = max(1, min(100, (int) query('pagina', '1')));
    $res = ['data' => [], 'meta' => ['current_page' => 1, 'last_page' => 1, 'total' => 0]];
    if ($q !== '') {
        try {
            $res = Catalog::search($q, $page);
        } catch (Throwable) {
        }
    }
    View::show('pages/search', ['q' => $q, 'res' => $res, 'page' => $page, 'favs' => Library::favIds(Profiles::currentId())], ['title' => $q ? "Busca: $q" : 'Busca', 'noindex' => true]);
});

$router->get('/aleatorio', static function (): void {
    try {
        $l = Catalog::listing('animes', random_int(1, 5));
        $items = $l['data'] ?: Catalog::listing('animes', 1)['data'];
        if ($items) {
            redirect(url('/anime/' . rawurlencode((string) $items[array_rand($items)]['id'])));
        }
    } catch (Throwable) {
    }
    flash('error', 'Não foi possível sortear um anime agora.');
    redirect(url('/'));
});

$router->get('/anime/{id}', static function (string $id) use ($pickProfile): void {
    $pickProfile();
    try {
        $d = Catalog::anime($id);
    } catch (Throwable) {
        abort(503, 'Catálogo fora do ar', 'O catálogo não respondeu agora. Tente de novo em alguns segundos.');
    }
    if (!$d) {
        abort(404, 'Título não encontrado', 'Não encontramos este título. Ele pode ter sido removido do catálogo.');
    }
    $pid = Profiles::currentId();
    $hero = $d['hero'];
    $title = title_of($hero['titles'] ?? null);
    $rating = Db::one('SELECT ROUND(AVG(rating), 1) AS avg, COUNT(*) AS n FROM episode_ratings WHERE anime_id = :a', ['a' => $id]);
    View::show('pages/anime', [
        'id' => $id, 'd' => $d, 'title' => $title,
        'fav' => Library::has($pid, 'fav', $id), 'done' => Library::has($pid, 'done', $id),
        'progress' => Library::animeProgress($pid, $id),
        'last' => $pid ? Db::one('SELECT episode_id, season, number, position, duration FROM watch_history WHERE profile_id = :p AND anime_id = :a', ['p' => $pid, 'a' => $id]) : null,
        'rating' => $rating, 'favs' => Library::favIds($pid),
    ], [
        'title' => $title,
        'description' => str_limit((string) ($hero['synopsis'] ?? "Assistir $title online"), 160),
        'image' => tmdb_img($hero['backdrop_src'] ?? $hero['poster_src'] ?? '', 'w780'),
    ]);
});

// "Últimos Lançamentos" traz o id do episódio: descobre o anime e abre o player.
$router->get('/episodio/{id}', static function (string $id): void {
    try {
        $ep = Catalog::episode($id);
    } catch (Throwable) {
        abort(503, 'Catálogo fora do ar', 'O catálogo não respondeu agora. Tente de novo em alguns segundos.');
    }
    if (!$ep || $ep['anime_id'] === '') {
        abort(404, 'Episódio não encontrado');
    }
    redirect(url('/assistir/' . rawurlencode($ep['anime_id']) . '/' . rawurlencode($id), $_GET), 302);
});

$router->get('/assistir/{anime}/{episode}', static function (string $animeId, string $episodeId) use ($pickProfile): void {
    $pickProfile();
    try {
        $d = Catalog::anime($animeId);
        $ep = $d ? Catalog::episode($episodeId) : null;
    } catch (Throwable) {
        abort(503, 'Catálogo fora do ar', 'O catálogo não respondeu agora. Tente de novo em alguns segundos.');
    }
    if (!$d || !$ep) {
        abort(404, 'Episódio não encontrado', 'Este episódio não existe ou foi removido.');
    }
    $ep['anime_id'] = $animeId;
    $episodes = $d['episodes'];
    $idx = null;
    foreach ($episodes as $i => $e) {
        if ((string) $e['id'] === $episodeId) {
            $idx = $i;
        }
    }
    if ($idx === null) {
        foreach ($episodes as $i => $e) {
            if ((int) $e['season'] === $ep['season'] && (int) $e['number'] === $ep['number']) {
                $idx = $i;
            }
        }
    }
    $current = $idx !== null ? $episodes[$idx] : ['id' => $episodeId, 'season' => $ep['season'], 'number' => $ep['number'], 'title' => $ep['title'] ?? ''];
    $prev = $idx !== null && $idx > 0 ? $episodes[$idx - 1] : null;
    $next = $idx !== null ? ($episodes[$idx + 1] ?? null) : null;
    $choices = Player::choices($ep);
    $panelIntro = Player::panelIntro($animeId);
    $hero = $d['hero'];
    $title = title_of($hero['titles'] ?? null);
    $movie = ($d['format'] ?? '') === 'movie';
    $label = $movie && count($episodes) <= 1 ? 'Filme' : (($ep['season'] > 1 ? 'T' . $ep['season'] . ' · ' : '') . 'Episódio ' . $ep['number']);
    $pid = Profiles::currentId();
    $me = Auth::user();
    $epKey = $animeId . ':' . $ep['season'] . ':' . $ep['number'];
    View::show('pages/watch', [
        'animeId' => $animeId, 'episodeId' => $episodeId, 'd' => $d, 'ep' => $ep, 'current' => $current, 'prev' => $prev, 'next' => $next,
        'choices' => $choices, 'panelIntro' => $panelIntro, 'title' => $title, 'label' => $label, 'movie' => $movie, 'epKey' => $epKey,
        'resume' => Library::progress($pid, $episodeId), 'progress' => Library::animeProgress($pid, $animeId),
        'myRating' => $me ? (int) Db::value('SELECT rating FROM episode_ratings WHERE user_id = :u AND episode_key = :k', ['u' => $me['id'], 'k' => $epKey]) : 0,
        'comments' => Comments::forEpisode($epKey, $me ? (int) $me['id'] : null),
        'fav' => Library::has($pid, 'fav', $animeId),
    ], [
        'title' => "$title — $label",
        'description' => "Assistir $title $label online no Better Anime.",
        'image' => tmdb_img($current['still_src'] ?? $hero['backdrop_src'] ?? $hero['poster_src'] ?? '', 'w780'),
        'scripts' => ['vendor/hls.min.js', 'js/player.js'],
    ]);
});

$router->get('/ranking', static function (): void {
    $top = Db::all("SELECT f.anime_id, MAX(f.title) AS title, MAX(f.image) AS image, COUNT(*) AS n FROM favorites f WHERE f.list = 'fav' GROUP BY f.anime_id ORDER BY n DESC LIMIT 30");
    $rated = Db::all('SELECT anime_id, MAX(anime_title) AS title, ROUND(AVG(rating), 1) AS avg, COUNT(*) AS n FROM episode_ratings WHERE anime_id <> \'\' GROUP BY anime_id HAVING n >= 3 ORDER BY avg DESC, n DESC LIMIT 20');
    $watched = Db::all('SELECT anime_id, MAX(anime_title) AS title, MAX(image) AS image, COUNT(*) AS n FROM watch_history WHERE updated_at > UTC_TIMESTAMP() - INTERVAL 7 DAY GROUP BY anime_id ORDER BY n DESC LIMIT 20');
    View::show('pages/ranking', ['top' => $top, 'rated' => $rated, 'watched' => $watched], ['title' => 'Ranking', 'description' => 'Os animes mais favoritados e mais bem avaliados da comunidade Better Anime.']);
});

$router->get('/salas', static function (): void {
    $me = Auth::user();
    $tab = query('aba') === 'minhas' && $me ? 'minhas' : 'comunidade';
    View::show('pages/rooms', ['tab' => $tab, 'rooms' => $tab === 'minhas' ? Rooms::mine((int) $me['id']) : Rooms::publicList(48)], ['title' => 'Assistir junto', 'description' => 'Salas abertas por quem está assistindo agora no Better Anime.']);
});

$router->get('/sala/{id}', static function (string $id): void {
    $me = Auth::require();
    $room = Rooms::get($id);
    if (!$room) {
        abort(404, 'Sala não encontrada', 'Esta sala foi fechada ou o link está errado.');
    }
    Rooms::join($id, (int) $me['id']);
    $d = null;
    $ep = null;
    try {
        $d = Catalog::anime($room['anime_id']);
        $ep = Catalog::episode($room['episode_id']);
    } catch (Throwable) {
    }
    if ($ep) {
        $ep['anime_id'] = $room['anime_id'];
    }
    View::show('pages/room', [
        'room' => $room, 'd' => $d, 'ep' => $ep,
        'choices' => $ep ? Player::choices($ep) : [],
        'owner' => (int) $room['owner_id'] === (int) $me['id'],
    ], ['title' => $room['title'], 'noindex' => true, 'scripts' => ['vendor/hls.min.js', 'js/player.js', 'js/room.js']]);
});

$router->get('/u/{id:\d+}', static function (string $id): void {
    $u = Db::one('SELECT id, name, username, avatar_url, banner_url, bio, verified, email, email_public, created_at, last_seen_at, vip_until, current_room FROM users WHERE id = :id', ['id' => (int) $id]);
    if (!$u) {
        abort(404, 'Perfil não encontrado');
    }
    $me = Auth::user();
    $mainProfile = Db::value('SELECT id FROM viewer_profiles WHERE user_id = :u ORDER BY position, id LIMIT 1', ['u' => $u['id']]);
    View::show('pages/user', [
        'u' => $u,
        'followers' => (int) Db::value('SELECT COUNT(*) FROM follows WHERE followee = :u', ['u' => $u['id']]),
        'following' => (int) Db::value('SELECT COUNT(*) FROM follows WHERE follower = :u', ['u' => $u['id']]),
        'iFollow' => $me ? (bool) Db::value('SELECT 1 FROM follows WHERE follower = :a AND followee = :b', ['a' => $me['id'], 'b' => $u['id']]) : false,
        'favorites' => $mainProfile ? Db::all("SELECT anime_id AS id, title, image FROM favorites WHERE profile_id = :p AND list = 'fav' ORDER BY created_at DESC LIMIT 24", ['p' => $mainProfile]) : [],
        'room' => $u['current_room'] ? Rooms::get((string) $u['current_room']) : null,
        'isMe' => $me && (int) $me['id'] === (int) $u['id'],
    ], ['title' => $u['name'], 'image' => $u['avatar_url']]);
});

$router->get('/amigos', static function (): void {
    $me = Auth::require();
    $tab = in_array(query('aba'), ['seguindo', 'seguidores', 'buscar'], true) ? query('aba') : 'seguindo';
    $q = mb_substr(query('q'), 0, 40);
    $sql = 'SELECT u.id, u.name, u.username, u.avatar_url, u.verified, u.last_seen_at, u.current_room FROM users u ';
    $list = match ($tab) {
        'seguidores' => Db::all($sql . 'JOIN follows f ON f.follower = u.id WHERE f.followee = :me ORDER BY f.created_at DESC LIMIT 200', ['me' => $me['id']]),
        'buscar' => $q !== '' ? Db::all($sql . 'WHERE (u.name LIKE :q OR u.username LIKE :q2) AND u.id <> :me ORDER BY u.verified DESC, u.last_seen_at DESC LIMIT 50', ['q' => '%' . addcslashes($q, '%_') . '%', 'q2' => '%' . addcslashes($q, '%_') . '%', 'me' => $me['id']]) : [],
        default => Db::all($sql . 'JOIN follows f ON f.followee = u.id WHERE f.follower = :me ORDER BY (u.last_seen_at > UTC_TIMESTAMP() - INTERVAL 5 MINUTE) DESC, u.last_seen_at DESC LIMIT 200', ['me' => $me['id']]),
    };
    View::show('pages/friends', ['tab' => $tab, 'list' => $list, 'q' => $q], ['title' => 'Amigos', 'noindex' => true]);
});

$router->get('/vip', static function (): void {
    $me = Auth::user();
    if (!Settings::get('vip_enabled')) {
        abort(404);
    }
    if (query('pagamento') === 'falhou') {
        flash('error', 'O pagamento não foi concluído. Você pode tentar de novo.');
    }
    View::show('pages/vip', ['plans' => \BA\Vip::plans(), 'canTrial' => $me && !$me['trial_used_at'] && (int) Settings::get('vip_trial_days') > 0 && !$me['vip_until'], 'mp' => \BA\MercadoPago::configured()], ['title' => 'VIP', 'description' => (string) Settings::get('vip_subtitle')]);
});

$router->get('/vip/retorno', static function (): void {
    $me = Auth::require();
    $pid = query('payment_id') ?: query('collection_id');
    $r = $pid !== '' ? \BA\MercadoPago::process($pid) : ['ok' => false, 'status' => 'invalido'];
    Auth::refresh();
    $status = $r['status'] ?? '';
    if ($status === 'approved' && (int) ($r['user_id'] ?? 0) === (int) $me['id']) {
        flash('success', 'Pagamento aprovado! Seu VIP já está ativo.');
    } elseif (in_array($status, ['pending', 'in_process', 'authorized'], true)) {
        flash('info', 'Pagamento em análise. Assim que o Mercado Pago aprovar, o VIP ativa sozinho e você recebe um aviso.');
    } else {
        flash('error', 'Não conseguimos confirmar o pagamento ainda. Se você pagou, o VIP ativa sozinho em alguns minutos.');
    }
    redirect(url('/vip'));
});

foreach (['contato' => 'Contato', 'termos' => 'Termos de uso', 'privacidade' => 'Política de privacidade', 'ajuda' => 'Ajuda'] as $slug => $t) {
    $router->get('/' . $slug, static fn() => View::show('pages/' . $slug, [], ['title' => $t]));
}

$router->get('/cron', static function (): void {
    require BA_ROOT . '/cron.php';
    exit;
});

$router->get('/robots.txt', static function (): void {
    header('Content-Type: text/plain; charset=utf-8');
    echo "User-agent: *\nDisallow: /admin\nDisallow: /api/\nDisallow: /sala/\nDisallow: /busca\nSitemap: " . abs_url('/sitemap.xml') . "\n";
    exit;
});

$router->get('/sitemap.xml', static function (): void {
    header('Content-Type: application/xml; charset=utf-8');
    $urls = ['/', '/animes', '/filmes', '/lancamentos', '/ranking', '/salas', '/vip'];
    try {
        foreach (array_slice(Catalog::listing('animes', 1)['data'], 0, 60) as $it) {
            $urls[] = '/anime/' . rawurlencode((string) $it['id']);
        }
    } catch (Throwable) {
    }
    echo '<?xml version="1.0" encoding="UTF-8"?><urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">';
    foreach ($urls as $u) {
        echo '<url><loc>' . e(abs_url($u)) . '</loc></url>';
    }
    echo '</urlset>';
    exit;
});
