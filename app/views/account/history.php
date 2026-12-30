<div class="wrap">
  <h1 class="page-title">Continuar assistindo</h1>
  <?php if (!$items): ?>
    <div class="empty"><?= icon('clock') ?><p>Os episódios que você começar a ver aparecem aqui.</p></div>
  <?php else: ?>
    <div class="grid" style="grid-template-columns:repeat(auto-fill,minmax(240px,1fr));margin-top:18px">
      <?php foreach ($items as $c): $pct = $c['duration'] > 0 ? min(100, round($c['position'] / $c['duration'] * 100)) : 0; ?>
        <article class="card wide-card" data-continue="<?= e($c['anime_id']) ?>">
          <a href="<?= e(url('/assistir/' . rawurlencode($c['anime_id']) . '/' . rawurlencode($c['episode_id']), ['idioma' => $c['lang'] ?: null])) ?>">
            <div class="card-img"><?php if ($c['image']): ?><img src="<?= e(tmdb_img($c['image'], 'w780')) ?>" alt="" loading="lazy"><?php endif; ?><span class="play-ico"><?= icon('play') ?></span><span class="progress"><i style="width:<?= $pct ?>%"></i></span></div>
            <h3 class="card-title"><?= e($c['anime_title']) ?></h3>
            <p class="card-meta"><?= e($c['episode_label']) ?> · <?= e(time_ago($c['updated_at'])) ?></p>
          </a>
          <button type="button" class="card-x" data-hide-continue="<?= e($c['anime_id']) ?>" aria-label="Tirar daqui"><?= icon('x') ?></button>
        </article>
      <?php endforeach; ?>
    </div>
  <?php endif; ?>
</div>
