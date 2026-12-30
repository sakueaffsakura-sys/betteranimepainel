<?php use BA\View; ?>
<div class="wrap">
  <p class="crumbs"><a href="<?= e(url('/')) ?>">Início</a> › Lançamentos</p>
  <h1 class="page-title">Lançamentos</h1>
  <section class="section">
    <div class="section-head"><h2 class="section-title">Calendário da semana</h2></div>
    <div class="panel" data-calendar><p class="muted" style="padding:18px">Carregando...</p></div>
  </section>
  <section class="section">
    <div class="section-head"><h2 class="section-title">Últimos episódios</h2></div>
    <?php if ($episodes): ?>
      <div class="grid" style="grid-template-columns:repeat(auto-fill,minmax(240px,1fr))">
        <?php foreach ($episodes as $item): ?><?= View::partial('partials/release-card', ['item' => $item]) ?><?php endforeach; ?>
      </div>
    <?php else: ?><div class="empty"><p>Nenhum episódio novo agora.</p></div><?php endif; ?>
  </section>
</div>
