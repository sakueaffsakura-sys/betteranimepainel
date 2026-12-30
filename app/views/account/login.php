<div class="wrap auth">
  <div class="panel">
    <h1>Entrar</h1>
    <p class="muted">Use a mesma conta do app Better Anime.</p>
    <form method="post" action="<?= e(url('/login')) ?>">
      <?= csrf_field() ?><input type="hidden" name="next" value="<?= e($next) ?>">
      <label class="field"><span>E-mail</span><input type="email" name="email" value="<?= e(old('email')) ?>" required autocomplete="email" autofocus maxlength="190"></label>
      <label class="field"><span>Senha</span><span class="pw-wrap"><input type="password" name="password" required autocomplete="current-password" maxlength="200"><button type="button" data-show-pass>Mostrar</button></span></label>
      <div class="row" style="justify-content:space-between">
        <label class="check small"><input type="checkbox" name="remember" value="1" checked> Continuar conectado</label>
        <a class="small" style="color:var(--ba-text)" href="<?= e(url('/esqueci-senha')) ?>">Esqueci a senha</a>
      </div>
      <button class="btn btn-primary btn-block">Entrar</button>
    </form>
    <p class="alt-link">Ainda não tem conta? <a href="<?= e(url('/registrar')) ?>">Criar conta grátis</a></p>
  </div>
</div>
<?php clear_old(); ?>
