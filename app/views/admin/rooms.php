<div class="box table-wrap" style="padding:0"><table class="t">
  <tr><th>Sala</th><th>Dono</th><th>Assistindo</th><th>Mensagens</th><th>Dono visto</th><th></th></tr>
  <?php foreach ($rows as $r): ?>
    <tr><td><a href="<?= e(url('/sala/' . $r['id'])) ?>" target="_blank"><b><?= e($r['title']) ?></b></a><br><span class="small muted"><?= e($r['anime_title']) ?> · <?= e($r['episode_label']) ?> · <?= $r['is_public'] ? 'pública' : 'privada' ?></span></td>
      <td class="small"><a href="<?= e(url('/admin/usuarios/' . $r['owner_id'])) ?>"><?= e($r['owner_name']) ?></a></td><td><?= (int) $r['viewers'] ?></td><td><?= (int) $r['msgs'] ?></td><td class="small muted"><?= e(time_ago($r['owner_seen_at'])) ?></td>
      <td class="actions-cell"><form method="post" action="<?= e(url('/admin/salas')) ?>" data-confirm="Fechar esta sala?"><?= csrf_field() ?><input type="hidden" name="id" value="<?= e($r['id']) ?>"><button class="btn btn-danger btn-xs">Fechar</button></form></td></tr>
  <?php endforeach; ?>
  <?php if (!$rows): ?><tr><td colspan="6" class="muted">Nenhuma sala aberta.</td></tr><?php endif; ?>
</table></div>
<p class="small muted">As salas fecham sozinhas 12 horas depois de o dono sair (pelo cron).</p>
