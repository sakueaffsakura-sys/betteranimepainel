/* Better Anime — player (HLS com hls.js, MP4, embed e pCloud), igual ao do app: qualidades, pular abertura,
   próximo episódio, voltar de onde parou e atalhos de teclado. */
(() => {
  'use strict';
  const root = document.querySelector('[data-player]');
  const cfgEl = root && root.querySelector('[data-player-config]');
  if (!root || !cfgEl) return;
  const cfg = JSON.parse(cfgEl.textContent);
  const BA = window.BA || {};
  const api = window.BAapi;
  const toast = window.BAtoast || (() => {});
  const url = (p) => (BA.base || '/').replace(/\/$/, '') + '/' + String(p).replace(/^\//, '');
  const choices = cfg.choices || [];
  if (!choices.length) return;

  const ICON = {
    play: '<svg viewBox="0 0 24 24"><path fill="currentColor" d="M8 5.5v13a1 1 0 0 0 1.5.9l10-6.5a1 1 0 0 0 0-1.7l-10-6.5A1 1 0 0 0 8 5.5z"/></svg>',
    pause: '<svg viewBox="0 0 24 24"><rect x="6.5" y="5" width="3.5" height="14" rx="1" fill="currentColor"/><rect x="14" y="5" width="3.5" height="14" rx="1" fill="currentColor"/></svg>',
    back: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M4 12a8 8 0 1 0 2.4-5.7L4 8.5"/><path d="M4 4v4.5h4.5"/><text x="12" y="15.5" font-size="7" text-anchor="middle" fill="currentColor" stroke="none" font-family="Arial" font-weight="700">10</text></svg>',
    fwd: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M20 12a8 8 0 1 1-2.4-5.7L20 8.5"/><path d="M20 4v4.5h-4.5"/><text x="12" y="15.5" font-size="7" text-anchor="middle" fill="currentColor" stroke="none" font-family="Arial" font-weight="700">10</text></svg>',
    vol: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path fill="currentColor" stroke="none" d="M4 9h4l5-4v14l-5-4H4z"/><path d="M16 9a4 4 0 0 1 0 6M18.5 6.5a7.5 7.5 0 0 1 0 11"/></svg>',
    mute: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path fill="currentColor" stroke="none" d="M4 9h4l5-4v14l-5-4H4z"/><path d="m17 9 5 6M22 9l-5 6"/></svg>',
    full: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5"/></svg>',
    gear: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="3"/><path d="M12 2v3M12 19v3M4.2 4.2l2.1 2.1M17.7 17.7l2.1 2.1M2 12h3M19 12h3M4.2 19.8l2.1-2.1M17.7 6.3l2.1-2.1"/></svg>',
    pip: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="5" width="18" height="14" rx="2"/><rect x="12" y="11" width="7" height="6" rx="1" fill="currentColor" stroke="none"/></svg>',
    next: '<svg viewBox="0 0 24 24"><path fill="currentColor" d="M5 6v12l9-6zM16 6h2.5v12H16z"/></svg>',
  };

  // ---------- montagem ----------
  root.insertAdjacentHTML('beforeend', `
    <video playsinline preload="metadata" ${cfg.image ? `poster="${window.BAesc(cfg.image)}"` : ''}></video>
    <iframe hidden allow="autoplay; fullscreen; picture-in-picture; encrypted-media" allowfullscreen referrerpolicy="no-referrer"></iframe>
    <div class="spinner" hidden></div>
    <button class="big-play" type="button" aria-label="Assistir">${ICON.play}</button>
    <div class="top-bar"><b>${window.BAesc(cfg.animeTitle || '')}</b> <span class="muted">· ${window.BAesc(cfg.label || '')}</span></div>
    <button class="skip-btn" type="button" hidden>Pular abertura</button>
    <div class="next-box" hidden><span class="small">Próximo em <b data-count>5</b>s<br><span class="muted" data-next-label></span></span><button class="btn btn-primary btn-sm" type="button" data-next-now>Assistir</button><button class="btn btn-ghost btn-sm" type="button" data-next-cancel>Cancelar</button></div>
    <div class="player-msg" hidden></div>
    <div class="pmenu" role="menu"></div>
    <div class="ctrl">
      <div class="seek" role="slider" aria-label="Tempo do vídeo" tabindex="0"><div class="bar"><div class="buf"></div><div class="fill"></div><div class="knob"></div></div><span class="tip"></span></div>
      <div class="ctrl-row">
        <button class="pbtn" type="button" data-act="play" aria-label="Assistir ou pausar (espaço)">${ICON.play}</button>
        <button class="pbtn" type="button" data-act="back" aria-label="Voltar 10 segundos">${ICON.back}</button>
        <button class="pbtn" type="button" data-act="fwd" aria-label="Avançar 10 segundos">${ICON.fwd}</button>
        ${cfg.next ? `<button class="pbtn" type="button" data-act="next" aria-label="Próximo episódio (N)">${ICON.next}</button>` : ''}
        <button class="pbtn" type="button" data-act="mute" aria-label="Mudo (M)">${ICON.vol}</button>
        <input class="vol" type="range" min="0" max="1" step="0.05" aria-label="Volume">
        <span class="ptime">0:00 / 0:00</span>
        <span class="grow"></span>
        <button class="pbtn" type="button" data-act="menu" aria-label="Qualidade e velocidade">${ICON.gear}</button>
        ${document.pictureInPictureEnabled ? `<button class="pbtn" type="button" data-act="pip" aria-label="Janela flutuante">${ICON.pip}</button>` : ''}
        <button class="pbtn" type="button" data-act="full" aria-label="Tela cheia (F)">${ICON.full}</button>
      </div>
    </div>`);
  const $ = (s) => root.querySelector(s);
  const video = $('video');
  const frame = $('iframe');
  const spinner = $('.spinner');
  const bigPlay = $('.big-play');
  const msg = $('.player-msg');
  const menu = $('.pmenu');
  const skipBtn = $('.skip-btn');
  const nextBox = $('.next-box');
  const seek = $('.seek');
  const fill = $('.fill');
  const buf = $('.buf');
  const knob = $('.knob');
  const tip = $('.tip');
  const timeEl = $('.ptime');
  const vol = $('.vol');
  const playBtn = $('[data-act="play"]');
  const muteBtn = $('[data-act="mute"]');

  let hls = null;
  let sources = [];
  let srcIndex = 0;
  let current = null; // escolha (idioma) atual
  let intro = null;
  let locked = false; // sala: quem não é dono não controla
  let resumed = false;
  let lastSave = 0;
  let nextTimer = 0;
  let nextCancelled = false;
  let speed = 1;

  const fmt = (s) => {
    s = Math.max(0, Math.floor(s || 0));
    const h = Math.floor(s / 3600); const m = Math.floor((s % 3600) / 60); const ss = String(s % 60).padStart(2, '0');
    return h ? `${h}:${String(m).padStart(2, '0')}:${ss}` : `${m}:${ss}`;
  };
  const store = { get: (k, d) => { try { const v = localStorage.getItem(k); return v === null ? d : v; } catch (_) { return d; } }, set: (k, v) => { try { localStorage.setItem(k, v); } catch (_) { /* sem espaço */ } } };

  video.volume = Number(store.get('ba_vol', '1'));
  video.muted = store.get('ba_muted', '0') === '1';
  vol.value = video.muted ? 0 : video.volume;

  function showMsg(html, retry) {
    msg.hidden = false;
    bigPlay.hidden = true;
    nextBox.hidden = true;
    msg.innerHTML = html + (retry ? '<button type="button" class="btn btn-primary btn-sm" data-retry>Tentar de novo</button>' : '');
    const r = msg.querySelector('[data-retry]');
    if (r) r.addEventListener('click', () => { msg.hidden = true; start(current, true); });
  }
  const loading = (on) => { spinner.hidden = !on; };

  // ---------- fontes ----------
  const isHls = (u) => /\.m3u8(\?|$)/i.test(u) || u.includes('/api/pcloud/hls');
  const playable = (codecs) => {
    const v = (codecs || '').split(',').find((c) => !c.trim().startsWith('mp4a'));
    if (!v) return true;
    return document.createElement('video').canPlayType(`video/mp4; codecs="${v.trim()}"`) !== '';
  };
  const rank = (h) => (h === 720 ? 0 : h === 1080 ? 1 : 2 + Math.abs(720 - h) / 10000);

  async function buildSources(choice) {
    if (choice.kind === 'api') {
      let variants = [];
      try { variants = (await api('/api/variants?src=' + encodeURIComponent(choice.url))).data.variants || []; } catch (_) { /* usa a playlist original */ }
      const ok = variants.filter((v) => v.url.startsWith('https://') && playable(v.codecs));
      const avc = ok.filter((v) => (v.codecs || '').startsWith('avc1')).sort((a, b) => b.height - a.height);
      const heights = new Set(avc.map((v) => v.height));
      const rest = ok.filter((v) => !(v.codecs || '').startsWith('avc1')).sort((a, b) => rank(a.height) - rank(b.height));
      const preferred = Number(store.get('ba_quality', '0'));
      let list = [
        ...avc.map((v) => ({ url: v.url, label: v.height ? v.height + 'p' : 'Padrão', height: v.height })),
        ...rest.map((v) => ({ url: v.url, label: v.height ? v.height + 'p' + (heights.has(v.height) ? ' (economiza dados)' : '') : 'Alternativa', height: v.height })),
        { url: choice.url, label: 'Automático', height: 0 },
      ];
      if (preferred) {
        const i = list.findIndex((s) => s.height === preferred);
        if (i > 0) list = [list[i], ...list.filter((_, k) => k !== i)];
      }
      return list;
    }
    if (choice.kind === 'pcloud') {
      const ref = await api('/api/pcloud/ref?url=' + encodeURIComponent(choice.url));
      // MP4: o link direto é pedido pelo navegador de quem assiste (o pCloud prende o link ao IP).
      for (const host of ['https://api.pcloud.com', 'https://eapi.pcloud.com']) {
        try {
          const q = new URLSearchParams({ code: ref.code });
          if (ref.fileid) q.set('fileid', ref.fileid);
          const r = await fetch(`${host}/getpublinkdownload?${q}`, { cache: 'no-store', referrerPolicy: 'no-referrer' });
          const j = await r.json();
          if (j.result === 0 && j.hosts && j.hosts.length) {
            const direct = 'https://' + j.hosts[0] + j.path;
            if (!/\.m3u8$/i.test(decodeURIComponent(j.path))) return [{ url: direct, label: 'Padrão', height: 0 }];
            break;
          }
          if (j.result !== 7001 && j.result !== 7002) break;
        } catch (_) { break; }
      }
      if (!ref.proxy) throw new Error('pcloud');
      return [{ url: url('/api/pcloud/hls?code=' + encodeURIComponent(ref.code) + (ref.fileid ? '&fileid=' + ref.fileid : '')), label: 'Padrão', height: 0 }];
    }
    return [{ url: choice.url, label: 'Padrão', height: 0 }];
  }

  function destroyHls() { if (hls) { hls.destroy(); hls = null; } }

  function load(src) {
    destroyHls();
    loading(true);
    const t = video.currentTime;
    const keep = resumed && t > 1 ? t : 0;
    const onReady = () => {
      if (keep) video.currentTime = keep;
      video.playbackRate = speed;
    };
    if (!isHls(src.url) || video.canPlayType('application/vnd.apple.mpegurl')) {
      video.src = src.url;
      video.addEventListener('loadedmetadata', onReady, { once: true });
    } else if (window.Hls && window.Hls.isSupported()) {
      hls = new window.Hls({ enableWorker: true, maxBufferLength: 30, backBufferLength: 60 });
      hls.on(window.Hls.Events.ERROR, (_e, data) => {
        if (!data.fatal) return;
        if (data.type === window.Hls.ErrorTypes.MEDIA_ERROR && !hls._recovered) { hls._recovered = true; hls.recoverMediaError(); return; }
        fail();
      });
      hls.loadSource(src.url);
      hls.attachMedia(video);
      hls.on(window.Hls.Events.MANIFEST_PARSED, onReady);
    } else {
      showMsg('<p>Seu navegador não toca este vídeo. Use o Chrome, o Firefox ou o app Better Anime.</p>');
      loading(false);
      return;
    }
    if (!locked && (bigPlay.dataset.started || cfg.autoplay)) video.play().catch(() => {});
  }

  function fail() {
    if (srcIndex + 1 < sources.length) {
      srcIndex++;
      load(sources[srcIndex]);
      return;
    }
    if (current && current.fallback) {
      const fb = current.fallback;
      toast('Trocando para outro player...');
      start(fb, true, true);
      return;
    }
    loading(false);
    showMsg('<p><b>O vídeo não carregou.</b></p><p class="small muted">Tente outro idioma, outra qualidade ou avise pelo botão "Problema no vídeo".</p>', true);
  }
  video.addEventListener('error', () => { if (video.src && !hls) fail(); });

  async function start(choice, keepPosition, isFallback) {
    current = choice;
    msg.hidden = true;
    if (!isFallback) {
      store.set('ba_lang', choice.label);
      window.BAplayer.lang = choice.label;
      document.querySelectorAll('[data-lang]').forEach((b) => b.classList.toggle('on', b.dataset.lang === choice.label));
    }
    intro = choice.intro || cfg.intro || null;
    if (choice.kind === 'embed') {
      destroyHls();
      video.pause();
      video.removeAttribute('src');
      video.hidden = true;
      $('.ctrl').hidden = true;
      bigPlay.hidden = true;
      frame.hidden = false;
      frame.src = choice.url;
      return;
    }
    frame.hidden = true;
    frame.removeAttribute('src');
    video.hidden = false;
    $('.ctrl').hidden = false;
    if (!keepPosition) resumed = false;
    loading(true);
    try {
      sources = await buildSources(choice);
    } catch (_) {
      if (choice.fallback) { start(choice.fallback, keepPosition, true); return; }
      loading(false);
      showMsg('<p><b>Este vídeo está indisponível agora.</b></p><p class="small muted">Tente outro idioma ou volte mais tarde.</p>', true);
      return;
    }
    srcIndex = 0;
    load(sources[0]);
    drawMenu();
  }

  // ---------- controles ----------
  const togglePlay = () => { if (locked) return; if (video.paused) { bigPlay.dataset.started = '1'; video.play().catch(() => {}); } else video.pause(); };
  const skip = (s) => { if (locked) return; video.currentTime = Math.max(0, Math.min((video.duration || 0) - 1, video.currentTime + s)); flashy(s > 0 ? ICON.fwd : ICON.back); };
  function flashy(svg) {
    const f = document.createElement('div');
    f.className = 'flashy';
    f.innerHTML = svg;
    root.appendChild(f);
    setTimeout(() => f.remove(), 650);
  }
  const fullscreen = () => {
    const el = root;
    if (document.fullscreenElement || document.webkitFullscreenElement) (document.exitFullscreen || document.webkitExitFullscreen).call(document);
    else if (el.requestFullscreen) el.requestFullscreen().then(() => { try { screen.orientation.lock('landscape'); } catch (_) { /* nem todo aparelho deixa */ } }).catch(() => {});
    else if (video.webkitEnterFullscreen) video.webkitEnterFullscreen();
  };
  bigPlay.addEventListener('click', () => { bigPlay.dataset.started = '1'; bigPlay.hidden = true; video.play().catch(() => {}); });
  root.addEventListener('click', (e) => {
    const b = e.target.closest('[data-act]');
    if (b) {
      const a = b.dataset.act;
      if (a === 'play') togglePlay();
      else if (a === 'back') skip(-10);
      else if (a === 'fwd') skip(10);
      else if (a === 'mute') { video.muted = !video.muted; }
      else if (a === 'full') fullscreen();
      else if (a === 'pip') { (document.pictureInPictureElement ? document.exitPictureInPicture() : video.requestPictureInPicture()).catch(() => {}); }
      else if (a === 'menu') { menu.classList.toggle('open'); }
      else if (a === 'next') goNext();
      return;
    }
    if (e.target === video) {
      if (matchMedia('(hover: none)').matches) { root.classList.toggle('idle'); return; }
      togglePlay();
    }
    if (!e.target.closest('.pmenu')) menu.classList.remove('open');
  });
  video.addEventListener('dblclick', fullscreen);
  // Toque duplo nas laterais no celular: volta/avança 10 s.
  let lastTap = 0;
  video.addEventListener('touchend', (e) => {
    const now = Date.now();
    if (now - lastTap < 300) {
      const x = e.changedTouches[0].clientX - root.getBoundingClientRect().left;
      const w = root.clientWidth;
      if (x < w * 0.35) skip(-10); else if (x > w * 0.65) skip(10); else togglePlay();
      e.preventDefault();
    }
    lastTap = now;
  });
  vol.addEventListener('input', () => { video.volume = Number(vol.value); video.muted = video.volume === 0; });
  video.addEventListener('volumechange', () => {
    muteBtn.innerHTML = video.muted || video.volume === 0 ? ICON.mute : ICON.vol;
    vol.value = video.muted ? 0 : video.volume;
    store.set('ba_vol', String(video.volume));
    store.set('ba_muted', video.muted ? '1' : '0');
  });
  video.addEventListener('play', () => { playBtn.innerHTML = ICON.pause; bigPlay.hidden = true; });
  video.addEventListener('pause', () => { playBtn.innerHTML = ICON.play; save(true); });
  video.addEventListener('waiting', () => loading(true));
  video.addEventListener('playing', () => loading(false));
  video.addEventListener('canplay', () => loading(false));
  video.addEventListener('loadedmetadata', () => {
    loading(false);
    if (!resumed) {
      resumed = true;
      const r = Number(cfg.resume || 0);
      if (r > 30 && video.duration && r < video.duration - 60) { video.currentTime = r; toast('Continuando de onde você parou (' + fmt(r) + ')'); }
    }
  });

  // barra de tempo
  const ratio = (e) => { const r = seek.getBoundingClientRect(); return Math.max(0, Math.min(1, ((e.touches ? e.touches[0].clientX : e.clientX) - r.left) / r.width)); };
  let dragging = false;
  const seekTo = (e) => { if (locked || !video.duration) return; const p = ratio(e); video.currentTime = p * video.duration; paint(p); };
  seek.addEventListener('pointerdown', (e) => { dragging = true; seek.setPointerCapture(e.pointerId); seekTo(e); });
  seek.addEventListener('pointermove', (e) => {
    const p = ratio(e);
    tip.textContent = fmt(p * (video.duration || 0));
    tip.style.left = p * 100 + '%';
    if (dragging) seekTo(e);
  });
  seek.addEventListener('pointerup', () => { dragging = false; });
  seek.addEventListener('keydown', (e) => { if (e.key === 'ArrowLeft') skip(-5); if (e.key === 'ArrowRight') skip(5); });
  function paint(p) {
    fill.style.width = p * 100 + '%';
    knob.style.left = p * 100 + '%';
  }
  video.addEventListener('timeupdate', () => {
    const d = video.duration || 0;
    const t = video.currentTime;
    if (!dragging) paint(d ? t / d : 0);
    timeEl.textContent = fmt(t) + ' / ' + fmt(d);
    try { if (video.buffered.length && d) buf.style.width = (video.buffered.end(video.buffered.length - 1) / d) * 100 + '%'; } catch (_) { /* sem buffer */ }
    skipBtn.hidden = !(intro && t >= intro.start && t < intro.end - 1);
    if (cfg.next && !cfg.room && d > 60 && d - t < 25 && !nextCancelled && nextBox.hidden && !video.paused) showNext();
    if (Date.now() - lastSave > 15000) save();
  });
  skipBtn.addEventListener('click', () => { if (intro) video.currentTime = intro.end; skipBtn.hidden = true; });
  video.addEventListener('ended', () => { save(true); if (cfg.next && !cfg.room && !nextCancelled) goNext(); });

  function showNext() {
    let n = Math.max(1, Math.round((video.duration || 0) - video.currentTime));
    nextBox.hidden = false;
    nextBox.querySelector('[data-next-label]').textContent = cfg.next.label || '';
    const tick = () => {
      nextBox.querySelector('[data-count]').textContent = n;
      if (n-- <= 0) { goNext(); return; }
      nextTimer = setTimeout(tick, 1000);
    };
    tick();
  }
  nextBox.querySelector('[data-next-now]').addEventListener('click', goNext);
  nextBox.querySelector('[data-next-cancel]').addEventListener('click', () => { nextCancelled = true; clearTimeout(nextTimer); nextBox.hidden = true; });
  function goNext() {
    if (!cfg.next) return;
    save(true);
    location.href = cfg.next.url + (current ? (cfg.next.url.includes('?') ? '&' : '?') + 'idioma=' + encodeURIComponent(current.label.toLowerCase()) : '');
  }

  // menu de qualidade e velocidade
  function drawMenu() {
    const speeds = [0.5, 0.75, 1, 1.25, 1.5, 2];
    menu.innerHTML = (sources.length > 1 ? '<p class="h">Qualidade</p>' + sources.map((s, i) => `<button type="button" data-src="${i}" class="${i === srcIndex ? 'on' : ''}">${window.BAesc(s.label)}</button>`).join('') : '')
      + '<p class="h">Velocidade</p>' + speeds.map((s) => `<button type="button" data-speed="${s}" class="${s === speed ? 'on' : ''}">${s === 1 ? 'Normal' : s + 'x'}</button>`).join('');
  }
  menu.addEventListener('click', (e) => {
    const s = e.target.closest('[data-src]');
    const sp = e.target.closest('[data-speed]');
    if (s) {
      srcIndex = Number(s.dataset.src);
      store.set('ba_quality', String(sources[srcIndex].height || 0));
      load(sources[srcIndex]);
    }
    if (sp) { speed = Number(sp.dataset.speed); video.playbackRate = speed; }
    drawMenu();
    menu.classList.remove('open');
  });

  // esconde os controles parado
  let idleTimer = 0;
  const wake = () => { root.classList.remove('idle'); clearTimeout(idleTimer); idleTimer = setTimeout(() => { if (!video.paused && !menu.classList.contains('open')) root.classList.add('idle'); }, 2800); };
  root.addEventListener('pointermove', wake);
  root.addEventListener('touchstart', wake, { passive: true });
  video.addEventListener('pause', () => root.classList.remove('idle'));

  // atalhos
  document.addEventListener('keydown', (e) => {
    if (e.target.closest('input, textarea, select, [contenteditable]') || e.ctrlKey || e.metaKey || e.altKey) return;
    const k = e.key.toLowerCase();
    if (k === ' ' || k === 'k') { e.preventDefault(); togglePlay(); }
    else if (k === 'arrowleft' || k === 'j') { e.preventDefault(); skip(-10); }
    else if (k === 'arrowright' || k === 'l') { e.preventDefault(); skip(10); }
    else if (k === 'arrowup') { e.preventDefault(); video.volume = Math.min(1, video.volume + 0.1); video.muted = false; }
    else if (k === 'arrowdown') { e.preventDefault(); video.volume = Math.max(0, video.volume - 0.1); }
    else if (k === 'f') fullscreen();
    else if (k === 'm') video.muted = !video.muted;
    else if (k === 'n' && cfg.next) goNext();
    else return;
    wake();
  });

  // ---------- progresso ----------
  function save(force) {
    if (!BA.logged || cfg.room || !video.duration || video.currentTime < 5) return;
    if (!force && video.paused) return;
    lastSave = Date.now();
    const body = {
      anime_id: cfg.animeId, episode_id: cfg.episodeId, anime_title: cfg.animeTitle, image: cfg.image || cfg.poster || '',
      episode_label: cfg.label, season: cfg.season, number: cfg.number, lang: current ? current.label.toLowerCase() : '',
      position: Math.floor(video.currentTime), duration: Math.floor(video.duration),
    };
    fetch(url('/api/progress'), { method: 'POST', keepalive: true, credentials: 'same-origin', headers: { 'Content-Type': 'application/json', 'X-CSRF': BA.csrf || '' }, body: JSON.stringify(body) }).catch(() => {});
  }
  addEventListener('pagehide', () => save(true));
  document.addEventListener('visibilitychange', () => { if (document.hidden) save(true); });

  // Media Session: controles na tela de bloqueio e no fone.
  if ('mediaSession' in navigator) {
    try {
      navigator.mediaSession.metadata = new MediaMetadata({ title: cfg.label || '', artist: cfg.animeTitle || '', artwork: cfg.poster ? [{ src: cfg.poster, sizes: '342x513' }] : [] });
      navigator.mediaSession.setActionHandler('seekbackward', () => skip(-10));
      navigator.mediaSession.setActionHandler('seekforward', () => skip(10));
      if (cfg.next) navigator.mediaSession.setActionHandler('nexttrack', goNext);
    } catch (_) { /* navegador antigo */ }
  }

  // ---------- idiomas ----------
  document.querySelectorAll('[data-lang]').forEach((b) => b.addEventListener('click', () => {
    const c = choices.find((x) => x.label === b.dataset.lang);
    if (c && c !== current) { resumed = true; start(c, true); }
  }));

  // ---------- para a sala ----------
  window.BAplayer = {
    video,
    lang: '',
    lock(on) {
      locked = on;
      root.querySelectorAll('[data-act="play"],[data-act="back"],[data-act="fwd"],[data-act="next"]').forEach((b) => { b.hidden = on; });
      seek.style.pointerEvents = on ? 'none' : '';
    },
    play() { bigPlay.hidden = true; bigPlay.dataset.started = '1'; return video.play(); },
    pause() { video.pause(); },
    seek(t) { video.currentTime = t; },
    setLang(label) { const c = choices.find((x) => x.label === label); if (c && c !== current) start(c, true); },
  };

  const wanted = cfg.lang || store.get('ba_lang', '');
  start(choices.find((c) => c.label === wanted) || choices[0], false);
})();
