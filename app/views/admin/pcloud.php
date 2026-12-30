<?php $hid = static fn(string $a) => csrf_field() . '<input type="hidden" name="act" value="' . e($a) . '">'; ?>
<div class="notice" style="margin-bottom:16px">Cadastre o link público de uma pasta do pCloud: os vídeos viram episódios sozinhos (o cron confere a cada 5 minutos). Nomes como <code>1x05.mp4</code>, <code>Ep5/1x5.m3u8</code>, <code>temporada1/episódio5/ap.mp4</code> ou <code>Black Clover - 080 [1080p].mkv</code> são entendidos.</div>
<?php if (!setting('pcloud_proxy')): ?><div class="notice warn" style="margin-bottom:16px">O repasse de vídeos M3U8 está desligado em Aparência do site: só MP4 toca.</div><?php endif; ?>
<form class="box" method="post" action="<?= e(url('/admin/pcloud')) ?>"><?= $hid('adicionar') ?><h2>Nova pasta</h2>
  <div class="form-grid">
    <label class="field full"><span>Link público da pasta</span><input name="url" placeholder="https://u.pcloud.link/publink/show?code=..." required></label>
    <label class="field"><span>Id da obra</span><input name="anime_id" required placeholder="Veja em Catálogo"></label>
    <label class="field"><span>Nome da obra</span><input name="anime_title"></label>
    <label class="field"><span>Idioma</span><select name="audio"><option value="legendado">Legendado</option><option value="dublado">Dublado</option></select></label>
    <label class="field"><span>Temporada (se o nome não disser)</span><input type="number" name="season" value="1" min="1"></label>
    <label class="check"><input type="checkbox" name="auto" value="1" checked> Puxar episódios novos sozinho</label>
  </div>
  <p style="margin-top:12px"><button class="btn btn-primary">Salvar e puxar agora</button></p>
</form>
<div class="box table-wrap" style="padding:0"><table class="t">
  <tr><th>Obra</th><th>Idioma</th><th>Episódios</th><th>Última vez</th><th>Resultado</th><th></th></tr>
  <?php foreach ($rows as $f): ?>
    <tr><td><b><?= e($f['anime_title'] ?: $f['anime_id']) ?></b><br><code><?= e($f['anime_id']) ?></code> <?= $f['auto'] ? '<span class="pill green">automático</span>' : '<span class="pill">manual</span>' ?></td><td><?= e(ucfirst($f['audio'])) ?> · T<?= (int) $f['season'] ?></td><td><?= (int) $f['eps'] ?></td><td class="small"><?= e(time_ago($f['last_sync']) ?: 'nunca') ?></td><td class="small muted" style="max-width:300px"><?= e($f['last_result']) ?></td>
      <td class="actions-cell">
        <form class="inline" method="post" action="<?= e(url('/admin/pcloud')) ?>"><?= $hid('puxar') ?><input type="hidden" name="id" value="<?= (int) $f['id'] ?>"><button class="btn btn-primary btn-xs">Puxar agora</button></form>
        <form class="inline" method="post" action="<?= e(url('/admin/pcloud')) ?>"><?= $hid('auto') ?><input type="hidden" name="id" value="<?= (int) $f['id'] ?>"><button class="btn btn-ghost btn-xs"><?= $f['auto'] ? 'Desligar auto' : 'Ligar auto' ?></button></form>
        <form class="inline" method="post" action="<?= e(url('/admin/pcloud')) ?>" data-confirm="Apagar esta pasta? (os episódios ficam, a não ser que marque)"><?= $hid('apagar') ?><input type="hidden" name="id" value="<?= (int) $f['id'] ?>"><label class="small"><input type="checkbox" name="com_episodios" value="1"> + episódios</label> <button class="btn btn-ghost btn-xs"><?= icon('trash') ?></button></form>
      </td></tr>
  <?php endforeach; ?>
  <?php if (!$rows): ?><tr><td colspan="6" class="muted">Nenhuma pasta ainda.</td></tr><?php endif; ?>
</table></div>
