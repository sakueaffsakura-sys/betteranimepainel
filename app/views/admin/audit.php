<div class="box table-wrap" style="padding:0"><table class="t">
  <tr><th>Quando</th><th>Quem</th><th>O quê</th><th>Em</th><th>Detalhes</th></tr>
  <?php foreach ($rows as $r): ?>
    <tr><td class="small"><?= e(local_time($r['created_at'])) ?></td><td class="small"><?= e($r['actor_email']) ?></td><td><span class="pill blue"><?= e($r['action']) ?></span></td><td class="small"><?= e($r['target']) ?></td><td class="small muted" style="max-width:360px"><code><?= e(str_limit((string) $r['details'], 160)) ?></code></td></tr>
  <?php endforeach; ?>
  <?php if (!$rows): ?><tr><td colspan="5" class="muted">Nada registrado ainda.</td></tr><?php endif; ?>
</table></div>
