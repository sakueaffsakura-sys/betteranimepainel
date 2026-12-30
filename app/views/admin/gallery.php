<?php $hid = static fn(string $a) => csrf_field() . '<input type="hidden" name="act" value="' . e($a) . '">'; ?>
<div class="box"><h2>Fotos de perfil <small>as pessoas escolhem estas fotos nos perfis</small></h2>
  <form class="searchbar" method="post" action="<?= e(url('/admin/galeria')) ?>"><?= $hid('grupo') ?><input class="input" name="name" placeholder="Nome do grupo (ex.: Naruto)" required maxlength="60"><button class="btn btn-primary">Criar grupo</button></form>
  <?php foreach ($groups as $g): ?>
    <details class="panel panel-pad" style="margin-top:12px" <?= count($groups) <= 3 ? 'open' : '' ?>>
      <summary style="cursor:pointer"><b><?= e($g['name']) ?></b> <span class="muted small">(<?= count($g['images']) ?> fotos)</span></summary>
      <div class="row" style="margin:12px 0">
        <form class="row" method="post" action="<?= e(url('/admin/galeria')) ?>"><?= $hid('renomear_grupo') ?><input type="hidden" name="id" value="<?= (int) $g['id'] ?>"><input class="input" style="width:200px" name="name" value="<?= e($g['name']) ?>"><input class="input" style="width:80px" type="number" name="position" value="<?= (int) $g['position'] ?>" title="Ordem"><button class="btn btn-ghost btn-sm">Salvar</button></form>
        <form method="post" action="<?= e(url('/admin/galeria')) ?>" data-confirm="Apagar o grupo e as fotos dele?"><?= $hid('apagar_grupo') ?><input type="hidden" name="id" value="<?= (int) $g['id'] ?>"><button class="btn btn-ghost btn-sm"><?= icon('trash') ?> Apagar grupo</button></form>
      </div>
      <div class="thumbs"><?php foreach ($g['images'] as $i): ?><figure><img src="<?= e($i['url']) ?>" alt="" loading="lazy"><form method="post" action="<?= e(url('/admin/galeria')) ?>"><?= $hid('apagar_foto') ?><input type="hidden" name="id" value="<?= (int) $i['id'] ?>"><button class="icon-btn" style="width:26px;height:26px" aria-label="Apagar"><?= icon('x') ?></button></form></figure><?php endforeach; ?></div>
      <form method="post" action="<?= e(url('/admin/galeria')) ?>" enctype="multipart/form-data" class="stack" style="margin-top:12px"><?= $hid('fotos') ?><input type="hidden" name="group_id" value="<?= (int) $g['id'] ?>">
        <label class="field"><span>Enviar fotos do PC (pode escolher várias)</span><input type="file" name="files[]" multiple accept="image/*"></label>
        <label class="field"><span>ou cole links (um por linha)</span><textarea name="urls" rows="3"></textarea></label>
        <div><button class="btn btn-primary btn-sm">Adicionar fotos</button></div>
      </form>
    </details>
  <?php endforeach; ?>
</div>
<div class="box"><h2>Banners de perfil <small>aceita imagem, GIF ou vídeo MP4 curto</small></h2>
  <form method="post" action="<?= e(url('/admin/galeria')) ?>" enctype="multipart/form-data" class="form-grid"><?= $hid('banners') ?>
    <label class="field"><span>Nome (opcional)</span><input name="title" maxlength="80"></label>
    <label class="field"><span>Enviar do PC</span><input type="file" name="files[]" multiple accept="image/*"></label>
    <label class="field full"><span>ou cole links (um por linha)</span><textarea name="urls" rows="2"></textarea></label>
    <div><button class="btn btn-primary">Adicionar banners</button></div>
  </form>
  <div class="grid" style="grid-template-columns:repeat(auto-fill,minmax(220px,1fr));margin-top:14px">
    <?php foreach ($banners as $b): ?>
      <div class="panel" style="overflow:hidden"><?php if (preg_match('/\.(mp4|webm)(\?|$)/i', $b['url'])): ?><video src="<?= e($b['url']) ?>" muted loop autoplay playsinline style="width:100%;aspect-ratio:3/1;object-fit:cover"></video><?php else: ?><img src="<?= e($b['url']) ?>" alt="" style="width:100%;aspect-ratio:3/1;object-fit:cover" loading="lazy"><?php endif; ?>
        <div class="row" style="padding:8px;justify-content:space-between"><span class="small"><?= e($b['title'] ?: 'Sem nome') ?> <?= $b['active'] ? '' : '<span class="pill">oculto</span>' ?></span>
          <span><form class="inline" method="post" action="<?= e(url('/admin/galeria')) ?>"><?= $hid('banner_ativo') ?><input type="hidden" name="id" value="<?= (int) $b['id'] ?>"><button class="btn btn-ghost btn-xs"><?= $b['active'] ? 'Ocultar' : 'Mostrar' ?></button></form>
          <form class="inline" method="post" action="<?= e(url('/admin/galeria')) ?>" data-confirm="Apagar este banner?"><?= $hid('apagar_banner') ?><input type="hidden" name="id" value="<?= (int) $b['id'] ?>"><button class="btn btn-ghost btn-xs"><?= icon('trash') ?></button></form></span></div></div>
    <?php endforeach; ?>
  </div>
</div>
