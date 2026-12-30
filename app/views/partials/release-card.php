<?php
/** Card deitado de episódio novo ("Últimos Lançamentos"). */
$t = title_of($item['titles'] ?? null);
$img = (string) ($item['still_src'] ?? '') ?: (string) ($item['backdrop_src'] ?? '') ?: (string) ($item['poster_src'] ?? '');
$s = (int) ($item['season'] ?? 1);
$n = (int) ($item['number'] ?? 0);
$ep = $n ? ($s > 1 ? "T$s · " : '') . "Episódio $n" : '';
$fresh = !empty($item['created_at']) && strtotime((string) $item['created_at']) > time() - 86400;
?>
<article class="card wide-card">
  <a href="<?= e(url('/episodio/' . rawurlencode((string) $item['id']))) ?>" title="<?= e($t . ($ep ? " - $ep" : '')) ?>">
    <div class="card-img">
      <?php if ($img): ?><img src="<?= e(tmdb_img($img, 'w780')) ?>" alt="" loading="lazy" decoding="async"><?php else: ?><div class="noimg"><?= e($t) ?></div><?php endif; ?>
      <?php if ($fresh): ?><span class="card-tag new">Novo</span><?php endif; ?>
      <span class="play-ico"><?= icon('play') ?></span>
    </div>
    <h3 class="card-title"><?= e($t) ?></h3>
    <p class="card-meta"><?= e(trim($ep . ' · ' . audio_short($item['audio'] ?? null), ' ·')) ?></p>
  </a>
</article>
