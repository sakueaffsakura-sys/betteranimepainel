<?php
$groups = [];
foreach ($gallery as $g) {
    $groups[$g['name']][] = $g['url'];
}
?>
<div class="who-page">
  <h1><?= $manage ? 'Gerenciar perfis' : 'Quem vai assistir?' ?></h1>
  <div class="profiles">
    <?php foreach ($profiles as $p): ?>
      <?php if ($manage): ?>
        <button type="button" class="profile-pick" data-open="#pf-<?= (int) $p['id'] ?>">
          <span class="pic"><?= avatar_html($p['avatar_url'], $p['name']) ?><span class="lock"><?= icon('edit') ?></span></span><span><?= e($p['name']) ?></span>
        </button>
      <?php else: ?>
        <form method="post" action="<?= e(url('/perfis/escolher')) ?>" data-pick-form>
          <?= csrf_field() ?><input type="hidden" name="id" value="<?= (int) $p['id'] ?>"><input type="hidden" name="next" value="<?= e($next) ?>"><input type="hidden" name="pin" value="">
          <button class="profile-pick" <?= $p['has_pin'] ? 'data-needs-pin' : '' ?>>
            <span class="pic"><?= avatar_html($p['avatar_url'], $p['name']) ?><?php if ($p['has_pin']): ?><span class="lock"><?= icon('lock') ?></span><?php endif; ?></span><span><?= e($p['name']) ?></span>
          </button>
        </form>
      <?php endif; ?>
    <?php endforeach; ?>
    <?php if ($manage && count($profiles) < \BA\Profiles::MAX): ?>
      <button type="button" class="profile-pick" data-open="#pf-0"><span class="pic" style="display:flex;align-items:center;justify-content:center"><?= icon('plus') ?></span><span>Novo perfil</span></button>
    <?php endif; ?>
  </div>
  <?php if ($manage): ?>
    <a class="btn btn-primary" href="<?= e(url('/perfis')) ?>">Pronto</a>
  <?php else: ?>
    <a class="btn btn-ghost" href="<?= e(url('/perfis', ['editar' => '1', 'next' => $next])) ?>"><?= icon('edit') ?> Gerenciar perfis</a>
  <?php endif; ?>
</div>

<?php if ($manage): foreach (array_merge($profiles, [['id' => 0, 'name' => '', 'avatar_url' => '', 'is_kids' => 0, 'has_pin' => 0]]) as $p): ?>
<div class="modal" id="pf-<?= (int) $p['id'] ?>"><div class="modal-box wide">
  <button class="modal-close" type="button" data-close aria-label="Fechar"><?= icon('x') ?></button>
  <h2><?= $p['id'] ? 'Editar perfil' : 'Novo perfil' ?></h2>
  <form method="post" action="<?= e(url('/perfis/salvar')) ?>" class="stack" data-avatar-form>
    <?= csrf_field() ?><input type="hidden" name="id" value="<?= (int) $p['id'] ?>"><input type="hidden" name="avatar_url" value="<?= e($p['avatar_url']) ?>">
    <label class="field"><span>Nome</span><input name="name" value="<?= e($p['name']) ?>" maxlength="30" required></label>
    <label class="check"><input type="checkbox" name="is_kids" value="1" <?= $p['is_kids'] ? 'checked' : '' ?>> Perfil infantil</label>
    <label class="field"><span><?= $p['has_pin'] ? 'Trocar PIN (4 números)' : 'PIN de 4 números (opcional)' ?></span><input name="pin" inputmode="numeric" pattern="\d{4}" maxlength="4" autocomplete="off"></label>
    <?php if ($p['has_pin']): ?><label class="check small"><input type="checkbox" name="pin_action" value="remove"> Tirar o PIN</label><?php endif; ?>
    <?php if ($groups): ?>
      <div><p class="muted small" style="margin-bottom:8px">Foto do perfil</p>
        <?php foreach ($groups as $gname => $urls): ?><p class="small" style="margin:10px 0 6px"><b><?= e($gname) ?></b></p><div class="avatar-grid">
          <?php foreach ($urls as $url): ?><button type="button" data-avatar="<?= e($url) ?>" class="<?= $url === $p['avatar_url'] ? 'on' : '' ?>"><img src="<?= e($url) ?>" alt="" loading="lazy"></button><?php endforeach; ?>
        </div><?php endforeach; ?>
      </div>
    <?php endif; ?>
    <button class="btn btn-primary btn-block">Salvar</button>
  </form>
  <?php if ($p['id'] && count($profiles) > 1): ?>
    <form method="post" action="<?= e(url('/perfis/apagar')) ?>" data-confirm="Apagar este perfil, a lista e o histórico dele?" style="margin-top:10px"><?= csrf_field() ?><input type="hidden" name="id" value="<?= (int) $p['id'] ?>"><button class="btn btn-ghost btn-block" style="color:#ff8a8a"><?= icon('trash') ?> Apagar perfil</button></form>
  <?php endif; ?>
</div></div>
<?php endforeach; endif; ?>
