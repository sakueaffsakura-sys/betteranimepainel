<?php
/** Lista de comentários (também devolvida pela API depois de comentar). */
$me = \BA\Auth::user();
$canMod = $me && \BA\Auth::can('comentarios');
$render = static function (array $c, bool $reply = false) use (&$render, $me, $canMod): string {
    ob_start(); ?>
    <div class="comment" id="c<?= (int) $c['id'] ?>">
      <a href="<?= e(url('/u/' . $c['user_id'])) ?>"><?= avatar_html($c['avatar_url'], $c['name'], $reply ? 'avatar sm' : 'avatar') ?></a>
      <div class="grow">
        <p class="who"><a href="<?= e(url('/u/' . $c['user_id'])) ?>"><?= e($c['name']) ?></a> <?= verified_badge((bool) $c['verified']) ?><?php if ($c['staff']): ?><span class="staff-tag">Equipe</span><?php endif; ?> <small><?= e(time_ago($c['created_at'])) ?></small></p>
        <p class="body<?= $c['spoiler'] ? ' spoiler' : '' ?>"<?= $c['spoiler'] ? ' title="Spoiler: toque para ver" data-spoiler' : '' ?>><?= e($c['body']) ?></p>
        <div class="tools">
          <button type="button" data-like="<?= (int) $c['id'] ?>" class="<?= $c['liked'] ? 'on' : '' ?>"><?= icon($c['liked'] ? 'heart-fill' : 'heart') ?> <span><?= (int) $c['like_count'] ?: '' ?></span></button>
          <?php if ($me && !$reply): ?><button type="button" data-reply="<?= (int) $c['id'] ?>">Responder</button><?php endif; ?>
          <?php if ($me && ((int) $me['id'] === (int) $c['user_id'] || $canMod)): ?><button type="button" data-del-comment="<?= (int) $c['id'] ?>">Apagar</button><?php endif; ?>
        </div>
        <?php if (!empty($c['replies'])): ?><div class="replies"><?php foreach ($c['replies'] as $r) { echo $render($r, true); } ?></div><?php endif; ?>
      </div>
    </div>
    <?php return (string) ob_get_clean();
};
if (!$comments): ?>
  <p class="muted" style="padding:20px 0">Ninguém comentou ainda. Seja o primeiro!</p>
<?php else:
    foreach ($comments as $c) {
        echo $render($c);
    }
endif;
