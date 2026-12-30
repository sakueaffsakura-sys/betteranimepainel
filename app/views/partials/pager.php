<?php
/** $page, $last, $base (path), $query (array) */
if ($last <= 1) {
    return;
}
$link = static fn(int $p) => url($base, array_merge($query ?? [], ['pagina' => $p > 1 ? $p : null]));
$from = max(1, $page - 2);
$to = min($last, $page + 2);
?>
<nav class="pager" aria-label="Páginas">
  <?php if ($page > 1): ?><a href="<?= e($link($page - 1)) ?>" aria-label="Anterior"><?= icon('chev-left') ?></a><?php else: ?><span class="off"><?= icon('chev-left') ?></span><?php endif; ?>
  <?php if ($from > 1): ?><a href="<?= e($link(1)) ?>">1</a><?php if ($from > 2): ?><span class="off">…</span><?php endif; endif; ?>
  <?php for ($p = $from; $p <= $to; $p++): ?>
    <?php if ($p === $page): ?><span class="on" aria-current="page"><?= $p ?></span><?php else: ?><a href="<?= e($link($p)) ?>"><?= $p ?></a><?php endif; ?>
  <?php endfor; ?>
  <?php if ($to < $last): ?><?php if ($to < $last - 1): ?><span class="off">…</span><?php endif; ?><a href="<?= e($link($last)) ?>"><?= $last ?></a><?php endif; ?>
  <?php if ($page < $last): ?><a href="<?= e($link($page + 1)) ?>" aria-label="Próxima"><?= icon('chev-right') ?></a><?php else: ?><span class="off"><?= icon('chev-right') ?></span><?php endif; ?>
</nav>
