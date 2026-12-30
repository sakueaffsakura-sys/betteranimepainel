<div class="wrap"><div class="error-page">
  <p class="error-code"><?= (int) $code ?></p>
  <h1><?= e($title) ?></h1>
  <p class="muted"><?= e($text) ?></p>
  <a class="btn btn-primary" href="<?= e(url('/')) ?>">Voltar para o início</a>
</div></div>
