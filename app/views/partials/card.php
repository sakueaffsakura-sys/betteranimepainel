<?php
/** Card em pé (capa 2:3). $item = obra da API ou do painel; $favs = ids na lista. */
$id = (string) ($item['id'] ?? '');
$t = title_of($item['titles'] ?? null);
$img = (string) ($item['poster_src'] ?? ($item['image'] ?? ''));
$isFav = isset($favs[$id]);
$meta = trim(implode(' · ', array_filter([year_of($item['published_at'] ?? null), audio_short($item['audio'] ?? null)])));
?>
<article class="card">
  <a href="<?= e(url('/anime/' . rawurlencode($id))) ?>" title="<?= e($t) ?>">
    <div class="card-img">
      <?php if ($img): ?><img src="<?= e(tmdb_img($img, 'w342')) ?>" alt="<?= e($t) ?>" loading="<?= !empty($eager) ? 'eager' : 'lazy' ?>" decoding="async"><?php else: ?><div class="noimg"><?= e($t) ?></div><?php endif; ?>
      <?php if (($item['format'] ?? '') === 'movie'): ?><span class="card-tag">Filme</span><?php endif; ?>
    </div>
    <h3 class="card-title"><?= e($t) ?></h3>
    <?php if ($meta): ?><p class="card-meta"><?= e($meta) ?></p><?php endif; ?>
  </a>
  <button type="button" class="card-fav<?= $isFav ? ' on' : '' ?>" data-fav="<?= e($id) ?>" data-title="<?= e($t) ?>" data-image="<?= e($img) ?>" aria-label="<?= $isFav ? 'Tirar da minha lista' : 'Pôr na minha lista' ?>" aria-pressed="<?= $isFav ? 'true' : 'false' ?>"><?= icon($isFav ? 'heart-fill' : 'heart') ?></button>
</article>
