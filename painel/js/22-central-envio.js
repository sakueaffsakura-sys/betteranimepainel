// Central de envio: a tela de quem sobe episódios (uploader e admin).
// Uma busca só (catálogo da API, obras próprias e TMDB), atalhos, a fila de envio e os envios recentes.
let upTmdbFound = [], upQueueRows = [], upSearchSeq = 0;
// "há 5 min" (usa o ago() da visão geral).
const agoTxt = d => { const a = ago(d); return !a || a === "agora" ? a : "há " + a; };
const upCard = (onclick, img, title, sub) => `<button type="button" onclick="${onclick}">${img ? `<img src="${esc(img)}" alt="" loading="lazy">` : '<div class="noimg"></div>'}<span>${esc(title)}${sub ? `<small>${esc(sub)}</small>` : ""}</span></button>`;

async function loadUp(){ loadedAt.up = Date.now();
  const h = new Date().getHours();
  $("upHello").textContent = (h < 12 ? "Bom dia" : h < 18 ? "Boa tarde" : "Boa noite") + ", " + (me?.name || "equipe") + "!";
  $("upRecentTitle").textContent = me?.is_admin ? "Envios recentes" : "Seus envios recentes";
  await Promise.all([upLoadQueue(), upLoadRecent(), upLoadTeam()].map(p => p.catch(e => console.warn(e))));
}

// ---------- Busca única ----------
async function upSearch(){
  const q = $("upQ").value.trim(); if (!q) { $("upQ").focus(); return toast("Digite o nome da obra"); }
  const seq = ++upSearchSeq; // resposta de uma busca antiga não apaga a nova
  $("upResults").classList.remove("hidden");
  ["upApi", "upOwn", "upTmdb"].forEach(id => $(id).innerHTML = '<p class="note">Procurando…</p>');
  $("upApiNote").textContent = "";
  if (!customs.length) await loadCatalog().catch(() => {});
  if (seq !== upSearchSeq) return;
  // Obras próprias: na hora, sem acento e em qualquer ordem de palavras.
  const words = fold(q).split(/\s+/).filter(Boolean);
  const own = customs.filter(c => { const t = fold(c.title + " " + (c.title_alt || "")); return words.every(w => t.includes(w)); }).slice(0, 18);
  $("upOwn").innerHTML = own.map(c => upCard(`openObra('${esc(c.id)}')`, c.poster_url, c.title, `${FMT[c.format] || "Anime"}${c.year ? " · " + c.year : ""}${c.visible ? "" : " · oculta"}`)).join("")
    || '<p class="note">Nenhuma obra própria com esse nome.</p>';
  // Catálogo da API e TMDB ao mesmo tempo.
  const apiP = tmdbRef(q, "tv") ? Promise.resolve({ data: [] }) : api("/animes/pesquisar", { q });
  const [apiR, tmdbR] = await Promise.allSettled([apiP, tmdbSearch(q)]);
  if (seq !== upSearchSeq) return;
  if (apiR.status === "fulfilled") {
    const list = (apiR.value.data || []).slice(0, 18);
    $("upApi").innerHTML = list.map(a => upCard(`openObra('${esc(a.id)}')`, tmdbSmall(a.poster_src || a.poster_url || ""), a.title || titleOf(a.titles), a.audio || "")).join("")
      || '<p class="note">Nada no catálogo com esse nome.</p>';
  } else {
    // API fora do ar: mostra as obras que já têm player salvo.
    const seen = new Map();
    for (const m of media.length ? media : (await sb.from("episode_media").select("anime_id,anime_title").limit(2000)).data || [])
      if (words.every(w => fold(m.anime_title).includes(w)) && !seen.has(m.anime_id)) seen.set(m.anime_id, m);
    $("upApiNote").textContent = "Catálogo fora do ar agora: mostrando as obras que já têm player.";
    $("upApi").innerHTML = [...seen.values()].slice(0, 18).map(m => upCard(`openObra('${esc(m.anime_id)}')`, "", m.anime_title || m.anime_id, "")).join("")
      || '<p class="note">Nada encontrado.</p>';
  }
  if (tmdbR.status === "fulfilled") {
    upTmdbFound = tmdbR.value;
    $("upTmdb").innerHTML = upTmdbFound.map((x, i) => upCard(`upFromTmdb(${i})`, tmdbImg(x.poster_path, "w185"), x.name || x.title,
      `${x._type === "movie" ? "Filme" : "Série"}${tmdbYear(x) ? " · " + tmdbYear(x) : ""}`)).join("")
      || '<p class="note">Nada no TMDB. Tente o nome original ou cole o link da obra no TMDB.</p>';
  } else $("upTmdb").innerHTML = `<p class="note">${esc(tmdbR.reason?.message || "TMDB indisponível")}</p>`;
}
window.upFromTmdb = i => { const x = upTmdbFound[i]; if (x) newCustomFromTmdb(x); };
$("upForm").onsubmit = e => { e.preventDefault(); upSearch(); };

// ---------- Atalhos ----------
$("t-up").addEventListener("click", e => {
  const a = e.target.closest("[data-upa]"); if (!a) return;
  const k = a.dataset.upa;
  if (k === "search") { $("upQ").focus(); $("upQ").scrollIntoView({ behavior: "smooth", block: "center" }); toast("Procure a obra e toque nela para colocar os episódios"); }
  if (k === "new") { cEditing = null; fillCustom(null); $("tmdbQ").value = $("upQ").value.trim(); $("tmdbRes").innerHTML = ""; $("cDlg").showModal();
    if ($("tmdbQ").value) $("tmdbGo").click(); else $("tmdbQ").focus(); }
  if (k === "pcloud") { go("media"); setTimeout(() => $("pcFolders")?.closest(".card")?.scrollIntoView({ behavior: "smooth" }), 250); }
  if (k === "queue") go("queue");
});

// ---------- Sua fila ----------
const UP_PRI = { 1: ["Alta", "t-bad"], 2: ["Normal", ""], 3: ["Baixa", ""] };
async function upLoadQueue(){
  const { data, error } = await sb.from("upload_tasks").select("*").neq("status", "feito").order("priority").order("created_at").limit(30);
  if (error) { $("upQueue").innerHTML = `<p class="note">${esc(error.message)}</p>`; return; }
  // Primeiro o que está com você, depois o que ninguém pegou.
  upQueueRows = (data || []).sort((a, b) => (b.assigned_to === me.id) - (a.assigned_to === me.id) || (a.status === "fazendo") - (b.status === "fazendo"));
  const mine = upQueueRows.filter(r => r.assigned_to === me.id && r.status === "fazendo").length;
  $("upQueueSub").textContent = upQueueRows.length ? `${upQueueRows.length} para subir${mine ? ` · ${mine} com você` : ""}` : "Nada pendente";
  $("qBadge").textContent = upQueueRows.length; $("qBadge").classList.toggle("hidden", !upQueueRows.length);
  $("upQueue").innerHTML = upQueueRows.slice(0, 6).map(r => {
    const [pl, pc] = UP_PRI[r.priority] || ["Normal", ""];
    const withMe = r.status === "fazendo" && r.assigned_to === me.id;
    return `<div class="fi upq"><div style="flex:1;min-width:0"><b>${esc(r.anime_title)}</b>${r.episodes ? ` <span class="tag">${esc(r.episodes)}</span>` : ""}
        <span class="tag adm">${Q_AUDIO[r.audio] || esc(r.audio || "")}</span> <span class="tag ${pc}">${pl}</span>${r.status === "fazendo" ? ` <span class="tag t-ok">${withMe ? "com você" : "alguém fazendo"}</span>` : ""}
        ${r.note ? `<p>${esc(r.note)}</p>` : ""}</div>
      <div class="upqb">${r.status === "pendente" ? `<button class="btn s" data-upq="start" data-id="${r.id}">Começar</button>` : `<button class="btn g s" data-upq="find" data-id="${r.id}">Procurar</button>`}
        <button class="btn g s" data-upq="done" data-id="${r.id}">Feito ✓</button></div></div>`;
  }).join("") || '<p class="note">Nada na fila agora. Quando o administrador pedir uma obra, ela aparece aqui.</p>';
}
$("upQueue").addEventListener("click", async e => {
  const b = e.target.closest("[data-upq]"); if (!b) return;
  const r = upQueueRows.find(x => x.id === +b.dataset.id); if (!r) return;
  if (b.dataset.upq === "done") return queueMarkDone(r.id).then(() => upLoadQueue());
  if (b.dataset.upq === "start") {
    const { error } = await sb.from("upload_tasks").update({ status: "fazendo", assigned_to: me.id }).eq("id", r.id);
    if (error) return toast(error.message, "err");
    toast("Marcado como \"fazendo\" com você", "ok"); upLoadQueue();
  }
  // Abre a obra se a fila já sabe qual é; se não, procura pelo nome.
  if (r.anime_id) return openObra(r.anime_id);
  $("upQ").value = r.anime_title; upSearch(); $("upResults").scrollIntoView({ behavior: "smooth" });
});
// Marca um pedido da fila como feito (usado aqui e na tela da obra).
async function queueMarkDone(id){
  const { error } = await sb.from("upload_tasks").update({ status: "feito", done_at: new Date().toISOString(), done_by: me.id }).eq("id", id);
  if (error) { toast(error.message, "err"); return false; }
  toast("Marcado como feito na fila ✓", "ok"); loadedAt.queue = 0; return true;
}
// Pedidos da fila que batem com uma obra (pelo id ou pelo nome): a tela da obra oferece "marcar feito".
async function queueForObra(id, title){
  const { data } = await sb.from("upload_tasks").select("id,anime_title,anime_id,episodes,status").neq("status", "feito").limit(200);
  const t = fold(title);
  return (data || []).filter(r => r.anime_id === id || (t && fold(r.anime_title) === t));
}

// ---------- Envios recentes ----------
async function upLoadRecent(){
  let q = sb.from("episode_media").select("id,anime_id,anime_title,season,number,audio,kind,created_at,created_by").order("created_at", { ascending: false }).limit(12);
  if (!me.is_admin) q = q.eq("created_by", me.id);
  const weekAgo = new Date(Date.now() - 7 * 86400000).toISOString();
  const mineQ = sb.from("episode_media").select("id", { count: "exact", head: true }).eq("created_by", me.id);
  const [list, week, total] = await Promise.all([q, mineQ.gte("created_at", weekAgo), sb.from("episode_media").select("id", { count: "exact", head: true }).eq("created_by", me.id)]);
  if (list.error) { $("upRecent").innerHTML = `<p class="note">${esc(list.error.message)}</p>`; return; }
  $("upStats").innerHTML = `<div><b>${week.count ?? 0}</b><span>seus envios em 7 dias</span></div><div><b>${total.count ?? 0}</b><span>seus envios no total</span></div>`;
  $("upRecent").innerHTML = (list.data || []).slice(0, 12).map(m => `<div class="fi" style="cursor:pointer" onclick="openObra('${esc(m.anime_id)}')">
      <span class="kic c1" style="width:32px;height:32px;border-radius:9px"><svg class="ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="5" width="18" height="14" rx="2"/><path d="M10 9.5v5l4.5-2.5z"/></svg></span>
      <div style="min-width:0"><b>${esc(m.anime_title || m.anime_id)}</b><p>T${m.season} · Ep ${pad2(m.number)} · ${AUD[m.audio] || esc(m.audio)} · ${kindName(m.kind)}</p></div>
      <time>${agoTxt(m.created_at)}</time></div>`).join("")
    || `<p class="note">${me.is_admin ? "Nenhum envio registrado ainda." : "Você ainda não subiu nada por aqui. Procure uma obra acima para começar."}</p>`;
}

// ---------- Envios da equipe (só admin) ----------
async function upLoadTeam(){
  if (!me.is_admin) return;
  const { data, error } = await sb.rpc("admin_upload_stats", { p_days: 7 });
  if (error || !data?.length) { $("upTeamCard").classList.add("hidden"); return; }
  $("upTeamCard").classList.remove("hidden");
  const max = Math.max(...data.map(r => r.uploads));
  $("upTeam").innerHTML = data.map(r => `<div class="fi"><div style="flex:1;min-width:0"><b>${esc(r.name)}</b> <span class="tag">${esc(ROLE_LABEL[r.role] || r.role || "—")}</span>
      <div class="meter"><i style="width:${Math.round(r.uploads / max * 100)}%"></i></div></div><time>${r.uploads} · ${agoTxt(r.last_at)}</time></div>`).join("");
}
