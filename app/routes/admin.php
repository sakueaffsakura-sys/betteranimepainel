<?php
declare(strict_types=1);

/** Painel (/admin): só a equipe. O dono vê tudo; moderadores só as abas liberadas em Equipe. */

use BA\Audit;
use BA\Auth;
use BA\Cache;
use BA\Catalog;
use BA\Csrf;
use BA\Db;
use BA\Mailer;
use BA\MercadoPago;
use BA\Notify;
use BA\Pcloud;
use BA\Rooms;
use BA\Settings;
use BA\Tmdb;
use BA\Upload;
use BA\View;
use BA\Vip;

/** Abre uma tela do painel conferindo a permissão da aba. */
$page = static function (string $tab, string $view, array $data = [], string $title = '', string $actions = ''): never {
    Auth::requireTab($tab);
    View::show('admin/' . $view, $data + ['tab' => $tab], ['layout' => 'admin/layout', 'tab' => $tab, 'title' => $title ?: Auth::TABS[$tab], 'actions' => $actions]);
};

/** POST do painel: confere aba e CSRF. */
$post = static function (string $tab): array {
    Auth::requireTab($tab);
    Csrf::check();
    return Auth::user();
};

$back = static function (string $type, string $msg, ?string $to = null): never {
    flash($type, $msg);
    redirect($to ?? ($_SERVER['HTTP_REFERER'] ?? url('/admin')));
};

$bool = static fn(string $k): bool => !empty($_POST[$k]);

// ---------------------------------------------------------------- início

$router->get('/admin', static function () use ($page): void {
    Auth::require();
    if (!Auth::staff()) {
        abort(403, 'Sem permissão', 'O painel é só para a equipe do Better Anime.');
    }
    $n = static fn(string $sql) => (int) Db::value($sql);
    $stats = [
        'Contas' => $n('SELECT COUNT(*) FROM users'),
        'Novas hoje' => $n('SELECT COUNT(*) FROM users WHERE created_at >= UTC_DATE()'),
        'Online agora' => $n('SELECT COUNT(*) FROM users WHERE last_seen_at > UTC_TIMESTAMP() - INTERVAL 5 MINUTE'),
        'VIP ativos' => $n('SELECT COUNT(*) FROM users WHERE vip_until > UTC_TIMESTAMP()'),
        'Assistindo (24 h)' => $n('SELECT COUNT(DISTINCT profile_id) FROM watch_progress WHERE updated_at > UTC_TIMESTAMP() - INTERVAL 1 DAY'),
        'Comentários hoje' => $n('SELECT COUNT(*) FROM episode_comments WHERE created_at >= UTC_DATE()'),
        'Problemas abertos' => $n("SELECT COUNT(*) FROM episode_reports WHERE status = 'aberto'"),
        'Salas ao vivo' => $n('SELECT COUNT(*) FROM watch_rooms WHERE owner_seen_at > UTC_TIMESTAMP() - INTERVAL 3 MINUTE'),
    ];
    $money = Db::one("SELECT COALESCE(SUM(amount), 0) AS month FROM vip_events WHERE source = 'mercadopago' AND created_at >= DATE_FORMAT(UTC_TIMESTAMP(), '%Y-%m-01')");
    $page('inicio', 'home', [
        'stats' => $stats,
        'monthRevenue' => (float) ($money['month'] ?? 0),
        'signups' => Db::all('SELECT DATE(created_at) AS d, COUNT(*) AS n FROM users WHERE created_at > UTC_TIMESTAMP() - INTERVAL 14 DAY GROUP BY DATE(created_at) ORDER BY d'),
        'recentUsers' => Db::all('SELECT id, name, email, avatar_url, created_at FROM users ORDER BY id DESC LIMIT 8'),
        'reports' => Db::all("SELECT * FROM episode_reports WHERE status = 'aberto' ORDER BY id DESC LIMIT 6"),
        'cron' => Db::all('SELECT * FROM cron_runs ORDER BY task'),
    ], 'Início');
});

// ---------------------------------------------------------------- usuários

$router->get('/admin/usuarios', static function () use ($page): void {
    $q = mb_substr(query('q'), 0, 80);
    $f = query('filtro');
    $p = max(1, (int) query('pagina', '1'));
    $where = ['1 = 1'];
    $params = [];
    if ($q !== '') {
        if (ctype_digit($q)) {
            $where[] = 'u.id = :id';
            $params['id'] = (int) $q;
        } else {
            $where[] = '(u.name LIKE :q OR u.email LIKE :q2 OR u.username LIKE :q3)';
            $params += ['q' => "%$q%", 'q2' => "%$q%", 'q3' => "%$q%"];
        }
    }
    $where[] = match ($f) {
        'vip' => 'u.vip_until > UTC_TIMESTAMP()',
        'equipe' => '(u.is_admin = 1 OR s.user_id IS NOT NULL)',
        'suspensos' => 'u.banned_until > UTC_TIMESTAMP()',
        'verificados' => 'u.verified = 1',
        'online' => 'u.last_seen_at > UTC_TIMESTAMP() - INTERVAL 5 MINUTE',
        default => '1 = 1',
    };
    $sqlWhere = implode(' AND ', $where);
    $total = (int) Db::value("SELECT COUNT(*) FROM users u LEFT JOIN staff_members s ON s.user_id = u.id WHERE $sqlWhere", $params);
    $rows = Db::all("SELECT u.*, s.role FROM users u LEFT JOIN staff_members s ON s.user_id = u.id WHERE $sqlWhere ORDER BY u.id DESC LIMIT 50 OFFSET " . (($p - 1) * 50), $params);
    $page('usuarios', 'users', ['rows' => $rows, 'q' => $q, 'f' => $f, 'p' => $p, 'last' => max(1, (int) ceil($total / 50)), 'total' => $total]);
});

$router->get('/admin/usuarios/{id:\d+}', static function (string $id) use ($page): void {
    $u = Db::one('SELECT u.*, s.role, s.tabs FROM users u LEFT JOIN staff_members s ON s.user_id = u.id WHERE u.id = :id', ['id' => (int) $id]);
    if (!$u) {
        abort(404);
    }
    $page('usuarios', 'user', [
        'u' => $u,
        'profiles' => Db::all('SELECT * FROM viewer_profiles WHERE user_id = :u ORDER BY position', ['u' => $u['id']]),
        'events' => Db::all('SELECT * FROM vip_events WHERE user_id = :u ORDER BY id DESC LIMIT 20', ['u' => $u['id']]),
        'payments' => Db::all('SELECT * FROM mp_payments WHERE user_id = :u ORDER BY created_at DESC LIMIT 20', ['u' => $u['id']]),
        'comments' => Db::all('SELECT id, body, episode_key, created_at FROM episode_comments WHERE user_id = :u ORDER BY id DESC LIMIT 10', ['u' => $u['id']]),
    ], $u['name']);
});

$router->post('/admin/usuarios/{id:\d+}', static function (string $id) use ($post, $back, $bool): void {
    $me = $post('usuarios');
    $u = Db::one('SELECT * FROM users WHERE id = :id', ['id' => (int) $id]);
    if (!$u) {
        abort(404);
    }
    $act = input('act');
    $isOwnerTarget = (int) $u['is_admin'] === 1;
    if ($isOwnerTarget && !(int) $me['is_admin']) {
        $back('error', 'Só um dono mexe na conta de outro dono.');
    }
    switch ($act) {
        case 'dados':
            $email = mb_strtolower(input('email'));
            if (!filter_var($email, FILTER_VALIDATE_EMAIL)) {
                $back('error', 'E-mail inválido.');
            }
            if (Db::value('SELECT 1 FROM users WHERE email = :e AND id <> :id', ['e' => $email, 'id' => $u['id']])) {
                $back('error', 'Este e-mail é de outra conta.');
            }
            Db::update('users', ['name' => mb_substr(input('name'), 0, 60) ?: $u['name'], 'email' => $email, 'verified' => $bool('verified') ? 1 : 0], 'id = :id', ['id' => $u['id']]);
            Audit::log('usuario.editar', $u['email'], ['verified' => $bool('verified')]);
            $back('success', 'Conta salva.');
        case 'vip':
            $days = (int) input('days');
            if (input('mode') === 'tirar') {
                Db::update('users', ['vip_until' => null], 'id = :id', ['id' => $u['id']]);
                Audit::log('vip.tirar', $u['email']);
                $back('success', 'VIP retirado.');
            }
            if ($days < 1 || $days > 3650) {
                $back('error', 'Digite de 1 a 3650 dias.');
            }
            $until = Vip::grant((int) $u['id'], $days, 'painel', 'painel', 0, (int) $me['id']);
            Audit::log('vip.dar', $u['email'], ['dias' => $days]);
            $back('success', "+$days dias de VIP (até " . local_time($until, 'd/m/Y') . ').');
        case 'suspender':
            $days = (int) input('days');
            if ((int) $u['id'] === (int) $me['id']) {
                $back('error', 'Você não pode suspender a própria conta.');
            }
            if ($days <= 0) {
                Db::update('users', ['banned_until' => null, 'ban_reason' => ''], 'id = :id', ['id' => $u['id']]);
                Audit::log('usuario.liberar', $u['email']);
                $back('success', 'Suspensão retirada.');
            }
            Db::update('users', ['banned_until' => gmdate('Y-m-d H:i:s', time() + 86400 * min($days, 36500)), 'ban_reason' => mb_substr(input('reason'), 0, 300)], 'id = :id', ['id' => $u['id']]);
            Db::exec("DELETE FROM user_tokens WHERE user_id = :u AND kind = 'lembrar'", ['u' => $u['id']]);
            Audit::log('usuario.suspender', $u['email'], ['dias' => $days, 'motivo' => input('reason')]);
            $back('success', "Conta suspensa por $days dia(s).");
        case 'senha':
            $p = (string) ($_POST['password'] ?? '');
            if (strlen($p) < 8) {
                $back('error', 'A senha precisa ter 8 caracteres ou mais.');
            }
            Db::update('users', ['password_hash' => password_hash($p, PASSWORD_DEFAULT)], 'id = :id', ['id' => $u['id']]);
            Db::exec("DELETE FROM user_tokens WHERE user_id = :u AND kind = 'lembrar'", ['u' => $u['id']]);
            Audit::log('usuario.senha', $u['email']);
            $back('success', 'Senha trocada. Passe a senha nova para a pessoa por um canal seguro.');
        case 'aviso':
            Notify::send((int) $u['id'], input('about') ?: 'Aviso da equipe', input('message'), 'equipe', input('link'));
            Audit::log('aviso.usuario', $u['email']);
            $back('success', 'Aviso enviado.');
        case 'apagar':
            if ((int) $u['id'] === (int) $me['id'] || $isOwnerTarget) {
                $back('error', 'Esta conta não pode ser apagada por aqui.');
            }
            if (input('confirm') !== 'APAGAR') {
                $back('error', 'Digite APAGAR para confirmar.');
            }
            Db::exec('DELETE FROM users WHERE id = :id', ['id' => $u['id']]);
            Audit::log('usuario.apagar', $u['email']);
            $back('success', 'Conta apagada.', url('/admin/usuarios'));
    }
    $back('error', 'Ação desconhecida.');
});

// ---------------------------------------------------------------- avisos

$router->get('/admin/avisos', static function () use ($page): void {
    $page('avisos', 'notices', ['rows' => Db::all('SELECT n.*, u.email FROM notifications n LEFT JOIN users u ON u.id = n.user_id ORDER BY n.publish_at DESC LIMIT 80')]);
});

$router->post('/admin/avisos', static function () use ($post, $back): void {
    $post('avisos');
    if (input('act') === 'apagar') {
        Db::exec('DELETE FROM notifications WHERE id = :id', ['id' => (int) input('id')]);
        $back('success', 'Aviso apagado.');
    }
    $about = mb_substr(input('about'), 0, 120);
    $msg = mb_substr(input('message'), 0, 4000);
    if ($about === '' || $msg === '') {
        $back('error', 'Escreva o título e a mensagem.');
    }
    $userId = null;
    if (input('to') !== '') {
        $userId = (int) Db::value('SELECT id FROM users WHERE email = :e OR id = :id', ['e' => mb_strtolower(input('to')), 'id' => ctype_digit(input('to')) ? (int) input('to') : 0]);
        if (!$userId) {
            $back('error', 'Não achei a conta ' . input('to') . '.');
        }
    }
    $at = null;
    if (input('publish_at') !== '') {
        try {
            $at = (new DateTimeImmutable(input('publish_at'), app_tz()))->setTimezone(new DateTimeZone('UTC'))->format('Y-m-d H:i:s');
        } catch (Throwable) {
            $back('error', 'Data inválida.');
        }
    }
    $link = input('link');
    Notify::send($userId, $about, $msg, $userId ? 'equipe' : 'geral', safe_link($link) ?: (str_starts_with($link, '/') ? $link : ''), null, $at);
    Audit::log('aviso.enviar', $userId ? '#' . $userId : 'todos', ['titulo' => $about, 'quando' => $at]);
    $back('success', $at ? 'Aviso agendado.' : 'Aviso enviado.');
});

// ---------------------------------------------------------------- catálogo

$router->get('/admin/catalogo', static function () use ($page): void {
    $results = [];
    $q = mb_substr(query('q'), 0, 80);
    if ($q !== '') {
        try {
            $results = array_slice(Catalog::search($q)['data'], 0, 24);
        } catch (Throwable) {
        }
    }
    $tmdb = [];
    if (query('tmdb') !== '' && Tmdb::configured()) {
        $tmdb = Tmdb::search(mb_substr(query('tmdb'), 0, 80));
    }
    $edit = null;
    if (query('editar') !== '') {
        $edit = Db::one('SELECT * FROM custom_animes WHERE id = :id', ['id' => query('editar')]);
    } elseif (query('importar') !== '' && preg_match('/^(tv|movie):(\d+)$/', query('importar'), $m)) {
        $edit = Tmdb::details($m[1], (int) $m[2]);
        if ($edit) {
            $edit['genres'] = json_encode($edit['genres'], JSON_UNESCAPED_UNICODE);
            $edit['id'] = '';
            $edit['visible'] = 1;
            $edit['audio'] = 'Legendado';
            $edit['age_rating'] = 'L';
        }
    }
    $page('catalogo', 'catalog', [
        'q' => $q, 'results' => $results, 'tmdb' => $tmdb, 'edit' => $edit,
        'blocked' => Db::all('SELECT * FROM blocked_animes ORDER BY created_at DESC'),
        'custom' => Db::all('SELECT c.*, (SELECT COUNT(*) FROM episode_media m WHERE m.anime_id = c.id) AS eps FROM custom_animes c ORDER BY c.created_at DESC'),
        'intros' => Db::all('SELECT * FROM anime_intros ORDER BY updated_at DESC LIMIT 50'),
        'tmdbOn' => Tmdb::configured(),
    ]);
});

$router->post('/admin/catalogo', static function () use ($post, $back, $bool): void {
    $me = $post('catalogo');
    $act = input('act');
    $done = static function (string $msg) use ($back): never {
        Catalog::flushRules();
        Cache::forget('page:home');
        $back('success', $msg);
    };
    if ($act === 'bloquear') {
        $id = input('anime_id');
        if (!preg_match('/^[A-Za-z0-9_-]{1,80}$/', $id)) {
            $back('error', 'Id inválido.');
        }
        Db::exec('REPLACE INTO blocked_animes (anime_id, title, titles, reason) VALUES (:i, :t, :ts, :r)', [
            'i' => $id, 't' => mb_substr(input('title'), 0, 255), 'ts' => json_encode(array_values(array_filter(array_map('trim', explode(',', input('titles'))))), JSON_UNESCAPED_UNICODE), 'r' => mb_substr(input('reason'), 0, 300),
        ]);
        Audit::log('catalogo.bloquear', input('title') . " ($id)");
        $done('Obra bloqueada: some do site e do app.');
    }
    if ($act === 'desbloquear') {
        Db::exec('DELETE FROM blocked_animes WHERE anime_id = :i', ['i' => input('anime_id')]);
        Audit::log('catalogo.desbloquear', input('anime_id'));
        $done('Obra liberada.');
    }
    if ($act === 'salvar_obra') {
        $id = input('id');
        $title = mb_substr(input('title'), 0, 255);
        if ($title === '') {
            $back('error', 'Digite o nome da obra.');
        }
        $row = [
            'title' => $title, 'title_alt' => mb_substr(input('title_alt'), 0, 255), 'format' => input('format') === 'movie' ? 'movie' : 'series',
            'synopsis' => mb_substr(input('synopsis'), 0, 5000), 'genres' => json_encode(array_values(array_filter(array_map('trim', explode(',', input('genres'))))), JSON_UNESCAPED_UNICODE),
            'year' => (int) input('year') ?: null, 'audio' => mb_substr(input('audio'), 0, 40) ?: 'Legendado', 'status' => mb_substr(input('status'), 0, 30) ?: 'Completo',
            'age_rating' => mb_substr(input('age_rating'), 0, 5) ?: 'L', 'runtime' => (int) input('runtime') ?: null,
            'poster_url' => safe_link(input('poster_url')), 'backdrop_url' => safe_link(input('backdrop_url')), 'trailer_url' => safe_link(input('trailer_url')),
            'tmdb_id' => (int) input('tmdb_id') ?: null, 'visible' => $bool('visible') ? 1 : 0,
        ];
        foreach (['poster_file' => 'poster_url', 'backdrop_file' => 'backdrop_url'] as $f => $col) {
            if (!empty($_FILES[$f]['name'])) {
                $up = Upload::image($_FILES[$f], 'capas', 6 * 1048576);
                if (!$up['ok']) {
                    $back('error', $up['error']);
                }
                $row[$col] = $up['url'];
            }
        }
        if ($id !== '' && Db::value('SELECT 1 FROM custom_animes WHERE id = :id', ['id' => $id])) {
            Db::update('custom_animes', $row, 'id = :id', ['id' => $id]);
            Audit::log('obra.editar', $title);
        } else {
            $id = 'ba_' . random_code(9);
            Db::insert('custom_animes', $row + ['id' => $id, 'created_by' => $me['id']]);
            Audit::log('obra.criar', $title);
        }
        Catalog::flushRules();
        Cache::forget('page:home');
        $back('success', 'Obra salva. Agora cadastre os episódios em "Episódios e players".', url('/admin/midias', ['anime' => $id]));
    }
    if ($act === 'apagar_obra') {
        $id = input('id');
        Db::exec('DELETE FROM custom_animes WHERE id = :id', ['id' => $id]);
        Db::exec('DELETE FROM episode_media WHERE anime_id = :id', ['id' => $id]);
        Audit::log('obra.apagar', $id);
        $done('Obra e episódios apagados.');
    }
    if ($act === 'abertura') {
        $id = input('anime_id');
        $s = (int) input('start');
        $e = (int) input('end');
        if (!preg_match('/^[A-Za-z0-9_-]{1,80}$/', $id) || $e <= $s || $e - $s > 300) {
            $back('error', 'Confira o id e os segundos (fim maior que o começo, até 5 minutos).');
        }
        Db::exec('REPLACE INTO anime_intros (anime_id, title, start_sec, end_sec) VALUES (:a, :t, :s, :e)', ['a' => $id, 't' => mb_substr(input('title'), 0, 255), 's' => $s, 'e' => $e]);
        $back('success', 'Abertura salva.');
    }
    if ($act === 'apagar_abertura') {
        Db::exec('DELETE FROM anime_intros WHERE anime_id = :a', ['a' => input('anime_id')]);
        $back('success', 'Abertura apagada.');
    }
    if ($act === 'tmdb_key') {
        Settings::set('tmdb_key', input('tmdb_key'));
        Audit::log('config.tmdb');
        $back('success', input('tmdb_key') ? 'Chave do TMDB salva.' : 'Chave do TMDB apagada.');
    }
    $back('error', 'Ação desconhecida.');
});

// ---------------------------------------------------------------- episódios e players

$router->get('/admin/midias', static function () use ($page): void {
    $anime = query('anime');
    $rows = [];
    $info = null;
    if ($anime !== '' && preg_match('/^[A-Za-z0-9_-]{1,80}$/', $anime)) {
        $rows = Db::all('SELECT * FROM episode_media WHERE anime_id = :a ORDER BY season, number, audio', ['a' => $anime]);
        try {
            $info = Catalog::anime($anime);
        } catch (Throwable) {
        }
    } else {
        $rows = Db::all('SELECT * FROM episode_media ORDER BY id DESC LIMIT 60');
    }
    $results = [];
    if (query('q') !== '') {
        try {
            $results = array_slice(Catalog::search(mb_substr(query('q'), 0, 80))['data'], 0, 18);
        } catch (Throwable) {
        }
    }
    $page('midias', 'media', ['anime' => $anime, 'rows' => $rows, 'info' => $info, 'results' => $results, 'q' => query('q'), 'edit' => query('editar') !== '' ? Db::one('SELECT * FROM episode_media WHERE id = :id', ['id' => (int) query('editar')]) : null]);
});

$router->post('/admin/midias', static function () use ($post, $back): void {
    $me = $post('midias');
    $act = input('act');
    $flush = static function (): void {
        Catalog::flushRules();
        Cache::forget('page:home');
    };
    if ($act === 'apagar') {
        $m = Db::one('SELECT anime_id, season, number, audio FROM episode_media WHERE id = :id', ['id' => (int) input('id')]);
        Db::exec('DELETE FROM episode_media WHERE id = :id', ['id' => (int) input('id')]);
        $flush();
        Audit::log('midia.apagar', $m ? "{$m['anime_id']} T{$m['season']}E{$m['number']} {$m['audio']}" : '');
        $back('success', 'Player apagado.');
    }
    $anime = input('anime_id');
    if (!preg_match('/^[A-Za-z0-9_-]{1,80}$/', $anime)) {
        $back('error', 'Escolha a obra.');
    }
    $audio = input('audio') === 'dublado' ? 'dublado' : 'legendado';
    $kind = in_array(input('kind'), ['video', 'embed', 'pcloud'], true) ? input('kind') : 'video';
    $title = mb_substr(input('anime_title'), 0, 255);
    $own = str_starts_with($anime, 'ba_');
    // Ids dos episódios da API (para aparecer em Lançamentos com o id certo).
    $apiIds = [];
    if (!$own) {
        try {
            foreach ((Catalog::anime($anime)['episodes'] ?? []) as $e) {
                if (empty($e['panel'])) {
                    $apiIds[(int) $e['season'] . ':' . (int) $e['number']] = (string) $e['id'];
                }
            }
        } catch (Throwable) {
        }
    }
    $save = static function (int $season, int $number, string $url, string $epTitle, ?int $id) use ($anime, $audio, $kind, $title, $own, $apiIds, $me): void {
        $ref = $kind === 'pcloud' ? Pcloud::ref($url) : null;
        $row = [
            'anime_id' => $anime, 'anime_title' => $title, 'season' => $season, 'number' => $number, 'audio' => $audio, 'kind' => $kind, 'url' => $url,
            'title' => mb_substr($epTitle, 0, 200), 'note' => mb_substr(input('note'), 0, 300),
            'episode_id' => $own ? "{$anime}_{$season}_{$number}" : ($apiIds["$season:$number"] ?? null),
            'ref_code' => $ref['code'] ?? null, 'ref_fileid' => $ref['fileid'] ?? null,
        ];
        if ($id) {
            Db::update('episode_media', $row, 'id = :id', ['id' => $id]);
        } else {
            Db::exec('INSERT INTO episode_media (anime_id, anime_title, season, number, audio, kind, url, title, note, episode_id, ref_code, ref_fileid, created_by)
                      VALUES (:anime_id, :anime_title, :season, :number, :audio, :kind, :url, :title, :note, :episode_id, :ref_code, :ref_fileid, :cb)
                      ON DUPLICATE KEY UPDATE kind = VALUES(kind), url = VALUES(url), title = VALUES(title), note = VALUES(note), episode_id = VALUES(episode_id), ref_code = VALUES(ref_code), ref_fileid = VALUES(ref_fileid)', $row + ['cb' => $me['id']]);
        }
    };
    $check = static function (string $url) use ($kind, $back): void {
        if (!preg_match('#^https://\S+$#', $url)) {
            $back('error', 'O link precisa começar com https:// (' . str_limit($url, 60) . ').');
        }
        if ($kind === 'pcloud' && !Pcloud::ref($url)) {
            $back('error', 'Link do pCloud inválido. Use o link público (…pcloud.link/publink/show?code=…).');
        }
    };
    if ($act === 'salvar') {
        $url = input('url');
        $check($url);
        $save(max(0, (int) input('season')), max(0, (int) input('number')), $url, input('title'), input('id') !== '' ? (int) input('id') : null);
        $flush();
        Cache::forget('pc:allow:' . (Pcloud::ref($url)['code'] ?? ''));
        Audit::log('midia.salvar', "$anime T" . input('season') . 'E' . input('number') . " $audio");
        $back('success', 'Player salvo.', url('/admin/midias', ['anime' => $anime]));
    }
    if ($act === 'lote') {
        // Uma linha por episódio: "número | link" ou "temporada x número | link"
        $season = max(0, (int) input('season'));
        $n = 0;
        foreach (preg_split('/\r?\n/', input('lines')) ?: [] as $line) {
            $line = trim($line);
            if ($line === '') {
                continue;
            }
            if (!preg_match('/^(?:(\d{1,3})\s*x\s*)?(\d{1,5})\s*[|;\t,]\s*(\S+)$/i', $line, $m)) {
                $back('error', "Linha não entendida: \"$line\". Use: 5 | https://...");
            }
            $check($m[3]);
            $save($m[1] !== '' ? (int) $m[1] : $season, (int) $m[2], $m[3], '', null);
            $n++;
        }
        $flush();
        Audit::log('midia.lote', $anime, ['qtd' => $n]);
        $back('success', "$n player(s) salvos.", url('/admin/midias', ['anime' => $anime]));
    }
    $back('error', 'Ação desconhecida.');
});

// ---------------------------------------------------------------- pCloud

$router->get('/admin/pcloud', static function () use ($page): void {
    $page('pcloud', 'pcloud', ['rows' => Db::all('SELECT f.*, (SELECT COUNT(*) FROM episode_media m WHERE m.ref_code = f.code) AS eps FROM pcloud_folders f ORDER BY f.created_at DESC')]);
});

$router->post('/admin/pcloud', static function () use ($post, $back, $bool): void {
    $post('pcloud');
    $act = input('act');
    if ($act === 'adicionar') {
        $ref = Pcloud::ref(input('url'));
        $anime = input('anime_id');
        if (!$ref || !preg_match('/^[A-Za-z0-9_-]{1,80}$/', $anime)) {
            $back('error', 'Confira o link público da pasta do pCloud e o id da obra.');
        }
        $id = (int) Db::insert('pcloud_folders', [
            'anime_id' => $anime, 'anime_title' => mb_substr(input('anime_title'), 0, 255), 'url' => input('url'), 'code' => $ref['code'],
            'audio' => input('audio') === 'dublado' ? 'dublado' : 'legendado', 'season' => max(1, (int) input('season')), 'auto' => $bool('auto') ? 1 : 0,
        ]);
        $r = Pcloud::syncFolder(Db::one('SELECT * FROM pcloud_folders WHERE id = :id', ['id' => $id]));
        Db::update('pcloud_folders', ['last_sync' => now_utc(), 'last_added' => $r['added'], 'last_result' => $r['result']], 'id = :id', ['id' => $id]);
        Audit::log('pcloud.adicionar', $anime);
        $back('success', 'Pasta salva. ' . $r['result']);
    }
    $f = Db::one('SELECT * FROM pcloud_folders WHERE id = :id', ['id' => (int) input('id')]);
    if (!$f) {
        $back('error', 'Pasta não encontrada.');
    }
    if ($act === 'puxar') {
        $r = Pcloud::syncFolder($f);
        Db::update('pcloud_folders', ['last_sync' => now_utc(), 'last_added' => $r['added'], 'last_result' => $r['result']], 'id = :id', ['id' => $f['id']]);
        $back('success', $r['result']);
    }
    if ($act === 'auto') {
        Db::update('pcloud_folders', ['auto' => $f['auto'] ? 0 : 1], 'id = :id', ['id' => $f['id']]);
        $back('success', $f['auto'] ? 'Puxar sozinho desligado.' : 'Puxar sozinho ligado.');
    }
    if ($act === 'apagar') {
        Db::exec('DELETE FROM pcloud_folders WHERE id = :id', ['id' => $f['id']]);
        if ($bool('com_episodios')) {
            Db::exec('DELETE FROM episode_media WHERE ref_code = :c AND anime_id = :a', ['c' => $f['code'], 'a' => $f['anime_id']]);
            Catalog::flushRules();
        }
        Audit::log('pcloud.apagar', $f['anime_id']);
        $back('success', 'Pasta apagada.');
    }
    $back('error', 'Ação desconhecida.');
});

// ---------------------------------------------------------------- comentários

$router->get('/admin/comentarios', static function () use ($page): void {
    $q = mb_substr(query('q'), 0, 80);
    $rows = Db::all('SELECT c.*, u.name, u.email, u.avatar_url FROM episode_comments c JOIN users u ON u.id = c.user_id' . ($q !== '' ? ' WHERE c.body LIKE :q OR u.name LIKE :q2 OR u.email LIKE :q3' : '') . ' ORDER BY c.id DESC LIMIT 100', $q !== '' ? ['q' => "%$q%", 'q2' => "%$q%", 'q3' => "%$q%"] : []);
    $page('comentarios', 'comments', ['rows' => $rows, 'q' => $q, 'words' => array_column(Db::all('SELECT word FROM bad_words ORDER BY word'), 'word')]);
});

$router->post('/admin/comentarios', static function () use ($post, $back): void {
    $post('comentarios');
    $act = input('act');
    if ($act === 'apagar') {
        Db::exec('DELETE FROM episode_comments WHERE id = :id OR parent_id = :id2', ['id' => (int) input('id'), 'id2' => (int) input('id')]);
        Audit::log('comentario.apagar', '#' . input('id'));
        $back('success', 'Comentário apagado.');
    }
    if ($act === 'palavras') {
        $words = array_unique(array_filter(array_map(static fn($w) => mb_strtolower(trim($w)), preg_split('/[\n,]+/', input('words')) ?: [])));
        Db::tx(static function () use ($words): void {
            Db::exec('DELETE FROM bad_words');
            foreach ($words as $w) {
                Db::exec('INSERT IGNORE INTO bad_words (word) VALUES (:w)', ['w' => mb_substr($w, 0, 60)]);
            }
        });
        Cache::forget('badwords');
        Audit::log('comentario.palavras', '', ['qtd' => count($words)]);
        $back('success', count($words) . ' palavra(s) proibida(s) salvas.');
    }
    $back('error', 'Ação desconhecida.');
});

// ---------------------------------------------------------------- denúncias e sugestões

$router->get('/admin/denuncias', static function () use ($page): void {
    $st = query('status') === 'resolvido' ? 'resolvido' : 'aberto';
    $page('denuncias', 'reports', [
        'st' => $st,
        'eps' => Db::all('SELECT r.*, u.name, u.email FROM episode_reports r LEFT JOIN users u ON u.id = r.user_id WHERE r.status = :s ORDER BY r.id DESC LIMIT 100', ['s' => $st]),
        'users' => Db::all('SELECT r.*, a.name AS reporter_name, b.name AS reported_name, b.avatar_url AS reported_avatar FROM user_reports r JOIN users a ON a.id = r.reporter JOIN users b ON b.id = r.reported WHERE r.status = :s ORDER BY r.id DESC LIMIT 100', ['s' => $st]),
        'suggestions' => Db::all('SELECT s.*, u.name FROM suggestions s LEFT JOIN users u ON u.id = s.user_id ORDER BY s.id DESC LIMIT 60'),
    ]);
});

$router->post('/admin/denuncias', static function () use ($post, $back): void {
    $post('denuncias');
    $table = match (input('type')) { 'usuario' => 'user_reports', 'sugestao' => 'suggestions', default => 'episode_reports' };
    $status = input('status');
    if (!in_array($status, ['aberto', 'resolvido', 'nova', 'lida', 'feita'], true)) {
        $back('error', 'Situação inválida.');
    }
    if (input('all') === '1' && $table === 'episode_reports') {
        Db::exec("UPDATE episode_reports SET status = 'resolvido' WHERE episode_key = :k AND status = 'aberto'", ['k' => input('key')]);
        $back('success', 'Todos os avisos deste episódio foram resolvidos.');
    }
    Db::exec("UPDATE `$table` SET status = :s WHERE id = :id", ['s' => $status, 'id' => (int) input('id')]);
    $back('success', 'Atualizado.');
});

// ---------------------------------------------------------------- galeria

$router->get('/admin/galeria', static function () use ($page): void {
    $groups = Db::all('SELECT * FROM avatar_groups ORDER BY position, id');
    foreach ($groups as &$g) {
        $g['images'] = Db::all('SELECT * FROM avatar_images WHERE group_id = :g ORDER BY position, id', ['g' => $g['id']]);
    }
    unset($g);
    $page('galeria', 'gallery', ['groups' => $groups, 'banners' => Db::all('SELECT * FROM profile_banners ORDER BY position, id')]);
});

$router->post('/admin/galeria', static function () use ($post, $back): void {
    $post('galeria');
    $act = input('act');
    $urlsFromInput = static function (): array {
        $out = [];
        foreach (preg_split('/\s+/', input('urls')) ?: [] as $u) {
            if (safe_link($u) !== '') {
                $out[] = mb_substr($u, 0, 500);
            }
        }
        foreach ($_FILES['files']['name'] ?? [] as $i => $name) {
            if ($name === '') {
                continue;
            }
            $up = Upload::image(['name' => $name, 'tmp_name' => $_FILES['files']['tmp_name'][$i], 'error' => $_FILES['files']['error'][$i], 'size' => $_FILES['files']['size'][$i]], 'galeria', 8 * 1048576);
            if ($up['ok']) {
                $out[] = $up['url'];
            }
        }
        return $out;
    };
    switch ($act) {
        case 'grupo':
            $name = mb_substr(input('name'), 0, 60);
            if ($name === '') {
                $back('error', 'Dê um nome ao grupo.');
            }
            Db::insert('avatar_groups', ['name' => $name, 'position' => (int) Db::value('SELECT COALESCE(MAX(position), 0) + 1 FROM avatar_groups')]);
            $back('success', 'Grupo criado.');
        case 'renomear_grupo':
            Db::update('avatar_groups', ['name' => mb_substr(input('name'), 0, 60), 'position' => (int) input('position')], 'id = :id', ['id' => (int) input('id')]);
            $back('success', 'Grupo salvo.');
        case 'apagar_grupo':
            Db::exec('DELETE FROM avatar_groups WHERE id = :id', ['id' => (int) input('id')]);
            $back('success', 'Grupo apagado.');
        case 'fotos':
            $gid = (int) input('group_id');
            $n = 0;
            foreach ($urlsFromInput() as $u) {
                Db::insert('avatar_images', ['group_id' => $gid, 'url' => $u, 'position' => $n++]);
            }
            $back($n ? 'success' : 'error', $n ? "$n foto(s) adicionada(s)." : 'Nenhuma foto válida (cole links https ou envie arquivos).');
        case 'apagar_foto':
            Db::exec('DELETE FROM avatar_images WHERE id = :id', ['id' => (int) input('id')]);
            $back('success', 'Foto apagada.');
        case 'banners':
            $n = 0;
            foreach ($urlsFromInput() as $u) {
                Db::insert('profile_banners', ['url' => $u, 'title' => mb_substr(input('title'), 0, 80), 'position' => (int) Db::value('SELECT COALESCE(MAX(position), 0) + 1 FROM profile_banners')]);
                $n++;
            }
            $back($n ? 'success' : 'error', $n ? "$n banner(s) adicionado(s)." : 'Nenhum banner válido.');
        case 'banner_ativo':
            Db::exec('UPDATE profile_banners SET active = 1 - active WHERE id = :id', ['id' => (int) input('id')]);
            $back('success', 'Banner atualizado.');
        case 'apagar_banner':
            Db::exec('DELETE FROM profile_banners WHERE id = :id', ['id' => (int) input('id')]);
            $back('success', 'Banner apagado.');
    }
    $back('error', 'Ação desconhecida.');
});

// ---------------------------------------------------------------- VIP

$router->get('/admin/vip', static function () use ($page): void {
    $page('vip', 'vip', [
        'plans' => (array) Settings::get('vip_plans'),
        'codes' => Db::all('SELECT * FROM vip_codes ORDER BY id DESC LIMIT 100'),
        'payments' => Db::all('SELECT p.*, u.name, u.email FROM mp_payments p LEFT JOIN users u ON u.id = p.user_id ORDER BY p.created_at DESC LIMIT 60'),
        'events' => Db::all('SELECT e.*, u.name, u.email FROM vip_events e LEFT JOIN users u ON u.id = e.user_id ORDER BY e.id DESC LIMIT 60'),
        'month' => Db::all("SELECT DATE_FORMAT(created_at, '%Y-%m') AS m, COUNT(*) AS n, SUM(amount) AS total FROM vip_events WHERE source = 'mercadopago' GROUP BY m ORDER BY m DESC LIMIT 12"),
        'mpOn' => MercadoPago::configured(),
        'webhookOn' => Settings::has('mp_webhook_secret'),
    ]);
});

$router->post('/admin/vip', static function () use ($post, $back, $bool): void {
    $post('vip');
    $act = input('act');
    if ($act === 'textos') {
        foreach (['vip_title', 'vip_subtitle', 'vip_terms', 'vip_message'] as $k) {
            Settings::set($k, mb_substr(input($k), 0, 2000));
        }
        Settings::set('vip_enabled', $bool('vip_enabled'));
        Settings::set('vip_trial_days', max(0, min(60, (int) input('vip_trial_days'))));
        Settings::set('vip_accent', preg_match('/^#[0-9a-fA-F]{3,8}$/', input('vip_accent')) ? input('vip_accent') : '#3D7BFF');
        Settings::set('vip_bg_url', safe_link(input('vip_bg_url')));
        Audit::log('vip.textos');
        $back('success', 'Página VIP salva.');
    }
    if ($act === 'planos') {
        $plans = [];
        foreach ((array) ($_POST['plans'] ?? []) as $p) {
            if (!is_array($p) || trim((string) ($p['name'] ?? '')) === '') {
                continue;
            }
            $id = preg_replace('/[^a-z0-9_-]/', '', strtolower((string) ($p['id'] ?? ''))) ?: preg_replace('/[^a-z0-9]/', '', strtolower(fold((string) $p['name'])));
            $plans[] = [
                'id' => substr((string) $id, 0, 30), 'name' => mb_substr(trim((string) $p['name']), 0, 40), 'days' => max(1, min(3650, (int) ($p['days'] ?? 30))),
                'price' => round(max(0.5, (float) str_replace(',', '.', (string) ($p['price'] ?? 0))), 2), 'highlight' => !empty($p['highlight']),
                'perks' => array_values(array_filter(array_map('trim', explode("\n", (string) ($p['perks'] ?? ''))))),
            ];
        }
        Settings::set('vip_plans', $plans);
        Audit::log('vip.planos', '', ['planos' => array_column($plans, 'price', 'id')]);
        $back('success', count($plans) . ' plano(s) salvo(s).');
    }
    if ($act === 'mercadopago') {
        if (input('mp_access_token') !== '' || $bool('apagar_token')) {
            Settings::set('mp_access_token', $bool('apagar_token') ? '' : input('mp_access_token'));
        }
        if (input('mp_webhook_secret') !== '' || $bool('apagar_secret')) {
            Settings::set('mp_webhook_secret', $bool('apagar_secret') ? '' : input('mp_webhook_secret'));
        }
        Settings::set('mp_sandbox', $bool('mp_sandbox'));
        Audit::log('vip.mercadopago');
        $back('success', 'Mercado Pago salvo. As chaves ficam guardadas criptografadas.');
    }
    if ($act === 'codigo') {
        $code = strtoupper(preg_replace('/[^A-Za-z0-9_-]/', '', input('code')) ?: random_code(10, 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'));
        if (Db::value('SELECT 1 FROM vip_codes WHERE code = :c', ['c' => $code])) {
            $back('error', 'Este código já existe.');
        }
        $exp = input('expires') !== '' ? gmdate('Y-m-d H:i:s', strtotime(input('expires') . ' 23:59:59') ?: time()) : null;
        Db::insert('vip_codes', ['code' => $code, 'days' => max(1, min(3650, (int) input('days'))), 'max_uses' => max(1, (int) input('max_uses')), 'expires_at' => $exp, 'note' => mb_substr(input('note'), 0, 200)]);
        Audit::log('vip.codigo', $code);
        $back('success', "Código $code criado.");
    }
    if ($act === 'codigo_ativo') {
        Db::exec('UPDATE vip_codes SET active = 1 - active WHERE id = :id', ['id' => (int) input('id')]);
        $back('success', 'Código atualizado.');
    }
    if ($act === 'conferir') {
        $r = MercadoPago::process(input('mp_id'));
        $back($r['ok'] ? 'success' : 'error', 'Pagamento ' . input('mp_id') . ': ' . ($r['status'] ?? '?') . (!empty($r['applied_now']) ? ' — VIP ativado agora.' : ''));
    }
    $back('error', 'Ação desconhecida.');
});

// ---------------------------------------------------------------- parceiros

$router->get('/admin/parceiros', static function () use ($page): void {
    $page('parceiros', 'partners', ['rows' => Db::all('SELECT p.*, u.email,
        (SELECT COUNT(*) FROM users x WHERE x.referred_by = p.id) AS signups,
        (SELECT COUNT(*) FROM vip_events e WHERE e.partner_id = p.id) AS sales,
        (SELECT COALESCE(SUM(e.commission), 0) FROM vip_events e WHERE e.partner_id = p.id) AS commission
        FROM referral_partners p LEFT JOIN users u ON u.id = p.user_id ORDER BY p.id DESC')]);
});

$router->post('/admin/parceiros', static function () use ($post, $back): void {
    $post('parceiros');
    if (input('act') === 'ativo') {
        Db::exec('UPDATE referral_partners SET active = 1 - active WHERE id = :id', ['id' => (int) input('id')]);
        $back('success', 'Parceiro atualizado.');
    }
    $code = strtoupper(preg_replace('/[^A-Za-z0-9_-]/', '', input('code')) ?? '');
    if (strlen($code) < 2) {
        $back('error', 'O código precisa ter 2 letras ou mais.');
    }
    if (Db::value('SELECT 1 FROM referral_partners WHERE code = :c', ['c' => $code])) {
        $back('error', 'Este código já existe.');
    }
    $uid = input('email') !== '' ? Db::value('SELECT id FROM users WHERE email = :e', ['e' => mb_strtolower(input('email'))]) : null;
    Db::insert('referral_partners', ['code' => $code, 'name' => mb_substr(input('name'), 0, 80), 'user_id' => $uid ?: null, 'commission_pct' => max(0, min(100, (float) str_replace(',', '.', input('pct')))), 'active' => 1]);
    Audit::log('parceiro.criar', $code);
    $back('success', "Parceiro criado. Link: " . abs_url('/', ['ref' => $code]));
});

// ---------------------------------------------------------------- salas

$router->get('/admin/salas', static function () use ($page): void {
    $page('salas', 'rooms', ['rows' => Db::all('SELECT r.*, u.name AS owner_name, u.email, (SELECT COUNT(*) FROM watch_room_members m WHERE m.room_id = r.id AND m.seen_at > UTC_TIMESTAMP() - INTERVAL 90 SECOND) AS viewers, (SELECT COUNT(*) FROM watch_room_messages x WHERE x.room_id = r.id) AS msgs FROM watch_rooms r JOIN users u ON u.id = r.owner_id ORDER BY r.owner_seen_at DESC LIMIT 100')]);
});

$router->post('/admin/salas', static function () use ($post, $back): void {
    $post('salas');
    $room = Rooms::get(input('id'));
    if ($room) {
        Rooms::close($room);
        Audit::log('sala.fechar', $room['title']);
    }
    $back('success', 'Sala fechada.');
});

// ---------------------------------------------------------------- aparência do site e app

$router->get('/admin/aparencia', static fn() => $page('aparencia', 'appearance'));

$router->post('/admin/aparencia', static function () use ($post, $back, $bool): void {
    $post('aparencia');
    $texts = ['site_name' => 60, 'site_description' => 300, 'site_popup_text' => 300, 'maintenance_message' => 500, 'contact_email' => 190, 'mail_from' => 190, 'mail_from_name' => 60, 'smtp_host' => 120, 'smtp_user' => 190];
    foreach ($texts as $k => $max) {
        Settings::set($k, mb_substr(input($k), 0, $max));
    }
    foreach (['link_discord', 'link_instagram', 'link_facebook', 'link_twitter', 'link_tiktok', 'play_store_url', 'catalog_api'] as $k) {
        Settings::set($k, safe_link(input($k)));
    }
    if (!Settings::get('catalog_api')) {
        Settings::set('catalog_api', 'https://api.animefire.one');
    }
    foreach (['site_snow', 'site_popup', 'maintenance', 'registrations_open', 'comments_open', 'rooms_open', 'pcloud_proxy'] as $k) {
        Settings::set($k, $bool($k));
    }
    Settings::set('site_color', in_array(input('site_color'), ['padrao', 'natal', 'roxo', 'verde'], true) ? input('site_color') : 'padrao');
    $bg = input('site_bg');
    Settings::set('site_bg', in_array($bg, ['listras', 'natal', 'nenhum'], true) ? $bg : (safe_link($bg) ?: 'listras'));
    Settings::set('site_bg_dim', max(0, min(100, (int) input('site_bg_dim'))));
    Settings::set('site_snow_amount', max(5, min(150, (int) input('site_snow_amount'))));
    Settings::set('manual_release_days', max(1, min(120, (int) input('manual_release_days'))));
    Settings::set('catalog_video_hosts', array_values(array_filter(array_map('trim', explode(',', input('catalog_video_hosts'))))));
    Settings::set('smtp_port', (int) input('smtp_port') ?: 465);
    Settings::set('smtp_secure', in_array(input('smtp_secure'), ['ssl', 'tls', 'none'], true) ? input('smtp_secure') : 'ssl');
    if (input('smtp_pass') !== '') {
        Settings::set('smtp_pass', input('smtp_pass'));
    }
    foreach (['logo_file' => 'site_logo_url', 'bg_file' => 'site_bg'] as $f => $k) {
        if (!empty($_FILES[$f]['name'])) {
            $up = Upload::image($_FILES[$f], 'site', 8 * 1048576);
            if (!$up['ok']) {
                $back('error', $up['error']);
            }
            Settings::set($k, $up['url']);
        }
    }
    if ($bool('remove_logo')) {
        Settings::set('site_logo_url', '');
    } elseif (input('site_logo_url') !== '' && empty($_FILES['logo_file']['name'])) {
        Settings::set('site_logo_url', safe_link(input('site_logo_url')));
    }
    Cache::forget('page:home');
    Audit::log('config.site');
    $back('success', 'Aparência salva.');
});

$router->get('/admin/app', static fn() => $page('app', 'app'));

$router->post('/admin/app', static function () use ($post, $back, $bool): void {
    $post('app');
    Settings::set('app_latest_version', max(0, (int) input('app_latest_version')));
    Settings::set('app_update_required', $bool('app_update_required'));
    Settings::set('app_update_notice', mb_substr(input('app_update_notice'), 0, 500));
    Settings::set('app_apk_url', safe_link(input('app_apk_url')));
    foreach (['unity_game_id', 'unity_ad_unit', 'unity_banner_unit'] as $k) {
        Settings::set($k, mb_substr(preg_replace('/[^A-Za-z0-9_-]/', '', input($k)) ?? '', 0, 60));
    }
    Settings::set('unity_test_mode', $bool('unity_test_mode'));
    Settings::set('ad_every_episodes', max(1, min(50, (int) input('ad_every_episodes'))));
    Settings::set('help_more_every', max(1, min(50, (int) input('help_more_every'))));
    Audit::log('config.app');
    $back('success', 'Configurações do app salvas.');
});

// ---------------------------------------------------------------- equipe

$router->get('/admin/equipe', static function () use ($page): void {
    $page('equipe', 'staff', [
        'owners' => Db::all('SELECT id, name, email, avatar_url FROM users WHERE is_admin = 1'),
        'rows' => Db::all('SELECT s.*, u.name, u.email, u.avatar_url, u.last_seen_at FROM staff_members s JOIN users u ON u.id = s.user_id ORDER BY s.created_at'),
    ]);
});

$router->post('/admin/equipe', static function () use ($post, $back): void {
    $me = $post('equipe');
    $act = input('act');
    $tabs = array_values(array_intersect((array) ($_POST['tabs'] ?? []), array_keys(Auth::TABS)));
    // Só o dono libera a aba Equipe e a de Sistema.
    if (!(int) $me['is_admin']) {
        $tabs = array_values(array_diff($tabs, ['equipe', 'sistema']));
    }
    if ($act === 'adicionar') {
        $u = Db::one('SELECT id, email, is_admin FROM users WHERE email = :e', ['e' => mb_strtolower(input('email'))]);
        if (!$u) {
            $back('error', 'Não achei uma conta com este e-mail. A pessoa precisa criar a conta antes.');
        }
        if ((int) $u['is_admin']) {
            $back('error', 'Esta conta já é dona do painel.');
        }
        Db::exec('REPLACE INTO staff_members (user_id, role, tabs, created_by) VALUES (:u, :r, :t, :c)', ['u' => $u['id'], 'r' => in_array(input('role'), ['moderador', 'uploader', 'suporte', 'parceiro'], true) ? input('role') : 'moderador', 't' => json_encode($tabs), 'c' => $me['id']]);
        Notify::send((int) $u['id'], 'Você entrou na equipe', 'Agora você tem acesso ao painel do Better Anime.', 'equipe', url('/admin'));
        Audit::log('equipe.adicionar', $u['email'], ['abas' => $tabs]);
        $back('success', 'Pessoa adicionada à equipe.');
    }
    if ($act === 'salvar') {
        Db::update('staff_members', ['role' => in_array(input('role'), ['moderador', 'uploader', 'suporte', 'parceiro'], true) ? input('role') : 'moderador', 'tabs' => json_encode($tabs)], 'user_id = :u', ['u' => (int) input('user_id')]);
        Audit::log('equipe.salvar', '#' . input('user_id'), ['abas' => $tabs]);
        $back('success', 'Permissões salvas.');
    }
    if ($act === 'remover') {
        Db::exec('DELETE FROM staff_members WHERE user_id = :u', ['u' => (int) input('user_id')]);
        Audit::log('equipe.remover', '#' . input('user_id'));
        $back('success', 'Removido da equipe.');
    }
    if ($act === 'dono' && (int) $me['is_admin']) {
        $u = Db::one('SELECT id, email FROM users WHERE email = :e', ['e' => mb_strtolower(input('email'))]);
        if (!$u || input('confirm') !== 'DONO') {
            $back('error', 'Confira o e-mail e digite DONO para confirmar.');
        }
        Db::exec('UPDATE users SET is_admin = 1 WHERE id = :id', ['id' => $u['id']]);
        Db::exec('DELETE FROM staff_members WHERE user_id = :id', ['id' => $u['id']]);
        Audit::log('equipe.dono', $u['email']);
        $back('success', $u['email'] . ' agora também é dono do painel.');
    }
    $back('error', 'Ação desconhecida.');
});

// ---------------------------------------------------------------- registro

$router->get('/admin/registro', static function () use ($page): void {
    $page('registro', 'audit', ['rows' => Db::all('SELECT * FROM admin_audit ORDER BY id DESC LIMIT 300')]);
});

// ---------------------------------------------------------------- sistema e backup

$router->get('/admin/sistema', static function () use ($page): void {
    $size = Db::one('SELECT ROUND(SUM(data_length + index_length) / 1048576, 1) AS mb FROM information_schema.tables WHERE table_schema = DATABASE()');
    $cacheFiles = count(glob(BA_STORAGE . '/cache/*/*.cache') ?: []);
    if (!Settings::has('cron_token')) {
        Settings::set('cron_token', bin2hex(random_bytes(16)));
    }
    $page('sistema', 'system', [
        'dbMb' => (float) ($size['mb'] ?? 0), 'cacheFiles' => $cacheFiles, 'cronToken' => (string) Settings::get('cron_token'),
        'cron' => Db::all('SELECT * FROM cron_runs ORDER BY task'),
        'tables' => Db::all('SELECT table_name AS name, table_rows AS n FROM information_schema.tables WHERE table_schema = DATABASE() ORDER BY table_name'),
    ]);
});

$router->post('/admin/sistema', static function () use ($post, $back): void {
    $me = $post('sistema');
    $act = input('act');
    if ($act === 'limpar_cache') {
        foreach (glob(BA_STORAGE . '/cache/*/*.cache') ?: [] as $f) {
            @unlink($f);
        }
        Settings::flush();
        $back('success', 'Cache limpo: o catálogo será lido de novo.');
    }
    if ($act === 'email_teste') {
        $ok = Mailer::send($me['email'], 'Teste de e-mail — Better Anime', Mailer::template('Funcionou!', 'Este é um e-mail de teste do painel do Better Anime.'));
        $back($ok ? 'success' : 'error', $ok ? 'E-mail de teste enviado para ' . $me['email'] . '. Olhe também o spam.' : 'O servidor não conseguiu mandar o e-mail. Confira o SMTP em Aparência do site.');
    }
    if ($act === 'novo_token') {
        Settings::set('cron_token', bin2hex(random_bytes(16)));
        $back('success', 'Endereço do cron trocado. Atualize o comando no cPanel.');
    }
    if ($act === 'backup') {
        Audit::log('sistema.backup');
        @set_time_limit(300);
        $name = 'betteranime-backup-' . gmdate('Y-m-d-His') . '.sql.gz';
        header('Content-Type: application/gzip');
        header('Content-Disposition: attachment; filename="' . $name . '"');
        header('Cache-Control: no-store');
        while (ob_get_level() > 0) {
            ob_end_clean();
        }
        $gz = fopen('php://output', 'wb');
        stream_filter_append($gz, 'zlib.deflate', STREAM_FILTER_WRITE, ['level' => 6, 'window' => 31]); // 31 = formato .gz
        $pdo = Db::pdo();
        fwrite($gz, "-- Backup Better Anime " . gmdate('c') . "\nSET NAMES utf8mb4;\nSET FOREIGN_KEY_CHECKS=0;\n\n");
        foreach ($pdo->query('SHOW TABLES')->fetchAll(PDO::FETCH_COLUMN) as $table) {
            $create = $pdo->query("SHOW CREATE TABLE `$table`")->fetch(PDO::FETCH_NUM)[1];
            fwrite($gz, "DROP TABLE IF EXISTS `$table`;\n$create;\n");
            $st = $pdo->query("SELECT * FROM `$table`", PDO::FETCH_ASSOC);
            $batch = [];
            foreach ($st as $row) {
                $batch[] = '(' . implode(',', array_map(static fn($v) => $v === null ? 'NULL' : $pdo->quote((string) $v), $row)) . ')';
                if (count($batch) >= 200) {
                    fwrite($gz, "INSERT INTO `$table` VALUES " . implode(",\n", $batch) . ";\n");
                    $batch = [];
                }
            }
            if ($batch) {
                fwrite($gz, "INSERT INTO `$table` VALUES " . implode(",\n", $batch) . ";\n");
            }
            fwrite($gz, "\n");
        }
        fwrite($gz, "SET FOREIGN_KEY_CHECKS=1;\n");
        fclose($gz);
        exit;
    }
    $back('error', 'Ação desconhecida.');
});
