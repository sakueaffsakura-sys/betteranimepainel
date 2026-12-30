<?php $mail = (string) setting('contact_email'); $discord = safe_link((string) setting('link_discord')); ?>
<div class="wrap" style="max-width:760px">
  <h1 class="page-title">Contato</h1>
  <p class="muted">Fale com a equipe do Better Anime.</p>
  <div class="stack" style="margin-top:22px">
    <?php if ($discord): ?><a class="panel panel-pad row" href="<?= e($discord) ?>" target="_blank" rel="noopener"><?= icon('discord') ?><span class="grow"><b>Discord</b><br><span class="muted small">O jeito mais rápido de falar com a gente</span></span></a><?php endif; ?>
    <?php if ($mail): ?><a class="panel panel-pad row" href="mailto:<?= e($mail) ?>"><?= icon('chat') ?><span class="grow"><b>E-mail</b><br><span class="muted small"><?= e($mail) ?></span></span></a><?php endif; ?>
    <?php if ($me): ?>
      <form class="panel panel-pad stack" method="post" action="<?= e(url('/sugestao')) ?>"><?= csrf_field() ?>
        <h2 style="font-size:18px">Mande uma sugestão ou peça um anime</h2>
        <label class="field"><span>Tipo</span><select name="kind"><option value="ideia">Ideia para o site/app</option><option value="pedido">Pedido de anime</option><option value="problema">Problema</option></select></label>
        <label class="field"><span>Mensagem</span><textarea name="body" maxlength="2000" required></textarea></label>
        <button class="btn btn-primary">Enviar</button>
      </form>
    <?php else: ?>
      <p class="notice"><a href="<?= e(url('/login', ['next' => '/contato'])) ?>"><b>Entre</b></a> para mandar sugestões e pedidos de anime.</p>
    <?php endif; ?>
  </div>
</div>
