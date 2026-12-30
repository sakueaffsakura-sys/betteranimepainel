<?php $s = static fn(string $k) => e((string) setting($k)); $c = static fn(string $k) => setting($k) ? 'checked' : ''; $bg = (string) setting('site_bg'); ?>
<form method="post" action="<?= e(url('/admin/aparencia')) ?>" enctype="multipart/form-data"><?= csrf_field() ?>
<div class="box"><h2>Site</h2>
  <div class="form-grid">
    <label class="field"><span>Nome do site</span><input name="site_name" value="<?= $s('site_name') ?>" maxlength="60"></label>
    <label class="field"><span>E-mail de contato</span><input type="email" name="contact_email" value="<?= $s('contact_email') ?>"></label>
    <label class="field full"><span>Descrição (Google)</span><input name="site_description" value="<?= $s('site_description') ?>" maxlength="300"></label>
    <label class="field"><span>Logo (link)</span><input name="site_logo_url" value="<?= $s('site_logo_url') ?>"></label>
    <label class="field"><span>ou enviar logo</span><input type="file" name="logo_file" accept="image/*"></label>
    <label class="check"><input type="checkbox" name="remove_logo" value="1"> Voltar ao logo padrão</label>
  </div>
</div>
<div class="box"><h2>Visual</h2>
  <div class="form-grid">
    <label class="field"><span>Cor</span><select name="site_color"><?php foreach (['padrao' => 'Azul (padrão)', 'natal' => 'Vermelho (Natal)', 'roxo' => 'Roxo', 'verde' => 'Verde'] as $k => $t): ?><option value="<?= $k ?>"<?= setting('site_color') === $k ? ' selected' : '' ?>><?= $t ?></option><?php endforeach; ?></select></label>
    <label class="field"><span>Fundo do topo</span><select name="site_bg"><?php foreach (['listras' => 'Listras azuis', 'natal' => 'Natal', 'nenhum' => 'Nenhum'] as $k => $t): ?><option value="<?= $k ?>"<?= $bg === $k ? ' selected' : '' ?>><?= $t ?></option><?php endforeach; ?><?php if (preg_match('#^https?://#', $bg)): ?><option value="<?= e($bg) ?>" selected>Imagem enviada</option><?php endif; ?></select></label>
    <label class="field"><span>ou enviar imagem de fundo</span><input type="file" name="bg_file" accept="image/*"></label>
    <label class="field"><span>Escurecer o fundo (%)</span><input type="number" name="site_bg_dim" value="<?= (int) setting('site_bg_dim') ?>" min="0" max="100"></label>
    <label class="check"><input type="checkbox" name="site_snow" value="1" <?= $c('site_snow') ?>> Neve caindo</label>
    <label class="field"><span>Quantidade de neve</span><input type="number" name="site_snow_amount" value="<?= (int) setting('site_snow_amount') ?>" min="5" max="150"></label>
    <label class="check"><input type="checkbox" name="site_popup" value="1" <?= $c('site_popup') ?>> Aviso do app na página inicial</label>
    <label class="field"><span>Texto do aviso</span><input name="site_popup_text" value="<?= $s('site_popup_text') ?>"></label>
  </div>
</div>
<div class="box"><h2>Funções</h2>
  <div class="form-grid">
    <label class="check"><input type="checkbox" name="registrations_open" value="1" <?= $c('registrations_open') ?>> Cadastro aberto</label>
    <label class="check"><input type="checkbox" name="comments_open" value="1" <?= $c('comments_open') ?>> Comentários ligados</label>
    <label class="check"><input type="checkbox" name="rooms_open" value="1" <?= $c('rooms_open') ?>> Salas "Assistir junto" ligadas</label>
    <label class="check"><input type="checkbox" name="maintenance" value="1" <?= $c('maintenance') ?>> <b>Modo manutenção</b> (só a equipe navega)</label>
    <label class="field full"><span>Mensagem da manutenção</span><input name="maintenance_message" value="<?= $s('maintenance_message') ?>"></label>
  </div>
</div>
<div class="box"><h2>Redes e app</h2>
  <div class="form-grid">
    <?php foreach (['link_discord' => 'Discord', 'link_instagram' => 'Instagram', 'link_facebook' => 'Facebook', 'link_twitter' => 'X (Twitter)', 'link_tiktok' => 'TikTok', 'play_store_url' => 'App na Play Store'] as $k => $t): ?><label class="field"><span><?= $t ?></span><input name="<?= $k ?>" value="<?= $s($k) ?>" placeholder="https://"></label><?php endforeach; ?>
  </div>
</div>
<div class="box"><h2>Catálogo e vídeos</h2>
  <div class="form-grid">
    <label class="field"><span>Endereço da API de catálogo</span><input name="catalog_api" value="<?= $s('catalog_api') ?>"></label>
    <label class="field"><span>Servidores de vídeo da API (vírgula)</span><input name="catalog_video_hosts" value="<?= e(implode(', ', (array) setting('catalog_video_hosts'))) ?>"></label>
    <label class="field"><span>Dias em "Últimos Lançamentos" (painel)</span><input type="number" name="manual_release_days" value="<?= (int) setting('manual_release_days') ?>" min="1" max="120"></label>
    <label class="check"><input type="checkbox" name="pcloud_proxy" value="1" <?= $c('pcloud_proxy') ?>> Repassar vídeos M3U8 do pCloud pelo site</label>
  </div>
  <p class="small muted" style="margin-top:8px">O repasse gasta o tráfego da hospedagem (cada episódio ~300 MB). MP4 do pCloud não passa pelo site.</p>
</div>
<div class="box"><h2>E-mail <small>troca de senha e avisos</small></h2>
  <div class="form-grid">
    <label class="field"><span>E-mail que envia</span><input name="mail_from" value="<?= $s('mail_from') ?>" placeholder="nao-responda@seudominio.com"></label>
    <label class="field"><span>Nome de quem envia</span><input name="mail_from_name" value="<?= $s('mail_from_name') ?>"></label>
    <label class="field"><span>Servidor SMTP (opcional)</span><input name="smtp_host" value="<?= $s('smtp_host') ?>" placeholder="mail.seudominio.com"></label>
    <label class="field"><span>Porta</span><input type="number" name="smtp_port" value="<?= (int) setting('smtp_port') ?>"></label>
    <label class="field"><span>Segurança</span><select name="smtp_secure"><?php foreach (['ssl' => 'SSL (465)', 'tls' => 'TLS (587)', 'none' => 'Nenhuma'] as $k => $t): ?><option value="<?= $k ?>"<?= setting('smtp_secure') === $k ? ' selected' : '' ?>><?= $t ?></option><?php endforeach; ?></select></label>
    <label class="field"><span>Usuário SMTP</span><input name="smtp_user" value="<?= $s('smtp_user') ?>"></label>
    <label class="field"><span>Senha SMTP</span><input type="password" name="smtp_pass" autocomplete="off" placeholder="<?= \BA\Settings::has('smtp_pass') ? '•••••••• (deixe vazio para manter)' : '' ?>"></label>
  </div>
  <p class="small muted" style="margin-top:8px">Sem SMTP, o site usa o envio da própria hospedagem. Crie a conta de e-mail no cPanel e teste em Sistema e backup.</p>
</div>
<p><button class="btn btn-primary">Salvar tudo</button></p>
</form>
