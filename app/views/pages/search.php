<?php use BA\View; ?>
<div class="wrap">
  <p class="crumbs"><a href="<?= e(url('/')) ?>">Início</a> › Busca</p>
  <h1 class="page-title"><?= $q !== '' ? 'Resultados para “' . e($q) . '”' : 'Pesquisar' ?></h1>
  <form class="filters" action="<?= e(url('/busca')) ?>" method="get" role="search">
    <input class="input" style="max-width:420px" type="search" name="q" value="<?= e($q) ?>" placeholder="Nome do anime ou filme" maxlength="80" autofocus>
    <button class="btn btn-primary"><?= icon('search') ?> Buscar</button>
  </form>
  <?php if ($q !== ''): ?>
    <p class="muted small" style="margin-bottom:14px"><?= (int) $res['meta']['total'] ?> resultado(s)</p>
    <?= View::partial('partials/grid', ['items' => $res['data'], 'favs' => $favs, 'empty' => 'Nada encontrado. Confira o nome ou tente outra palavra.']) ?>
    <?= View::partial('partials/pager', ['page' => $page, 'last' => (int) $res['meta']['last_page'], 'base' => '/busca', 'query' => ['q' => $q]]) ?>
  <?php endif; ?>
</div>
