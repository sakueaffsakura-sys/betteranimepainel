<?php
use BA\View;

$h = $d['hero'];
$poster = $h['poster_src'] ?? '';
$backdrop = $h['backdrop_src'] ?? $poster;
$eps = $d['episodes'];
$seasons = $d['seasons'] ?: ($eps ? [['number' => (int) $eps[0]['season'], 'title' => 'Temporada ' . (int) $eps[0]['season']]] : []);
$movie = ($d['format'] ?? '') === 'movie';
$age = strtoupper((string) ($h['age_rating'] ?? ''));
$ageClass = match (true) { str_contains($age, '18') => 'a18', str_contains($age, '16') => 'a16', str_contains($age, '14') => 'a14', str_contains($age, '12') => 'a12', str_contains($age, '10') => 'a10', default => '' };
$first = $eps[0] ?? null;
$resumeEp = null;
if ($last) {
    foreach ($eps as $e) {
        if ((string) $e['id'] === (string) $last['episode_id']) {
            $resumeEp = $e;
        }
    }
}
$watchUrl = static fn(array $e) => url('/assistir/' . rawurlencode($id) . '/' . rawurlencode((string) $e['id']));
$share = abs_url('/anime/' . rawurlencode($id));
$trailer = safe_link((string) ($h['trailer'] ?? ''));
$lastSeason = $resumeEp ? (int) $resumeEp['season'] : (int) ($seasons[0]['number'] ?? 1);
?>
<div class="wrap">
  <p class="crumbs"><a href="<?= e(url('/')) ?>">Início</a> › <a href="<?= e(url($movie ? '/filmes' : '/animes')) ?>"><?= $movie ? 'Filmes' : 'Animes' ?></a> › <?= e(str_limit($title, 50)) ?></p>
  <section class="anime-top">
    <?php if ($backdrop): ?><img class="backdrop" src="<?= e(tmdb_img($backdrop, 'w1280')) ?>" alt="" decoding="async"><?php endif; ?>
    <div class="anime-in">
      <div class="anime-poster"><?php if ($poster): ?><img src="<?= e(tmdb_img($poster, 'w500')) ?>" alt="<?= e($title) ?>" fetchpriority="high"><?php endif; ?></div>
      <div class="anime-info">
        <h1><?= e($title) ?></h1>
        <?php $alt = $h['titles']['JP'] ?? $h['titles']['US'] ?? ''; if ($alt && $alt !== $title): ?><p class="alt"><?= e($alt) ?></p><?php endif; ?>
        <div class="facts">
          <?php if ($age): ?><span class="age <?= $ageClass ?>"><?= e($age) ?></span><?php endif; ?>
          <?php if ($y = year_of($h['published_at'] ?? null)): ?><span><b><?= e($y) ?></b></span><?php endif; ?>
          <?php if (!empty($h['status'])): ?><span><?= e($h['status']) ?></span><?php endif; ?>
          <?php if (!$movie && $eps): ?><span><b><?= count($eps) ?></b> episódios</span><?php endif; ?>
          <span><?= icon('clock') ?> <?= e(runtime_text($h['runtime_min'] ?? null)) ?></span>
          <?php if (!empty($h['audio'])): ?><span><?= e($h['audio']) ?></span><?php endif; ?>
          <?php if (!empty($h['score'])): ?><span>★ <b><?= e(number_format((float) $h['score'], 1, ',', '')) ?></b></span><?php endif; ?>
          <?php if ($rating && (int) $rating['n'] >= 3): ?><span>Comunidade: <b><?= e(str_replace('.', ',', (string) $rating['avg'])) ?></b>/5 (<?= (int) $rating['n'] ?>)</span><?php endif; ?>
        </div>
        <div class="chips" style="margin-bottom:14px"><?php foreach ($h['genres'] ?? [] as $g): ?><a class="chip solid" href="<?= e(url($movie ? '/filmes' : '/animes', ['genero' => $g])) ?>"><?= e($g) ?></a><?php endforeach; ?></div>
        <?php if (!empty($h['synopsis'])): ?>
          <p class="synopsis clamp" data-clamp><?= nl2br(e($h['synopsis'])) ?></p>
          <button type="button" class="link-btn" data-unclamp>Ler mais</button>
        <?php endif; ?>
        <div class="actions">
          <?php if ($resumeEp): ?>
            <a class="btn btn-primary" href="<?= e($watchUrl($resumeEp)) ?>"><?= icon('play') ?> Continuar <?= $movie ? '' : 'T' . (int) $resumeEp['season'] . ' E' . (int) $resumeEp['number'] ?></a>
          <?php elseif ($first): ?>
            <a class="btn btn-primary" href="<?= e($watchUrl($first)) ?>"><?= icon('play') ?> <?= $movie ? 'Assistir filme' : 'Assistir do começo' ?></a>
          <?php endif; ?>
          <button type="button" class="btn btn-ghost" data-fav="<?= e($id) ?>" data-title="<?= e($title) ?>" data-image="<?= e($poster) ?>" data-label aria-pressed="<?= $fav ? 'true' : 'false' ?>"><?= icon($fav ? 'heart-fill' : 'heart') ?> <span><?= $fav ? 'Na minha lista' : 'Minha lista' ?></span></button>
          <button type="button" class="btn btn-ghost" data-done="<?= e($id) ?>" data-title="<?= e($title) ?>" data-image="<?= e($poster) ?>" aria-pressed="<?= $done ? 'true' : 'false' ?>"><?= icon('check') ?> <span><?= $done ? 'Completo' : 'Marcar completo' ?></span></button>
          <?php if ($trailer): ?><a class="btn btn-ghost" href="<?= e($trailer) ?>" target="_blank" rel="noopener"><?= icon('film') ?> Trailer</a><?php endif; ?>
          <button type="button" class="btn btn-ghost" data-share="<?= e($share) ?>" data-share-title="<?= e($title) ?>"><?= icon('share') ?> Compartilhar</button>
        </div>
      </div>
    </div>
  </section>

  <?php if ($eps): ?>
  <section data-episodes>
    <div class="ep-tools">
      <?php if (count($seasons) > 1): ?>
        <div class="tabs no-scrollbar" style="border:0;padding:0" role="tablist">
          <?php foreach ($seasons as $s): ?><button type="button" role="tab" data-season-tab="<?= (int) $s['number'] ?>" class="<?= (int) $s['number'] === $lastSeason ? 'on' : '' ?>"><?= e($s['title'] ?: 'Temporada ' . (int) $s['number']) ?></button><?php endforeach; ?>
        </div>
      <?php else: ?>
        <h2 class="section-title"><?= $movie ? 'Assistir' : 'Episódios' ?></h2>
      <?php endif; ?>
      <?php if (count($eps) > 12): ?>
        <div class="row">
          <input class="input" style="width:200px;min-height:38px" type="search" placeholder="Número do episódio" data-ep-filter inputmode="numeric" aria-label="Procurar episódio">
          <button type="button" class="btn btn-ghost btn-sm" data-ep-sort>Inverter ordem</button>
        </div>
      <?php endif; ?>
    </div>
    <div class="ep-list" data-ep-list>
      <?php foreach ($eps as $e): $p = $progress[(string) $e['id']] ?? null; $pct = $p && $p['duration'] ? min(100, round($p['position'] / $p['duration'] * 100)) : 0; ?>
        <a class="ep<?= $pct >= 90 ? ' seen' : '' ?>" href="<?= e($watchUrl($e)) ?>" data-season="<?= (int) $e['season'] ?>" data-num="<?= (int) $e['number'] ?>"<?= count($seasons) > 1 && (int) $e['season'] !== $lastSeason ? ' hidden' : '' ?>>
          <span class="thumb">
            <?php $st = $e['still_src'] ?? ''; if ($st): ?><img src="<?= e(tmdb_img($st, 'w342')) ?>" alt="" loading="lazy" decoding="async"><?php elseif ($backdrop): ?><img src="<?= e(tmdb_img($backdrop, 'w342')) ?>" alt="" loading="lazy" decoding="async" style="opacity:.5"><?php endif; ?>
            <?php if (!$movie): ?><span class="num">EP <?= (int) $e['number'] ?></span><?php endif; ?>
            <?php if ($pct): ?><span class="progress"><i style="width:<?= $pct ?>%"></i></span><?php endif; ?>
          </span>
          <span class="grow">
            <span class="t truncate" style="display:block"><?= e($e['title'] ?: ($movie ? 'Filme' : 'Episódio ' . (int) $e['number'])) ?></span>
            <span class="muted small"><?= e(audio_short($e['audio'] ?? '') ?: ($e['audio'] ?? '')) ?></span>
          </span>
        </a>
      <?php endforeach; ?>
    </div>
  </section>
  <?php else: ?>
    <div class="empty" style="margin-top:20px"><p>Os episódios deste título ainda não estão disponíveis.</p></div>
  <?php endif; ?>

  <?= View::partial('partials/row', ['title' => 'Relacionados', 'items' => $d['relations']['items'] ?? [], 'favs' => $favs]) ?>
  <?= View::partial('partials/row', ['title' => 'Você também pode gostar', 'items' => $d['recommendations']['items'] ?? [], 'favs' => $favs]) ?>
</div>
