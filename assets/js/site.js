/* Better Anime — interações do site (sem frameworks). */
(() => {
  'use strict';
  const BA = window.BA || {};
  const $ = (s, el = document) => el.querySelector(s);
  const $$ = (s, el = document) => Array.from(el.querySelectorAll(s));
  const url = (p) => (BA.base || '/').replace(/\/$/, '') + '/' + String(p).replace(/^\//, '');
  const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

  /** Pedido JSON para a API do site (manda o token CSRF). */
  async function api(path, body, method) {
    const opts = { method: method || (body ? 'POST' : 'GET'), headers: { Accept: 'application/json', 'X-CSRF': BA.csrf || '' }, credentials: 'same-origin' };
    if (body) { opts.headers['Content-Type'] = 'application/json'; opts.body = JSON.stringify(body); }
    const res = await fetch(url(path), opts);
    let data = null;
    try { data = await res.json(); } catch (_) { /* sem JSON */ }
    if (!res.ok) {
      const err = new Error((data && data.error) || 'Não deu certo agora. Tente de novo.');
      err.status = res.status;
      throw err;
    }
    return data;
  }

  function toast(msg, type) {
    const box = $('.toasts');
    if (!box) return;
    const t = document.createElement('div');
    t.className = 'toast ' + (type || '');
    t.textContent = msg;
    box.appendChild(t);
    setTimeout(() => t.remove(), 4200);
  }

  function needLogin() {
    toast('Entre na sua conta para continuar.');
    setTimeout(() => { location.href = url('/login?next=' + encodeURIComponent(location.pathname + location.search)); }, 700);
  }

  window.BAapi = api;
  window.BAtoast = toast;
  window.BAesc = esc;
  window.BAneedLogin = needLogin;

  // ---------- menus ----------
  document.addEventListener('click', (e) => {
    const t = e.target.closest('[data-drop]');
    $$('.drop.open').forEach((d) => { if (!t || d !== t.closest('.drop')) d.classList.remove('open'); });
    if (t) { e.preventDefault(); t.closest('.drop').classList.toggle('open'); }
  });
  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') {
      $$('.drop.open').forEach((d) => d.classList.remove('open'));
      $$('.modal.open').forEach(closeModal);
    }
  });
  $$('[data-toggle]').forEach((b) => b.addEventListener('click', () => {
    const el = $(b.dataset.toggle);
    if (el) { el.classList.toggle('open'); b.setAttribute('aria-expanded', el.classList.contains('open')); }
  }));

  // ---------- janelas ----------
  function openModal(m) { if (m) { m.classList.add('open'); const f = $('input,select,textarea,button:not(.modal-close)', m); if (f) setTimeout(() => f.focus(), 50); } }
  function closeModal(m) {
    m.classList.remove('open');
    if (m.id === 'app-popup') document.cookie = 'ba_popup=1; max-age=' + 86400 * 7 + '; path=/; samesite=lax';
  }
  document.addEventListener('click', (e) => {
    const o = e.target.closest('[data-open]');
    if (o) { e.preventDefault(); openModal($(o.dataset.open)); return; }
    const c = e.target.closest('[data-close]');
    if (c) { closeModal(c.closest('.modal')); return; }
    if (e.target.classList && e.target.classList.contains('modal')) closeModal(e.target);
  });
  $$('[data-auto-open]').forEach((m) => setTimeout(() => openModal(m), 1200));
  window.BAopenModal = openModal;

  // ---------- confirmação ----------
  document.addEventListener('submit', (e) => {
    const f = e.target.closest('[data-confirm]');
    if (f && !confirm(f.dataset.confirm)) e.preventDefault();
  });

  // ---------- busca com sugestões ----------
  $$('[data-search]').forEach((form) => {
    const input = $('input', form);
    const box = $('.suggest', form);
    let timer = 0;
    let last = '';
    let active = -1;
    const hide = () => { box.classList.add('hidden'); active = -1; };
    input.addEventListener('input', () => {
      clearTimeout(timer);
      const q = input.value.trim();
      if (q.length < 2) { hide(); return; }
      timer = setTimeout(async () => {
        if (q === last) return;
        last = q;
        try {
          const r = await api('/api/search?q=' + encodeURIComponent(q));
          if (input.value.trim() !== q) return;
          box.innerHTML = r.data.length
            ? r.data.map((it) => `<a href="${url('/anime/' + encodeURIComponent(it.id))}">${it.image ? `<img src="${esc(it.image)}" alt="">` : ''}<span class="grow"><span class="truncate" style="display:block">${esc(it.title)}</span><span class="small muted">${esc(it.meta)}</span></span></a>`).join('') + `<a class="more" href="${url('/busca?q=' + encodeURIComponent(q))}">Ver todos os resultados</a>`
            : '<p class="muted small" style="padding:12px">Nada encontrado.</p>';
          box.classList.remove('hidden');
        } catch (_) { hide(); }
      }, 250);
    });
    input.addEventListener('keydown', (e) => {
      const links = $$('a', box);
      if (box.classList.contains('hidden') || !links.length) return;
      if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
        e.preventDefault();
        active = (active + (e.key === 'ArrowDown' ? 1 : -1) + links.length) % links.length;
        links.forEach((l, i) => l.classList.toggle('on', i === active));
      } else if (e.key === 'Enter' && active >= 0) {
        e.preventDefault();
        location.href = links[active].href;
      }
    });
    document.addEventListener('click', (e) => { if (!form.contains(e.target)) hide(); });
  });

  // ---------- favoritos e completos ----------
  document.addEventListener('click', async (e) => {
    const b = e.target.closest('[data-fav],[data-done]');
    if (!b) return;
    e.preventDefault();
    if (!BA.logged) { needLogin(); return; }
    const list = b.hasAttribute('data-done') ? 'done' : 'fav';
    const id = b.dataset.fav || b.dataset.done;
    b.disabled = true;
    try {
      const r = await api('/api/favorite', { anime_id: id, list, title: b.dataset.title || '', image: b.dataset.image || '' });
      if (b.hasAttribute('data-remove-card')) { b.closest('.card').remove(); return; }
      $$(list === 'fav' ? `[data-fav="${CSS.escape(id)}"]` : `[data-done="${CSS.escape(id)}"]`).forEach((x) => {
        x.classList.toggle('on', r.on);
        x.setAttribute('aria-pressed', r.on);
        const span = $('span', x);
        if (span) span.textContent = list === 'fav' ? (r.on ? 'Na minha lista' : 'Minha lista') : (r.on ? 'Completo' : 'Marcar completo');
        const svg = $('svg', x);
        if (svg && list === 'fav') svg.outerHTML = r.on ? '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M12 20s-7-4.4-9.2-9A5 5 0 0 1 12 5.6 5 5 0 0 1 21.2 11C19 15.6 12 20 12 20z"/></svg>' : '<svg class="ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true"><path d="M12 20s-7-4.4-9.2-9A5 5 0 0 1 12 5.6 5 5 0 0 1 21.2 11C19 15.6 12 20 12 20z"/></svg>';
      });
      toast(list === 'fav' ? (r.on ? 'Na sua lista ❤️' : 'Saiu da sua lista') : (r.on ? 'Marcado como completo' : 'Desmarcado'), 'success');
    } catch (err) {
      if (err.status === 401) needLogin(); else toast(err.message, 'error');
    } finally { b.disabled = false; }
  });

  document.addEventListener('click', async (e) => {
    const b = e.target.closest('[data-hide-continue]');
    if (!b) return;
    e.preventDefault();
    try {
      await api('/api/continue/hide', { anime_id: b.dataset.hideContinue });
      b.closest('[data-continue]').remove();
    } catch (err) { toast(err.message, 'error'); }
  });

  // ---------- compartilhar e copiar ----------
  document.addEventListener('click', async (e) => {
    const s = e.target.closest('[data-share]');
    const c = e.target.closest('[data-copy]');
    if (!s && !c) return;
    const link = (s || c).dataset.share || (s || c).dataset.copy;
    if (s && navigator.share) {
      try { await navigator.share({ title: s.dataset.shareTitle || document.title, url: link }); return; } catch (_) { return; }
    }
    try { await navigator.clipboard.writeText(link); toast('Link copiado!', 'success'); } catch (_) { prompt('Copie o link:', link); }
  });

  // ---------- destaques: toque no celular abre o painel ----------
  $$('[data-hero]').forEach((card) => card.addEventListener('click', (e) => {
    if (window.matchMedia('(hover: hover)').matches || e.target.closest('a')) return;
    $$('[data-hero]').forEach((c) => c.classList.toggle('on', c === card && !card.classList.contains('on')));
  }));

  // ---------- setas das fileiras ----------
  document.addEventListener('click', (e) => {
    const b = e.target.closest('[data-scroll]');
    if (!b) return;
    const row = $('.row-scroll', b.closest('.row-wrap'));
    row.scrollBy({ left: row.clientWidth * 0.9 * Number(b.dataset.scroll), behavior: 'smooth' });
  });

  // ---------- filtros (enviam ao trocar) ----------
  $$('[data-autosubmit] select').forEach((s) => s.addEventListener('change', () => s.form.submit()));

  // ---------- sinopse "ler mais" ----------
  $$('[data-unclamp]').forEach((b) => {
    const p = b.previousElementSibling;
    if (p && p.scrollHeight <= p.clientHeight + 4) { b.remove(); return; }
    b.addEventListener('click', () => { p.classList.toggle('clamp'); b.textContent = p.classList.contains('clamp') ? 'Ler mais' : 'Ler menos'; });
  });

  // ---------- episódios: temporada, procurar, ordem ----------
  $$('[data-episodes]').forEach((sec) => {
    const list = $('[data-ep-list]', sec);
    const items = $$('.ep', list);
    let season = ($('[data-season-tab].on', sec) || {}).dataset?.seasonTab || null;
    const filter = $('[data-ep-filter]', sec);
    const apply = () => {
      const q = (filter && filter.value.trim()) || '';
      items.forEach((it) => {
        const okS = !season || q !== '' || it.dataset.season === season;
        const okQ = q === '' || it.dataset.num === q || it.textContent.toLowerCase().includes(q.toLowerCase());
        it.hidden = !(okS && okQ);
      });
    };
    $$('[data-season-tab]', sec).forEach((t) => t.addEventListener('click', () => {
      season = t.dataset.seasonTab;
      $$('[data-season-tab]', sec).forEach((x) => x.classList.toggle('on', x === t));
      apply();
    }));
    if (filter) filter.addEventListener('input', apply);
    const sort = $('[data-ep-sort]', sec);
    if (sort) sort.addEventListener('click', () => { items.reverse().forEach((it) => list.appendChild(it)); items.reverse(); });
  });

  // ---------- calendário ----------
  $$('[data-calendar]').forEach(async (box) => {
    const days = ['Dom', 'Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb'];
    const today = new Date().getDay();
    let data = [];
    const draw = (day) => {
      const list = data.filter((a) => new Date(a.date + 'T12:00:00').getDay() === day).sort((a, b) => (a.time || '').localeCompare(b.time || ''));
      box.innerHTML = `<div class="tabs no-scrollbar" role="tablist">${days.map((d, i) => `<button type="button" role="tab" data-day="${i}" class="${i === day ? 'on' : ''}" aria-selected="${i === day}">${d}${i === today ? ' <small style="opacity:.8">hoje</small>' : ''}</button>`).join('')}</div>`
        + (list.length ? `<div class="cal-list">${list.map((a) => `<a class="cal-item" href="${url('/anime/' + encodeURIComponent(a.id))}">${a.image ? `<img src="${esc(a.image)}" alt="" loading="lazy">` : '<span class="ph"></span>'}<span class="grow"><b class="truncate" style="display:block">${esc(a.title)}</b><span class="small muted">${a.new_season ? 'Nova temporada' : 'Episódio novo'}</span></span><span class="time-pill">${esc(a.time || '--:--')}</span></a>`).join('')}</div>` : '<p class="muted" style="padding:18px">Nenhum lançamento neste dia.</p>');
      $$('[data-day]', box).forEach((b) => b.addEventListener('click', () => draw(Number(b.dataset.day))));
    };
    const load = async () => {
      try { data = (await api('/api/releases')).data; draw(today); }
      catch (_) {
        box.innerHTML = '<p class="muted" style="padding:18px">O calendário não respondeu agora. <button type="button" class="btn btn-primary btn-sm" data-retry>Tentar de novo</button></p>';
        $('[data-retry]', box).addEventListener('click', load);
      }
    };
    if ('IntersectionObserver' in window) {
      const io = new IntersectionObserver((en) => { if (en[0].isIntersecting) { io.disconnect(); load(); } }, { rootMargin: '200px' });
      io.observe(box);
    } else load();
  });

  // ---------- avisos (sino) ----------
  $$('[data-notif]').forEach((b) => b.addEventListener('click', async () => {
    const box = $('[data-notif-list]', b.closest('.drop'));
    if (box.dataset.loaded) return;
    try {
      const r = await api('/api/notifications');
      box.dataset.loaded = '1';
      const dot = $('.badge-dot', b);
      if (dot) dot.remove();
      box.innerHTML = (r.data.length ? r.data.map((n) => `<${n.link ? `a href="${esc(n.link)}"` : 'div style="padding:9px 10px"'}><span><b>${esc(n.about)}</b><br><span class="small muted">${esc(n.message)}</span><br><small class="muted">${esc(n.ago)}</small></span></${n.link ? 'a' : 'div'}>`).join('') : '<p class="label">Nenhum aviso.</p>')
        + `<hr><a href="${url('/avisos')}" style="justify-content:center">Ver todos</a>`;
    } catch (_) { box.innerHTML = '<p class="label">Não foi possível abrir os avisos.</p>'; }
  }));

  // ---------- comentários ----------
  const commentsBox = $('[data-comments]');
  $$('[data-comment-form]').forEach((form) => form.addEventListener('submit', async (e) => {
    e.preventDefault();
    const btn = $('button', form);
    btn.disabled = true;
    try {
      const r = await api('/api/comments', { key: form.dataset.key, anime_id: form.dataset.anime, body: form.body.value, spoiler: form.spoiler && form.spoiler.checked, parent: form.dataset.parent ? Number(form.dataset.parent) : undefined });
      if (commentsBox) commentsBox.innerHTML = r.html;
      if (form.dataset.parent) form.remove(); else form.reset();
      toast('Comentário publicado!', 'success');
    } catch (err) { toast(err.message, 'error'); } finally { btn.disabled = false; }
  }));
  document.addEventListener('click', async (e) => {
    const sp = e.target.closest('[data-spoiler]');
    if (sp) { sp.classList.remove('spoiler'); sp.removeAttribute('data-spoiler'); return; }
    const like = e.target.closest('[data-like]');
    if (like) {
      if (!BA.logged) { needLogin(); return; }
      try {
        const r = await api('/api/comments/' + like.dataset.like + '/like', {});
        like.classList.toggle('on', r.liked);
        $('span', like).textContent = r.count || '';
      } catch (err) { toast(err.message, 'error'); }
      return;
    }
    const del = e.target.closest('[data-del-comment]');
    if (del) {
      if (!confirm('Apagar este comentário?')) return;
      try { await api('/api/comments/' + del.dataset.delComment + '/delete', {}); del.closest('.comment').remove(); } catch (err) { toast(err.message, 'error'); }
      return;
    }
    const rep = e.target.closest('[data-reply]');
    if (rep) {
      const holder = rep.closest('.grow');
      if ($('form', holder)) return;
      const main = $('[data-comment-form]');
      const f = document.createElement('form');
      f.className = 'comment-form';
      f.style.marginTop = '8px';
      f.dataset.key = main.dataset.key;
      f.dataset.anime = main.dataset.anime;
      f.dataset.parent = rep.dataset.reply;
      f.innerHTML = '<textarea name="body" maxlength="1000" placeholder="Sua resposta..." required style="min-height:60px"></textarea><div class="row" style="justify-content:flex-end;margin-top:6px"><button class="btn btn-primary btn-sm">Responder</button></div>';
      holder.appendChild(f);
      f.body.focus();
      f.addEventListener('submit', async (ev) => {
        ev.preventDefault();
        try { const r = await api('/api/comments', { key: f.dataset.key, anime_id: f.dataset.anime, body: f.body.value, parent: Number(f.dataset.parent) }); commentsBox.innerHTML = r.html; }
        catch (err) { toast(err.message, 'error'); }
      });
    }
  });

  // ---------- nota do episódio ----------
  $$('[data-rating]').forEach((box) => box.addEventListener('click', async (e) => {
    const b = e.target.closest('[data-star]');
    if (!b) return;
    if (!BA.logged) { needLogin(); return; }
    const n = Number(b.dataset.star);
    try {
      await api('/api/rating', { key: box.dataset.rating, anime_id: box.dataset.anime, anime_title: box.dataset.animeTitle, rating: n });
      $$('[data-star]', box).forEach((s) => s.classList.toggle('on', Number(s.dataset.star) <= n));
      toast('Obrigado pela nota!', 'success');
    } catch (err) { toast(err.message, 'error'); }
  }));

  // ---------- problema no vídeo ----------
  $$('[data-report]').forEach((f) => f.addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
      await api('/api/report', { key: f.dataset.key, anime_id: f.dataset.anime, anime_title: f.dataset.animeTitle, label: f.dataset.label, reason: f.reason.value, details: f.details.value });
      f.closest('.modal').classList.remove('open');
      f.reset();
      toast('Aviso enviado. A equipe vai olhar. Obrigado!', 'success');
    } catch (err) { toast(err.message, 'error'); }
  }));

  // ---------- criar sala ----------
  $$('[data-room-create]').forEach((f) => f.addEventListener('submit', async (e) => {
    e.preventDefault();
    const p = JSON.parse(f.dataset.payload);
    p.title = f.title.value;
    p.is_public = f.is_public.checked;
    p.lang = (window.BAplayer && window.BAplayer.lang) || '';
    try { const r = await api('/api/rooms', p); location.href = r.url; } catch (err) { toast(err.message, 'error'); }
  }));

  // ---------- seguir, bloquear, denunciar ----------
  document.addEventListener('click', async (e) => {
    const f = e.target.closest('[data-follow]');
    if (f) {
      try {
        const r = await api('/api/follow/' + f.dataset.follow, {});
        f.textContent = r.following ? 'Seguindo' : 'Seguir';
        f.classList.toggle('btn-primary', !r.following);
        f.classList.toggle('btn-ghost', r.following);
      } catch (err) { toast(err.message, 'error'); }
      return;
    }
    const b = e.target.closest('[data-block]');
    if (b && confirm('Bloquear? Vocês deixam de se seguir e você não vê mais os comentários dessa pessoa.')) {
      try { await api('/api/block/' + b.dataset.block, {}); toast('Bloqueado.', 'success'); setTimeout(() => location.reload(), 600); } catch (err) { toast(err.message, 'error'); }
    }
  });
  $$('[data-user-report]').forEach((f) => f.addEventListener('submit', async (e) => {
    e.preventDefault();
    try { await api('/api/user-report/' + f.dataset.userReport, { reason: f.reason.value, details: f.details.value }); f.closest('.modal').classList.remove('open'); toast('Denúncia enviada.', 'success'); }
    catch (err) { toast(err.message, 'error'); }
  }));

  // ---------- escolher foto e banner ----------
  document.addEventListener('click', (e) => {
    const a = e.target.closest('[data-avatar]');
    if (a) {
      const form = a.closest('form');
      form.avatar_url.value = a.dataset.avatar;
      $$('[data-avatar]', form).forEach((x) => x.classList.toggle('on', x === a));
      return;
    }
    const bn = e.target.closest('[data-banner]');
    if (bn) {
      const form = bn.closest('form');
      form.banner_url.value = bn.dataset.banner;
      $$('[data-banner]', form).forEach((x) => { x.style.outline = x === bn ? '3px solid var(--ba)' : ''; });
    }
  });

  // ---------- perfil com PIN ----------
  $$('[data-pick-form]').forEach((f) => f.addEventListener('submit', (e) => {
    if (!$('[data-needs-pin]', f) || f.pin.value) return;
    const pin = prompt('Digite o PIN de 4 números deste perfil:');
    if (!pin) { e.preventDefault(); return; }
    f.pin.value = pin;
  }));

  // ---------- mostrar senha ----------
  document.addEventListener('click', (e) => {
    const b = e.target.closest('[data-show-pass]');
    if (!b) return;
    const i = b.previousElementSibling;
    i.type = i.type === 'password' ? 'text' : 'password';
    b.textContent = i.type === 'password' ? 'Mostrar' : 'Esconder';
  });

  // ---------- avisos que somem ----------
  $$('.flashes .flash').forEach((f) => setTimeout(() => f.remove(), 6000));

  // ---------- neve ----------
  const snow = $('canvas.snow');
  if (snow && !window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
    const ctx = snow.getContext('2d');
    const n = Math.min(150, Number(snow.dataset.amount) || 40);
    let w = 0; let h = 0;
    const resize = () => { w = snow.width = innerWidth; h = snow.height = innerHeight; };
    resize();
    addEventListener('resize', resize);
    const flakes = Array.from({ length: n }, () => ({ x: Math.random() * w, y: Math.random() * h, r: 1 + Math.random() * 2.5, s: 0.3 + Math.random() * 1, d: Math.random() * 2 * Math.PI }));
    const tick = () => {
      if (document.hidden) { requestAnimationFrame(tick); return; }
      ctx.clearRect(0, 0, w, h);
      ctx.fillStyle = 'rgba(255,255,255,.8)';
      for (const f of flakes) {
        f.y += f.s; f.d += 0.01; f.x += Math.sin(f.d) * 0.4;
        if (f.y > h) { f.y = -5; f.x = Math.random() * w; }
        ctx.beginPath(); ctx.arc(f.x, f.y, f.r, 0, Math.PI * 2); ctx.fill();
      }
      requestAnimationFrame(tick);
    };
    tick();
  }
})();
