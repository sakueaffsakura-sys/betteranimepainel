<div class="wrap auth">
  <div class="panel">
    <h1>Esqueci a senha</h1>
    <p class="muted">Digite o e-mail da conta. Vamos mandar um link para você criar uma senha nova.</p>
    <form method="post" action="<?= e(url('/esqueci-senha')) ?>">
      <?= csrf_field() ?>
      <label class="field"><span>E-mail</span><input type="email" name="email" required maxlength="190" autocomplete="email" autofocus></label>
      <button class="btn btn-primary btn-block">Mandar link</button>
    </form>
    <p class="alt-link"><a href="<?= e(url('/login')) ?>">Voltar para Entrar</a></p>
  </div>
</div>
