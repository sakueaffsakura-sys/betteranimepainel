<?php
$hid = static fn(string $a) => csrf_field() . '<input type="hidden" name="act" value="' . e($a) . '">';
$title = $info ? title_of($info['hero']['titles'] ?? null) : ($rows[0]['anime_title'] ?? '');
$e = $edit;
$kinds = ['video' => 'Vídeo direto (MP4 ou M3U8)', 'embed' => 'Embed (iframe de outro site)', 'pcloud' => 'pCloud (link público)'];
?>
<?php if ($anime === ''): ?>
<div class="box"><h2>Escolha a obra</h2>
  <form class="searchbar" method="get" action="<?= e(url('/admin/midias')) ?>"><input class="input" name="q" value="<?= e($q) ?>" placeholder="Nome do anime"><button class="btn btn-primary">Buscar</button></form>
  <form class="searchbar" method="get" action="<?= e(url('/admin/midias')) ?>"><input class="input" name="anime" placeholder="ou cole o id da obra"><button class="btn btn-ghost">Abrir</button></form>
  <?php if ($results): ?><div class="tmdb-results"><?php foreach ($results as $r): ?><a href="<?= e(url('/admin/midias', ['anime' => $r['id']])) ?>"><button type="button"><?php if (!empty($r['poster_src'])): ?><img src="<?= e(tmdb_img($r['poster_src'], 'w185')) ?>" alt=""><?php endif; ?><b class="small"><?= e(title_of($r['titles'] ?? null)) ?></b><br><code><?= e($r['id']) ?></code></button></a><?php endforeach; ?></div><?php endif; ?>
</div>
<div class="box table-wrap"><h2>Últimos players cadastrados</h2>
<?php else: ?>
<p style="margin-bottom:12px"><a class="muted" href="<?= e(url('/admin/midias')) ?>">← Outra obra</a> · <a class="muted" href="<?= e(url('/anime/' . rawurlencode($anime))) ?>" target="_blank">Ver no site</a></p>
<div class="box"><h2><?= e($title ?: $anime) ?> <small><code><?= e($anime) ?></code> · <?= $info ? count($info['episodes']) . ' episódios no catálogo' : 'não achei no catálogo' ?></small></h2>
  <form method="post" action="<?= e(url('/admin/midias')) ?>"><?= $hid('salvar') ?><input type="hidden" name="id" value="<?= e($e['id'] ?? '') ?>"><input type="hidden" name="anime_id" value="<?= e($anime) ?>"><input type="hidden" name="anime_title" value="<?= e($title) ?>">
    <div class="form-grid">
      <label class="field"><span>Temporada</span><input type="number" name="season" min="0" value="<?= e($e['season'] ?? 1) ?>" required></label>
      <label class="field"><span>Episódio</span><input type="number" name="number" min="0" value="<?= e($e['number'] ?? '') ?>" required></label>
      <label class="field"><span>Idioma</span><select name="audio"><option value="legendado">Legendado</option><option value="dublado"<?= ($e['audio'] ?? '') === 'dublado' ? ' selected' : '' ?>>Dublado</option></select></label>
      <label class="field"><span>Tipo</span><select name="kind"><?php foreach ($kinds as $k => $t): ?><option value="<?= $k ?>"<?= ($e['kind'] ?? '') === $k ? ' selected' : '' ?>><?= e($t) ?></option><?php endforeach; ?></select></label>
      <label class="field full"><span>Link (https://)</span><input name="url" value="<?= e($e['url'] ?? '') ?>" required></label>
      <label class="field"><span>Nome do episódio (opcional)</span><input name="title" value="<?= e($e['title'] ?? '') ?>" maxlength="200"></label>
      <label class="field"><span>Nota interna</span><input name="note" value="<?= e($e['note'] ?? '') ?>" maxlength="300"></label>
    </div>
    <p style="margin-top:12px"><button class="btn btn-primary"><?= $e ? 'Salvar player' : 'Adicionar player' ?></button> <?php if ($e): ?><a class="btn btn-ghost" href="<?= e(url('/admin/midias', ['anime' => $anime])) ?>">Cancelar</a><?php endif; ?></p>
    <p class="small muted" style="margin-top:6px">Se o episódio já tem player no mesmo idioma, ele é trocado. O player do painel vence o da API. pCloud: se falhar, o site volta para o player da API.</p>
  </form>
</div>
<details class="box"><summary style="cursor:pointer;font-weight:600">Adicionar vários de uma vez</summary>
  <form method="post" action="<?= e(url('/admin/midias')) ?>" style="margin-top:12px"><?= $hid('lote') ?><input type="hidden" name="anime_id" value="<?= e($anime) ?>"><input type="hidden" name="anime_title" value="<?= e($title) ?>">
    <div class="form-grid">
      <label class="field"><span>Temporada</span><input type="number" name="season" value="1" min="0"></label>
      <label class="field"><span>Idioma</span><select name="audio"><option value="legendado">Legendado</option><option value="dublado">Dublado</option></select></label>
      <label class="field"><span>Tipo</span><select name="kind"><?php foreach ($kinds as $k => $t): ?><option value="<?= $k ?>"><?= e($t) ?></option><?php endforeach; ?></select></label>
      <label class="field full"><span>Uma linha por episódio: <code>número | link</code> (ou <code>2x5 | link</code>)</span><textarea name="lines" rows="8" placeholder="1 | https://...&#10;2 | https://..."></textarea></label>
    </div>
    <p style="margin-top:12px"><button class="btn btn-primary">Salvar todos</button></p>
  </form>
</details>
<div class="box table-wrap"><h2>Players desta obra <small><?= count($rows) ?></small></h2>
<?php endif; ?>
  <table class="t"><tr><?php if ($anime === ''): ?><th>Obra</th><?php endif; ?><th>Ep.</th><th>Idioma</th><th>Tipo</th><th>Link</th><th>Quando</th><th></th></tr>
    <?php foreach ($rows as $m): ?>
      <tr><?php if ($anime === ''): ?><td><a href="<?= e(url('/admin/midias', ['anime' => $m['anime_id']])) ?>"><b><?= e($m['anime_title'] ?: $m['anime_id']) ?></b></a></td><?php endif; ?>
        <td>T<?= (int) $m['season'] ?> E<?= (int) $m['number'] ?></td><td><?= e(ucfirst($m['audio'])) ?></td><td><span class="pill <?= $m['kind'] === 'pcloud' ? 'blue' : '' ?>"><?= e($m['kind']) ?></span></td>
        <td class="small" style="max-width:320px"><code><?= e(str_limit($m['url'], 70)) ?></code><?= $m['episode_id'] ? '' : ($anime && !str_starts_with($anime, 'ba_') ? ' <span class="pill gold" title="Sem id da API: não entra em Lançamentos">sem id</span>' : '') ?></td>
        <td class="small muted"><?= e(time_ago($m['created_at'])) ?></td>
        <td class="actions-cell"><a class="btn btn-ghost btn-xs" href="<?= e(url('/admin/midias', ['anime' => $m['anime_id'], 'editar' => $m['id']])) ?>"><?= icon('edit') ?></a>
          <form class="inline" method="post" action="<?= e(url('/admin/midias')) ?>" data-confirm="Apagar este player?"><?= $hid('apagar') ?><input type="hidden" name="id" value="<?= (int) $m['id'] ?>"><button class="btn btn-ghost btn-xs"><?= icon('trash') ?></button></form></td></tr>
    <?php endforeach; ?>
    <?php if (!$rows): ?><tr><td colspan="7" class="muted">Nenhum player cadastrado.</td></tr><?php endif; ?>
  </table>
</div>
