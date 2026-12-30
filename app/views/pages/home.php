<?php
use BA\View;

$hero = array_slice($home['hero'] ?? [], 0, 6);
$carousels = $home['carousels'] ?? [];
$more = ['new-episodes' => url('/lancamentos'), 'new-animes' => url('/animes'), 'movies' => url('/filmes')];
?>
<div class="wrap">
  <?php if (!empty($home['offline'])): ?>
    <div class="notice warn" style="margin-bottom:16px">O catálogo principal está demorando para responder. Mostrando o que temos aqui enquanto isso.</div>
  <?php endif; ?>

  <?php if ($hero): ?>
  <section class="hero" aria-label="Destaques">
    <?php foreach ($hero as $i => $h): $t = title_of($h['titles'] ?? null); $img = $h['poster_src'] ?? $h['backdrop_src'] ?? ''; ?>
      <article class="hero-card<?= $i === 0 ? '' : '' ?>" data-hero>
        <?php if ($img): ?><img src="<?= e(tmdb_img($img, 'w500')) ?>" alt="<?= e($t) ?>" loading="<?= $i < 3 ? 'eager' : 'lazy' ?>" <?= $i === 0 ? 'fetchpriority="high"' : '' ?> decoding="async"><?php endif; ?>
        <div class="hero-panel">
          <p class="small"><?= icon('clock') ?> <?= e(runtime_text(runtime_minutes($h['runtime'] ?? null))) ?></p>
          <div class="chips" style="margin-top:4px"><?php foreach (array_slice($h['genres'] ?? [], 0, 4) as $g): ?><span class="chip"><?= e($g) ?></span><?php endforeach; ?></div>
          <h3 class="truncate"><?= e($t) ?></h3>
          <p class="syn"><?= e(str_limit((string) ($h['synopsis'] ?? ''), 260)) ?></p>
          <a class="btn btn-primary btn-sm" href="<?= e(url('/anime/' . rawurlencode((string) $h['id']))) ?>"><?= icon('play') ?> Assistir</a>
        </div>
      </article>
    <?php endforeach; ?>
  </section>
  <?php endif; ?>

  <?php if ($continue): ?>
  <section class="section">
    <div class="section-head"><h2 class="section-title">Continue assistindo</h2><a href="<?= e(url('/historico')) ?>">Ver tudo</a></div>
    <div class="row-scroll no-scrollbar" style="grid-auto-columns:minmax(250px,24%)">
      <?php foreach ($continue as $c): $pct = $c['duration'] > 0 ? min(100, round($c['position'] / $c['duration'] * 100)) : 0; ?>
        <article class="card wide-card" data-continue="<?= e($c['anime_id']) ?>">
          <a href="<?= e(url('/assistir/' . rawurlencode($c['anime_id']) . '/' . rawurlencode($c['episode_id']), ['idioma' => $c['lang'] ?: null])) ?>">
            <div class="card-img">
              <?php if ($c['image']): ?><img src="<?= e(tmdb_img($c['image'], 'w780')) ?>" alt="" loading="lazy" style="object-position:center 25%"><?php endif; ?>
              <span class="play-ico"><?= icon('play') ?></span>
              <span class="progress"><i style="width:<?= $pct ?>%"></i></span>
            </div>
            <h3 class="card-title"><?= e($c['anime_title']) ?></h3>
            <p class="card-meta"><?= e($c['episode_label']) ?></p>
          </a>
          <button type="button" class="card-x" data-hide-continue="<?= e($c['anime_id']) ?>" aria-label="Tirar de Continue assistindo"><?= icon('x') ?></button>
        </article>
      <?php endforeach; ?>
    </div>
  </section>
  <?php endif; ?>

  <section class="section">
    <div class="section-head"><h2 class="section-title">Calendário de lançamentos</h2><a href="<?= e(url('/lancamentos')) ?>">Ver lançamentos</a></div>
    <div class="panel" data-calendar><p class="muted" style="padding:18px">Carregando...</p></div>
  </section>

  <?php if ($rooms): ?>
  <section class="section">
    <div class="section-head"><h2 class="section-title">Salas ao vivo</h2><a href="<?= e(url('/salas')) ?>">Ver todas</a></div>
    <div class="rooms-grid"><?php foreach (array_slice($rooms, 0, 4) as $room): ?><?= View::partial('partials/room-tile', ['room' => $room]) ?><?php endforeach; ?></div>
  </section>
  <?php endif; ?>

  <?php foreach ($carousels as $c): ?>
    <?= View::partial('partials/row', [
        'title' => $c['title'] ?? '', 'items' => $c['items'] ?? [], 'wide' => ($c['key'] ?? '') === 'new-episodes',
        'more' => $more[$c['key'] ?? ''] ?? null, 'favs' => $favs,
    ]) ?>
  <?php endforeach; ?>

  <?php if (!$hero && !$carousels): ?>
    <div class="empty"><?= icon('film') ?><p>O catálogo não respondeu agora. Atualize a página em alguns segundos.</p></div>
  <?php endif; ?>
</div>
