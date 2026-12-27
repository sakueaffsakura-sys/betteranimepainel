// Obras: players próprios, navegar e analisar, tela de detalhes da obra.
// ---------- Mídias (players próprios) ----------
const API = SUPABASE_URL + "/functions/v1/anime-api";
const api = async (path, params = {}) => {
  const u = new URL(API); u.searchParams.set("path", path);
  for (const [k, v] of Object.entries(params)) if (v !== undefined && v !== "") u.searchParams.set(k, v);
  const r = await fetch(u); if (!r.ok) throw new Error(r.status === 404 ? "Não encontrado na API" : r.status === 403 || r.status >= 500 ? "A API de catálogo está fora do ar agora (o servidor dela está recusando os pedidos). Tente de novo mais tarde; obras próprias e players salvos continuam funcionando." : "API respondeu " + r.status);
  return r.json();
};
const titleOf = t => (t && (t.BR || t.US || t.JP)) || "Sem título";
const pad2 = n => String(n).padStart(2, "0");
const AUD = { legendado: "Legendado", dublado: "Dublado" };
let media = [], mAnime = null, mEps = [], mStatus = {}, mPage = 0, mEditing = null;
const M_PAGE = 40;

async function loadMedia(){ loadedAt.media = Date.now();
  const { data, error } = await sb.from("episode_media").select("*").order("updated_at", { ascending: false }).limit(500);
  if (error) return toast(error.message, "err");
  media = data || []; renderMedia(); if (mAnime) renderEps();
  loadPcFolders();
}
let mlPage = 0; const ML_PAGE = 30;
const shortUrl = u => { try { const x = new URL(u); const f = x.pathname.split("/").filter(Boolean).pop() || ""; return x.hostname.replace(/^www\./, "") + (f ? " / " + (f.length > 28 ? f.slice(0, 26) + "…" : f) : ""); } catch { return u; } };
window.mlGo = i => { mlPage = i; renderMedia(); };
function renderMedia(){
  const q = $("mFilter").value.toLowerCase();
  const list = media.filter(m => !q || (m.anime_title + " " + m.url + " " + m.note).toLowerCase().includes(q));
  const pages = Math.max(1, Math.ceil(list.length / ML_PAGE)); mlPage = Math.min(mlPage, pages - 1);
  $("mlPager").innerHTML = pages > 1 ? `<button class="btn g s" ${mlPage ? "" : "disabled"} onclick="mlGo(${mlPage - 1})">‹ Anterior</button><span>Página ${mlPage + 1} de ${pages} · ${list.length} players</span><button class="btn g s" ${mlPage < pages - 1 ? "" : "disabled"} onclick="mlGo(${mlPage + 1})">Próxima ›</button>` : (list.length ? `<span>${list.length} players</span>` : "");
  $("mBody").innerHTML = list.slice(mlPage * ML_PAGE, (mlPage + 1) * ML_PAGE).map(m => `<tr>
    <td><a href="#" onclick="openObra('${esc(m.anime_id)}');return false">${esc(m.anime_title || m.anime_id)}</a><div class="mono">/anime/${esc(m.anime_id)}</div></td>
    <td style="white-space:nowrap">T${m.season} · Ep ${pad2(m.number)}</td><td>${AUD[m.audio] || esc(m.audio)}</td>
    <td><span class="tag ${m.kind === "embed" ? "adm" : "t-ok"}">${kindName(m.kind)}</span></td>
    <td class="mono" style="max-width:220px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap" title="${esc(m.url)}">${esc(m.kind === "partner" ? "(link pedido na hora do play)" : shortUrl(m.url))}</td>
    <td style="white-space:nowrap;text-align:right"><button class="btn g s" onclick="editMedia(${m.id})">Editar</button><button class="btn r s" onclick="delMedia(${m.id})">Apagar</button></td></tr>`).join("")
    || '<tr><td colspan="6" class="empty">Nenhum player salvo ainda.</td></tr>';
}
$("mFilter").oninput = () => { mlPage = 0; renderMedia(); };

$("mSearch").onclick = async () => {
  const q = $("mQ").value.trim(); if (!q) return toast("Digite o nome da obra");
  const box = $("mResults"); box.innerHTML = '<p class="note">Procurando…</p>';
  try {
    const r = await api("/animes/pesquisar", { q });
    const list = r.data || [];
    bItems = list.slice(0, 24); renderBrowse();
    if (!bItems.length) box.innerHTML = '<p class="note">Nada encontrado.</p>';
  } catch (e) {
    // API fora do ar: procura nas obras que já têm player salvo e nas obras próprias.
    const f = x => String(x || "").normalize("NFD").replace(/\p{M}/gu, "").toLowerCase();
    const seen = new Map();
    for (const m of media) if (f(m.anime_title).includes(f(q)) && !seen.has(m.anime_id)) seen.set(m.anime_id, { id: m.anime_id, titles: { BR: m.anime_title } });
    for (const c of customs) if (f(c.title).includes(f(q)) && !seen.has(c.id)) seen.set(c.id, { id: c.id, titles: { BR: c.title }, poster_src: c.poster_url });
    bItems = [...seen.values()].slice(0, 24);
    if (bItems.length) { renderBrowse(); box.insertAdjacentHTML("afterbegin", `<p class="note" style="grid-column:1/-1">${esc(e.message)} Mostrando as obras que já têm player salvo.</p>`); }
    else box.innerHTML = `<p class="note">${esc(e.message)}</p>`;
  }
};
$("mQ").onkeydown = e => { if (e.key === "Enter") $("mSearch").click(); };

// Episódio sem player = a API não traz nenhum stream online com link https.
async function streamsOf(epId){
  try {
    const r = await api("/episode/" + epId);
    return (r.data?.streams || []).filter(s => !s.is_offline && String(s.url || "").startsWith("https://")).map(s => String(s.audio || "").toLowerCase());
  } catch { return null; }
}
async function pool(items, n, fn){ let i = 0; await Promise.all(Array.from({ length: n }, async () => { while (i < items.length) { const it = items[i++]; await fn(it); } })); }

$("mScan").onclick = async () => {
  const box = $("mResults"); box.innerHTML = '<p class="note">Verificando os últimos lançamentos…</p>';
  try {
    const h = await api("/home");
    const items = ((h.data?.carousels || []).find(c => c.key === "new-episodes")?.items || []).slice(0, 30);
    const missing = [];
    await pool(items, 4, async it => { const st = await streamsOf(it.id); if (st && st.length === 0) missing.push(it); });
    if (!missing.length) { box.innerHTML = '<p class="note">Todos os últimos lançamentos têm player na API.</p>'; return; }
    const det = await Promise.all(missing.map(async it => { try { const e = await api("/episode/" + it.id); return { it, anime: e.data?.anime }; } catch { return { it, anime: null }; } }));
    box.innerHTML = det.map(({ it, anime }) => `<div class="scan card" style="margin:0"><img src="${esc(it.poster_src || anime?.poster_src || "")}" alt=""><div style="flex:1"><b>${esc(titleOf(it.titles || anime?.titles))}</b><div class="mono">Episódio ${pad2(it.number || 0)} · sem player na API</div></div>${anime ? `<button class="btn g s" onclick="openAnime('${esc(anime.id)}')">Abrir obra</button>` : ""}</div>`).join("");
  } catch (e) { box.innerHTML = `<p class="note">${esc(e.message)}</p>`; }
};

// ---------- Navegar e analisar (status de player por obra) ----------
let bItems = [], bLast = 1;
const aStat = {}; // id -> "ok" | "no" | "part" | "blk" | "wait"
const ST_TXT = { ok: "Com player", no: "Sem player", part: "Parcial", blk: "Bloqueada", wait: "Analisando…" };
function renderBrowse(){
  const only = $("bOnlyNo").checked;
  const list = bItems.filter(a => !only || ["no", "part"].includes(aStat[a.id]));
  $("mResults").innerHTML = list.map(a => {
    const st = aStat[a.id];
    return `<button onclick="openObra('${esc(a.id)}')">${st ? `<em class="st ${st}">${ST_TXT[st]}</em>` : ""}<img src="${esc(tmdbSmall(a.poster_src || a.poster_url || ""))}" loading="lazy" alt=""><span>${esc(a.title || titleOf(a.titles))}${a.audio ? " · " + esc(a.audio) : ""}</span></button>`;
  }).join("") || (only ? '<p class="note">Nenhuma obra sem player nesta página.</p>' : "");
}
const tmdbSmall = u => String(u).replace(/^https:\/\/image\.tmdb\.org\/t\/p\/(?:original|w\d+)\//, "https://image.tmdb.org/t/p/w185/");
$("bOnlyNo").onchange = renderBrowse;
async function browse(){
  const kind = $("bKind").value, page = Math.max(1, Math.round(+$("bPage").value) || 1);
  $("bPage").value = page; $("bNote").textContent = "Carregando…"; $("mResults").innerHTML = "";
  try {
    if (kind === "own") {
      if (!customs.length) await loadCatalog();
      bLast = Math.max(1, Math.ceil(customs.length / 24));
      bItems = customs.slice((page - 1) * 24, page * 24).map(c => ({ id: c.id, title: c.title, poster_src: c.poster_url, audio: c.audio }));
    } else {
      const r = await api(kind === "filmes" ? "/animes/filmes" : "/animes", { page });
      bItems = r.data || []; bLast = r.meta?.last_page || page;
    }
    $("bOf").textContent = `de ${bLast}`; $("bNote").textContent = bItems.length ? "" : "Página vazia.";
    renderBrowse();
  } catch (e) { $("bNote").textContent = e.message; }
}
$("bLoad").onclick = browse;
$("bKind").onchange = () => { $("bPage").value = 1; browse(); };
$("bPrev").onclick = () => { $("bPage").value = Math.max(1, (+$("bPage").value || 1) - 1); browse(); };
$("bNext").onclick = () => { $("bPage").value = Math.min(bLast, (+$("bPage").value || 1) + 1); browse(); };
$("bPage").onkeydown = e => { if (e.key === "Enter") browse(); };

// Analisa só a página aberta: obra com player = primeiro e último episódio tocam (pela API ou por player seu).
$("bAnalyze").onclick = async () => {
  if (!bItems.length) return toast("Abra uma página ou faça uma busca primeiro");
  if (!blocks.length && !customs.length) await loadCatalog();
  const blocked = new Set(blocks.map(b => b.anime_id));
  const ids = bItems.map(a => a.id);
  const { data: rows } = await sb.from("episode_media").select("anime_id,season,number").in("anime_id", ids).limit(20000);
  const mine = {}; for (const m of rows || []) (mine[m.anime_id] ||= new Set()).add(m.season + "-" + m.number);
  bItems.forEach(a => { if (!aStat[a.id] || aStat[a.id] === "wait") aStat[a.id] = "wait"; });
  renderBrowse();
  let done = 0; $("bNote").textContent = `Analisando ${bItems.length} obras…`;
  await pool(bItems, 4, async a => {
    try {
      if (blocked.has(a.id)) { aStat[a.id] = "blk"; return; }
      if (String(a.id).startsWith("ba_")) { aStat[a.id] = mine[a.id]?.size ? "ok" : "no"; return; }
      const d = await api("/anime/" + a.id);
      const eps = (d.data?.episodes || []).slice().sort((x, y) => x.season - y.season || x.number - y.number);
      if (!eps.length) { aStat[a.id] = mine[a.id]?.size ? "ok" : "no"; return; }
      const ends = eps.length === 1 ? [eps[0]] : [eps[0], eps[eps.length - 1]];
      const ok = await Promise.all(ends.map(async e => mine[a.id]?.has(e.season + "-" + e.number) || ((await streamsOf(e.id)) || []).length > 0));
      aStat[a.id] = ok.every(Boolean) ? "ok" : ok.some(Boolean) ? "part" : "no";
    } catch { aStat[a.id] = "no"; }
    finally { done++; $("bNote").textContent = `Analisando… ${done}/${bItems.length}`; renderBrowse(); }
  });
  const c = k => bItems.filter(a => aStat[a.id] === k).length;
  $("bNote").textContent = `Pronto: ${c("ok")} com player · ${c("part")} parcial · ${c("no")} sem player${c("blk") ? ` · ${c("blk")} bloqueada(s)` : ""}. "Parcial" = só o primeiro ou só o último episódio toca.`;
};

// ---------- Tela de detalhes da obra ----------
let oBackTo = "media";
window.openObra = async id => {
  const from = document.querySelector("nav button.on")?.dataset.t;
  if (from && from !== "obra") oBackTo = from;
  go("obra");
  $("pageTitle").textContent = "Obra"; $("crumb").textContent = "Obras / Detalhes";
  $("oTitle").textContent = "Carregando…"; $("oId").textContent = "/anime/" + id; $("oMeta").innerHTML = ""; $("oSyn").textContent = "";
  $("oActions").innerHTML = ""; $("oStats").innerHTML = ""; $("oPoster").removeAttribute("src");
  $("mEpBody").innerHTML = ""; $("mPager").innerHTML = ""; $("mSeason").innerHTML = "";
  if (!blocks.length && !customs.length) await loadCatalog();
  if (!media.length) await loadMedia();
  const own = customs.find(c => c.id === id);
  const blocked = blocks.find(b => b.anime_id === id);
  try {
    let hero = {}, format = "", offline = false;
    if (own) {
      // Obra própria: lida direto do banco (a função do catálogo demora até 1 min para ver obras novas).
      hero = { titles: { BR: own.title, JP: own.title_alt }, poster_src: own.poster_url, synopsis: own.synopsis, genres: own.genres, audio: own.audio, status: own.status, published_at: own.year ? own.year + "-01-01" : "" };
      format = own.format === "movie" ? "movie" : "tv";
      const { data } = await sb.from("episode_media").select("season,number").eq("anime_id", id).limit(5000);
      const uniq = [...new Map((data || []).map(m => [m.season + "-" + m.number, m])).values()];
      mEps = uniq.map(m => ({ id: `${id}_${m.season}_${m.number}`, season: m.season, number: m.number, title: "" })).sort((a, b) => a.season - b.season || a.number - b.number);
    } else if (blocked) {
      hero = { titles: { BR: blocked.title } }; mEps = [];
    } else {
      try {
        const r = await api("/anime/" + id);
        hero = r.data?.hero || {}; format = r.data?.format || "";
        // Filme da API vem sem temporada (null): o app e o site tratam como Temporada 1, o painel também.
        const rawEps = r.data?.episodes || [];
        if (rawEps.length && rawEps.every(e => e.season === null || e.season === undefined) && rawEps.length <= 3) format = format || "movie";
        mEps = rawEps.map(e => ({ ...e, season: Number.isFinite(+e.season) && e.season !== null ? +e.season : 1, number: Number.isFinite(+e.number) && e.number !== null ? +e.number : 1 }))
          .sort((a, b) => a.season - b.season || a.number - b.number);
        for (const m of media.filter(m => m.anime_id === id && !m.episode_id)) {
          const e = mEps.find(e => e.season === m.season && e.number === m.number);
          if (e) sb.from("episode_media").update({ episode_id: e.id }).eq("id", m.id).then(({ error }) => { if (!error) m.episode_id = e.id; });
        }
      } catch (e) {
        // API de catálogo fora do ar: abre com os players já salvos e deixa adicionar episódio à mão.
        const saved = media.filter(m => m.anime_id === id);
        if (!saved.length) throw e;
        offline = true;
        hero = { titles: { BR: saved[0].anime_title || id } };
        const uniq = [...new Map(saved.map(m => [m.season + "-" + m.number, m])).values()];
        mEps = uniq.map(m => ({ id: m.episode_id || `${id}_${m.season}_${m.number}`, season: m.season, number: m.number, title: "" })).sort((a, b) => a.season - b.season || a.number - b.number);
        toast("API de catálogo fora do ar: mostrando só os episódios com player salvo.");
      }
    }
    const movie = format === "movie";
    if (movie && !mEps.length && (own || offline)) mEps = [{ id: `${id}_1_1`, season: 1, number: 1, title: "" }];
    if (movie) mEps = mEps.map(e => ({ ...e, season: 1 }));
    mAnime = { id, title: titleOf(hero.titles), format, own: !!own, offline, movie };
    $("oTitle").textContent = mAnime.title;
    if (hero.poster_src) $("oPoster").src = tmdbSmall(hero.poster_src).replace("/w185/", "/w342/");
    const tag = (t, c = "free") => `<span class="tag ${c}">${esc(t)}</span>`;
    $("oMeta").innerHTML = [
      own ? tag("Obra própria", "vip") : tag("Da API", "free"),
      blocked ? tag("Bloqueada", "exp") : "",
      own && !own.visible ? tag("Oculta", "exp") : "",
      tag(format === "movie" ? "Filme" : "Anime"),
      hero.published_at ? tag(String(hero.published_at).slice(0, 4)) : "",
      hero.audio ? tag(hero.audio) : "",
      hero.status ? tag(hero.status) : "",
      ...(hero.genres || []).slice(0, 5).map(g => tag(typeof g === "string" ? g : g.name || "")),
    ].join("");
    $("oSyn").textContent = hero.synopsis || "";
    // Botões em dois grupos: colocar episódios (o que a equipe mais usa) e cuidar da obra.
    const eid = esc(id);
    const addBtns = [
      (own || offline) && !movie ? `<button class="btn s" onclick="addEpisode()">Adicionar episódio</button>` : "",
      movie ? "" : `<button class="btn s" onclick="openBulk()">Adicionar vários links</button>`,
      `<button class="btn s" onclick="openPcImport()">${movie ? "Pegar do pCloud" : "Importar pasta do pCloud"}</button>`,
    ].join("");
    const objBtns = [
      movie ? "" : `<button class="btn g s" onclick="checkAll()">Verificar todos os episódios</button>`,
      own ? `<button class="btn g s" onclick="editCustom('${eid}')">Editar obra</button><button class="btn g s" onclick="editCustom('${eid}', true)">Atualizar com o TMDB</button><button class="btn g s" onclick="toggleCustom('${eid}').then(() => openObra('${eid}'))">${own.visible ? "Ocultar" : "Mostrar"}</button>` : "",
      blocked ? `<button class="btn s" onclick="unblock('${eid}').then(() => openObra('${eid}'))">Desbloquear</button>`
        : own ? "" : `<button class="btn r s" onclick="quickBlock('${eid}')">Bloquear obra</button>`,
    ].join("");
    $("oActions").innerHTML = `<div class="oact"><span>Colocar episódios</span>${addBtns}</div>` + (objBtns ? `<div class="oact"><span>Obra</span>${objBtns}</div>` : "");
    // Pedido desta obra na fila de envio: marca como feito daqui mesmo.
    $("oQueue").innerHTML = "";
    queueForObra(id, mAnime.title).then(rows => {
      if (mAnime?.id !== id || !rows.length) return;
      $("oQueue").innerHTML = rows.map(r => `<div class="oqueue"><span>Na fila de envio: <b>${esc(r.anime_title)}</b>${r.episodes ? " · " + esc(r.episodes) : ""}${r.status === "fazendo" ? " · fazendo" : ""}</span>
        <button class="btn s" onclick="queueMarkDone(${r.id}).then(ok => ok && this.closest('.oqueue').remove())">Marcar como feito</button></div>`).join("");
    }).catch(() => {});
    mStatus = {}; mPage = 0;
    if (own || offline) for (const e of mEps) mStatus[e.id] = []; // obra própria (ou API fora) não consulta a API
    const seasons = [...new Set(mEps.map(e => e.season))];
    $("mSeason").innerHTML = seasons.map(s => `<option value="${s}">Temporada ${s}</option>`).join("");
    $("mSeasonBox").classList.toggle("hidden", movie);
    $("mAnimeTitle").textContent = movie ? "Filme" : mEps.length ? `Episódios (${mEps.length})` : "Episódios";
    renderEps(); renderStats(); checkPage();
    $("oPc").innerHTML = ""; loadPcFolders();
  } catch (e) { $("oTitle").textContent = e.message; }
};
window.openAnime = id => openObra(id);
$("oBack").onclick = () => go(oBackTo || "media");

function renderStats(){
  if (!mAnime) return;
  const known = mEps.filter(e => e.id in mStatus);
  const has = e => (mStatus[e.id] || []).length > 0 || mineOf(e).length > 0;
  const withP = known.filter(has).length, without = known.length - withP;
  $("oStats").innerHTML = mEps.length
    ? `<span class="tag free">${mEps.length} episódios</span><span class="tag t-ok">${withP} com player</span><span class="tag exp">${without} sem player</span>${known.length < mEps.length ? `<span class="tag free">${mEps.length - known.length} não verificados</span>` : ""}`
    : '<span class="tag free">Nenhum episódio ainda</span>';
}
window.checkAll = async () => {
  const eps = mEps.filter(e => !(e.id in mStatus));
  if (!eps.length) return toast("Todos os episódios já foram verificados");
  let n = 0; $("mCheckNote").textContent = `Verificando ${eps.length} episódios…`;
  await pool(eps, 4, async e => { mStatus[e.id] = await streamsOf(e.id); n++; $("mCheckNote").textContent = `Verificando… ${n}/${eps.length}`; if (n % 8 === 0) { renderEps(); renderStats(); } });
  $("mCheckNote").textContent = ""; renderEps(); renderStats();
};
window.quickBlock = async id => {
  const reason = prompt("Motivo do bloqueio (opcional, só você vê):", "");
  if (reason === null) return;
  const t = mAnime?.title || id;
  const { error } = await sb.from("blocked_animes").upsert({ anime_id: id, title: t.slice(0, 300), titles: [t.slice(0, 300)], reason: reason.slice(0, 300) }, { onConflict: "anime_id" });
  if (error) return toast(error.message, "err");
  toast(`"${t}" bloqueada. Some do app e do site em até 2 minutos.`, "ok");
  await loadCatalog(); openObra(id);
};
window.addEpisode = () => {
  if (!mAnime?.own && !mAnime?.offline) return;
  const last = mEps[mEps.length - 1];
  mEditing = { id: null, anime_id: mAnime.id, anime_title: mAnime.title, newEp: true };
  $("mEpRow").classList.remove("hidden");
  $("mSeasonIn").value = last ? last.season : 1; $("mNumIn").value = mAnime.format === "movie" ? 1 : (last ? last.number + 1 : 1);
  $("mAudio").value = "legendado"; $("mKind").value = "video"; $("mUrl").value = ""; $("mNote").value = "";
  openDlg(`${mAnime.title} · novo episódio`);
};
$("mSeason").onchange = () => { mPage = 0; renderEps(); checkPage(); };
$("mOnlyMissing").onchange = () => renderEps();

const seasonEps = () => mEps.filter(e => String(e.season) === $("mSeason").value);
const pageEps = () => seasonEps().slice(mPage * M_PAGE, (mPage + 1) * M_PAGE);
const mineOf = e => media.filter(m => m.anime_id === mAnime.id && m.season === e.season && m.number === e.number);

async function checkPage(){
  const eps = pageEps().filter(e => !(e.id in mStatus));
  $("mCheckNote").textContent = eps.length ? `Verificando ${eps.length} episódios na API…` : "";
  await pool(eps, 4, async e => { mStatus[e.id] = await streamsOf(e.id); renderEps(); });
  $("mCheckNote").textContent = ""; renderStats();
}
function renderEps(){
  if (!mAnime) return;
  const only = $("mOnlyMissing").checked;
  const rows = pageEps().filter(e => !only || !(e.id in mStatus) || (mStatus[e.id] && mStatus[e.id].length === 0) || mStatus[e.id] === null);
  $("mEpBody").innerHTML = rows.map(e => {
    const st = mStatus[e.id];
    const api = !(e.id in mStatus) ? '<span class="tag free">verificando…</span>' : st === null ? '<span class="tag exp">erro</span>' : st.length ? `<span class="tag t-ok">${st.map(a => AUD[a] || a).join(" + ")}</span>` : '<span class="tag exp">sem player</span>';
    const mine = mineOf(e).map(m => `<span class="tag vip" style="cursor:pointer" title="Editar" onclick="editMedia(${m.id})">${AUD[m.audio]} · ${kindName(m.kind).toLowerCase()} ✎</span><button class="btn r s" style="padding:2px 7px;margin-left:2px" title="Apagar" onclick="delMedia(${m.id})">×</button>`).join(" ") || '<span class="mono">—</span>';
    const apiCell = mAnime.own ? '<span class="mono">—</span>' : api;
    const label = mAnime.movie ? (seasonEps().length > 1 ? `Parte ${e.number}` : "Filme") : `Ep ${pad2(e.number)}`;
    return `<tr><td style="white-space:nowrap">${label}${e.title && e.title !== "Episódio " + e.number ? `<div class="mono">${esc(e.title)}</div>` : ""}</td><td>${apiCell}</td><td>${mine}</td>
      <td style="text-align:right"><button class="btn s" onclick="addMedia('${esc(e.id)}')">Adicionar player</button></td></tr>`;
  }).join("") || '<tr><td colspan="4" class="empty">Nenhum episódio sem player nesta página.</td></tr>';
  const pages = Math.ceil(seasonEps().length / M_PAGE);
  $("mPager").innerHTML = pages > 1 ? Array.from({ length: pages }, (_, i) => `<button class="btn ${i === mPage ? "" : "g"} s" onclick="mGo(${i})">${i * M_PAGE + 1}–${Math.min((i + 1) * M_PAGE, seasonEps().length)}</button>`).join("") : "";
}
window.mGo = i => { mPage = i; renderEps(); checkPage(); };

function openDlg(info){ $("mDlgInfo").textContent = info; $("mDlg").showModal(); }
window.addMedia = epId => {
  const e = mEps.find(x => x.id === epId); if (!e) return;
  const st = mStatus[e.id] || [];
  mEditing = { id: null, anime_id: mAnime.id, anime_title: mAnime.title, season: e.season, number: e.number, episode_id: mAnime.own ? null : e.id };
  $("mEpRow").classList.add("hidden");
  $("mAudio").value = st.includes("legendado") && !st.includes("dublado") ? "dublado" : "legendado";
  $("mKind").value = "video"; $("mUrl").value = ""; $("mNote").value = "";
  openDlg(mAnime.movie ? `${mAnime.title} · Filme` : `${mAnime.title} · Temporada ${e.season} · Episódio ${pad2(e.number)}`);
};
window.editMedia = id => {
  const m = media.find(x => x.id === id); if (!m) return;
  mEditing = { ...m };
  $("mEpRow").classList.add("hidden");
  $("mAudio").value = m.audio; $("mKind").value = m.kind; $("mUrl").value = m.url; $("mNote").value = m.note || "";
  openDlg(mAnime?.movie && m.anime_id === mAnime.id ? `${m.anime_title || m.anime_id} · Filme` : `${m.anime_title || m.anime_id} · Temporada ${m.season} · Episódio ${pad2(m.number)}`);
};
window.delMedia = async id => {
  if (!confirm("Apagar este player? O episódio volta a usar só a API.")) return;
  const { error } = await sb.from("episode_media").delete().eq("id", id);
  if (error) return toast(error.message, "err");
  toast("Player apagado", "ok"); await loadMedia();
  if (mAnime?.own && !$("t-obra").classList.contains("hidden")) openObra(mAnime.id); else { renderEps(); renderStats(); }
};
$("mUrl").oninput = () => { const v = $("mUrl").value.trim().toLowerCase(); if (pcRef(v)) $("mKind").value = "pcloud"; else if (/\.(mp4|m3u8|webm)(\?|$)/.test(v)) $("mKind").value = "video"; };
$("mClose").onclick = () => $("mDlg").close();
$("mTest").onclick = async () => { const v = $("mUrl").value.trim(); if (!v.startsWith("https://")) return toast("O link precisa começar com https://", "err");
  if ($("mKind").value === "pcloud") { try { const r = await pcResolve(v); toast("pCloud OK: " + r.name, "ok"); window.open(r.url, "_blank", "noopener"); } catch (e) { toast(e.message, "err"); } return; }
  window.open(v, "_blank", "noopener"); };
$("mSave").onclick = async () => {
  const url = $("mUrl").value.trim();
  if (!/^https:\/\/[^\s]{6,}$/.test(url) || url.length > 1000) return toast("Cole um link válido começando com https://", "err");
  if ($("mKind").value === "pcloud" && !pcRef(url)) return toast("Link do pCloud inválido: use o link compartilhado (…pcloud.link/publink/show?code=…)", "err");
  if (mEditing.newEp) {
    const sN = Math.round(+$("mSeasonIn").value), nN = Math.round(+$("mNumIn").value);
    if (!(sN >= 1 && sN <= 99) || !(nN >= 0 && nN <= 99999)) return toast("Temporada ou episódio inválido", "err");
    mEditing.season = sN; mEditing.number = nN;
  }
  if (mAnime?.movie && mEditing.anime_id === mAnime.id) mEditing.season = 1;
  const row = { anime_id: mEditing.anime_id, anime_title: (mEditing.anime_title || "").slice(0, 200), season: mEditing.season ?? 1, number: mEditing.number ?? 1,
    episode_id: mEditing.episode_id || null, audio: $("mAudio").value, kind: $("mKind").value, url, note: $("mNote").value.trim().slice(0, 300), updated_at: new Date().toISOString() };
  const q = mEditing.id ? sb.from("episode_media").update(row).eq("id", mEditing.id) : sb.from("episode_media").upsert(row, { onConflict: "anime_id,season,number,audio" });
  const { error } = await q;
  if (error) return toast(error.message, "err");
  $("mDlg").close(); toast("Player salvo. O app e o site já usam este link.", "ok");
  await loadMedia();
  if (mAnime && !$("t-obra").classList.contains("hidden") && mEditing.anime_id === mAnime.id && (mEditing.newEp || mAnime.own)) openObra(mAnime.id);
  else { renderEps(); renderStats(); }
};
