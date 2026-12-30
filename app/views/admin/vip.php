<?php $hid = static fn(string $a) => csrf_field() . '<input type="hidden" name="act" value="' . e($a) . '">'; $plans = array_values($plans); $plans[] = ['id' => '', 'name' => '', 'days' => 30, 'price' => '', 'highlight' => false, 'perks' => []]; ?>
<div class="cards"><?php foreach (array_slice($month, 0, 4) as $m): ?><div class="stat"><p><?= e($m['m']) ?></p><b><?= e(money((float) $m['total'])) ?></b><p><?= (int) $m['n'] ?> venda(s)</p></div><?php endforeach; ?></div>

<form class="box" method="post" action="<?= e(url('/admin/vip')) ?>"><?= $hid('mercadopago') ?><h2>Mercado Pago <small><?= $mpOn ? '<span class="pill green">conectado</span>' : '<span class="pill red">sem chave</span>' ?></small></h2>
  <div class="form-grid">
    <label class="field"><span>Access Token (de produção)</span><input type="password" name="mp_access_token" autocomplete="off" placeholder="<?= $mpOn ? '•••••••• (deixe vazio para manter)' : 'APP_USR-...' ?>"></label>
    <label class="field"><span>Chave secreta do webhook (opcional)</span><input type="password" name="mp_webhook_secret" autocomplete="off" placeholder="<?= $webhookOn ? '•••••••• (deixe vazio para manter)' : 'assinatura secreta' ?>"></label>
    <label class="check"><input type="checkbox" name="mp_sandbox" value="1" <?= setting('mp_sandbox') ? 'checked' : '' ?>> Modo de teste (sandbox)</label>
    <?php if ($mpOn): ?><label class="check small"><input type="checkbox" name="apagar_token" value="1"> Apagar o Access Token</label><?php endif; ?>
  </div>
  <p class="small muted" style="margin-top:10px">No Mercado Pago, em Suas integrações → Webhooks, cadastre: <code><?= e(abs_url('/api/mp/webhook')) ?></code> (evento "Pagamentos"). As chaves ficam criptografadas no banco e nunca aparecem no site.</p>
  <p style="margin-top:12px"><button class="btn btn-primary">Salvar</button></p>
</form>

<form class="box" method="post" action="<?= e(url('/admin/vip')) ?>"><?= $hid('planos') ?><h2>Planos</h2>
  <div class="stack">
  <?php foreach ($plans as $i => $p): ?>
    <div class="form-grid panel panel-pad">
      <label class="field"><span>Nome <?= $p['name'] === '' ? '(novo plano)' : '' ?></span><input name="plans[<?= $i ?>][name]" value="<?= e($p['name']) ?>" maxlength="40"></label>
      <label class="field"><span>Código</span><input name="plans[<?= $i ?>][id]" value="<?= e($p['id']) ?>" maxlength="30" placeholder="mensal"></label>
      <label class="field"><span>Dias</span><input type="number" name="plans[<?= $i ?>][days]" value="<?= (int) $p['days'] ?>" min="1"></label>
      <label class="field"><span>Preço (R$)</span><input name="plans[<?= $i ?>][price]" value="<?= e($p['price'] === '' ? '' : number_format((float) $p['price'], 2, ',', '')) ?>"></label>
      <label class="field full"><span>Vantagens (uma por linha)</span><textarea name="plans[<?= $i ?>][perks]" rows="3"><?= e(implode("\n", $p['perks'] ?? [])) ?></textarea></label>
      <label class="check"><input type="checkbox" name="plans[<?= $i ?>][highlight]" value="1" <?= !empty($p['highlight']) ? 'checked' : '' ?>> Destacar ("Mais escolhido")</label>
    </div>
  <?php endforeach; ?>
  </div>
  <p class="small muted" style="margin-top:8px">Para apagar um plano, deixe o nome vazio.</p>
  <p style="margin-top:12px"><button class="btn btn-primary">Salvar planos</button></p>
</form>

<form class="box" method="post" action="<?= e(url('/admin/vip')) ?>"><?= $hid('textos') ?><h2>Página VIP</h2>
  <div class="form-grid">
    <label class="check"><input type="checkbox" name="vip_enabled" value="1" <?= setting('vip_enabled') ? 'checked' : '' ?>> Página VIP ligada</label>
    <label class="field"><span>Dias de teste grátis (0 = sem teste)</span><input type="number" name="vip_trial_days" value="<?= (int) setting('vip_trial_days') ?>" min="0" max="60"></label>
    <label class="field"><span>Cor</span><input type="color" name="vip_accent" value="<?= e((string) setting('vip_accent')) ?>"></label>
    <label class="field"><span>Imagem de fundo (link)</span><input name="vip_bg_url" value="<?= e((string) setting('vip_bg_url')) ?>"></label>
    <label class="field full"><span>Título</span><input name="vip_title" value="<?= e((string) setting('vip_title')) ?>"></label>
    <label class="field full"><span>Subtítulo</span><textarea name="vip_subtitle"><?= e((string) setting('vip_subtitle')) ?></textarea></label>
    <label class="field full"><span>Termos (aparece embaixo)</span><textarea name="vip_terms"><?= e((string) setting('vip_terms')) ?></textarea></label>
    <label class="field full"><span>Aviso quando a conta vira VIP</span><input name="vip_message" value="<?= e((string) setting('vip_message')) ?>"></label>
  </div>
  <p style="margin-top:12px"><button class="btn btn-primary">Salvar</button></p>
</form>

<div class="box"><h2>Códigos VIP</h2>
  <form class="form-grid" method="post" action="<?= e(url('/admin/vip')) ?>"><?= $hid('codigo') ?>
    <label class="field"><span>Código (vazio = aleatório)</span><input name="code" maxlength="40" style="text-transform:uppercase"></label>
    <label class="field"><span>Dias</span><input type="number" name="days" value="30" min="1" required></label>
    <label class="field"><span>Quantas pessoas podem usar</span><input type="number" name="max_uses" value="1" min="1"></label>
    <label class="field"><span>Vale até (opcional)</span><input type="date" name="expires"></label>
    <label class="field"><span>Nota</span><input name="note" maxlength="200"></label>
    <div><button class="btn btn-primary">Criar código</button></div>
  </form>
  <?php if ($codes): ?><div class="table-wrap"><table class="t" style="margin-top:12px"><tr><th>Código</th><th>Dias</th><th>Usos</th><th>Vale até</th><th>Nota</th><th></th></tr>
    <?php foreach ($codes as $c): ?><tr><td><code><?= e($c['code']) ?></code> <?= $c['active'] ? '' : '<span class="pill">desligado</span>' ?></td><td><?= (int) $c['days'] ?></td><td><?= (int) $c['uses'] ?>/<?= (int) $c['max_uses'] ?></td><td class="small"><?= e($c['expires_at'] ? local_time($c['expires_at'], 'd/m/Y') : '—') ?></td><td class="small muted"><?= e($c['note']) ?></td>
      <td class="actions-cell"><form method="post" action="<?= e(url('/admin/vip')) ?>"><?= $hid('codigo_ativo') ?><input type="hidden" name="id" value="<?= (int) $c['id'] ?>"><button class="btn btn-ghost btn-xs"><?= $c['active'] ? 'Desligar' : 'Ligar' ?></button></form></td></tr><?php endforeach; ?></table></div><?php endif; ?>
</div>

<div class="box table-wrap"><h2>Pagamentos do Mercado Pago</h2>
  <form class="searchbar" method="post" action="<?= e(url('/admin/vip')) ?>"><?= $hid('conferir') ?><input class="input" name="mp_id" placeholder="Número do pagamento" required><button class="btn btn-ghost">Conferir e ativar</button></form>
  <table class="t"><tr><th>Pagamento</th><th>Conta</th><th>Plano</th><th>Valor</th><th>Situação</th><th>Quando</th></tr>
    <?php foreach ($payments as $p): ?><tr><td><code><?= e($p['mp_id']) ?></code></td><td class="small"><a href="<?= e(url('/admin/usuarios/' . $p['user_id'])) ?>"><?= e($p['name'] ?? '#' . $p['user_id']) ?></a><br><span class="muted"><?= e($p['email'] ?? '') ?></span></td><td><?= e($p['plan_id']) ?></td><td><?= e(money($p['amount'])) ?></td><td><span class="pill <?= $p['status'] === 'approved' ? 'green' : ($p['status'] === 'rejected' ? 'red' : '') ?>"><?= e($p['status']) ?></span><?= $p['applied'] ? ' ✓' : '' ?></td><td class="small muted"><?= e(local_time($p['created_at'])) ?></td></tr><?php endforeach; ?>
    <?php if (!$payments): ?><tr><td colspan="6" class="muted">Nenhum pagamento ainda.</td></tr><?php endif; ?></table>
</div>
<div class="box table-wrap"><h2>VIP dado (todos)</h2>
  <table class="t"><tr><th>Conta</th><th>Origem</th><th>Plano</th><th>Dias</th><th>Valor</th><th>Quando</th></tr>
  <?php foreach ($events as $ev): ?><tr><td class="small"><a href="<?= e(url('/admin/usuarios/' . $ev['user_id'])) ?>"><?= e($ev['name'] ?? '#' . $ev['user_id']) ?></a></td><td><?= e($ev['source']) ?></td><td><?= e($ev['plan']) ?></td><td><?= (int) $ev['days'] ?></td><td><?= $ev['amount'] > 0 ? e(money($ev['amount'])) : '—' ?></td><td class="small muted"><?= e(local_time($ev['created_at'])) ?></td></tr><?php endforeach; ?></table>
</div>
