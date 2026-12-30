<?php $act = static fn(string $a) => '<input type="hidden" name="act" value="' . e($a) . '">' . csrf_field(); $to = e(url('/admin/usuarios/' . $u['id'])); ?>
<p style="margin-bottom:14px"><a class="muted" href="<?= e(url('/admin/usuarios')) ?>">← Usuários</a> · <a class="muted" href="<?= e(url('/u/' . $u['id'])) ?>" target="_blank">Ver perfil público</a></p>
<div class="cards">
  <div class="stat"><p>VIP</p><b style="font-size:18px"><?= is_vip($u) ? 'até ' . e(local_time($u['vip_until'], 'd/m/Y')) : 'Não' ?></b></div>
  <div class="stat"><p>Visto</p><b style="font-size:18px"><?= e(time_ago($u['last_seen_at']) ?: 'nunca') ?></b></div>
  <div class="stat"><p>Criada</p><b style="font-size:18px"><?= e(local_time($u['created_at'], 'd/m/Y')) ?></b></div>
  <div class="stat"><p>Situação</p><b style="font-size:18px"><?= \BA\Auth::isBanned($u) ? 'Suspensa até ' . e(local_time($u['banned_until'], 'd/m/Y')) : 'Normal' ?></b></div>
</div>
<div class="form-grid">
  <form class="box" method="post" action="<?= $to ?>"><?= $act('dados') ?><h2>Dados</h2>
    <div class="stack">
      <label class="field"><span>Nome</span><input name="name" value="<?= e($u['name']) ?>" maxlength="60"></label>
      <label class="field"><span>E-mail</span><input type="email" name="email" value="<?= e($u['email']) ?>"></label>
      <label class="check"><input type="checkbox" name="verified" value="1" <?= $u['verified'] ? 'checked' : '' ?>> Selo de verificado <?= verified_badge(true) ?></label>
      <button class="btn btn-primary">Salvar</button>
    </div>
  </form>
  <form class="box" method="post" action="<?= $to ?>"><?= $act('vip') ?><h2>VIP</h2>
    <div class="stack">
      <label class="field"><span>Dar dias de VIP</span><input type="number" name="days" min="1" max="3650" value="30"></label>
      <div class="row"><button class="btn btn-gold" name="mode" value="dar">Dar VIP</button><?php if (is_vip($u)): ?><button class="btn btn-ghost" name="mode" value="tirar" onclick="return confirm('Tirar o VIP desta conta?')">Tirar VIP</button><?php endif; ?></div>
    </div>
  </form>
  <form class="box" method="post" action="<?= $to ?>"><?= $act('aviso') ?><h2>Mandar aviso</h2>
    <div class="stack">
      <label class="field"><span>Título</span><input name="about" maxlength="120" value="Aviso da equipe"></label>
      <label class="field"><span>Mensagem</span><textarea name="message" required maxlength="4000"></textarea></label>
      <button class="btn btn-primary">Enviar</button>
    </div>
  </form>
  <form class="box" method="post" action="<?= $to ?>"><?= $act('suspender') ?><h2>Suspender</h2>
    <div class="stack">
      <label class="field"><span>Dias (0 = tirar a suspensão)</span><input type="number" name="days" min="0" max="36500" value="<?= \BA\Auth::isBanned($u) ? 0 : 7 ?>"></label>
      <label class="field"><span>Motivo (a pessoa vê)</span><input name="reason" maxlength="300" value="<?= e($u['ban_reason']) ?>"></label>
      <button class="btn btn-danger">Aplicar</button>
    </div>
  </form>
  <form class="box" method="post" action="<?= $to ?>"><?= $act('senha') ?><h2>Senha nova</h2>
    <div class="stack">
      <label class="field"><span>Senha nova (8+ caracteres)</span><input name="password" minlength="8" autocomplete="new-password"></label>
      <p class="small muted">A pessoa também pode usar "Esqueci a senha" no login.</p>
      <button class="btn btn-ghost">Trocar senha</button>
    </div>
  </form>
  <?php if (!$u['is_admin']): ?>
  <form class="box" method="post" action="<?= $to ?>" data-confirm="Apagar esta conta para sempre?"><?= $act('apagar') ?><h2 style="color:#ff8a8a">Apagar conta</h2>
    <div class="stack"><label class="field"><span>Digite APAGAR</span><input name="confirm" pattern="APAGAR" required></label><button class="btn btn-danger">Apagar</button></div>
  </form>
  <?php endif; ?>
</div>
<div class="box"><h2>Perfis</h2><div class="row"><?php foreach ($profiles as $p): ?><span class="row" style="gap:6px"><?= avatar_html($p['avatar_url'], $p['name'], 'avatar sm') ?><?= e($p['name']) ?><?= $p['pin_hash'] ? ' 🔒' : '' ?></span><?php endforeach; ?></div></div>
<div class="box table-wrap"><h2>VIP e pagamentos</h2>
  <table class="t"><tr><th>Quando</th><th>Origem</th><th>Plano</th><th>Dias</th><th>Valor</th></tr>
  <?php foreach ($events as $ev): ?><tr><td class="small"><?= e(local_time($ev['created_at'])) ?></td><td><?= e($ev['source']) ?></td><td><?= e($ev['plan']) ?></td><td><?= (int) $ev['days'] ?></td><td><?= $ev['amount'] > 0 ? e(money($ev['amount'])) : '—' ?></td></tr><?php endforeach; ?>
  <?php foreach ($payments as $p): ?><tr><td class="small"><?= e(local_time($p['created_at'])) ?></td><td>Mercado Pago <code><?= e($p['mp_id']) ?></code></td><td><?= e($p['plan_id']) ?></td><td><?= e($p['status']) ?></td><td><?= e(money($p['amount'])) ?></td></tr><?php endforeach; ?>
  <?php if (!$events && !$payments): ?><tr><td colspan="5" class="muted">Nada ainda.</td></tr><?php endif; ?></table>
</div>
<div class="box"><h2>Últimos comentários</h2><?php foreach ($comments as $c): ?><p class="small" style="padding:6px 0;border-bottom:1px solid var(--line)"><?= e(str_limit($c['body'], 160)) ?> <span class="muted">· <?= e(time_ago($c['created_at'])) ?></span></p><?php endforeach; ?><?php if (!$comments): ?><p class="muted">Nenhum.</p><?php endif; ?></div>
