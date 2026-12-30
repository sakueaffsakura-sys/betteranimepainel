<form class="box" method="post" action="<?= e(url('/admin/avisos')) ?>"><?= csrf_field() ?><h2>Mandar aviso</h2>
  <div class="form-grid">
    <label class="field"><span>Título</span><input name="about" maxlength="120" required></label>
    <label class="field"><span>Para (vazio = todo mundo)</span><input name="to" placeholder="e-mail ou id da conta"></label>
    <label class="field full"><span>Mensagem</span><textarea name="message" maxlength="4000" required></textarea></label>
    <label class="field"><span>Link ao tocar (opcional)</span><input name="link" placeholder="https://... ou /anime/..."></label>
    <label class="field"><span>Publicar em (opcional, agenda)</span><input type="datetime-local" name="publish_at"></label>
  </div>
  <p style="margin-top:14px"><button class="btn btn-primary">Enviar aviso</button></p>
  <p class="small muted" style="margin-top:8px">O aviso aparece no sino do site e na central de avisos do app.</p>
</form>
<div class="box table-wrap" style="padding:0"><table class="t">
  <tr><th>Quando</th><th>Para</th><th>Título</th><th>Mensagem</th><th></th></tr>
  <?php foreach ($rows as $n): $future = strtotime($n['publish_at'] . ' UTC') > time(); ?>
    <tr><td class="small"><?= e(local_time($n['publish_at'])) ?><?= $future ? ' <span class="pill gold">agendado</span>' : '' ?></td><td class="small"><?= $n['user_id'] ? e($n['email'] ?? '#' . $n['user_id']) : '<span class="pill blue">todos</span>' ?></td><td><b><?= e($n['about']) ?></b></td><td class="small muted"><?= e(str_limit($n['message'], 90)) ?></td>
      <td class="actions-cell"><form method="post" action="<?= e(url('/admin/avisos')) ?>" data-confirm="Apagar este aviso?"><?= csrf_field() ?><input type="hidden" name="act" value="apagar"><input type="hidden" name="id" value="<?= (int) $n['id'] ?>"><button class="btn btn-ghost btn-xs"><?= icon('trash') ?></button></form></td></tr>
  <?php endforeach; ?>
</table></div>
