<?php
$live = strtotime($room['owner_seen_at'] . ' UTC') > time() - \BA\Rooms::LIVE_SECONDS;
$cover = $room['backdrop'] ?: $room['poster'];
?>
<article class="room-tile">
  <a href="<?= e(url('/sala/' . $room['id'])) ?>">
    <div class="room-cover">
      <?php if ($cover): ?><img class="bgimg" src="<?= e(tmdb_img($cover, 'w780')) ?>" alt="" loading="lazy"><?php endif; ?>
      <?php if ($room['poster']): ?><img class="poster" src="<?= e(tmdb_img($room['poster'], 'w342')) ?>" alt="" loading="lazy"><?php endif; ?>
      <?php if ($live): ?><span class="live"><?= icon('live') ?> Ao vivo</span><?php endif; ?>
      <?php if (!empty($room['viewers'])): ?><span class="viewers"><?= (int) $room['viewers'] ?> assistindo</span><?php endif; ?>
    </div>
  </a>
  <div class="room-info">
    <a href="<?= e(url('/u/' . $room['owner_id'])) ?>"><?= avatar_html($room['owner_avatar'], $room['owner_name'], 'avatar') ?></a>
    <div class="grow">
      <a href="<?= e(url('/sala/' . $room['id'])) ?>">
        <p class="t1 truncate"><?= e($room['anime_title']) ?></p>
        <p class="t2"><?= e($room['title']) ?><?= $room['episode_label'] ? ' · ' . e($room['episode_label']) : '' ?></p>
      </a>
      <p class="muted small"><?= e($room['owner_name']) ?> <?= verified_badge((bool) $room['owner_verified']) ?> · <?= e(time_ago($room['created_at'])) ?></p>
    </div>
  </div>
</article>
