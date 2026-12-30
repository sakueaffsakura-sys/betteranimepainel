<?php
$groups = [];
foreach ($gallery as $g) {
    $groups[$g['name']][] = $g['url'];
}
?>
<div class="wrap" style="max-width:860px">
  <h1 class="page-title">Minha conta</h1>
  <p class="muted"><?= e($me['email']) ?> · conta criada em <?= e(local_time($me['created_at'], 'd/m/Y')) ?><?= is_vip($me) ? ' · <span class="vip-badge">VIP até ' . e(local_time($me['vip_until'], 'd/m/Y')) . '</span>' : '' ?></p>

  <div class="stack" style="margin-top:24px">
    <section class="panel panel-pad" id="foto">
      <h2 style="font-size:18px;margin-bottom:14px">Foto</h2>
      <form method="post" action="<?= e(url('/perfil')) ?>" enctype="multipart/form-data" class="stack" data-avatar-form>
        <?= csrf_field() ?><input type="hidden" name="section" value="foto"><input type="hidden" name="avatar_url" value="<?= e($me['avatar_url']) ?>">
        <div class="row"><?= avatar_html($me['avatar_url'], $me['name'], 'avatar lg') ?><label class="field grow"><span>Enviar foto do aparelho (até 3 MB)</span><input type="file" name="avatar_file" accept="image/jpeg,image/png,image/webp,image/gif"></label></div>
        <?php foreach ($groups as $gname => $urls): ?><p class="small"><b><?= e($gname) ?></b></p><div class="avatar-grid">
          <?php foreach ($urls as $url): ?><button type="button" data-avatar="<?= e($url) ?>" class="<?= $url === $me['avatar_url'] ? 'on' : '' ?>"><img src="<?= e($url) ?>" alt="" loading="lazy"></button><?php endforeach; ?>
        </div><?php endforeach; ?>
        <div><button class="btn btn-primary">Salvar foto</button></div>
      </form>
    </section>

    <section class="panel panel-pad" id="dados">
      <h2 style="font-size:18px;margin-bottom:14px">Dados do perfil</h2>
      <form method="post" action="<?= e(url('/perfil')) ?>" class="stack"><?= csrf_field() ?><input type="hidden" name="section" value="dados">
        <label class="field"><span>Nome</span><input name="name" value="<?= e($me['name']) ?>" maxlength="60" required></label>
        <label class="field"><span>@usuário (opcional)</span><input name="username" value="<?= e((string) $me['username']) ?>" maxlength="30" pattern="@?[a-zA-Z0-9_.]{3,30}"><small>Seus amigos acham você por ele.</small></label>
        <label class="field"><span>Sobre você</span><textarea name="bio" maxlength="300"><?= e($me['bio']) ?></textarea></label>
        <label class="check"><input type="checkbox" name="email_public" value="1" <?= $me['email_public'] ? 'checked' : '' ?>> Mostrar meu e-mail no perfil público</label>
        <div><button class="btn btn-primary">Salvar</button> <a class="btn btn-ghost" href="<?= e(url('/u/' . $me['id'])) ?>">Ver perfil público</a></div>
      </form>
    </section>

    <?php if ($banners): ?>
    <section class="panel panel-pad" id="banner">
      <h2 style="font-size:18px;margin-bottom:14px">Banner do perfil</h2>
      <form method="post" action="<?= e(url('/perfil')) ?>" class="stack" data-banner-form><?= csrf_field() ?><input type="hidden" name="section" value="banner"><input type="hidden" name="banner_url" value="<?= e($me['banner_url']) ?>">
        <div class="grid" style="grid-template-columns:repeat(auto-fill,minmax(200px,1fr))">
          <button type="button" class="panel" data-banner="" style="aspect-ratio:3/1;<?= $me['banner_url'] === '' ? 'outline:3px solid var(--ba)' : '' ?>">Sem banner</button>
          <?php foreach ($banners as $b): $isVid = preg_match('/\.(mp4|webm)(\?|$)/i', $b['url']); ?>
            <button type="button" data-banner="<?= e($b['url']) ?>" style="padding:0;border:0;border-radius:10px;overflow:hidden;aspect-ratio:3/1;<?= $b['url'] === $me['banner_url'] ? 'outline:3px solid var(--ba)' : '' ?>" title="<?= e($b['title']) ?>">
              <?php if ($isVid): ?><video src="<?= e($b['url']) ?>" muted loop autoplay playsinline style="width:100%;height:100%;object-fit:cover"></video><?php else: ?><img src="<?= e($b['url']) ?>" alt="" loading="lazy" style="width:100%;height:100%;object-fit:cover"><?php endif; ?>
            </button>
          <?php endforeach; ?>
        </div>
        <div><button class="btn btn-primary">Salvar banner</button></div>
      </form>
    </section>
    <?php endif; ?>

    <section class="panel panel-pad" id="senha">
      <h2 style="font-size:18px;margin-bottom:14px">Trocar senha</h2>
      <form method="post" action="<?= e(url('/perfil')) ?>" class="stack"><?= csrf_field() ?><input type="hidden" name="section" value="senha">
        <label class="field"><span>Senha atual</span><input type="password" name="current" required autocomplete="current-password"></label>
        <label class="field"><span>Senha nova</span><input type="password" name="password" minlength="8" required autocomplete="new-password"></label>
        <label class="field"><span>Repita a senha nova</span><input type="password" name="password2" minlength="8" required autocomplete="new-password"></label>
        <div><button class="btn btn-primary">Trocar senha</button></div>
      </form>
    </section>

    <section class="panel panel-pad" id="email">
      <h2 style="font-size:18px;margin-bottom:14px">Trocar e-mail</h2>
      <form method="post" action="<?= e(url('/perfil')) ?>" class="stack"><?= csrf_field() ?><input type="hidden" name="section" value="email">
        <label class="field"><span>E-mail novo</span><input type="email" name="email" required maxlength="190"></label>
        <label class="field"><span>Sua senha</span><input type="password" name="current" required autocomplete="current-password"></label>
        <div><button class="btn btn-primary">Trocar e-mail</button></div>
      </form>
    </section>

    <?php if ($blocked): ?>
    <section class="panel panel-pad" id="bloqueados">
      <h2 style="font-size:18px;margin-bottom:10px">Pessoas bloqueadas</h2>
      <?php foreach ($blocked as $b): ?>
        <form method="post" action="<?= e(url('/perfil')) ?>" class="user-row"><?= csrf_field() ?><input type="hidden" name="section" value="desbloquear"><input type="hidden" name="id" value="<?= (int) $b['id'] ?>"><?= avatar_html($b['avatar_url'], $b['name'], 'avatar sm') ?><span class="grow"><?= e($b['name']) ?></span><button class="btn btn-ghost btn-sm">Desbloquear</button></form>
      <?php endforeach; ?>
    </section>
    <?php endif; ?>

    <section class="panel panel-pad" id="historico">
      <h2 style="font-size:18px;margin-bottom:8px">Histórico</h2>
      <p class="muted small" style="margin-bottom:12px">Apaga o "Continue assistindo" e o progresso dos episódios do perfil que está em uso.</p>
      <form method="post" action="<?= e(url('/perfil')) ?>" data-confirm="Apagar todo o histórico deste perfil?"><?= csrf_field() ?><input type="hidden" name="section" value="historico"><button class="btn btn-ghost">Apagar histórico</button></form>
    </section>

    <section class="panel panel-pad" id="apagar" style="border-color:rgba(239,68,68,.35)">
      <h2 style="font-size:18px;margin-bottom:8px;color:#ff8a8a">Apagar conta</h2>
      <p class="muted small" style="margin-bottom:12px">Apaga a conta, os perfis, a lista, o histórico, os comentários e as salas. Não dá para desfazer.</p>
      <form method="post" action="<?= e(url('/perfil')) ?>" class="stack" data-confirm="Tem certeza? A conta será apagada para sempre."><?= csrf_field() ?><input type="hidden" name="section" value="apagar">
        <label class="field"><span>Sua senha</span><input type="password" name="current" required autocomplete="current-password"></label>
        <label class="field"><span>Digite APAGAR</span><input name="confirm" required pattern="APAGAR"></label>
        <div><button class="btn btn-danger">Apagar minha conta</button></div>
      </form>
    </section>
  </div>
</div>
