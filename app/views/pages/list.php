<?php
use BA\View;

$genres = $list['meta']['genres'] ?? [];
?>
<div class="wrap">
  <p class="crumbs"><a href="<?= e(url('/')) ?>">Início</a> › <?= e($title) ?></p>
  <h1 class="page-title"><?= e($title) ?></h1>
  <form class="filters" method="get" action="<?= e(url($path)) ?>" data-autosubmit>
    <select name="genero" aria-label="Gênero">
      <option value="">Todos os gêneros</option>
      <?php foreach ($genres as $g): ?><option value="<?= e($g) ?>"<?= fold($g) === fold($genre) ? ' selected' : '' ?>><?= e($g) ?></option><?php endforeach; ?>
      <?php if ($genre !== '' && !in_array(fold($genre), array_map('fold', $genres), true)): ?><option value="<?= e($genre) ?>" selected><?= e($genre) ?></option><?php endif; ?>
    </select>
    <select name="audio" aria-label="Áudio">
      <option value="">Dublado e legendado</option>
      <option value="dublado"<?= $audio === 'dublado' ? ' selected' : '' ?>>Dublado</option>
      <option value="legendado"<?= $audio === 'legendado' ? ' selected' : '' ?>>Legendado</option>
    </select>
    <noscript><button class="btn btn-sm">Filtrar</button></noscript>
  </form>
  <?php if (!empty($list['offline'])): ?><div class="notice warn" style="margin-bottom:16px">O catálogo não respondeu agora. Tente de novo em alguns segundos.</div><?php endif; ?>
  <?= View::partial('partials/grid', ['items' => $list['data'], 'favs' => $favs, 'empty' => 'Nenhum título com esses filtros.']) ?>
  <?= View::partial('partials/pager', ['page' => $page, 'last' => (int) $list['meta']['last_page'], 'base' => $path, 'query' => ['genero' => $genre ?: null, 'audio' => $audio ?: null]]) ?>
</div>
