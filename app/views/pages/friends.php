<div class="wrap">
  <h1 class="page-title">Amigos</h1>
  <div class="tabs" style="border:0;padding:0;margin:14px 0 20px">
    <?php foreach (['seguindo' => 'Seguindo', 'seguidores' => 'Seguidores', 'buscar' => 'Encontrar pessoas'] as $k => $t): ?><a class="<?= $tab === $k ? 'on' : '' ?>" href="<?= e(url('/amigos', ['aba' => $k])) ?>"><?= e($t) ?></a><?php endforeach; ?>
  </div>
  <?php if ($tab === 'buscar'): ?>
    <form class="filters" method="get" action="<?= e(url('/amigos')) ?>"><input type="hidden" name="aba" value="buscar"><input class="input" style="max-width:380px" name="q" value="<?= e($q) ?>" placeholder="Nome ou @usuário" maxlength="40" autofocus><button class="btn btn-primary">Buscar</button></form>
  <?php endif; ?>
  <div class="panel">
    <?php foreach ($list as $p): $on = $p['last_seen_at'] && strtotime($p['last_seen_at'] . ' UTC') > time() - 300; ?>
      <a class="user-row" href="<?= e(url('/u/' . $p['id'])) ?>">
        <?= avatar_html($p['avatar_url'], $p['name']) ?>
        <span class="grow"><b><?= e($p['name']) ?></b> <?= verified_badge((bool) $p['verified']) ?><?= $p['username'] ? ' <span class="muted small">@' . e($p['username']) . '</span>' : '' ?><br>
          <span class="small muted"><?= $on ? '<span class="online-dot"></span> Online' . ($p['current_room'] ? ' · numa sala' : '') : ($p['last_seen_at'] ? 'Visto ' . e(time_ago($p['last_seen_at'])) : '') ?></span></span>
        <?= icon('chev-right') ?>
      </a>
    <?php endforeach; ?>
    <?php if (!$list): ?><p class="empty"><?= $tab === 'buscar' ? ($q ? 'Ninguém encontrado.' : 'Digite um nome para buscar.') : ($tab === 'seguidores' ? 'Ninguém te segue ainda.' : 'Você ainda não segue ninguém. Use "Encontrar pessoas".') ?></p><?php endif; ?>
  </div>
</div>
