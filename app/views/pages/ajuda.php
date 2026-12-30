<?php $faq = [
    ['O vídeo não carrega. O que faço?', 'Troque o idioma (Legendado/Dublado) ou a qualidade no ⚙ do player. Se continuar, toque em "Problema no vídeo" que a equipe arruma.'],
    ['Como continuo de onde parei?', 'Entre na sua conta: o site guarda o ponto de cada episódio. Ele aparece em "Continue assistindo" na página inicial.'],
    ['Para que servem os perfis?', 'Cada pessoa da casa tem a própria lista e o próprio histórico. Você pode pôr um PIN de 4 números num perfil.'],
    ['Como assisto junto com amigos?', 'Abra um episódio, toque em "Assistir junto", crie a sala e mande o link. O vídeo de todos acompanha quem criou a sala.'],
    ['O que o VIP dá?', 'Assistir sem anúncios no app e apoiar o Better Anime. O pagamento é único e não renova sozinho.'],
    ['Atalhos do player', 'Espaço ou K: pausar · ← →: voltar/avançar 10 s · ↑ ↓: volume · F: tela cheia · M: mudo · N: próximo episódio.'],
]; ?>
<div class="wrap" style="max-width:820px">
  <h1 class="page-title">Ajuda</h1>
  <div class="stack" style="margin-top:18px">
    <?php foreach ($faq as [$q, $a]): ?>
      <details class="panel panel-pad"><summary style="cursor:pointer;font-weight:600"><?= e($q) ?></summary><p class="muted" style="margin-top:10px"><?= e($a) ?></p></details>
    <?php endforeach; ?>
  </div>
</div>
