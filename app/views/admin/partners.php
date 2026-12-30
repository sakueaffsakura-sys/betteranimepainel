<form class="box" method="post" action="<?= e(url('/admin/parceiros')) ?>"><?= csrf_field() ?><h2>Novo parceiro <small>quem cria conta pelo link do parceiro conta para ele; ele ganha a comissão do VIP</small></h2>
  <div class="form-grid">
    <label class="field"><span>Código</span><input name="code" required maxlength="30" style="text-transform:uppercase" placeholder="OTTAKU"></label>
    <label class="field"><span>Nome</span><input name="name" maxlength="80"></label>
    <label class="field"><span>E-mail da conta do parceiro (opcional)</span><input type="email" name="email"></label>
    <label class="field"><span>Comissão (%)</span><input name="pct" value="20"></label>
  </div>
  <p style="margin-top:12px"><button class="btn btn-primary">Criar</button></p>
</form>
<div class="box table-wrap" style="padding:0"><table class="t">
  <tr><th>Parceiro</th><th>Link</th><th>Contas</th><th>Vendas VIP</th><th>Comissão</th><th></th></tr>
  <?php foreach ($rows as $p): ?>
    <tr><td><b><?= e($p['name'] ?: $p['code']) ?></b> <code><?= e($p['code']) ?></code><?= $p['active'] ? '' : ' <span class="pill">desligado</span>' ?><br><span class="small muted"><?= e($p['email'] ?? '') ?> · <?= e(rtrim(rtrim(number_format((float) $p['commission_pct'], 2, ',', ''), '0'), ',')) ?>%</span></td>
      <td><button type="button" class="btn btn-ghost btn-xs" data-copy="<?= e(abs_url('/', ['ref' => $p['code']])) ?>"><?= icon('copy') ?> Copiar link</button></td>
      <td><?= (int) $p['signups'] ?></td><td><?= (int) $p['sales'] ?></td><td><?= e(money((float) $p['commission'])) ?></td>
      <td class="actions-cell"><form method="post" action="<?= e(url('/admin/parceiros')) ?>"><?= csrf_field() ?><input type="hidden" name="act" value="ativo"><input type="hidden" name="id" value="<?= (int) $p['id'] ?>"><button class="btn btn-ghost btn-xs"><?= $p['active'] ? 'Desligar' : 'Ligar' ?></button></form></td></tr>
  <?php endforeach; ?>
  <?php if (!$rows): ?><tr><td colspan="6" class="muted">Nenhum parceiro.</td></tr><?php endif; ?>
</table></div>
