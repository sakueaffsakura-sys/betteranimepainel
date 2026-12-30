<form class="searchbar" method="get" action="<?= e(url('/admin/usuarios')) ?>">
  <input class="input" name="q" value="<?= e($q) ?>" placeholder="Nome, e-mail, @usuário ou id">
  <select class="input" style="width:auto" name="filtro"><?php foreach (['' => 'Todas', 'online' => 'Online agora', 'vip' => 'VIP ativo', 'equipe' => 'Equipe', 'verificados' => 'Verificados', 'suspensos' => 'Suspensas'] as $k => $t): ?><option value="<?= e($k) ?>"<?= $f === $k ? ' selected' : '' ?>><?= e($t) ?></option><?php endforeach; ?></select>
  <button class="btn btn-primary">Buscar</button>
</form>
<p class="muted small" style="margin-bottom:10px"><?= number_format($total, 0, ',', '.') ?> conta(s)</p>
<div class="box table-wrap" style="padding:0">
  <table class="t">
    <tr><th>Conta</th><th>E-mail</th><th>VIP</th><th>Visto</th><th>Criada</th><th></th></tr>
    <?php foreach ($rows as $u): ?>
      <tr>
        <td><a class="row" style="gap:8px;flex-wrap:nowrap" href="<?= e(url('/admin/usuarios/' . $u['id'])) ?>"><?= avatar_html($u['avatar_url'], $u['name'], 'avatar sm') ?><span><b><?= e($u['name']) ?></b> <?= verified_badge((bool) $u['verified']) ?><br><span class="small muted">#<?= (int) $u['id'] ?><?= $u['is_admin'] ? ' · <span class="pill blue">dono</span>' : ($u['role'] ? ' · <span class="pill blue">' . e($u['role']) . '</span>' : '') ?><?= \BA\Auth::isBanned($u) ? ' · <span class="pill red">suspensa</span>' : '' ?></span></span></a></td>
        <td class="small"><?= e($u['email']) ?></td>
        <td><?= is_vip($u) ? '<span class="pill gold">até ' . e(local_time($u['vip_until'], 'd/m/y')) . '</span>' : '<span class="muted small">—</span>' ?></td>
        <td class="small muted"><?= e(time_ago($u['last_seen_at'])) ?></td>
        <td class="small muted"><?= e(local_time($u['created_at'], 'd/m/Y')) ?></td>
        <td class="actions-cell"><a class="btn btn-ghost btn-xs" href="<?= e(url('/admin/usuarios/' . $u['id'])) ?>">Abrir</a></td>
      </tr>
    <?php endforeach; ?>
  </table>
</div>
<?= \BA\View::partial('partials/pager', ['page' => $p, 'last' => $last, 'base' => '/admin/usuarios', 'query' => ['q' => $q ?: null, 'filtro' => $f ?: null]]) ?>
