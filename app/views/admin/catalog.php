<?php
$hid = static fn(string $a) => csrf_field() . '<input type="hidden" name="act" value="' . e($a) . '">';
$e = $edit ?? null;
$genres = $e ? implode(', ', json_decode((string) ($e['genres'] ?? '[]'), true) ?: []) : '';
?>
<div class="box"><h2>Procurar obra no catálogo <small>para bloquear ou ver o id</small></h2>
  <form class="searchbar" method="get" action="<?= e(url('/admin/catalogo')) ?>"><input class="input" name="q" value="<?= e($q) ?>" placeholder="Nome do anime"><button class="btn btn-primary">Buscar</button></form>
  <?php if ($results): ?><div class="table-wrap"><table class="t"><tr><th>Obra</th><th>Id</th><th></th></tr>
    <?php foreach ($results as $r): $t = title_of($r['titles'] ?? null); ?>
      <tr><td class="row" style="flex-wrap:nowrap"><?php if (!empty($r['poster_src'])): ?><img src="<?= e(tmdb_img($r['poster_src'], 'w185')) ?>" alt="" style="width:34px;border-radius:4px"><?php endif; ?> <?= e($t) ?></td><td><code><?= e($r['id']) ?></code></td>
        <td class="actions-cell"><a class="btn btn-ghost btn-xs" href="<?= e(url('/admin/midias', ['anime' => $r['id']])) ?>">Players</a>
          <form class="inline" method="post" action="<?= e(url('/admin/catalogo')) ?>" data-confirm="Bloquear esta obra? Ela some do site e do app."><?= $hid('bloquear') ?><input type="hidden" name="anime_id" value="<?= e($r['id']) ?>"><input type="hidden" name="title" value="<?= e($t) ?>"><button class="btn btn-danger btn-xs">Bloquear</button></form></td></tr>
    <?php endforeach; ?></table></div><?php elseif ($q): ?><p class="muted">Nada encontrado.</p><?php endif; ?>
</div>

<div class="box"><h2>Obras bloqueadas <small><?= count($blocked) ?></small></h2>
  <form class="form-grid" method="post" action="<?= e(url('/admin/catalogo')) ?>" style="margin-bottom:12px"><?= $hid('bloquear') ?>
    <label class="field"><span>Id da obra</span><input name="anime_id" required></label>
    <label class="field"><span>Nome</span><input name="title" required></label>
    <label class="field"><span>Outros nomes (vírgula)</span><input name="titles"></label>
    <label class="field"><span>Motivo</span><input name="reason"></label>
    <div><button class="btn btn-danger">Bloquear</button></div>
  </form>
  <?php if ($blocked): ?><table class="t"><?php foreach ($blocked as $b): ?><tr><td><b><?= e($b['title']) ?></b> <code><?= e($b['anime_id']) ?></code><br><span class="small muted"><?= e($b['reason']) ?></span></td><td class="actions-cell"><form method="post" action="<?= e(url('/admin/catalogo')) ?>"><?= $hid('desbloquear') ?><input type="hidden" name="anime_id" value="<?= e($b['anime_id']) ?>"><button class="btn btn-ghost btn-xs">Liberar</button></form></td></tr><?php endforeach; ?></table><?php endif; ?>
</div>

<div class="box" id="obras"><h2>Obras próprias <small>não existem na API; os episódios são cadastrados no painel</small></h2>
  <?php if ($tmdbOn): ?>
    <form class="searchbar" method="get" action="<?= e(url('/admin/catalogo')) ?>#obras"><input class="input" name="tmdb" value="<?= e(query('tmdb')) ?>" placeholder="Importar do TMDB: nome do anime ou filme"><button class="btn btn-ghost">Buscar no TMDB</button></form>
    <?php if ($tmdb): ?><div class="tmdb-results"><?php foreach ($tmdb as $t): ?><a href="<?= e(url('/admin/catalogo', ['importar' => $t['kind'] . ':' . $t['tmdb_id']])) ?>#form-obra"><button type="button"><?php if ($t['poster']): ?><img src="<?= e($t['poster']) ?>" alt=""><?php endif; ?><b class="small"><?= e($t['title']) ?></b><br><span class="small muted"><?= e($t['year']) ?> · <?= $t['kind'] === 'movie' ? 'Filme' : 'Série' ?><?= $t['anime'] ? ' · Animação' : '' ?></span></button></a><?php endforeach; ?></div><?php endif; ?>
  <?php else: ?><p class="notice warn small" style="margin-bottom:12px">Coloque a chave do TMDB lá embaixo para importar nome, sinopse, capas e trailer automaticamente.</p><?php endif; ?>

  <form id="form-obra" method="post" action="<?= e(url('/admin/catalogo')) ?>" enctype="multipart/form-data" style="margin-top:16px"><?= $hid('salvar_obra') ?><input type="hidden" name="id" value="<?= e($e['id'] ?? '') ?>"><input type="hidden" name="tmdb_id" value="<?= e($e['tmdb_id'] ?? '') ?>">
    <p class="small muted" style="margin-bottom:10px"><?= !empty($e['id']) ? 'Editando <code>' . e($e['id']) . '</code>' : 'Nova obra' ?></p>
    <div class="form-grid">
      <label class="field"><span>Nome</span><input name="title" value="<?= e($e['title'] ?? '') ?>" required maxlength="255"></label>
      <label class="field"><span>Nome original</span><input name="title_alt" value="<?= e($e['title_alt'] ?? '') ?>"></label>
      <label class="field"><span>Tipo</span><select name="format"><option value="series">Série</option><option value="movie"<?= ($e['format'] ?? '') === 'movie' ? ' selected' : '' ?>>Filme</option></select></label>
      <label class="field"><span>Ano</span><input type="number" name="year" value="<?= e($e['year'] ?? '') ?>"></label>
      <label class="field"><span>Áudio</span><select name="audio"><?php foreach (['Legendado', 'Dublado', 'Dublado & Legendado'] as $a): ?><option<?= ($e['audio'] ?? '') === $a ? ' selected' : '' ?>><?= $a ?></option><?php endforeach; ?></select></label>
      <label class="field"><span>Situação</span><select name="status"><?php foreach (['Completo', 'Em lançamento'] as $a): ?><option<?= ($e['status'] ?? '') === $a ? ' selected' : '' ?>><?= $a ?></option><?php endforeach; ?></select></label>
      <label class="field"><span>Classificação</span><select name="age_rating"><?php foreach (['L', '10', '12', '14', '16', '18'] as $a): ?><option<?= ($e['age_rating'] ?? 'L') === $a ? ' selected' : '' ?>><?= $a ?></option><?php endforeach; ?></select></label>
      <label class="field"><span>Duração (min)</span><input type="number" name="runtime" value="<?= e($e['runtime'] ?? '') ?>"></label>
      <label class="field full"><span>Gêneros (vírgula)</span><input name="genres" value="<?= e($genres) ?>"></label>
      <label class="field full"><span>Sinopse</span><textarea name="synopsis" maxlength="5000"><?= e($e['synopsis'] ?? '') ?></textarea></label>
      <label class="field"><span>Capa (link)</span><input name="poster_url" value="<?= e($e['poster_url'] ?? '') ?>"></label>
      <label class="field"><span>ou enviar capa</span><input type="file" name="poster_file" accept="image/*"></label>
      <label class="field"><span>Fundo (link)</span><input name="backdrop_url" value="<?= e($e['backdrop_url'] ?? '') ?>"></label>
      <label class="field"><span>ou enviar fundo</span><input type="file" name="backdrop_file" accept="image/*"></label>
      <label class="field"><span>Trailer (YouTube)</span><input name="trailer_url" value="<?= e($e['trailer_url'] ?? '') ?>"></label>
      <label class="check"><input type="checkbox" name="visible" value="1" <?= ($e['visible'] ?? 1) ? 'checked' : '' ?>> Aparece no site e no app</label>
    </div>
    <?php if (!empty($e['seasons'])): ?><p class="small muted" style="margin-top:10px">No TMDB: <?= e(implode(' · ', array_map(static fn($s) => 'T' . $s['number'] . ': ' . $s['episodes'] . ' ep.', $e['seasons']))) ?></p><?php endif; ?>
    <p style="margin-top:14px"><button class="btn btn-primary">Salvar obra</button> <?php if (!empty($e['id'])): ?><a class="btn btn-ghost" href="<?= e(url('/admin/catalogo')) ?>#obras">Nova</a><?php endif; ?></p>
  </form>

  <?php if ($custom): ?><div class="table-wrap" style="margin-top:18px"><table class="t"><tr><th>Obra</th><th>Id</th><th>Episódios</th><th></th></tr>
    <?php foreach ($custom as $c): ?><tr><td class="row" style="flex-wrap:nowrap"><?php if ($c['poster_url']): ?><img src="<?= e(tmdb_img($c['poster_url'], 'w185')) ?>" alt="" style="width:34px;border-radius:4px"><?php endif; ?><span><b><?= e($c['title']) ?></b><?= $c['visible'] ? '' : ' <span class="pill">oculta</span>' ?><br><span class="small muted"><?= $c['format'] === 'movie' ? 'Filme' : 'Série' ?> · <?= e($c['audio']) ?></span></span></td><td><code><?= e($c['id']) ?></code></td><td><?= (int) $c['eps'] ?></td>
      <td class="actions-cell"><a class="btn btn-ghost btn-xs" href="<?= e(url('/anime/' . $c['id'])) ?>" target="_blank">Ver</a> <a class="btn btn-ghost btn-xs" href="<?= e(url('/admin/midias', ['anime' => $c['id']])) ?>">Episódios</a> <a class="btn btn-ghost btn-xs" href="<?= e(url('/admin/catalogo', ['editar' => $c['id']])) ?>#form-obra">Editar</a>
        <form class="inline" method="post" action="<?= e(url('/admin/catalogo')) ?>" data-confirm="Apagar a obra e todos os episódios dela?"><?= $hid('apagar_obra') ?><input type="hidden" name="id" value="<?= e($c['id']) ?>"><button class="btn btn-danger btn-xs"><?= icon('trash') ?></button></form></td></tr>
    <?php endforeach; ?></table></div><?php endif; ?>
</div>

<div class="box"><h2>Aberturas <small>botão "Pular abertura" quando a API não informa</small></h2>
  <form class="form-grid" method="post" action="<?= e(url('/admin/catalogo')) ?>"><?= $hid('abertura') ?>
    <label class="field"><span>Id da obra</span><input name="anime_id" required></label><label class="field"><span>Nome</span><input name="title"></label>
    <label class="field"><span>Começa (segundos)</span><input type="number" name="start" min="0" required></label><label class="field"><span>Termina (segundos)</span><input type="number" name="end" min="1" required></label>
    <div><button class="btn btn-primary">Salvar</button></div>
  </form>
  <?php if ($intros): ?><table class="t" style="margin-top:12px"><?php foreach ($intros as $i): ?><tr><td><?= e($i['title'] ?: $i['anime_id']) ?> <code><?= e($i['anime_id']) ?></code></td><td><?= gmdate('i:s', $i['start_sec']) ?> → <?= gmdate('i:s', $i['end_sec']) ?></td><td class="actions-cell"><form method="post" action="<?= e(url('/admin/catalogo')) ?>"><?= $hid('apagar_abertura') ?><input type="hidden" name="anime_id" value="<?= e($i['anime_id']) ?>"><button class="btn btn-ghost btn-xs"><?= icon('trash') ?></button></form></td></tr><?php endforeach; ?></table><?php endif; ?>
</div>

<form class="box" method="post" action="<?= e(url('/admin/catalogo')) ?>"><?= $hid('tmdb_key') ?><h2>Chave do TMDB <small><?= $tmdbOn ? '<span class="pill green">configurada</span>' : '<span class="pill">sem chave</span>' ?></small></h2>
  <div class="row"><input class="input grow" type="password" name="tmdb_key" placeholder="<?= $tmdbOn ? 'Deixe vazio e salve para apagar' : 'Chave da API (v3) ou token de leitura (v4)' ?>" autocomplete="off"><button class="btn btn-primary">Salvar chave</button></div>
  <p class="small muted" style="margin-top:8px">Pegue em themoviedb.org → Configurações → API. Fica guardada criptografada. Também completa capas que faltam em "Últimos Lançamentos".</p>
</form>
