<?php $cronUrl = abs_url('/cron', ['token' => $cronToken]); $hid = static fn(string $a) => csrf_field() . '<input type="hidden" name="act" value="' . e($a) . '">'; ?>
<div class="cards">
  <div class="stat"><p>PHP</p><b style="font-size:20px"><?= e(PHP_VERSION) ?></b></div>
  <div class="stat"><p>Banco</p><b style="font-size:20px"><?= e(number_format($dbMb, 1, ',', '.')) ?> MB</b></div>
  <div class="stat"><p>Arquivos de cache</p><b style="font-size:20px"><?= (int) $cacheFiles ?></b></div>
  <div class="stat"><p>Versão do site</p><b style="font-size:20px"><?= e(BA_VERSION) ?></b></div>
</div>
<div class="box"><h2>Cron (tarefas automáticas)</h2>
  <p class="small muted">No cPanel → <b>Trabalhos Cron</b>, adicione "A cada 5 minutos" com um destes comandos:</p>
  <p style="margin:8px 0"><code>php <?= e(BA_ROOT) ?>/cron.php</code></p>
  <p class="small muted">ou, se a hospedagem não deixar usar php no cron:</p>
  <p style="margin:8px 0"><code>curl -s "<?= e($cronUrl) ?>" &gt; /dev/null</code> <button type="button" class="btn btn-ghost btn-xs" data-copy="<?= e($cronUrl) ?>"><?= icon('copy') ?></button></p>
  <p class="small muted">Ele publica avisos agendados, fecha salas velhas, puxa episódios do pCloud, avisa VIP vencendo e limpa o cache velho.</p>
  <?php if ($cron): ?><table class="t" style="margin-top:12px"><?php foreach ($cron as $c): ?><tr><td><?= e($c['task']) ?></td><td class="small"><?= e(time_ago($c['ran_at'])) ?></td><td class="small muted"><?= e($c['result']) ?></td></tr><?php endforeach; ?></table><?php endif; ?>
  <form method="post" action="<?= e(url('/admin/sistema')) ?>" style="margin-top:10px" data-confirm="Trocar o endereço do cron? O antigo para de funcionar."><?= $hid('novo_token') ?><button class="btn btn-ghost btn-sm">Trocar endereço do cron</button></form>
</div>
<div class="box"><h2>Backup</h2>
  <p class="small muted" style="margin-bottom:10px">Baixa o banco inteiro (contas, listas, comentários, configurações) num arquivo .sql.gz. Guarde no PC ou no Google Drive. Para voltar um backup: cPanel → phpMyAdmin → Importar.</p>
  <form method="post" action="<?= e(url('/admin/sistema')) ?>"><?= $hid('backup') ?><button class="btn btn-primary"><?= icon('copy') ?> Baixar backup agora</button></form>
</div>
<div class="box"><h2>Ferramentas</h2>
  <div class="row">
    <form method="post" action="<?= e(url('/admin/sistema')) ?>"><?= $hid('limpar_cache') ?><button class="btn btn-ghost">Limpar cache</button></form>
    <form method="post" action="<?= e(url('/admin/sistema')) ?>"><?= $hid('email_teste') ?><button class="btn btn-ghost">Mandar e-mail de teste para mim</button></form>
  </div>
</div>
<div class="box table-wrap"><h2>Tabelas</h2><table class="t"><?php foreach ($tables as $t): ?><tr><td><code><?= e($t['name']) ?></code></td><td class="small muted">~<?= number_format((int) $t['n'], 0, ',', '.') ?> linhas</td></tr><?php endforeach; ?></table></div>
