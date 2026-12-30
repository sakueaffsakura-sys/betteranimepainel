<?php
/** @var string $content */
/** @var array $meta */
use BA\Auth;
use BA\Csrf;
use BA\Notify;
use BA\Profiles;
use BA\Settings;

$siteName = (string) Settings::get('site_name');
$title = isset($meta['title']) && $meta['title'] !== '' ? $meta['title'] . ' — ' . $siteName : $siteName . ' — Assistir animes online';
$desc = (string) ($meta['description'] ?? Settings::get('site_description'));
$image = (string) ($meta['image'] ?? '');
$color = (string) Settings::get('site_color');
$bg = (string) Settings::get('site_bg');
$bgDim = max(0, min(100, (int) Settings::get('site_bg_dim'))) / 100;
$logo = safe_link((string) Settings::get('site_logo_url'));
$profile = $me ? Profiles::current() : null;
$staff = $me ? Auth::staff() : null;
$unread = $me ? Notify::unread($me) : 0;
$discord = safe_link((string) Settings::get('link_discord'));
$path = $path ?? '/';
$navOn = static fn(string $p) => ($p === '/' ? $path === '/' : str_starts_with($path, $p)) ? ' class="on"' : '';
?><!doctype html>
<html lang="pt-BR">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
<title><?= e($title) ?></title>
<meta name="description" content="<?= e(str_limit($desc, 160)) ?>">
<meta name="theme-color" content="#15161f">
<?php if (!empty($meta['noindex'])): ?><meta name="robots" content="noindex"><?php endif; ?>
<link rel="canonical" href="<?= e(abs_url($meta['canonical'] ?? $path)) ?>">
<meta property="og:site_name" content="<?= e($siteName) ?>">
<meta property="og:title" content="<?= e($meta['title'] ?? $siteName) ?>">
<meta property="og:description" content="<?= e(str_limit($desc, 200)) ?>">
<?php if ($image): ?><meta property="og:image" content="<?= e($image) ?>"><meta name="twitter:card" content="summary_large_image"><?php endif; ?>
<link rel="icon" href="<?= e($logo ?: asset('img/icon.svg')) ?>">
<link rel="preconnect" href="https://image.tmdb.org" crossorigin>
<link rel="stylesheet" href="<?= e(asset('css/site.css')) ?>">
<script>window.BA = <?= json_encode([
    'base' => url('/'),
    'csrf' => Csrf::token(),
    'logged' => (bool) $me,
    'user' => $me ? ['id' => (int) $me['id'], 'name' => $me['name'], 'avatar' => $me['avatar_url'], 'vip' => is_vip($me)] : null,
    'profile' => $profile ? ['id' => (int) $profile['id'], 'name' => $profile['name']] : null,
], JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES) ?>;</script>
<script src="<?= e(asset('js/site.js')) ?>" defer></script>
<?php foreach ($meta['scripts'] ?? [] as $s): ?><script src="<?= e(str_starts_with($s, 'http') ? $s : asset($s)) ?>" defer></script>
<?php endforeach; ?>
</head>
<body class="theme-<?= e($color) ?> <?= e($meta['body_class'] ?? '') ?>">
<div class="site-bg <?= preg_match('#^https?://#', $bg) ? '' : 'bg-' . e($bg) ?>" style="--dim-top: <?= $bgDim ?>">
  <?php if (preg_match('#^https?://#', $bg)): ?><img src="<?= e($bg) ?>" alt="" decoding="async"><?php endif; ?>
</div>
<?php if (Settings::get('site_snow')): ?><canvas class="snow" data-amount="<?= (int) Settings::get('site_snow_amount') ?>"></canvas><?php endif; ?>

<header class="header">
  <div class="wrap header-in">
    <button class="menu-toggle" type="button" aria-label="Abrir menu" data-toggle="#mobile-nav"><?= icon('menu') ?></button>
    <a class="logo" href="<?= e(url('/')) ?>" aria-label="<?= e($siteName) ?> — início">
      <?php if ($logo): ?><img src="<?= e($logo) ?>" alt="<?= e($siteName) ?>"><?php else: ?>Better<b>Anime</b><?php endif; ?>
    </a>
    <nav class="nav" aria-label="Navegação do site">
      <a href="<?= e(url('/')) ?>"<?= $path === '/' ? ' class="on"' : '' ?>>Home</a>
      <div class="drop">
        <button type="button" data-drop>Lista <?= icon('chev-down') ?></button>
        <div class="drop-menu">
          <a href="<?= e(url('/animes')) ?>">Animes</a>
          <a href="<?= e(url('/filmes')) ?>">Filmes</a>
          <a href="<?= e(url('/lancamentos')) ?>">Lançamentos</a>
          <a href="<?= e(url('/ranking')) ?>">Ranking</a>
          <hr><a href="<?= e(url('/todos')) ?>">Todos</a>
        </div>
      </div>
      <a href="<?= e((string) Settings::get('play_store_url')) ?>" target="_blank" rel="noopener">Aplicativo</a>
      <?php if ($discord): ?><a href="<?= e($discord) ?>" target="_blank" rel="noopener"><?= icon('discord') ?> Discord</a><?php endif; ?>
      <a href="<?= e(url('/salas')) ?>"<?= $navOn('/sala') ?>>Assistir junto</a>
      <?php if (Settings::get('vip_enabled')): ?><a href="<?= e(url('/vip')) ?>"<?= $navOn('/vip') ?>><span class="vip-badge"><?= icon('crown') ?> VIP</span></a><?php endif; ?>
    </nav>
    <div class="header-tools">
      <form class="search-box" action="<?= e(url('/busca')) ?>" method="get" role="search" data-search>
        <?= icon('search') ?>
        <input type="search" name="q" placeholder="Pesquisar anime..." autocomplete="off" aria-label="Pesquisar" value="<?= e($path === '/busca' ? query('q') : '') ?>" maxlength="80">
        <div class="suggest hidden" role="listbox"></div>
      </form>
      <a class="icon-btn" href="<?= e(url('/aleatorio')) ?>" title="Anime aleatório" aria-label="Anime aleatório"><?= icon('dice') ?></a>
      <?php if ($me): ?>
        <div class="drop">
          <button class="icon-btn" type="button" data-drop data-notif aria-label="Avisos"><?= icon('bell') ?><?php if ($unread): ?><span class="badge-dot"><?= $unread > 9 ? '9+' : $unread ?></span><?php endif; ?></button>
          <div class="drop-menu right" style="width:320px" data-notif-list><p class="label">Carregando avisos...</p></div>
        </div>
        <div class="drop">
          <button class="account-btn" type="button" data-drop aria-label="Minha conta"><?= avatar_html($profile['avatar_url'] ?? $me['avatar_url'], $profile['name'] ?? $me['name']) ?></button>
          <div class="drop-menu right">
            <p class="label"><?= e($profile['name'] ?? $me['name']) ?><?= is_vip($me) ? ' · <span class="vip-badge">VIP</span>' : '' ?><br><small><?= e(mask_email($me['email'])) ?></small></p>
            <a href="<?= e(url('/minha-lista')) ?>"><?= icon('heart') ?> Minha lista</a>
            <a href="<?= e(url('/historico')) ?>"><?= icon('clock') ?> Continuar assistindo</a>
            <a href="<?= e(url('/u/' . $me['id'])) ?>"><?= icon('user') ?> Meu perfil público</a>
            <a href="<?= e(url('/amigos')) ?>"><?= icon('users') ?> Amigos</a>
            <a href="<?= e(url('/perfis')) ?>"><?= icon('users') ?> Trocar de perfil</a>
            <a href="<?= e(url('/perfil')) ?>"><?= icon('gear') ?> Minha conta</a>
            <?php if ($staff): ?><hr><a href="<?= e(url('/admin')) ?>"><?= icon('shield') ?> Painel</a><?php endif; ?>
            <hr>
            <form method="post" action="<?= e(url('/sair')) ?>"><?= csrf_field() ?><button type="submit"><?= icon('logout') ?> Sair</button></form>
          </div>
        </div>
      <?php else: ?>
        <a class="btn btn-primary btn-sm" href="<?= e(url('/login', ['next' => $path !== '/login' ? $_SERVER['REQUEST_URI'] ?? '' : ''])) ?>"><?= icon('login') ?> Entrar</a>
      <?php endif; ?>
    </div>
    <nav class="mobile-nav" id="mobile-nav" aria-label="Menu">
      <a href="<?= e(url('/')) ?>">Home</a>
      <a href="<?= e(url('/animes')) ?>">Animes</a>
      <a href="<?= e(url('/filmes')) ?>">Filmes</a>
      <a href="<?= e(url('/lancamentos')) ?>">Lançamentos</a>
      <a href="<?= e(url('/ranking')) ?>">Ranking</a>
      <a href="<?= e(url('/salas')) ?>">Assistir junto</a>
      <?php if (Settings::get('vip_enabled')): ?><a href="<?= e(url('/vip')) ?>">VIP</a><?php endif; ?>
      <a href="<?= e((string) Settings::get('play_store_url')) ?>" target="_blank" rel="noopener">Aplicativo</a>
      <?php if ($discord): ?><a href="<?= e($discord) ?>" target="_blank" rel="noopener">Discord</a><?php endif; ?>
      <a href="<?= e(url('/contato')) ?>">Contato</a>
    </nav>
  </div>
</header>

<?php $flashes = take_flashes(); if ($flashes): ?>
<div class="flashes" role="status"><?php foreach ($flashes as $f): ?><div class="flash <?= e($f['type']) ?>"><?= e($f['message']) ?></div><?php endforeach; ?></div>
<?php endif; ?>

<main id="conteudo">
<?= $content ?>
</main>

<footer class="footer">
  <div class="wrap footer-in">
    <div>
      <a class="logo" href="<?= e(url('/')) ?>" style="font-size:20px"><?php if ($logo): ?><img src="<?= e($logo) ?>" alt="" style="height:40px"><?php else: ?>Better<b>Anime</b><?php endif; ?></a>
      <p class="small" style="margin-top:8px;max-width:360px">Assista animes online em HD, dublados e legendados. Nenhum vídeo fica hospedado neste servidor.</p>
    </div>
    <nav aria-label="Rodapé">
      <a href="<?= e(url('/animes')) ?>">Animes</a><a href="<?= e(url('/filmes')) ?>">Filmes</a><a href="<?= e(url('/lancamentos')) ?>">Lançamentos</a>
      <a href="<?= e(url('/ajuda')) ?>">Ajuda</a><a href="<?= e(url('/contato')) ?>">Contato</a><a href="<?= e(url('/termos')) ?>">Termos de uso</a><a href="<?= e(url('/privacidade')) ?>">Privacidade</a>
    </nav>
    <div class="socials">
      <?php foreach (['discord' => 'link_discord', 'instagram' => 'link_instagram', 'facebook' => 'link_facebook', 'twitter' => 'link_twitter', 'tiktok' => 'link_tiktok'] as $ic => $key): $l = safe_link((string) Settings::get($key)); if ($l): ?>
        <a href="<?= e($l) ?>" target="_blank" rel="noopener" aria-label="<?= e(ucfirst($ic)) ?>"><?= icon($ic) ?></a>
      <?php endif; endforeach; ?>
    </div>
  </div>
  <div class="wrap small" style="margin-top:20px">© <?= date('Y') ?> <?= e($siteName) ?></div>
</footer>

<?php if (Settings::get('site_popup') && empty($_COOKIE['ba_popup']) && $path === '/'): ?>
<div class="modal" id="app-popup" data-auto-open>
  <div class="modal-box center">
    <button class="modal-close" type="button" data-close aria-label="Fechar"><?= icon('x') ?></button>
    <h2 style="padding:0">Novidade!</h2>
    <p class="muted"><?= e((string) (Settings::get('site_popup_text') ?: Settings::DEFAULTS['site_popup_text'])) ?></p>
    <p style="margin:20px 0"><a class="btn btn-primary" href="<?= e((string) Settings::get('play_store_url')) ?>" target="_blank" rel="noopener"><?= icon('android') ?> Baixar na Google Play</a></p>
    <p class="small muted">Better Anime facilitando a sua vida ❤️</p>
  </div>
</div>
<?php endif; ?>
<div class="toasts" aria-live="polite"></div>
</body>
</html>
