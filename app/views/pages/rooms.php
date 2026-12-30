<?php use BA\View; ?>
<div class="wrap">
  <p class="crumbs"><a href="<?= e(url('/')) ?>">Início</a> › Assistir junto</p>
  <h1 class="page-title">Salas da comunidade</h1>
  <p class="muted">Salas abertas por quem está assistindo agora. Entre e assista junto, em tempo real.</p>
  <div class="tabs" style="border:0;padding:0;margin:20px 0">
    <a href="<?= e(url('/salas')) ?>" class="<?= $tab === 'comunidade' ? 'on' : '' ?>">Comunidade</a>
    <a href="<?= e(url('/salas', ['aba' => 'minhas'])) ?>" class="<?= $tab === 'minhas' ? 'on' : '' ?>">Minhas salas</a>
  </div>
  <p class="notice" style="margin-bottom:26px">Para criar uma sala, abra um episódio e toque em <b>Assistir junto</b>. Mande o link para os amigos e conversem pelo chat.</p>
  <?php if ($rooms): ?>
    <div class="rooms-grid"><?php foreach ($rooms as $room): ?><?= View::partial('partials/room-tile', ['room' => $room]) ?><?php endforeach; ?></div>
  <?php else: ?>
    <div class="empty"><?= icon('users') ?><p><?= $tab === 'minhas' ? 'Você ainda não abriu nem entrou em nenhuma sala.' : 'Nenhuma sala aberta agora. Que tal abrir a primeira?' ?></p></div>
  <?php endif; ?>
</div>
