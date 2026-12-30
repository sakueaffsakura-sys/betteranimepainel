<div class="wrap auth">
  <div class="panel">
    <h1>Criar conta</h1>
    <p class="muted">Grátis. Guarde sua lista e continue de onde parou no site e no app.</p>
    <?php if (!setting('registrations_open')): ?>
      <p class="notice warn" style="margin-top:16px">Os cadastros estão fechados no momento.</p>
    <?php else: ?>
    <form method="post" action="<?= e(url('/registrar')) ?>">
      <?= csrf_field() ?>
      <label class="sr-only">Não preencha <input type="text" name="website" tabindex="-1" autocomplete="off"></label>
      <label class="field"><span>Nome</span><input name="name" value="<?= e(old('name')) ?>" required maxlength="60" autocomplete="nickname" autofocus></label>
      <label class="field"><span>E-mail</span><input type="email" name="email" value="<?= e(old('email')) ?>" required maxlength="190" autocomplete="email"></label>
      <label class="field"><span>Senha</span><span class="pw-wrap"><input type="password" name="password" required minlength="8" maxlength="200" autocomplete="new-password"><button type="button" data-show-pass>Mostrar</button></span><small>Pelo menos 8 caracteres.</small></label>
      <label class="field"><span>Repita a senha</span><input type="password" name="password2" required minlength="8" maxlength="200" autocomplete="new-password"></label>
      <label class="check small"><input type="checkbox" name="terms" value="1" required> Li e aceito os <a href="<?= e(url('/termos')) ?>" target="_blank" style="color:var(--ba-text)">termos de uso</a> e a <a href="<?= e(url('/privacidade')) ?>" target="_blank" style="color:var(--ba-text)">privacidade</a>.</label>
      <button class="btn btn-primary btn-block">Criar conta</button>
    </form>
    <?php endif; ?>
    <p class="alt-link">Já tem conta? <a href="<?= e(url('/login')) ?>">Entrar</a></p>
  </div>
</div>
<?php clear_old(); ?>
