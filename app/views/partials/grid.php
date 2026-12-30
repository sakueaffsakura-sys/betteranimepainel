<?php if (!$items): ?>
  <div class="empty"><?= icon('film') ?><p><?= e($empty ?? 'Nada por aqui.') ?></p></div>
<?php else: ?>
  <div class="grid">
    <?php foreach ($items as $i => $item): ?>
      <?= \BA\View::partial('partials/card', ['item' => $item, 'favs' => $favs ?? [], 'eager' => $i < 12]) ?>
    <?php endforeach; ?>
  </div>
<?php endif; ?>
