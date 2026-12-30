/* Better Anime — sala "Assistir junto": o dono manda o estado, quem entra segue. Chat a cada ~1,5 s. */
(() => {
  'use strict';
  const root = document.querySelector('[data-player]');
  const cfgEl = root && root.querySelector('[data-player-config]');
  if (!cfgEl) return;
  const cfg = JSON.parse(cfgEl.textContent);
  const api = window.BAapi;
  const esc = window.BAesc;
  const toast = window.BAtoast;
  const BA = window.BA || {};
  const msgs = document.querySelector('[data-msgs]');
  const members = document.querySelector('[data-members]');
  const status = document.querySelector('[data-room-status]');
  let after = 0;
  let closed = false;
  let lastSent = 0;
  let joined = cfg.owner;
  let episode = cfg.episodeId;

  const ready = () => window.BAplayer && window.BAplayer.video;
  const wait = setInterval(() => {
    if (!ready()) return;
    clearInterval(wait);
    const p = window.BAplayer;
    const v = p.video;
    if (cfg.owner) {
      const send = (extra) => {
        lastSent = Date.now();
        api('/api/rooms/' + cfg.roomId + '/state', Object.assign({ playing: !v.paused, position: v.currentTime, lang: p.lang }, extra || {})).catch((e) => { if (e.status === 410) end(); });
      };
      ['play', 'pause', 'seeked', 'ratechange'].forEach((ev) => v.addEventListener(ev, () => send()));
      setInterval(() => { if (Date.now() - lastSent > 5000) send(); }, 2500);
      const sel = document.querySelector('[data-room-episode]');
      if (sel) sel.addEventListener('change', async () => {
        const label = sel.options[sel.selectedIndex].text;
        await api('/api/rooms/' + cfg.roomId + '/state', { playing: false, position: 0, episode_id: sel.value, episode_label: label, lang: p.lang });
        location.reload();
      });
      const close = document.querySelector('[data-room-close]');
      if (close) close.addEventListener('click', async () => {
        if (!confirm('Fechar a sala para todo mundo?')) return;
        await api('/api/rooms/' + cfg.roomId + '/close', {});
        location.href = (BA.base || '/') + 'salas';
      });
    } else {
      p.lock(true);
      // O navegador só deixa tocar com som depois de um toque: o botão grande entra na sessão.
      const big = root.querySelector('.big-play');
      if (big) big.addEventListener('click', () => { joined = true; });
    }
  }, 100);

  function sync(state) {
    if (cfg.owner || !ready()) return;
    if (state.episode_id !== episode) { location.reload(); return; }
    const p = window.BAplayer;
    const v = p.video;
    if (state.lang && state.lang !== p.lang) p.setLang(state.lang);
    if (!joined) { if (status) status.textContent = ' Toque no play para entrar no mesmo ponto.'; return; }
    if (status) status.textContent = '';
    const target = state.position;
    if (Math.abs(v.currentTime - target) > 2.5 && v.readyState > 0) p.seek(target);
    if (state.playing && v.paused) p.play().catch(() => {});
    if (!state.playing && !v.paused) p.pause();
  }

  function addMsg(m) {
    const div = document.createElement('div');
    if (m.kind === 'sistema') {
      div.className = 'chat-msg sys';
      div.textContent = m.body;
    } else {
      div.className = 'chat-msg';
      div.innerHTML = (m.user.avatar ? `<img class="avatar sm" src="${esc(m.user.avatar)}" alt="">` : `<span class="avatar sm avatar-empty">${esc((m.user.name || '?')[0])}</span>`)
        + `<div class="b"><p class="n">${esc(m.user.name)}</p><p>${esc(m.body)}</p></div>`;
    }
    const atBottom = msgs.scrollHeight - msgs.scrollTop - msgs.clientHeight < 60;
    msgs.appendChild(div);
    if (atBottom) msgs.scrollTop = msgs.scrollHeight;
  }

  function end() {
    if (closed) return;
    closed = true;
    toast('A sala foi fechada pelo dono.');
    if (status) status.textContent = ' Sala fechada.';
  }

  async function poll() {
    if (closed) return;
    try {
      const r = await api('/api/rooms/' + cfg.roomId + '/poll?after=' + after);
      r.messages.forEach((m) => { addMsg(m); after = Math.max(after, m.id); });
      members.innerHTML = r.members.map((u) => `<span title="${esc(u.name)}">${u.avatar ? `<img class="avatar sm" src="${esc(u.avatar)}" alt="${esc(u.name)}">` : `<span class="avatar sm avatar-empty">${esc((u.name || '?')[0])}</span>`}</span>`).join('') + `<span class="small muted" style="align-self:center;white-space:nowrap">${r.members.length} na sala${r.owner_online ? '' : ' · dono fora'}</span>`;
      sync(r.state);
    } catch (e) {
      if (e.status === 410) { end(); return; }
    }
    setTimeout(poll, document.hidden ? 5000 : 1500);
  }
  poll();

  const form = document.querySelector('[data-chat-form]');
  if (form) form.addEventListener('submit', async (e) => {
    e.preventDefault();
    const body = form.body.value.trim();
    if (!body) return;
    form.body.value = '';
    try { await api('/api/rooms/' + cfg.roomId + '/say', { body }); } catch (err) { toast(err.message, 'error'); form.body.value = body; }
  });
})();
