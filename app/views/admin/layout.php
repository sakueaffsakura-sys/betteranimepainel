<?php
use BA\Auth;
use BA\Csrf;
use BA\Db;

$staff = Auth::staff();
$tab = $meta['tab'] ?? 'inicio';
$open = [
    'denuncias' => (int) Db::value("SELECT (SELECT COUNT(*) FROM episode_reports WHERE status = 'aberto') + (SELECT COUNT(*) FROM user_reports WHERE status = 'aberto')"),
];
$icons = ['inicio' => 'home', 'usuarios' => 'users', 'avisos' => 'bell', 'catalogo' => 'film', 'midias' => 'play', 'pcloud' => 'copy', 'comentarios' => 'chat', 'denuncias' => 'flag', 'galeria' => 'user', 'vip' => 'crown', 'parceiros' => 'share', 'salas' => 'live', 'aparencia' => 'eye', 'app' => 'android', 'equipe' => 'shield', 'registro' => 'list', 'sistema' => 'gear'];
?><!doctype html>
<html lang="pt-BR">
<head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><meta name="robots" content="noindex">
<title><?= e(($meta['title'] ?? 'Painel') . ' — Painel Better Anime') ?></title>
<link rel="stylesheet" href="<?= e(asset('css/site.css')) ?>"><link rel="stylesheet" href="<?= e(asset('css/admin.css')) ?>">
<script>window.BA = <?= json_encode(['base' => url('/'), 'csrf' => Csrf::token(), 'logged' => true], JSON_UNESCAPED_SLASHES) ?>;</script>
<script src="<?= e(asset('js/site.js')) ?>" defer></script><script src="<?= e(asset('js/admin.js')) ?>" defer></script>
</head>
<body class="admin theme-<?= e((string) setting('site_color')) ?>">
<div class="adm">
  <aside class="adm-side" id="adm-side">
    <a class="logo" href="<?= e(url('/admin')) ?>">Better<b>Anime</b> <span class="pill blue" style="margin-left:6px">Painel</span></a>
    <nav>
      <?php foreach (Auth::TABS as $k => $label): if (!in_array($k, $staff['tabs'], true)) continue; ?>
        <a href="<?= e(url('/admin' . ($k === 'inicio' ? '' : '/' . $k))) ?>" class="<?= $tab === $k ? 'on' : '' ?>"><?= icon($icons[$k] ?? 'list') ?> <?= e($label) ?><?php if (!empty($open[$k])): ?><span class="count"><?= $open[$k] ?></span><?php endif; ?></a>
      <?php endforeach; ?>
      <a href="<?= e(url('/')) ?>" style="margin-top:10px"><?= icon('chev-left') ?> Voltar ao site</a>
    </nav>
    <div class="me"><?= avatar_html($me['avatar_url'], $me['name'], 'avatar sm') ?><span class="grow"><b class="truncate" style="display:block"><?= e($me['name']) ?></b><span class="muted"><?= e(ucfirst($staff['role'])) ?></span></span></div>
  </aside>
  <main class="adm-main">
    <div class="adm-top">
      <div class="row"><button class="icon-btn adm-menu-btn" type="button" data-toggle="#adm-side" aria-label="Menu"><?= icon('menu') ?></button><h1><?= e($meta['title'] ?? 'Painel') ?></h1></div>
      <?= $meta['actions'] ?? '' ?>
    </div>
    <?php $flashes = take_flashes(); foreach ($flashes as $f): ?><div class="notice <?= $f['type'] === 'error' ? 'err' : '' ?>" style="margin-bottom:14px"><?= e($f['message']) ?></div><?php endforeach; ?>
    <?= $content ?>
  </main>
</div>
<div class="toasts" aria-live="polite"></div>
</body>
</html>
