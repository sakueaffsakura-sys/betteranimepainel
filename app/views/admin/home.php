<div class="cards">
  <?php foreach ($stats as $label => $n): ?><div class="stat"><p><?= e($label) ?></p><b><?= number_format($n, 0, ',', '.') ?></b></div><?php endforeach; ?>
  <div class="stat"><p>VIP pago este mês</p><b><?= e(money($monthRevenue)) ?></b></div>
</div>
<?php if ($signups): $max = max(array_column($signups, 'n')) ?: 1; ?>
<div class="box"><h2>Contas novas <small>últimos 14 dias</small></h2>
  <div style="display:flex;align-items:flex-end;gap:6px;height:120px">
    <?php foreach ($signups as $s): ?><div title="<?= e(local_time($s['d'] . ' 12:00:00', 'd/m')) ?>: <?= (int) $s['n'] ?>" style="flex:1;max-width:48px;background:var(--ba);border-radius:6px 6px 0 0;height:<?= max(4, round($s['n'] / $max * 100)) ?>%"></div><?php endforeach; ?>
  </div>
</div>
<?php endif; ?>
<div class="row" style="align-items:flex-start;gap:18px">
  <div class="box grow" style="min-width:300px"><h2>Contas novas</h2>
    <?php foreach ($recentUsers as $u): ?><a class="user-row" href="<?= e(url('/admin/usuarios/' . $u['id'])) ?>"><?= avatar_html($u['avatar_url'], $u['name'], 'avatar sm') ?><span class="grow truncate"><b><?= e($u['name']) ?></b> <span class="muted small"><?= e($u['email']) ?></span></span><span class="small muted"><?= e(time_ago($u['created_at'])) ?></span></a><?php endforeach; ?>
  </div>
  <div class="box grow" style="min-width:300px"><h2>Problemas no vídeo <a class="small" style="margin-left:auto;color:var(--ba-text)" href="<?= e(url('/admin/denuncias')) ?>">Ver todos</a></h2>
    <?php foreach ($reports as $r): ?><p class="user-row"><span class="grow"><b><?= e($r['anime_title']) ?></b> · <?= e($r['episode_label']) ?><br><span class="small muted"><?= e($r['reason']) ?> <?= e(str_limit($r['details'], 80)) ?></span></span><span class="small muted"><?= e(time_ago($r['created_at'])) ?></span></p><?php endforeach; ?>
    <?php if (!$reports): ?><p class="muted">Nenhum problema aberto. 🎉</p><?php endif; ?>
  </div>
</div>
<div class="box"><h2>Tarefas automáticas (cron)</h2>
  <?php if (!$cron): ?><p class="notice warn">O cron ainda não rodou. Veja como ligar em <a href="<?= e(url('/admin/sistema')) ?>"><b>Sistema e backup</b></a> — ele fecha salas velhas, publica avisos agendados e puxa episódios do pCloud.</p>
  <?php else: ?><table class="t"><tr><th>Tarefa</th><th>Última vez</th><th>Resultado</th></tr><?php foreach ($cron as $c): ?><tr><td><?= e($c['task']) ?></td><td><?= e(time_ago($c['ran_at'])) ?></td><td class="small muted"><?= e($c['result']) ?></td></tr><?php endforeach; ?></table><?php endif; ?>
</div>
