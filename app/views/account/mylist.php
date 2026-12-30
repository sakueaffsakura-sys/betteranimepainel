<?php $items = $lists[$tab]; ?>
<div class="wrap">
  <h1 class="page-title">Minha lista</h1>
  <div class="tabs" style="border:0;padding:0;margin:14px 0 22px">
    <a class="<?= $tab === 'fav' ? 'on' : '' ?>" href="<?= e(url('/minha-lista')) ?>">Favoritos (<?= count($lists['fav']) ?>)</a>
    <a class="<?= $tab === 'done' ? 'on' : '' ?>" href="<?= e(url('/minha-lista', ['aba' => 'completos'])) ?>">Completos (<?= count($lists['done']) ?>)</a>
  </div>
  <?php if (!$items): ?>
    <div class="empty"><?= icon('heart') ?><p><?= $tab === 'fav' ? 'Toque no coração de um anime para guardar aqui.' : 'Marque um anime como completo na página dele.' ?></p></div>
  <?php else: ?>
    <div class="grid">
      <?php foreach ($items as $f): ?>
        <article class="card">
          <a href="<?= e(url('/anime/' . rawurlencode($f['anime_id']))) ?>"><div class="card-img"><?php if ($f['image']): ?><img src="<?= e(tmdb_img($f['image'], 'w342')) ?>" alt="" loading="lazy"><?php else: ?><div class="noimg"><?= e($f['title']) ?></div><?php endif; ?></div><h3 class="card-title"><?= e($f['title']) ?></h3></a>
          <button type="button" class="card-fav on" <?= $tab === 'fav' ? 'data-fav' : 'data-done' ?>="<?= e($f['anime_id']) ?>" data-title="<?= e($f['title']) ?>" data-image="<?= e($f['image']) ?>" data-remove-card aria-label="Tirar da lista"><?= icon('x') ?></button>
        </article>
      <?php endforeach; ?>
    </div>
  <?php endif; ?>
</div>
