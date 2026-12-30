<?php
$online = $u['last_seen_at'] && strtotime($u['last_seen_at'] . ' UTC') > time() - 300;
$banner = safe_link($u['banner_url']);
?>
<div class="wrap">
  <div class="pub-banner"><?php if ($banner): ?><?php if (preg_match('/\.(mp4|webm)(\?|$)/i', $banner)): ?><video src="<?= e($banner) ?>" autoplay muted loop playsinline></video><?php else: ?><img src="<?= e($banner) ?>" alt=""><?php endif; ?><?php endif; ?></div>
  <div class="pub-head">
    <?= avatar_html($u['avatar_url'], $u['name'], 'avatar xl') ?>
    <div class="grow" style="padding-bottom:6px">
      <h1><?= e($u['name']) ?> <?= verified_badge((bool) $u['verified']) ?> <?php if (is_vip($u)): ?><span class="vip-badge"><?= icon('crown') ?> VIP</span><?php endif; ?></h1>
      <?php if ($u['username']): ?><p class="muted">@<?= e($u['username']) ?></p><?php endif; ?>
      <div class="stats"><span><b><?= $followers ?></b> seguidores</span><span><b><?= $following ?></b> seguindo</span><span><?= $online ? '<span class="online-dot"></span> Online agora' : ($u['last_seen_at'] ? 'Visto ' . e(time_ago($u['last_seen_at'])) : '') ?></span></div>
      <?php if ($u['email_public']): ?><p class="small muted" style="margin-top:4px"><?= e($u['email']) ?></p><?php endif; ?>
    </div>
    <div class="row" style="padding-bottom:8px">
      <?php if ($isMe): ?>
        <a class="btn btn-ghost btn-sm" href="<?= e(url('/perfil')) ?>"><?= icon('edit') ?> Editar perfil</a>
      <?php elseif ($me): ?>
        <button type="button" class="btn <?= $iFollow ? 'btn-ghost' : 'btn-primary' ?> btn-sm" data-follow="<?= (int) $u['id'] ?>" aria-pressed="<?= $iFollow ? 'true' : 'false' ?>"><?= $iFollow ? 'Seguindo' : 'Seguir' ?></button>
        <div class="drop"><button type="button" class="btn btn-ghost btn-sm" data-drop aria-label="Mais opções">•••</button>
          <div class="drop-menu right"><button type="button" data-block="<?= (int) $u['id'] ?>"><?= icon('x') ?> Bloquear</button><button type="button" data-open="#user-report"><?= icon('flag') ?> Denunciar</button></div></div>
      <?php endif; ?>
    </div>
  </div>
  <?php if ($u['bio']): ?><p style="margin:18px 20px 0;max-width:720px"><?= nl2br(e($u['bio'])) ?></p><?php endif; ?>
  <?php if ($room && $room['is_public']): ?><p class="notice" style="margin:20px 0">Está numa sala agora: <a href="<?= e(url('/sala/' . $room['id'])) ?>"><b><?= e($room['title']) ?></b></a></p><?php endif; ?>
  <section class="section">
    <div class="section-head"><h2 class="section-title">Lista de <?= e(explode(' ', $u['name'])[0]) ?></h2></div>
    <?php if ($favorites): ?>
      <div class="grid"><?php foreach ($favorites as $f): ?>
        <article class="card"><a href="<?= e(url('/anime/' . rawurlencode($f['id']))) ?>"><div class="card-img"><?php if ($f['image']): ?><img src="<?= e(tmdb_img($f['image'], 'w342')) ?>" alt="" loading="lazy"><?php else: ?><div class="noimg"><?= e($f['title']) ?></div><?php endif; ?></div><h3 class="card-title"><?= e($f['title']) ?></h3></a></article>
      <?php endforeach; ?></div>
    <?php else: ?><p class="muted">Nada na lista ainda.</p><?php endif; ?>
  </section>
</div>
<?php if ($me && !$isMe): ?>
<div class="modal" id="user-report"><div class="modal-box">
  <button class="modal-close" type="button" data-close aria-label="Fechar"><?= icon('x') ?></button>
  <h2>Denunciar <?= e($u['name']) ?></h2>
  <form class="stack" data-user-report="<?= (int) $u['id'] ?>">
    <label class="field"><span>Motivo</span><select name="reason"><option value="ofensa">Ofensa ou assédio</option><option value="spam">Spam</option><option value="impostor">Se passando por outra pessoa</option><option value="imagem">Foto ou banner impróprio</option><option value="outro">Outro</option></select></label>
    <label class="field"><span>Detalhes</span><textarea name="details" maxlength="1000"></textarea></label>
    <button class="btn btn-danger btn-block">Enviar denúncia</button>
  </form>
</div></div>
<?php endif; ?>
