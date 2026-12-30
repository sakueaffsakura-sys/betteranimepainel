<?php
$accent = preg_match('/^#[0-9a-fA-F]{3,8}$/', (string) setting('vip_accent')) ? setting('vip_accent') : '#3D7BFF';
$bg = safe_link((string) setting('vip_bg_url'));
$active = $me && is_vip($me);
?>
<div class="wrap" style="--vip: <?= e($accent) ?>">
  <section class="vip-hero"<?= $bg ? ' style="background:linear-gradient(rgba(10,10,20,.7),rgba(10,10,20,.85)),url(' . e($bg) . ') center/cover"' : '' ?>>
    <span class="vip-badge" style="font-size:13px;padding:4px 12px"><?= icon('crown') ?> Better Anime VIP</span>
    <h1 style="margin-top:14px"><?= e((string) setting('vip_title')) ?></h1>
    <p><?= e((string) setting('vip_subtitle')) ?></p>
    <?php if ($active): ?><p class="notice" style="display:inline-block;margin-top:22px">Seu VIP está ativo até <b><?= e(local_time($me['vip_until'], 'd/m/Y')) ?></b>. Comprar outro plano soma os dias.</p><?php endif; ?>
  </section>

  <?php if (!$plans): ?>
    <div class="empty"><p>Os planos VIP ainda não foram configurados.</p></div>
  <?php else: ?>
  <div class="plans">
    <?php foreach ($plans as $p): $perMonth = $p['days'] >= 60 ? $p['price'] / ($p['days'] / 30) : null; ?>
      <div class="plan<?= $p['highlight'] ? ' hl' : '' ?>">
        <?php if ($p['highlight']): ?><span class="best">Mais escolhido</span><?php endif; ?>
        <h2 style="font-size:20px"><?= e($p['name']) ?></h2>
        <p class="price"><?= e(money($p['price'])) ?> <small>/ <?= $p['days'] ?> dias</small></p>
        <?php if ($perMonth): ?><p class="muted small">Sai por <?= e(money($perMonth)) ?> por mês</p><?php endif; ?>
        <ul><?php foreach ($p['perks'] as $perk): ?><li><?= e($perk) ?></li><?php endforeach; ?></ul>
        <?php if (!$me): ?>
          <a class="btn btn-primary btn-block" href="<?= e(url('/login', ['next' => '/vip'])) ?>">Entrar para assinar</a>
        <?php elseif (!$mp): ?>
          <button class="btn btn-block" disabled>Pagamento indisponível</button>
        <?php else: ?>
          <form method="post" action="<?= e(url('/vip/comprar')) ?>"><?= csrf_field() ?><input type="hidden" name="plan" value="<?= e($p['id']) ?>"><button class="btn btn-primary btn-block" style="background:var(--vip)">Assinar com Mercado Pago</button></form>
        <?php endif; ?>
      </div>
    <?php endforeach; ?>
  </div>
  <?php endif; ?>

  <div class="row" style="align-items:stretch;gap:20px">
    <?php if ($canTrial): ?>
      <div class="panel panel-pad grow">
        <h2 style="font-size:18px">Teste grátis</h2>
        <p class="muted small" style="margin:6px 0 14px">Experimente o VIP por <?= (int) setting('vip_trial_days') ?> dias, sem pagar nada. Uma vez por conta.</p>
        <form method="post" action="<?= e(url('/vip/teste')) ?>"><?= csrf_field() ?><button class="btn btn-gold">Começar teste grátis</button></form>
      </div>
    <?php endif; ?>
    <?php if ($me): ?>
      <div class="panel panel-pad grow">
        <h2 style="font-size:18px">Tem um código VIP?</h2>
        <form method="post" action="<?= e(url('/vip/codigo')) ?>" class="row" style="margin-top:12px"><?= csrf_field() ?><input class="input grow" name="code" maxlength="40" placeholder="Digite o código" required style="text-transform:uppercase"><button class="btn btn-primary">Usar</button></form>
      </div>
    <?php endif; ?>
  </div>
  <p class="small muted" style="margin-top:22px"><?= e((string) setting('vip_terms')) ?> Ao assinar, você concorda com os <a href="<?= e(url('/termos')) ?>"><u>Termos de uso</u></a> e a <a href="<?= e(url('/privacidade')) ?>"><u>Política de privacidade</u></a>.</p>
</div>
