<div class="wrap" style="max-width:760px">
  <h1 class="page-title">Avisos</h1>
  <div class="panel" style="margin-top:18px">
    <?php foreach ($list as $n): $link = safe_link($n['link']) ?: (str_starts_with((string) $n['link'], '/') ? $n['link'] : ''); ?>
      <<?= $link ? 'a href="' . e($link) . '"' : 'div' ?> class="user-row" style="align-items:flex-start">
        <?= $n['from_user'] ? avatar_html($n['from_avatar'], (string) $n['from_name'], 'avatar sm') : '<span class="icon-btn" style="width:32px;height:32px">' . icon($n['kind'] === 'vip' ? 'crown' : 'bell') . '</span>' ?>
        <span class="grow"><b><?= e($n['about']) ?></b><br><span class="muted"><?= nl2br(e($n['message'])) ?></span><br><small class="muted"><?= e(time_ago($n['publish_at'])) ?></small></span>
      </<?= $link ? 'a' : 'div' ?>>
    <?php endforeach; ?>
    <?php if (!$list): ?><p class="empty">Nenhum aviso por enquanto.</p><?php endif; ?>
  </div>
</div>
