<div class="wrap">
  <p class="crumbs"><a href="<?= e(url('/')) ?>">Início</a> › Ranking</p>
  <h1 class="page-title">Ranking da comunidade</h1>
  <p class="muted">Feito com o que a comunidade do Better Anime favorita, assiste e avalia.</p>
  <?php $blocks = [['Mais assistidos da semana', $watched, 'pessoas'], ['Mais favoritados', $top, 'favoritos']]; ?>
  <?php foreach ($blocks as [$name, $rows, $unit]): if (!$rows) continue; ?>
    <section class="section">
      <div class="section-head"><h2 class="section-title"><?= e($name) ?></h2></div>
      <div class="grid">
        <?php foreach ($rows as $i => $r): ?>
          <article class="card">
            <a href="<?= e(url('/anime/' . rawurlencode($r['anime_id']))) ?>">
              <div class="card-img"><?php if ($r['image']): ?><img src="<?= e(tmdb_img($r['image'], 'w342')) ?>" alt="" loading="lazy"><?php else: ?><div class="noimg"><?= e($r['title']) ?></div><?php endif; ?><span class="card-tag<?= $i < 3 ? ' new' : '' ?>">#<?= $i + 1 ?></span></div>
              <h3 class="card-title"><?= e($r['title']) ?></h3>
              <p class="card-meta"><?= (int) $r['n'] ?> <?= e($unit) ?></p>
            </a>
          </article>
        <?php endforeach; ?>
      </div>
    </section>
  <?php endforeach; ?>
  <?php if ($rated): ?>
    <section class="section">
      <div class="section-head"><h2 class="section-title">Mais bem avaliados</h2></div>
      <div class="panel">
        <?php foreach ($rated as $i => $r): ?>
          <a class="user-row" href="<?= e(url('/anime/' . rawurlencode($r['anime_id']))) ?>"><b style="width:28px">#<?= $i + 1 ?></b><span class="grow truncate"><?= e($r['title']) ?></span><span class="time-pill">★ <?= e(str_replace('.', ',', (string) $r['avg'])) ?> · <?= (int) $r['n'] ?> notas</span></a>
        <?php endforeach; ?>
      </div>
    </section>
  <?php endif; ?>
  <?php if (!$top && !$rated && !$watched): ?><div class="empty"><p>O ranking aparece assim que a comunidade começar a favoritar e avaliar.</p></div><?php endif; ?>
</div>
