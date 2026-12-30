<?php $s = static fn(string $k) => e((string) setting($k)); ?>
<form method="post" action="<?= e(url('/admin/app')) ?>"><?= csrf_field() ?>
<div class="box"><h2>Atualização do app</h2>
  <div class="form-grid">
    <label class="field"><span>Versão mais nova (versionCode)</span><input type="number" name="app_latest_version" value="<?= (int) setting('app_latest_version') ?>" min="0"></label>
    <label class="check"><input type="checkbox" name="app_update_required" value="1" <?= setting('app_update_required') ? 'checked' : '' ?>> Atualização obrigatória</label>
    <label class="field full"><span>Mensagem da atualização</span><input name="app_update_notice" value="<?= $s('app_update_notice') ?>" maxlength="500"></label>
    <label class="field full"><span>Link para baixar (Play Store ou APK)</span><input name="app_apk_url" value="<?= $s('app_apk_url') ?>"></label>
  </div>
</div>
<div class="box"><h2>Anúncios (Unity Ads)</h2>
  <div class="form-grid">
    <label class="field"><span>Game ID</span><input name="unity_game_id" value="<?= $s('unity_game_id') ?>"></label>
    <label class="field"><span>Bloco do anúncio</span><input name="unity_ad_unit" value="<?= $s('unity_ad_unit') ?>"></label>
    <label class="field"><span>Bloco do banner</span><input name="unity_banner_unit" value="<?= $s('unity_banner_unit') ?>"></label>
    <label class="check"><input type="checkbox" name="unity_test_mode" value="1" <?= setting('unity_test_mode') ? 'checked' : '' ?>> Modo de teste</label>
    <label class="field"><span>Anúncio a cada X episódios</span><input type="number" name="ad_every_episodes" value="<?= (int) setting('ad_every_episodes') ?>" min="1"></label>
    <label class="field"><span>Com "Ajudar mais" ligado, a cada</span><input type="number" name="help_more_every" value="<?= (int) setting('help_more_every') ?>" min="1"></label>
  </div>
</div>
<p class="small muted" style="margin-bottom:12px">O app lê estas configurações em <code><?= e(abs_url('/api/config')) ?></code>.</p>
<p><button class="btn btn-primary">Salvar</button></p>
</form>
