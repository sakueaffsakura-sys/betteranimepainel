<?php
declare(strict_types=1);

/** Conta: entrar, criar conta, senha, perfis, minha conta, lista, histórico, avisos, VIP. */

use BA\Auth;
use BA\Csrf;
use BA\Db;
use BA\Library;
use BA\Mailer;
use BA\MercadoPago;
use BA\Moderation;
use BA\Notify;
use BA\Profiles;
use BA\RateLimit;
use BA\Settings;
use BA\Upload;
use BA\View;
use BA\Vip;

$authMeta = static fn(string $t) => ['title' => $t, 'noindex' => true];

// Código de parceiro no link (?ref=CODIGO): guardado por 30 dias para quando a pessoa criar a conta.
if (!empty($_GET['ref']) && is_string($_GET['ref']) && preg_match('/^[A-Za-z0-9_-]{2,30}$/', $_GET['ref'])) {
    setcookie('ba_ref', strtoupper($_GET['ref']), ['expires' => time() + 86400 * 30, 'path' => '/', 'httponly' => true, 'samesite' => 'Lax', 'secure' => str_starts_with(base_url(), 'https://')]);
}

$router->get('/login', static function () use ($authMeta): void {
    if (Auth::check()) {
        redirect(safe_next(query('next')));
    }
    View::show('account/login', ['next' => safe_next(query('next'), '')], $authMeta('Entrar'));
});

$router->post('/login', static function (): void {
    Csrf::check();
    $next = safe_next(input('next'));
    $r = Auth::attempt(input('email'), (string) ($_POST['password'] ?? ''));
    if (!$r['ok']) {
        remember_old(['email']);
        flash('error', $r['error']);
        redirect(url('/login', ['next' => $next !== '/' ? $next : null]));
    }
    clear_old();
    Auth::login($r['user'], !empty($_POST['remember']));
    redirect(Profiles::needsPicker() ? url('/perfis', ['next' => $next]) : $next);
});

$router->post('/sair', static function (): void {
    Csrf::check();
    Auth::logout();
    flash('success', 'Você saiu da conta.');
    redirect(url('/'));
});

$router->get('/registrar', static function () use ($authMeta): void {
    if (Auth::check()) {
        redirect(url('/'));
    }
    View::show('account/register', [], $authMeta('Criar conta'));
});

$router->post('/registrar', static function (): void {
    Csrf::check();
    $fields = ['name', 'email'];
    $fail = static function (string $msg) use ($fields): never {
        remember_old($fields);
        flash('error', $msg);
        redirect(url('/registrar'));
    };
    if (!Settings::get('registrations_open')) {
        $fail('Os cadastros estão fechados no momento.');
    }
    if (input('website') !== '') { // armadilha para robôs
        redirect(url('/'));
    }
    $name = Moderation::text(input('name'), 60);
    $email = mb_strtolower(input('email'));
    $pass = (string) ($_POST['password'] ?? '');
    if (mb_strlen($name) < 2) {
        $fail('Digite seu nome.');
    }
    if (!filter_var($email, FILTER_VALIDATE_EMAIL) || mb_strlen($email) > 190) {
        $fail('Digite um e-mail válido.');
    }
    if (strlen($pass) < 8 || strlen($pass) > 200) {
        $fail('A senha precisa ter pelo menos 8 caracteres.');
    }
    if ($pass !== (string) ($_POST['password2'] ?? '')) {
        $fail('As senhas não são iguais.');
    }
    if (empty($_POST['terms'])) {
        $fail('Para criar a conta, aceite os termos de uso.');
    }
    if (!RateLimit::hit('register:' . client_ip(), 5, 3600)) {
        $fail('Muitas contas criadas por esta internet. Tente de novo mais tarde.');
    }
    if (Db::value('SELECT 1 FROM users WHERE email = :e', ['e' => $email])) {
        $fail('Este e-mail já tem conta. Use "Entrar" ou "Esqueci a senha".');
    }
    $ref = null;
    if (!empty($_COOKIE['ba_ref'])) {
        $ref = Db::value('SELECT id FROM referral_partners WHERE code = :c AND active = 1', ['c' => (string) $_COOKIE['ba_ref']]);
    }
    $id = (int) Db::insert('users', ['name' => $name, 'email' => $email, 'password_hash' => password_hash($pass, PASSWORD_DEFAULT), 'referred_by' => $ref ?: null]);
    Profiles::create($id, $name);
    clear_old();
    $u = Db::one('SELECT * FROM users WHERE id = :id', ['id' => $id]);
    Auth::login($u, true);
    Notify::send($id, 'Bem-vindo ao Better Anime!', 'Sua conta foi criada. Monte sua lista e bom anime! 🎉', 'geral');
    flash('success', 'Conta criada! Bem-vindo, ' . $name . '.');
    redirect(url('/'));
});

$router->get('/esqueci-senha', static fn() => View::show('account/forgot', [], $authMeta('Esqueci a senha')));

$router->post('/esqueci-senha', static function (): void {
    Csrf::check();
    $email = mb_strtolower(input('email'));
    // Sempre a mesma resposta (não revela quem tem conta).
    $done = static function (): never {
        flash('success', 'Se este e-mail tiver conta, mandamos um link para criar uma senha nova. Olhe também o spam.');
        redirect(url('/login'));
    };
    if (!filter_var($email, FILTER_VALIDATE_EMAIL) || !RateLimit::hit('forgot:' . client_ip(), 5, 3600) || !RateLimit::hit('forgot:' . $email, 3, 3600)) {
        $done();
    }
    $u = Db::one('SELECT id, name, email FROM users WHERE email = :e', ['e' => $email]);
    if ($u) {
        $selector = bin2hex(random_bytes(12));
        $validator = bin2hex(random_bytes(32));
        Db::exec("DELETE FROM user_tokens WHERE user_id = :u AND kind = 'senha'", ['u' => $u['id']]);
        Db::insert('user_tokens', ['user_id' => $u['id'], 'kind' => 'senha', 'selector' => $selector, 'token_hash' => hash('sha256', $validator), 'expires_at' => gmdate('Y-m-d H:i:s', time() + 3600)]);
        $link = abs_url('/nova-senha', ['t' => $selector . '.' . $validator]);
        Mailer::send($u['email'], 'Criar uma senha nova — Better Anime', Mailer::template('Olá, ' . $u['name'], 'Recebemos um pedido para trocar a senha da sua conta. O link vale por 1 hora. Se não foi você, ignore este e-mail.', 'Criar senha nova', $link));
    }
    $done();
});

$findReset = static function (string $t): ?array {
    if (!preg_match('/^([a-f0-9]{24})\.([a-f0-9]{64})$/', $t, $m)) {
        return null;
    }
    $row = Db::one("SELECT * FROM user_tokens WHERE selector = :s AND kind = 'senha' AND expires_at > UTC_TIMESTAMP()", ['s' => $m[1]]);
    return $row && hash_equals($row['token_hash'], hash('sha256', $m[2])) ? $row : null;
};

$router->get('/nova-senha', static function () use ($findReset, $authMeta): void {
    $t = query('t');
    View::show('account/reset', ['t' => $t, 'valid' => (bool) $findReset($t)], $authMeta('Senha nova'));
});

$router->post('/nova-senha', static function () use ($findReset): void {
    Csrf::check();
    $t = input('t');
    $row = $findReset($t);
    if (!$row) {
        flash('error', 'O link venceu ou já foi usado. Peça outro.');
        redirect(url('/esqueci-senha'));
    }
    $pass = (string) ($_POST['password'] ?? '');
    if (strlen($pass) < 8 || $pass !== (string) ($_POST['password2'] ?? '')) {
        flash('error', 'A senha precisa ter 8 caracteres ou mais e as duas precisam ser iguais.');
        redirect(url('/nova-senha', ['t' => $t]));
    }
    Db::exec('UPDATE users SET password_hash = :h WHERE id = :id', ['h' => password_hash($pass, PASSWORD_DEFAULT), 'id' => $row['user_id']]);
    Db::exec("DELETE FROM user_tokens WHERE user_id = :u AND kind IN ('senha', 'lembrar')", ['u' => $row['user_id']]);
    Auth::login(Db::one('SELECT * FROM users WHERE id = :id', ['id' => $row['user_id']]), false);
    flash('success', 'Senha trocada! Você já está conectado.');
    redirect(url('/'));
});

// ---------------------------------------------------------------- perfis

$router->get('/perfis', static function (): void {
    $me = Auth::require();
    View::show('account/profiles', [
        'profiles' => Profiles::forUser((int) $me['id']),
        'next' => safe_next(query('next')),
        'manage' => query('editar') === '1',
        'gallery' => Db::all('SELECT g.id, g.name, i.url FROM avatar_groups g JOIN avatar_images i ON i.group_id = g.id ORDER BY g.position, g.id, i.position, i.id'),
    ], ['title' => 'Quem vai assistir?', 'noindex' => true, 'body_class' => 'who']);
});

$router->post('/perfis/escolher', static function (): void {
    Csrf::check();
    $me = Auth::require();
    $r = Profiles::choose((int) $me['id'], (int) input('id'), input('pin'));
    if (!$r['ok']) {
        flash('error', $r['error']);
        redirect(url('/perfis', ['next' => input('next')]));
    }
    redirect(safe_next(input('next')));
});

$router->post('/perfis/salvar', static function (): void {
    Csrf::check();
    $me = Auth::require();
    $id = (int) input('id');
    $data = ['name' => input('name'), 'avatar_url' => input('avatar_url'), 'is_kids' => !empty($_POST['is_kids'])];
    if (input('pin_action') === 'remove') {
        $data['pin'] = '';
    } elseif (input('pin') !== '') {
        $data['pin'] = input('pin');
    }
    if ($id) {
        $r = Profiles::update((int) $me['id'], $id, $data);
    } else {
        $r = Profiles::create((int) $me['id'], $data['name'], $data['avatar_url'], $data['is_kids']);
        if ($r['ok'] && isset($data['pin'])) {
            $r = Profiles::update((int) $me['id'], $r['id'], ['pin' => $data['pin']]);
        }
    }
    flash($r['ok'] ? 'success' : 'error', $r['ok'] ? 'Perfil salvo.' : $r['error']);
    redirect(url('/perfis', ['editar' => '1']));
});

$router->post('/perfis/apagar', static function (): void {
    Csrf::check();
    $me = Auth::require();
    $r = Profiles::delete((int) $me['id'], (int) input('id'));
    flash($r['ok'] ? 'success' : 'error', $r['ok'] ? 'Perfil apagado.' : $r['error']);
    redirect(url('/perfis', ['editar' => '1']));
});

// ---------------------------------------------------------------- minha conta

$router->get('/perfil', static function (): void {
    $me = Auth::require();
    View::show('account/settings', [
        'gallery' => Db::all('SELECT g.id, g.name, i.url FROM avatar_groups g JOIN avatar_images i ON i.group_id = g.id ORDER BY g.position, g.id, i.position, i.id'),
        'banners' => Db::all('SELECT url, title FROM profile_banners WHERE active = 1 ORDER BY position, id'),
        'blocked' => Db::all('SELECT u.id, u.name, u.avatar_url FROM user_blocks b JOIN users u ON u.id = b.blocked WHERE b.blocker = :u', ['u' => $me['id']]),
    ], ['title' => 'Minha conta', 'noindex' => true]);
});

$router->post('/perfil', static function (): void {
    Csrf::check();
    $me = Auth::require();
    $section = input('section');
    $back = static function (string $type, string $msg): never {
        flash($type, $msg);
        redirect(url('/perfil') . '#' . input('section'));
    };
    if ($section === 'dados') {
        $name = Moderation::text(input('name'), 60);
        $username = mb_strtolower(ltrim(input('username'), '@'));
        if (mb_strlen($name) < 2) {
            $back('error', 'Digite seu nome.');
        }
        if ($username !== '' && !preg_match('/^[a-z0-9_.]{3,30}$/', $username)) {
            $back('error', 'O @usuário tem de 3 a 30 letras, números, ponto ou _.');
        }
        if ($username !== '' && Db::value('SELECT 1 FROM users WHERE username = :n AND id <> :id', ['n' => $username, 'id' => $me['id']])) {
            $back('error', 'Este @usuário já é de outra pessoa.');
        }
        Db::update('users', [
            'name' => Moderation::clean($name), 'username' => $username !== '' ? $username : null,
            'bio' => Moderation::clean(Moderation::text(input('bio'), 300)), 'email_public' => !empty($_POST['email_public']) ? 1 : 0,
        ], 'id = :id', ['id' => $me['id']]);
        $back('success', 'Dados salvos.');
    }
    if ($section === 'foto') {
        $url = input('avatar_url');
        if (!empty($_FILES['avatar_file']['name'])) {
            if (!RateLimit::hit('avatar:' . $me['id'], 10, 3600)) {
                $back('error', 'Muitas fotos enviadas. Tente mais tarde.');
            }
            $up = Upload::image($_FILES['avatar_file'], 'avatars', 3 * 1048576);
            if (!$up['ok']) {
                $back('error', $up['error']);
            }
            $url = $up['url'];
        }
        $url = Profiles::cleanAvatar($url);
        Db::update('users', ['avatar_url' => $url], 'id = :id', ['id' => $me['id']]);
        // A foto da conta também vai para o perfil principal.
        $main = Db::value('SELECT id FROM viewer_profiles WHERE user_id = :u ORDER BY position, id LIMIT 1', ['u' => $me['id']]);
        if ($main) {
            Db::update('viewer_profiles', ['avatar_url' => $url], 'id = :id', ['id' => $main]);
        }
        $back('success', 'Foto salva.');
    }
    if ($section === 'banner') {
        $url = input('banner_url');
        $allowed = array_column(Db::all('SELECT url FROM profile_banners WHERE active = 1'), 'url');
        if ($url !== '' && !in_array($url, $allowed, true)) {
            $back('error', 'Escolha um dos banners da galeria.');
        }
        Db::update('users', ['banner_url' => $url], 'id = :id', ['id' => $me['id']]);
        $back('success', 'Banner salvo.');
    }
    if ($section === 'senha') {
        if (!password_verify((string) ($_POST['current'] ?? ''), $me['password_hash'])) {
            $back('error', 'A senha atual está errada.');
        }
        $p = (string) ($_POST['password'] ?? '');
        if (strlen($p) < 8 || $p !== (string) ($_POST['password2'] ?? '')) {
            $back('error', 'A senha nova precisa ter 8 caracteres ou mais e as duas precisam ser iguais.');
        }
        Db::exec('UPDATE users SET password_hash = :h WHERE id = :id', ['h' => password_hash($p, PASSWORD_DEFAULT), 'id' => $me['id']]);
        Auth::forgetAllDevices((int) $me['id']);
        Auth::login(Db::one('SELECT * FROM users WHERE id = :id', ['id' => $me['id']]), false);
        $back('success', 'Senha trocada. Os outros aparelhos vão pedir para entrar de novo.');
    }
    if ($section === 'email') {
        if (!password_verify((string) ($_POST['current'] ?? ''), $me['password_hash'])) {
            $back('error', 'A senha está errada.');
        }
        $email = mb_strtolower(input('email'));
        if (!filter_var($email, FILTER_VALIDATE_EMAIL)) {
            $back('error', 'Digite um e-mail válido.');
        }
        if (Db::value('SELECT 1 FROM users WHERE email = :e AND id <> :id', ['e' => $email, 'id' => $me['id']])) {
            $back('error', 'Este e-mail já é de outra conta.');
        }
        Db::update('users', ['email' => $email], 'id = :id', ['id' => $me['id']]);
        $back('success', 'E-mail trocado.');
    }
    if ($section === 'desbloquear') {
        Db::exec('DELETE FROM user_blocks WHERE blocker = :a AND blocked = :b', ['a' => $me['id'], 'b' => (int) input('id')]);
        $back('success', 'Desbloqueado.');
    }
    if ($section === 'historico') {
        $pid = Profiles::currentId();
        if ($pid) {
            Library::clearHistory($pid);
        }
        $back('success', 'Histórico deste perfil apagado.');
    }
    if ($section === 'apagar') {
        if (!password_verify((string) ($_POST['current'] ?? ''), $me['password_hash']) || input('confirm') !== 'APAGAR') {
            $back('error', 'Para apagar, digite a senha e a palavra APAGAR.');
        }
        if ((int) $me['is_admin'] === 1 && (int) Db::value('SELECT COUNT(*) FROM users WHERE is_admin = 1') <= 1) {
            $back('error', 'Você é o único dono do painel. Passe o painel para outra conta antes de apagar esta.');
        }
        Db::exec('DELETE FROM users WHERE id = :id', ['id' => $me['id']]);
        Auth::logout();
        flash('success', 'Sua conta e todos os dados dela foram apagados.');
        redirect(url('/'));
    }
    redirect(url('/perfil'));
});

// ---------------------------------------------------------------- lista, histórico, avisos

$router->get('/minha-lista', static function (): void {
    Auth::require();
    $pid = Profiles::currentId();
    View::show('account/mylist', ['lists' => Library::lists((int) $pid), 'tab' => query('aba') === 'completos' ? 'done' : 'fav'], ['title' => 'Minha lista', 'noindex' => true]);
});

$router->get('/historico', static function (): void {
    Auth::require();
    View::show('account/history', ['items' => Library::continueList((int) Profiles::currentId(), 100)], ['title' => 'Continuar assistindo', 'noindex' => true]);
});

$router->get('/avisos', static function (): void {
    $me = Auth::require();
    $list = Notify::listFor($me, 100);
    Notify::markRead((int) $me['id']);
    View::show('account/notices', ['list' => $list], ['title' => 'Avisos', 'noindex' => true]);
});

$router->post('/sugestao', static function (): void {
    Csrf::check();
    $me = Auth::require();
    $body = Moderation::text(input('body'), 2000);
    if (mb_strlen($body) < 5) {
        flash('error', 'Escreva a mensagem.');
    } elseif (!RateLimit::hit('suggest:' . $me['id'], 5, 3600)) {
        flash('error', 'Você já mandou várias mensagens. Tente mais tarde.');
    } else {
        Db::insert('suggestions', ['user_id' => $me['id'], 'kind' => in_array(input('kind'), ['ideia', 'pedido', 'problema'], true) ? input('kind') : 'ideia', 'body' => $body]);
        flash('success', 'Recebemos! Obrigado por ajudar o Better Anime.');
    }
    redirect(url('/contato'));
});

// ---------------------------------------------------------------- VIP

$router->post('/vip/comprar', static function (): void {
    Csrf::check();
    $me = Auth::require();
    $plan = Vip::plans()[input('plan')] ?? null;
    if (!$plan) {
        flash('error', 'Plano não encontrado.');
        redirect(url('/vip'));
    }
    if (!RateLimit::hit('checkout:' . $me['id'], 10, 3600)) {
        flash('error', 'Muitas tentativas de pagamento. Tente de novo mais tarde.');
        redirect(url('/vip'));
    }
    $r = MercadoPago::checkout($me, $plan);
    if (!$r['ok']) {
        flash('error', $r['error']);
        redirect(url('/vip'));
    }
    redirect($r['url']);
});

$router->post('/vip/teste', static function (): void {
    Csrf::check();
    $me = Auth::require();
    $r = Vip::startTrial($me);
    flash($r['ok'] ? 'success' : 'error', $r['ok'] ? 'Teste VIP ativado até ' . local_time($r['until'], 'd/m/Y') . '. Aproveite!' : $r['error']);
    redirect(url('/vip'));
});

$router->post('/vip/codigo', static function (): void {
    Csrf::check();
    $me = Auth::require();
    $r = Vip::redeem($me, input('code'));
    flash($r['ok'] ? 'success' : 'error', $r['ok'] ? 'Código aceito! +' . $r['days'] . ' dias de VIP (até ' . local_time($r['until'], 'd/m/Y') . ').' : $r['error']);
    redirect(url('/vip'));
});
