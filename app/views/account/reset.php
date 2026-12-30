<div class="wrap auth">
  <div class="panel">
    <h1>Senha nova</h1>
    <?php if (!$valid): ?>
      <p class="notice err" style="margin-top:14px">Este link venceu ou já foi usado.</p>
      <p class="alt-link"><a href="<?= e(url('/esqueci-senha')) ?>">Pedir outro link</a></p>
    <?php else: ?>
    <form method="post" action="<?= e(url('/nova-senha')) ?>">
      <?= csrf_field() ?><input type="hidden" name="t" value="<?= e($t) ?>">
      <label class="field"><span>Senha nova</span><span class="pw-wrap"><input type="password" name="password" required minlength="8" maxlength="200" autocomplete="new-password" autofocus><button type="button" data-show-pass>Mostrar</button></span></label>
      <label class="field"><span>Repita a senha</span><input type="password" name="password2" required minlength="8" maxlength="200" autocomplete="new-password"></label>
      <button class="btn btn-primary btn-block">Salvar senha</button>
    </form>
    <?php endif; ?>
  </div>
</div>
