<?php
/** Fileira com rolagem lateral. $title, $items, $wide (episódios), $more (link "ver tudo"). */
if (!$items) {
    return;
}
?>
<section class="section">
  <div class="section-head">
    <h2 class="section-title"><?= e($title) ?></h2>
    <?php if (!empty($more)): ?><a href="<?= e($more) ?>">Ver tudo</a><?php endif; ?>
  </div>
  <div class="row-wrap">
    <button type="button" class="row-arrow l" data-scroll="-1" aria-label="Voltar"><?= icon('chev-left') ?></button>
    <div class="row-scroll no-scrollbar"<?= !empty($wide) ? ' style="grid-auto-columns:minmax(250px,24%)"' : '' ?>>
      <?php foreach ($items as $i => $item): ?>
        <?= \BA\View::partial(!empty($wide) ? 'partials/release-card' : 'partials/card', ['item' => $item, 'favs' => $favs ?? [], 'eager' => $i < 6 && !empty($eager)]) ?>
      <?php endforeach; ?>
    </div>
    <button type="button" class="row-arrow r" data-scroll="1" aria-label="Avançar"><?= icon('chev-right') ?></button>
  </div>
</section>
