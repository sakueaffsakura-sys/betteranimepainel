<?php $form = static fn(string $type, int $id, string $status, string $label, string $cls = 'btn-ghost') => '<form class="inline" method="post" action="' . e(url('/admin/denuncias')) . '">' . csrf_field() . '<input type="hidden" name="type" value="' . $type . '"><input type="hidden" name="id" value="' . $id . '"><input type="hidden" name="status" value="' . $status . '"><button class="btn ' . $cls . ' btn-xs">' . e($label) . '</button></form>'; ?>
<div class="tabs" style="border:0;padding:0;margin-bottom:16px"><a class="<?= $st === 'aberto' ? 'on' : '' ?>" href="<?= e(url('/admin/denuncias')) ?>">Abertos</a><a class="<?= $st === 'resolvido' ? 'on' : '' ?>" href="<?= e(url('/admin/denuncias', ['status' => 'resolvido'])) ?>">Resolvidos</a></div>
<div class="box table-wrap"><h2>Problemas no vídeo <small><?= count($eps) ?></small></h2>
  <table class="t"><tr><th>Episódio</th><th>Problema</th><th>Quem</th><th>Quando</th><th></th></tr>
  <?php foreach ($eps as $r): [$aid, $s, $n] = array_pad(explode(':', $r['episode_key']), 3, ''); ?>
    <tr><td><b><?= e($r['anime_title']) ?></b><br><span class="small muted"><?= e($r['episode_label']) ?></span></td><td><span class="pill red"><?= e(str_replace('_', ' ', $r['reason'])) ?></span><br><span class="small"><?= e($r['details']) ?></span></td><td class="small"><?= e($r['name'] ?? 'visitante') ?></td><td class="small muted"><?= e(time_ago($r['created_at'])) ?></td>
      <td class="actions-cell"><a class="btn btn-primary btn-xs" href="<?= e(url('/admin/midias', ['anime' => $aid])) ?>">Players</a> <?= $st === 'aberto' ? $form('episodio', (int) $r['id'], 'resolvido', 'Resolvido') : $form('episodio', (int) $r['id'], 'aberto', 'Reabrir') ?></td></tr>
  <?php endforeach; ?>
  <?php if (!$eps): ?><tr><td colspan="5" class="muted">Nada aqui.</td></tr><?php endif; ?></table>
</div>
<div class="box table-wrap"><h2>Denúncias de contas <small><?= count($users) ?></small></h2>
  <table class="t"><tr><th>Denunciado</th><th>Motivo</th><th>Por</th><th>Quando</th><th></th></tr>
  <?php foreach ($users as $r): ?>
    <tr><td><a class="row" style="gap:6px;flex-wrap:nowrap" href="<?= e(url('/admin/usuarios/' . $r['reported'])) ?>"><?= avatar_html($r['reported_avatar'], $r['reported_name'], 'avatar sm') ?><b><?= e($r['reported_name']) ?></b></a></td><td><span class="pill red"><?= e($r['reason']) ?></span><br><span class="small"><?= e($r['details']) ?></span></td><td class="small"><?= e($r['reporter_name']) ?></td><td class="small muted"><?= e(time_ago($r['created_at'])) ?></td>
      <td class="actions-cell"><?= $st === 'aberto' ? $form('usuario', (int) $r['id'], 'resolvido', 'Resolvido') : $form('usuario', (int) $r['id'], 'aberto', 'Reabrir') ?></td></tr>
  <?php endforeach; ?>
  <?php if (!$users): ?><tr><td colspan="5" class="muted">Nada aqui.</td></tr><?php endif; ?></table>
</div>
<div class="box table-wrap"><h2>Sugestões e pedidos</h2>
  <table class="t"><tr><th>Tipo</th><th>Mensagem</th><th>Quem</th><th>Situação</th><th></th></tr>
  <?php foreach ($suggestions as $s): ?>
    <tr><td><span class="pill blue"><?= e($s['kind']) ?></span></td><td style="max-width:480px"><?= nl2br(e($s['body'])) ?></td><td class="small"><?= e($s['name'] ?? '—') ?><br><span class="muted"><?= e(time_ago($s['created_at'])) ?></span></td><td><span class="pill"><?= e($s['status']) ?></span></td>
      <td class="actions-cell"><?= $form('sugestao', (int) $s['id'], 'lida', 'Lida') ?> <?= $form('sugestao', (int) $s['id'], 'feita', 'Feita', 'btn-primary') ?></td></tr>
  <?php endforeach; ?>
  <?php if (!$suggestions): ?><tr><td colspan="5" class="muted">Nenhuma sugestão.</td></tr><?php endif; ?></table>
</div>
