<?php
declare(strict_types=1);

/** API usada pelo JavaScript do site (JSON). Tudo que muda algo exige login e o token CSRF. */

use BA\Auth;
use BA\Catalog;
use BA\Comments;
use BA\Csrf;
use BA\Db;
use BA\Library;
use BA\MercadoPago;
use BA\Moderation;
use BA\Notify;
use BA\Pcloud;
use BA\Profiles;
use BA\RateLimit;
use BA\Rooms;
use BA\Settings;
use BA\View;

/** Pedido que muda algo: login + CSRF. */
$write = static function (): array {
    if (!is_post()) {
        json_error('Use POST.', 405);
    }
    Csrf::check();
    return Auth::require();
};

$router->get('/api/search', static function (): void {
    $q = mb_substr(query('q'), 0, 80);
    if (mb_strlen($q) < 2) {
        json_out(['data' => []]);
    }
    session_write_close();
    try {
        $r = Catalog::search($q);
    } catch (Throwable) {
        json_out(['data' => []]);
    }
    json_out(['data' => array_map(static fn($it) => [
        'id' => (string) $it['id'], 'title' => title_of($it['titles'] ?? null), 'image' => tmdb_img($it['poster_src'] ?? '', 'w185'),
        'meta' => trim(year_of($it['published_at'] ?? null) . ' · ' . audio_short($it['audio'] ?? null), ' ·'),
    ], array_slice($r['data'], 0, 8))], 200, ['Cache-Control' => 'public, max-age=60']);
});

$router->get('/api/releases', static function (): void {
    session_write_close();
    try {
        $list = Catalog::releases();
    } catch (Throwable) {
        json_error('O calendário não respondeu agora.', 502);
    }
    json_out(['data' => array_map(static fn($a) => [
        'id' => (string) $a['id'], 'title' => title_of($a['titles'] ?? null), 'image' => tmdb_img($a['poster_src'] ?? '', 'w185'),
        'date' => $a['next_air']['date'] ?? null, 'time' => substr((string) ($a['next_air']['time'] ?? ''), 0, 5), 'new_season' => !empty($a['next_air']['is_new_season']),
    ], array_values(array_filter($list, static fn($a) => !empty($a['next_air']['date']))))]);
});

$router->get('/api/variants', static function (): void {
    session_write_close();
    $v = Catalog::variants(query('src'));
    if ($v === null) {
        json_error('Não foi possível ler as qualidades.', 502);
    }
    json_out(['data' => ['variants' => $v]], 200, ['Cache-Control' => 'private, max-age=60']);
});

// pCloud (sem sessão: ver index.php)
$router->get('/api/pcloud/hls', static function (): void {
    $code = query('code');
    $fileid = query('fileid');
    if (!Pcloud::validCode($code) || ($fileid !== '' && !ctype_digit($fileid))) {
        http_response_code(400);
        exit('link inválido');
    }
    if (!Settings::get('pcloud_proxy')) {
        http_response_code(403);
        exit('repasse do pCloud desligado no painel');
    }
    $r = Pcloud::playlist($code, $fileid);
    http_response_code($r['status']);
    foreach ($r['headers'] ?? ['Content-Type' => 'text/plain; charset=utf-8'] as $k => $v) {
        header("$k: $v");
    }
    header('Access-Control-Expose-Headers: X-Hls-Segments, X-Hls-Seconds');
    echo $r['body'];
    exit;
});

$router->get('/api/pcloud/seg', static function (): void {
    $code = query('code');
    if (!Pcloud::validCode($code) || !ctype_digit(query('fileid')) || !Settings::get('pcloud_proxy')) {
        http_response_code(400);
        exit('link inválido');
    }
    Pcloud::streamSegment($code, query('fileid'));
    exit;
});

// Link para o navegador pedir o vídeo direto ao pCloud (código + arquivo) — só de players cadastrados.
$router->get('/api/pcloud/ref', static function (): void {
    session_write_close();
    $ref = Pcloud::ref(query('url'));
    if (!$ref || !Pcloud::allowed($ref['code'])) {
        json_error('Link do pCloud não cadastrado.', 403);
    }
    json_out(['code' => $ref['code'], 'fileid' => $ref['fileid'], 'proxy' => (bool) Settings::get('pcloud_proxy')]);
});

$router->post('/api/progress', static function () use ($write): void {
    $write();
    $pid = Profiles::currentId();
    $d = json_body();
    if (!$pid || empty($d['episode_id']) || empty($d['anime_id']) || !preg_match('/^[A-Za-z0-9_-]{1,120}$/', (string) $d['episode_id']) || !preg_match('/^[A-Za-z0-9_-]{1,80}$/', (string) $d['anime_id'])) {
        json_error('Dados inválidos.');
    }
    session_write_close();
    Library::saveProgress($pid, $d);
    json_out(['ok' => true]);
});

$router->post('/api/favorite', static function () use ($write): void {
    $write();
    $d = json_body();
    $id = (string) ($d['anime_id'] ?? '');
    if (!preg_match('/^[A-Za-z0-9_-]{1,80}$/', $id)) {
        json_error('Título inválido.');
    }
    $pid = Profiles::currentId();
    try {
        $on = Library::toggle((int) $pid, ($d['list'] ?? '') === 'done' ? 'done' : 'fav', $id, (string) ($d['title'] ?? ''), (string) ($d['image'] ?? ''));
    } catch (RuntimeException $e) {
        json_error($e->getMessage());
    }
    json_out(['ok' => true, 'on' => $on]);
});

$router->post('/api/continue/hide', static function () use ($write): void {
    $write();
    Library::hideContinue((int) Profiles::currentId(), (string) (json_body()['anime_id'] ?? ''));
    json_out(['ok' => true]);
});

$router->post('/api/comments', static function () use ($write): void {
    $me = $write();
    if (Auth::isBanned($me)) {
        json_error('Sua conta está suspensa.', 403);
    }
    $d = json_body();
    $key = (string) ($d['key'] ?? '');
    if (!preg_match('/^[A-Za-z0-9_:-]{3,160}$/', $key)) {
        json_error('Episódio inválido.');
    }
    $r = Comments::post($me, $key, (string) ($d['anime_id'] ?? ''), (string) ($d['body'] ?? ''), isset($d['parent']) ? (int) $d['parent'] : null, !empty($d['spoiler']));
    if (!$r['ok']) {
        json_error($r['error']);
    }
    json_out(['ok' => true, 'html' => View::partial('partials/comments', ['comments' => Comments::forEpisode($key, (int) $me['id']), 'me' => $me])]);
});

$router->post('/api/comments/{id:\d+}/like', static function (string $id) use ($write): void {
    $me = $write();
    $r = Comments::toggleLike((int) $me['id'], (int) $id);
    $r['ok'] ? json_out($r) : json_error($r['error']);
});

$router->post('/api/comments/{id:\d+}/delete', static function (string $id) use ($write): void {
    $me = $write();
    Comments::delete($me, (int) $id) ? json_out(['ok' => true]) : json_error('Você não pode apagar este comentário.', 403);
});

$router->post('/api/rating', static function () use ($write): void {
    $me = $write();
    $d = json_body();
    $key = (string) ($d['key'] ?? '');
    $rating = (int) ($d['rating'] ?? 0);
    if (!preg_match('/^[A-Za-z0-9_:-]{3,160}$/', $key) || $rating < 1 || $rating > 5) {
        json_error('Nota inválida.');
    }
    Db::exec('INSERT INTO episode_ratings (user_id, episode_key, anime_id, anime_title, rating) VALUES (:u, :k, :a, :t, :r)
              ON DUPLICATE KEY UPDATE rating = VALUES(rating), updated_at = UTC_TIMESTAMP()', [
        'u' => $me['id'], 'k' => $key, 'a' => mb_substr((string) ($d['anime_id'] ?? ''), 0, 80), 't' => mb_substr((string) ($d['anime_title'] ?? ''), 0, 255), 'r' => $rating,
    ]);
    json_out(['ok' => true]);
});

$router->post('/api/report', static function (): void {
    if (!is_post()) {
        json_error('Use POST.', 405);
    }
    Csrf::check();
    $me = Auth::user();
    if (!RateLimit::hit('report:' . ($me['id'] ?? client_ip()), 10, 3600)) {
        json_error('Você já mandou vários avisos. Obrigado! Tente mais tarde.');
    }
    $d = json_body();
    $key = (string) ($d['key'] ?? '');
    if (!preg_match('/^[A-Za-z0-9_:-]{3,160}$/', $key)) {
        json_error('Episódio inválido.');
    }
    Db::insert('episode_reports', [
        'user_id' => $me['id'] ?? null, 'episode_key' => $key, 'anime_id' => mb_substr((string) ($d['anime_id'] ?? ''), 0, 80),
        'anime_title' => mb_substr((string) ($d['anime_title'] ?? ''), 0, 255), 'episode_label' => mb_substr((string) ($d['label'] ?? ''), 0, 120),
        'reason' => mb_substr((string) ($d['reason'] ?? 'outro'), 0, 60), 'details' => Moderation::text((string) ($d['details'] ?? ''), 1000),
    ]);
    json_out(['ok' => true]);
});

$router->post('/api/follow/{id:\d+}', static function (string $id) use ($write): void {
    $me = $write();
    $target = (int) $id;
    if ($target === (int) $me['id'] || !Db::value('SELECT 1 FROM users WHERE id = :id', ['id' => $target])) {
        json_error('Conta inválida.');
    }
    $had = Db::exec('DELETE FROM follows WHERE follower = :a AND followee = :b', ['a' => $me['id'], 'b' => $target]);
    if (!$had) {
        if (!RateLimit::hit('follow:' . $me['id'], 60, 3600)) {
            json_error('Calma! Muitas ações seguidas.');
        }
        Db::exec('INSERT IGNORE INTO follows (follower, followee) VALUES (:a, :b)', ['a' => $me['id'], 'b' => $target]);
        Notify::send($target, 'Novo seguidor', $me['name'] . ' começou a seguir você.', 'social', url('/u/' . $me['id']), (int) $me['id']);
    }
    json_out(['ok' => true, 'following' => !$had]);
});

$router->post('/api/block/{id:\d+}', static function (string $id) use ($write): void {
    $me = $write();
    if ((int) $id === (int) $me['id']) {
        json_error('Conta inválida.');
    }
    Db::exec('INSERT IGNORE INTO user_blocks (blocker, blocked) VALUES (:a, :b)', ['a' => $me['id'], 'b' => (int) $id]);
    Db::exec('DELETE FROM follows WHERE (follower = :a AND followee = :b) OR (follower = :b2 AND followee = :a2)', ['a' => $me['id'], 'b' => (int) $id, 'a2' => $me['id'], 'b2' => (int) $id]);
    json_out(['ok' => true]);
});

$router->post('/api/user-report/{id:\d+}', static function (string $id) use ($write): void {
    $me = $write();
    if (!RateLimit::hit('ureport:' . $me['id'], 10, 86400)) {
        json_error('Você já mandou várias denúncias hoje.');
    }
    $d = json_body();
    Db::insert('user_reports', ['reporter' => $me['id'], 'reported' => (int) $id, 'reason' => mb_substr((string) ($d['reason'] ?? 'outro'), 0, 60), 'details' => Moderation::text((string) ($d['details'] ?? ''), 1000)]);
    json_out(['ok' => true]);
});

$router->get('/api/notifications', static function (): void {
    $me = Auth::require();
    $list = Notify::listFor($me, 12);
    $unread = Notify::unread($me);
    Notify::markRead((int) $me['id']);
    json_out(['unread' => $unread, 'data' => array_map(static fn($n) => [
        'about' => $n['about'], 'message' => str_limit((string) $n['message'], 160), 'link' => safe_link($n['link']) ?: (str_starts_with((string) $n['link'], '/') ? $n['link'] : ''),
        'ago' => time_ago($n['publish_at']), 'kind' => $n['kind'],
    ], $list)]);
});

// ---------------------------------------------------------------- salas

$router->post('/api/rooms', static function () use ($write): void {
    $me = $write();
    $d = json_body();
    foreach (['anime_id', 'episode_id'] as $k) {
        if (!preg_match('/^[A-Za-z0-9_-]{1,120}$/', (string) ($d[$k] ?? ''))) {
            json_error('Episódio inválido.');
        }
    }
    $r = Rooms::create($me, $d);
    $r['ok'] ? json_out(['ok' => true, 'url' => url('/sala/' . $r['id'])]) : json_error($r['error']);
});

$roomOr404 = static function (string $id): array {
    $room = Rooms::get($id);
    if (!$room) {
        json_error('A sala foi fechada.', 410);
    }
    return $room;
};

$router->get('/api/rooms/{id}/poll', static function (string $id) use ($roomOr404): void {
    $me = Auth::require();
    session_write_close();
    $room = $roomOr404($id);
    json_out(Rooms::poll($room, (int) $me['id'], max(0, (int) query('after', '0'))));
});

$router->post('/api/rooms/{id}/state', static function (string $id) use ($write, $roomOr404): void {
    $me = $write();
    session_write_close();
    $room = $roomOr404($id);
    if ((int) $room['owner_id'] !== (int) $me['id']) {
        json_error('Só o dono controla o vídeo.', 403);
    }
    Rooms::setState($room, json_body());
    json_out(['ok' => true]);
});

$router->post('/api/rooms/{id}/say', static function (string $id) use ($write, $roomOr404): void {
    $me = $write();
    session_write_close();
    $r = Rooms::say($roomOr404($id), $me, (string) (json_body()['body'] ?? ''));
    $r['ok'] ? json_out($r) : json_error($r['error']);
});

$router->post('/api/rooms/{id}/close', static function (string $id) use ($write, $roomOr404): void {
    $me = $write();
    $room = $roomOr404($id);
    if ((int) $room['owner_id'] !== (int) $me['id'] && !Auth::can('salas')) {
        json_error('Só o dono fecha a sala.', 403);
    }
    Rooms::close($room);
    json_out(['ok' => true]);
});

// ---------------------------------------------------------------- Mercado Pago

$router->any('/api/mp/webhook', static function (): void {
    $body = json_body();
    $type = (string) ($body['type'] ?? $_GET['type'] ?? $_GET['topic'] ?? '');
    $id = (string) ($body['data']['id'] ?? $_GET['data_id'] ?? $_GET['data.id'] ?? $_GET['id'] ?? '');
    if ($type !== 'payment' || $id === '') {
        json_out(['ok' => true, 'ignored' => true]);
    }
    if (!MercadoPago::validSignature($id)) {
        json_error('assinatura inválida', 401);
    }
    $r = MercadoPago::process($id);
    json_out(['ok' => true, 'status' => $r['status'] ?? '']);
});

// ---------------------------------------------------------------- config pública (site e apps)

$router->get('/api/config', static function (): void {
    session_write_close();
    json_out(['data' => Settings::publicValues()], 200, ['Cache-Control' => 'public, max-age=60']);
});

$router->get('/api/ping', static fn() => json_out(['ok' => true, 'time' => time(), 'version' => BA_VERSION]));
