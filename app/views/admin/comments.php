<form class="searchbar" method="get" action="<?= e(url('/admin/comentarios')) ?>"><input class="input" name="q" value="<?= e($q) ?>" placeholder="Texto, nome ou e-mail"><button class="btn btn-primary">Buscar</button></form>
<div class="box table-wrap" style="padding:0"><table class="t">
  <tr><th>Quem</th><th>Comentário</th><th>Episódio</th><th>Quando</th><th></th></tr>
  <?php foreach ($rows as $c): [$aid, $s, $n] = array_pad(explode(':', $c['episode_key']), 3, ''); ?>
    <tr><td><a class="row" style="gap:6px;flex-wrap:nowrap" href="<?= e(url('/admin/usuarios/' . $c['user_id'])) ?>"><?= avatar_html($c['avatar_url'], $c['name'], 'avatar sm') ?><span><b><?= e($c['name']) ?></b><br><span class="small muted"><?= e($c['email']) ?></span></span></a></td>
      <td style="max-width:420px"><?= $c['spoiler'] ? '<span class="pill gold">spoiler</span> ' : '' ?><?= $c['parent_id'] ? '<span class="pill">resposta</span> ' : '' ?><?= e(str_limit($c['body'], 220)) ?></td>
      <td class="small"><a href="<?= e(url('/anime/' . rawurlencode($aid))) ?>" target="_blank"><code><?= e($aid) ?></code></a> T<?= e($s) ?>E<?= e($n) ?></td>
      <td class="small muted"><?= e(time_ago($c['created_at'])) ?></td>
      <td class="actions-cell"><form method="post" action="<?= e(url('/admin/comentarios')) ?>" data-confirm="Apagar este comentário (e as respostas)?"><?= csrf_field() ?><input type="hidden" name="act" value="apagar"><input type="hidden" name="id" value="<?= (int) $c['id'] ?>"><button class="btn btn-danger btn-xs"><?= icon('trash') ?></button></form></td></tr>
  <?php endforeach; ?>
  <?php if (!$rows): ?><tr><td colspan="5" class="muted">Nenhum comentário.</td></tr><?php endif; ?>
</table></div>
<form class="box" method="post" action="<?= e(url('/admin/comentarios')) ?>"><?= csrf_field() ?><input type="hidden" name="act" value="palavras"><h2>Palavras proibidas <small>viram *** nos comentários, salas e nomes</small></h2>
  <textarea class="input" name="words" rows="6" placeholder="uma por linha ou separadas por vírgula"><?= e(implode("\n", $words)) ?></textarea>
  <p style="margin-top:10px"><button class="btn btn-primary">Salvar lista</button></p>
</form>
