<?php
$h = $d['hero'] ?? [];
$config = [
    'roomId' => $room['id'],
    'owner' => $owner,
    'meId' => (int) $me['id'],
    'animeId' => $room['anime_id'],
    'episodeId' => $room['episode_id'],
    'animeTitle' => $room['anime_title'],
    'label' => $room['episode_label'],
    'image' => $room['backdrop'] ?: $room['poster'],
    'poster' => $room['poster'],
    'choices' => $choices,
    'lang' => $room['lang'] ?: null,
    'room' => true,
    'episodes' => array_map(static fn($e) => ['id' => (string) $e['id'], 'label' => (((int) $e['season'] > 1) ? 'T' . (int) $e['season'] . ' · ' : '') . 'Episódio ' . (int) $e['number']], $d['episodes'] ?? []),
];
?>
<div class="wrap">
  <p class="crumbs"><a href="<?= e(url('/salas')) ?>">Assistir junto</a> › <?= e(str_limit($room['title'], 50)) ?></p>
  <div class="room-layout">
    <div>
      <div class="player" data-player>
        <script type="application/json" data-player-config><?= json_encode($config, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES | JSON_HEX_TAG | JSON_HEX_AMP) ?></script>
        <?php if (!$choices): ?><div class="player-msg"><p>Este episódio não tem player agora.</p></div><?php endif; ?>
      </div>
      <div class="row" style="justify-content:space-between;margin-top:12px">
        <div class="grow">
          <h1 class="watch-title" style="margin-top:0"><?= e($room['title']) ?></h1>
          <p class="muted"><a href="<?= e(url('/anime/' . rawurlencode($room['anime_id']))) ?>"><?= e($room['anime_title']) ?></a> · <span data-room-label><?= e($room['episode_label']) ?></span></p>
          <p class="small muted" style="margin-top:4px"><?= $owner ? 'Você controla o vídeo: quem entrar segue você.' : 'Quem controla é ' . e($room['owner_name']) . '. O vídeo acompanha o dono da sala.' ?> <span data-room-status></span></p>
        </div>
        <div class="row">
          <button type="button" class="btn btn-ghost btn-sm" data-copy="<?= e(abs_url('/sala/' . $room['id'])) ?>"><?= icon('copy') ?> Copiar link</button>
          <?php if ($owner && count($config['episodes']) > 1): ?>
            <select class="input" style="width:auto;min-height:34px" data-room-episode aria-label="Trocar episódio">
              <?php foreach ($config['episodes'] as $e): ?><option value="<?= e($e['id']) ?>"<?= $e['id'] === $room['episode_id'] ? ' selected' : '' ?>><?= e($e['label']) ?></option><?php endforeach; ?>
            </select>
          <?php endif; ?>
          <?php if ($owner): ?><button type="button" class="btn btn-danger btn-sm" data-room-close>Fechar sala</button><?php endif; ?>
        </div>
      </div>
    </div>
    <aside class="panel chat" data-chat>
      <div class="members no-scrollbar" data-members></div>
      <div class="chat-msgs" data-msgs aria-live="polite"></div>
      <form class="chat-form" data-chat-form>
        <input name="body" maxlength="500" placeholder="Mande uma mensagem..." autocomplete="off" aria-label="Mensagem">
        <button class="btn btn-primary btn-sm" aria-label="Enviar">Enviar</button>
      </form>
    </aside>
  </div>
</div>
