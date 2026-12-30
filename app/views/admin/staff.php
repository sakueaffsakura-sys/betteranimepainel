<?php
use BA\Auth;

$isOwner = (int) $me['is_admin'] === 1;
$tabsBox = static function (array $on) use ($isOwner): string {
    $h = '<div class="row" style="gap:6px 14px">';
    foreach (Auth::TABS as $k => $t) {
        if ($k === 'inicio' || (!$isOwner && in_array($k, ['equipe', 'sistema'], true))) {
            continue;
        }
        $h .= '<label class="check small"><input type="checkbox" name="tabs[]" value="' . e($k) . '"' . (in_array($k, $on, true) ? ' checked' : '') . '> ' . e($t) . '</label>';
    }
    return $h . '</div>';
};
$roles = ['moderador' => 'Moderador', 'uploader' => 'Upador (episódios)', 'suporte' => 'Suporte', 'parceiro' => 'Parceiro'];
?>
<div class="box"><h2>Donos do painel <small>veem tudo</small></h2>
  <?php foreach ($owners as $o): ?><p class="user-row"><?= avatar_html($o['avatar_url'], $o['name'], 'avatar sm') ?> <b><?= e($o['name']) ?></b> <span class="muted small"><?= e($o['email']) ?></span></p><?php endforeach; ?>
  <?php if ($isOwner): ?>
    <form class="row" method="post" action="<?= e(url('/admin/equipe')) ?>" data-confirm="Esta conta vai poder fazer TUDO no painel. Continuar?" style="margin-top:10px"><?= csrf_field() ?><input type="hidden" name="act" value="dono"><input class="input" style="max-width:260px" type="email" name="email" placeholder="e-mail da conta" required><input class="input" style="max-width:150px" name="confirm" placeholder="digite DONO" required><button class="btn btn-ghost">Tornar dono</button></form>
  <?php endif; ?>
</div>
<form class="box" method="post" action="<?= e(url('/admin/equipe')) ?>"><?= csrf_field() ?><input type="hidden" name="act" value="adicionar"><h2>Adicionar à equipe</h2>
  <div class="form-grid">
    <label class="field"><span>E-mail da conta</span><input type="email" name="email" required></label>
    <label class="field"><span>Função</span><select name="role"><?php foreach ($roles as $k => $t): ?><option value="<?= $k ?>"><?= $t ?></option><?php endforeach; ?></select></label>
    <div class="full"><p class="small muted" style="margin-bottom:6px">O que pode abrir no painel:</p><?= $tabsBox(['midias', 'pcloud', 'denuncias']) ?></div>
  </div>
  <p style="margin-top:12px"><button class="btn btn-primary">Adicionar</button></p>
</form>
<?php foreach ($rows as $s): $tabs = json_decode((string) $s['tabs'], true) ?: []; ?>
  <form class="box" method="post" action="<?= e(url('/admin/equipe')) ?>"><?= csrf_field() ?><input type="hidden" name="user_id" value="<?= (int) $s['user_id'] ?>">
    <h2><?= avatar_html($s['avatar_url'], $s['name'], 'avatar sm') ?> <?= e($s['name']) ?> <small><?= e($s['email']) ?> · visto <?= e(time_ago($s['last_seen_at'])) ?></small></h2>
    <div class="stack">
      <label class="field" style="max-width:260px"><span>Função</span><select name="role"><?php foreach ($roles as $k => $t): ?><option value="<?= $k ?>"<?= $s['role'] === $k ? ' selected' : '' ?>><?= $t ?></option><?php endforeach; ?></select></label>
      <?= $tabsBox($tabs) ?>
      <div class="row"><button class="btn btn-primary btn-sm" name="act" value="salvar">Salvar permissões</button><button class="btn btn-ghost btn-sm" name="act" value="remover" onclick="return confirm('Tirar esta pessoa da equipe?')">Tirar da equipe</button></div>
    </div>
  </form>
<?php endforeach; ?>
