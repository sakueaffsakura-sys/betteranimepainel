<?php
use BA\View;

$h = $d['hero'];
$poster = $h['poster_src'] ?? '';
$eps = $d['episodes'];
$season = (int) $ep['season'];
$sideEps = array_values(array_filter($eps, static fn($e) => (int) $e['season'] === $season)) ?: $eps;
$epUrl = static fn(?array $e) => $e ? url('/assistir/' . rawurlencode($animeId) . '/' . rawurlencode((string) $e['id'])) : null;
$langs = array_map(static fn($c) => $c['label'], $choices);
$want = query('idioma');
$config = [
    'animeId' => $animeId,
    'episodeId' => $episodeId,
    'animeTitle' => $title,
    'label' => $label,
    'image' => $h['backdrop_src'] ?? $poster,
    'poster' => $poster,
    'season' => $season,
    'number' => (int) $ep['number'],
    'movie' => $movie,
    'choices' => $choices,
    'lang' => in_array(lang_label($want), $langs, true) ? lang_label($want) : null,
    'resume' => $resume ? (int) $resume['position'] : 0,
    'intro' => $panelIntro,
    'next' => $next ? ['url' => $epUrl($next), 'label' => 'Episódio ' . (int) $next['number'] . ($next['title'] && !str_starts_with((string) $next['title'], 'Episódio') ? ' — ' . $next['title'] : '')] : null,
    'prev' => $prev ? ['url' => $epUrl($prev)] : null,
];
?>
<div class="wrap">
  <p class="crumbs"><a href="<?= e(url('/')) ?>">Início</a> › <a href="<?= e(url('/anime/' . rawurlencode($animeId))) ?>"><?= e(str_limit($title, 40)) ?></a> › <?= e($label) ?></p>
  <div class="watch">
    <div class="grow">
      <?php if (count($choices) > 1): ?>
        <div class="lang-tabs" role="tablist" aria-label="Idioma" data-langs>
          <?php foreach ($choices as $c): ?><button type="button" data-lang="<?= e($c['label']) ?>"><?= e($c['label']) ?></button><?php endforeach; ?>
        </div>
      <?php endif; ?>
      <div class="player" data-player>
        <script type="application/json" data-player-config><?= json_encode($config, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES | JSON_HEX_TAG | JSON_HEX_AMP) ?></script>
        <?php if (!$choices): ?>
          <div class="player-msg"><p><b>Este episódio ainda não tem player.</b></p><p class="muted small">Avise a gente pelo botão "Problema no vídeo" que a equipe coloca rapidinho.</p></div>
        <?php endif; ?>
      </div>

      <div class="row" style="justify-content:space-between;margin-top:12px">
        <div class="grow">
          <h1 class="watch-title" style="margin-top:0"><?= e($title) ?></h1>
          <p class="muted"><?= e($label) ?><?= !empty($current['title']) && !str_starts_with((string) $current['title'], 'Episódio') ? ' — ' . e($current['title']) : '' ?></p>
        </div>
        <div class="row">
          <?php if ($prev): ?><a class="btn btn-ghost btn-sm" href="<?= e($epUrl($prev)) ?>"><?= icon('prev') ?> Anterior</a><?php endif; ?>
          <?php if ($next): ?><a class="btn btn-primary btn-sm" href="<?= e($epUrl($next)) ?>">Próximo <?= icon('next') ?></a><?php endif; ?>
        </div>
      </div>

      <div class="row" style="margin-top:14px">
        <div class="rating" data-rating="<?= e($epKey) ?>" data-anime="<?= e($animeId) ?>" data-anime-title="<?= e($title) ?>" aria-label="Avaliar episódio">
          <?php for ($i = 1; $i <= 5; $i++): ?><button type="button" data-star="<?= $i ?>" class="<?= $i <= $myRating ? 'on' : '' ?>" aria-label="<?= $i ?> estrela<?= $i > 1 ? 's' : '' ?>"><?= icon('star') ?></button><?php endfor; ?>
        </div>
        <button type="button" class="btn btn-ghost btn-sm" data-fav="<?= e($animeId) ?>" data-title="<?= e($title) ?>" data-image="<?= e($poster) ?>" data-label aria-pressed="<?= $fav ? 'true' : 'false' ?>"><?= icon($fav ? 'heart-fill' : 'heart') ?> <span><?= $fav ? 'Na minha lista' : 'Minha lista' ?></span></button>
        <?php if (setting('rooms_open')): ?><button type="button" class="btn btn-ghost btn-sm" data-open="#room-modal"><?= icon('users') ?> Assistir junto</button><?php endif; ?>
        <button type="button" class="btn btn-ghost btn-sm" data-share="<?= e(abs_url('/assistir/' . rawurlencode($animeId) . '/' . rawurlencode($episodeId))) ?>" data-share-title="<?= e("$title — $label") ?>"><?= icon('share') ?> Compartilhar</button>
        <button type="button" class="btn btn-ghost btn-sm" data-open="#report-modal"><?= icon('flag') ?> Problema no vídeo</button>
      </div>

      <section class="comments" id="comentarios">
        <h2 class="section-title" style="margin-bottom:14px">Comentários</h2>
        <?php if ($me): ?>
          <form class="comment-form" data-comment-form data-key="<?= e($epKey) ?>" data-anime="<?= e($animeId) ?>">
            <textarea name="body" maxlength="1000" placeholder="Escreva o que achou do episódio..." required></textarea>
            <div class="row" style="justify-content:space-between;margin-top:8px">
              <label class="check small"><input type="checkbox" name="spoiler"> Tem spoiler</label>
              <button class="btn btn-primary btn-sm">Comentar</button>
            </div>
          </form>
        <?php else: ?>
          <p class="notice"><a href="<?= e(url('/login', ['next' => $_SERVER['REQUEST_URI'] ?? ''])) ?>"><b>Entre na sua conta</b></a> para comentar.</p>
        <?php endif; ?>
        <div data-comments><?= View::partial('partials/comments', ['comments' => $comments]) ?></div>
      </section>
    </div>

    <aside>
      <div class="section-head" style="margin-bottom:10px"><h2 class="section-title" style="font-size:17px"><?= $movie ? 'Assistir' : (count($d['seasons']) > 1 ? 'Temporada ' . $season : 'Episódios') ?></h2><a href="<?= e(url('/anime/' . rawurlencode($animeId))) ?>">Ver todos</a></div>
      <div class="side-list" data-side-list>
        <?php foreach ($sideEps as $e): $p = $progress[(string) $e['id']] ?? null; $pct = $p && $p['duration'] ? min(100, round($p['position'] / $p['duration'] * 100)) : 0; $cur = (string) $e['id'] === (string) $episodeId || ((int) $e['season'] === $season && (int) $e['number'] === (int) $ep['number']); ?>
          <a class="ep<?= $cur ? ' current' : '' ?><?= $pct >= 90 ? ' seen' : '' ?>" href="<?= e($epUrl($e)) ?>"<?= $cur ? ' aria-current="true"' : '' ?>>
            <span class="thumb"><?php if (!empty($e['still_src'])): ?><img src="<?= e(tmdb_img($e['still_src'], 'w185')) ?>" alt="" loading="lazy"><?php endif; ?><?php if (!$movie): ?><span class="num">EP <?= (int) $e['number'] ?></span><?php endif; ?><?php if ($pct): ?><span class="progress"><i style="width:<?= $pct ?>%"></i></span><?php endif; ?></span>
            <span class="grow"><span class="t truncate" style="display:block"><?= e($e['title'] ?: 'Episódio ' . (int) $e['number']) ?></span><span class="muted small"><?= e(audio_short($e['audio'] ?? '')) ?></span></span>
          </a>
        <?php endforeach; ?>
      </div>
    </aside>
  </div>
</div>

<div class="modal" id="report-modal" role="dialog" aria-modal="true" aria-labelledby="report-title">
  <div class="modal-box">
    <button class="modal-close" type="button" data-close aria-label="Fechar"><?= icon('x') ?></button>
    <h2 id="report-title">Problema no vídeo</h2>
    <form data-report data-key="<?= e($epKey) ?>" data-anime="<?= e($animeId) ?>" data-anime-title="<?= e($title) ?>" data-label="<?= e($label) ?>" class="stack">
      <label class="field"><span>O que aconteceu?</span>
        <select name="reason" required>
          <option value="nao_carrega">O vídeo não carrega</option>
          <option value="travando">Fica travando</option>
          <option value="audio">Áudio errado ou fora de sincronia</option>
          <option value="legenda">Problema na legenda</option>
          <option value="episodio_errado">Episódio errado</option>
          <option value="qualidade">Qualidade ruim</option>
          <option value="outro">Outro</option>
        </select>
      </label>
      <label class="field"><span>Detalhes (opcional)</span><textarea name="details" maxlength="1000" placeholder="Ex.: para em 12:30, só no dublado..."></textarea></label>
      <button class="btn btn-primary btn-block">Enviar para a equipe</button>
    </form>
  </div>
</div>

<div class="modal" id="room-modal" role="dialog" aria-modal="true" aria-labelledby="room-title">
  <div class="modal-box">
    <button class="modal-close" type="button" data-close aria-label="Fechar"><?= icon('x') ?></button>
    <h2 id="room-title">Assistir junto</h2>
    <?php if ($me): ?>
      <p class="muted small" style="margin-bottom:14px">Crie uma sala e mande o link: todo mundo assiste no mesmo ponto, com chat.</p>
      <form data-room-create class="stack" data-payload="<?= e(json_encode(['anime_id' => $animeId, 'anime_title' => $title, 'poster' => $poster, 'backdrop' => $h['backdrop_src'] ?? '', 'episode_id' => $episodeId, 'episode_label' => $label, 'movie' => $movie], JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES)) ?>">
        <label class="field"><span>Nome da sala</span><input name="title" maxlength="120" value="<?= e('Assistindo ' . $title) ?>"></label>
        <label class="check"><input type="checkbox" name="is_public" checked> Aparece em "Salas da comunidade"</label>
        <button class="btn btn-primary btn-block"><?= icon('users') ?> Criar sala</button>
      </form>
    <?php else: ?>
      <p><a class="btn btn-primary" href="<?= e(url('/login', ['next' => $_SERVER['REQUEST_URI'] ?? ''])) ?>">Entrar para criar uma sala</a></p>
    <?php endif; ?>
  </div>
</div>
