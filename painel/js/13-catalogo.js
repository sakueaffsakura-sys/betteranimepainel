// Catálogo: bloqueios, obras próprias e episódios delas.
// ---------- Catálogo: bloqueios e obras próprias ----------
// O app e a função anime-api leem estas tabelas; bloqueio vale para app e site.
let blocks = [], customs = [], cPicked = null, cEditing = null, ceAnime = null, ceRows = [];
const FMT = { series: "Anime", movie: "Filme" };
const newCustomId = () => { const a = "abcdefghijklmnopqrstuvwxyz0123456789", r = crypto.getRandomValues(new Uint8Array(9)); return "ba_" + [...r].map(x => a[x % 36]).join(""); };
const idFromInput = v => { const m = /\/anime\/([A-Za-z0-9_-]{6,80})/.exec(v) || /^([A-Za-z0-9_-]{11})$/.exec(v.trim()); return m ? m[1] : null; };

async function loadCatalog(){ loadedAt.catalog = Date.now();
  loadTmdbKey();
  const [b, c] = await Promise.all([
    sb.from("blocked_animes").select("*").order("created_at", { ascending: false }).limit(2000),
    sb.from("custom_animes").select("*").order("created_at", { ascending: false }).limit(1000),
  ]);
  if (b.error || c.error) return toast((b.error || c.error).message, "err");
  blocks = b.data || []; customs = c.data || [];
  const ids = customs.map(x => x.id);
  const counts = {};
  if (ids.length) {
    const { data } = await sb.from("episode_media").select("anime_id,season,number").in("anime_id", ids).limit(20000);
    for (const m of data || []) (counts[m.anime_id] ||= new Set()).add(m.season + "-" + m.number);
  }
  customs.forEach(x => x._eps = counts[x.id]?.size || 0);
  renderBlocks(); renderCustoms();
}
function renderBlocks(){
  const q = $("cbFilter").value.toLowerCase();
  $("cbBody").innerHTML = blocks.filter(b => !q || (b.title + " " + b.anime_id + " " + b.reason).toLowerCase().includes(q)).map(b => `<tr>
    <td><a href="#" onclick="openObra('${esc(b.anime_id)}');return false">${esc(b.title || b.anime_id)}</a><div class="mono">/anime/${esc(b.anime_id)}</div></td><td>${esc(b.reason) || '<span class="mono">—</span>'}</td>
    <td style="white-space:nowrap">${fmt(b.created_at)}</td>
    <td style="text-align:right"><button class="btn g s" onclick="unblock('${esc(b.anime_id)}')">Desbloquear</button></td></tr>`).join("")
    || '<tr><td colspan="4" class="empty">Nenhuma obra bloqueada.</td></tr>';
}
$("cbFilter").oninput = renderBlocks;

let cFound = [];
$("cSearch").onclick = async () => {
  const v = $("catQ").value.trim(); if (!v) return toast("Digite o nome, o link ou o ID da obra");
  const box = $("cResults"); box.innerHTML = '<p class="note">Procurando…</p>'; $("cPick").classList.add("hidden");
  try {
    const id = idFromInput(v);
    if (id) {
      const r = await api("/anime/" + id);
      cFound = r.data?.hero ? [r.data.hero] : [];
    } else {
      cFound = ((await api("/animes/pesquisar", { q: v })).data || []).filter(a => !String(a.id).startsWith("ba_")).slice(0, 24);
    }
    box.innerHTML = cFound.map((a, i) => `<button onclick="pickBlock(${i})"><img src="${esc(a.poster_src || "")}" loading="lazy" alt=""><span>${esc(titleOf(a.titles))}${a.audio ? " · " + esc(a.audio) : ""}</span></button>`).join("")
      || '<p class="note">Nada encontrado (obras já bloqueadas não aparecem na busca).</p>';
  } catch (e) {
    const id = idFromInput(v);
    // API fora do ar: com o link ou o ID dá para bloquear mesmo assim (o nome fica o que foi digitado).
    if (id && !/não encontrado/i.test(e.message)) {
      cFound = [{ id, titles: { BR: v.startsWith("http") ? id : v } }];
      box.innerHTML = `<p class="note">${esc(e.message)} Dá para bloquear pelo ID mesmo assim:</p>`;
      pickBlock(0);
    } else box.innerHTML = `<p class="note">${esc(e.message)}${id ? " — ela pode já estar bloqueada." : ""}</p>`;
  }
};
$("catQ").onkeydown = e => { if (e.key === "Enter") $("cSearch").click(); };
window.pickBlock = i => {
  cPicked = cFound[i]; if (!cPicked) return;
  $("cPickImg").src = cPicked.poster_src || ""; $("cPickTitle").textContent = titleOf(cPicked.titles);
  $("cPickId").textContent = "/anime/" + cPicked.id; $("cReason").value = "";
  $("cPick").classList.remove("hidden"); $("cPick").scrollIntoView({ behavior: "smooth", block: "center" });
};
$("cPickClose").onclick = () => { cPicked = null; $("cPick").classList.add("hidden"); };
$("cBlock").onclick = async () => {
  if (!cPicked) return;
  const t = cPicked.titles || {};
  const titles = [...new Set([t.BR, t.US, t.JP].filter(Boolean).map(x => String(x).slice(0, 300)))].slice(0, 6);
  const row = { anime_id: String(cPicked.id), title: titleOf(t).slice(0, 300), titles, reason: $("cReason").value.trim().slice(0, 300) };
  const { error } = await sb.from("blocked_animes").upsert(row, { onConflict: "anime_id" });
  if (error) return toast(error.message, "err");
  toast(`"${row.title}" bloqueada. Some do app e do site em até 2 minutos.`, "ok");
  cPicked = null; $("cPick").classList.add("hidden"); $("cResults").innerHTML = ""; loadCatalog();
};
window.unblock = async id => {
  const b = blocks.find(x => x.anime_id === id);
  if (!confirm(`Desbloquear "${b?.title || id}"? Ela volta a aparecer no app e no site.`)) return;
  const { error } = await sb.from("blocked_animes").delete().eq("anime_id", id);
  if (error) return toast(error.message, "err");
  toast("Obra desbloqueada", "ok"); loadCatalog();
};

// Obras próprias
function renderCustoms(){
  $("ccBody").innerHTML = customs.map(c => `<tr>
    <td><div style="display:flex;gap:10px;align-items:center">${c.poster_url ? `<img src="${esc(c.poster_url)}" alt="" style="width:34px;aspect-ratio:2/3;object-fit:cover;border-radius:4px">` : ""}<div>${esc(c.title)}<div class="mono">${esc(c.id)}${c.year ? " · " + c.year : ""}</div></div></div></td>
    <td>${FMT[c.format] || esc(c.format)}</td><td>${c._eps || 0}</td>
    <td><span class="tag ${c.visible ? "t-ok" : "exp"}">${c.visible ? "Visível" : "Oculta"}</span>${c.visible && !c._eps ? '<div class="mono">sem episódios</div>' : ""}</td>
    <td style="white-space:nowrap;text-align:right"><button class="btn s" onclick="openObra('${c.id}')">Abrir</button><button class="btn g s" onclick="editCustom('${c.id}')">Editar</button><button class="btn g s" onclick="toggleCustom('${c.id}')">${c.visible ? "Ocultar" : "Mostrar"}</button><button class="btn r s" onclick="delCustom('${c.id}')">Apagar</button></td></tr>`).join("")
    || '<tr><td colspan="5" class="empty">Nenhuma obra própria ainda.</td></tr>';
}
function fillCustom(c){
  $("cDlgT").textContent = c ? "Editar obra" : "Adicionar obra";
  $("cTitle").value = c?.title || ""; $("cAlt").value = c?.title_alt || ""; $("cFormat").value = c?.format || "series";
  $("cAudio").value = c?.audio || "Legendado"; $("cYear").value = c?.year || new Date().getFullYear();
  $("cStatus").value = c?.status || "Completo"; $("cAge").value = c?.age_rating || "L"; $("cRuntime").value = c?.runtime || "";
  $("cGenres").value = (c?.genres || []).join(", "); $("cSyn").value = c?.synopsis || "";
  $("cPoster").value = c?.poster_url || ""; $("cBackdrop").value = c?.backdrop_url || ""; $("cPosterFile").value = ""; $("cBackdropFile").value = "";
  $("cVisible").checked = c ? !!c.visible : true;
}
$("cNew").onclick = () => { cEditing = null; fillCustom(null); $("tmdbQ").value = ""; $("tmdbRes").innerHTML = ""; $("cDlg").showModal(); };
window.editCustom = (id, refill) => {
  cEditing = customs.find(x => x.id === id) || null; if (!cEditing) return;
  fillCustom(cEditing); $("tmdbQ").value = cEditing.title || ""; $("tmdbRes").innerHTML = ""; $("cDlg").showModal();
  // "Atualizar com o TMDB": já procura pelo nome da obra.
  if (refill) { $("tmdbType").value = cEditing.format === "movie" ? "movie" : "tv"; $("tmdbGo").click(); }
};
$("cClose").onclick = () => $("cDlg").close();
const okUrl = v => v === "" || (/^https:\/\/\S{6,}$/.test(v) && v.length <= 1000);
for (const id of ["cPosterFile", "cBackdropFile"]) $(id).onchange = e => { const f = e.target.files[0]; if (f && f.size > 3*1024*1024) { toast("Imagem acima de 3 MB", "err"); e.target.value = ""; } };
$("cSave").onclick = async () => {
  const title = $("cTitle").value.trim();
  if (!title) return toast("Coloque o título da obra", "err");
  const year = $("cYear").value ? Math.round(+$("cYear").value) : null;
  if (year !== null && (year < 1900 || year > 2100)) return toast("Ano inválido", "err");
  const runtime = $("cRuntime").value ? Math.round(+$("cRuntime").value) : null;
  if (runtime !== null && (runtime < 1 || runtime > 1000)) return toast("Duração inválida (1 a 1000 minutos)", "err");
  let poster = $("cPoster").value.trim(), backdrop = $("cBackdrop").value.trim();
  if (!okUrl(poster) || !okUrl(backdrop)) return toast("Os links de imagem precisam começar com https://", "err");
  const b = $("cSave"); b.disabled = true; b.textContent = "Salvando…";
  try {
    if ($("cPosterFile").files[0]) poster = await upAppearance($("cPosterFile").files[0], "obra-capa");
    if ($("cBackdropFile").files[0]) backdrop = await upAppearance($("cBackdropFile").files[0], "obra-fundo");
    const row = {
      title: title.slice(0, 200), title_alt: $("cAlt").value.trim().slice(0, 200), format: $("cFormat").value, audio: $("cAudio").value,
      year, status: $("cStatus").value, age_rating: $("cAge").value, runtime,
      genres: [...new Set($("cGenres").value.split(",").map(g => g.trim()).filter(Boolean))].slice(0, 12).map(g => g.slice(0, 40)),
      synopsis: $("cSyn").value.trim().slice(0, 3000), poster_url: poster, backdrop_url: backdrop, visible: $("cVisible").checked,
      updated_at: new Date().toISOString(),
    };
    const { error } = cEditing ? await sb.from("custom_animes").update(row).eq("id", cEditing.id) : await sb.from("custom_animes").insert({ id: newCustomId(), ...row });
    if (error) throw error;
    $("cDlg").close(); toast(cEditing ? "Obra atualizada" : "Obra criada. Agora cadastre os episódios.", "ok");
    await loadCatalog();
    if (!cEditing && customs[0]) openObra(customs[0].id);
    else if (cEditing && mAnime?.id === cEditing.id && !$("t-obra").classList.contains("hidden")) openObra(cEditing.id);
  } catch (e) { toast(e.message || "Erro ao salvar", "err"); }
  finally { b.disabled = false; b.textContent = "Salvar obra"; }
};
window.toggleCustom = async id => {
  const c = customs.find(x => x.id === id); if (!c) return;
  const { error } = await sb.from("custom_animes").update({ visible: !c.visible, updated_at: new Date().toISOString() }).eq("id", id);
  if (error) return toast(error.message, "err");
  toast(c.visible ? "Obra ocultada" : "Obra visível de novo", "ok"); loadCatalog();
};
window.delCustom = async id => {
  const c = customs.find(x => x.id === id); if (!c) return;
  if (!confirm(`Apagar "${c.title}" e todos os episódios dela? Não dá para desfazer.`)) return;
  const m = await sb.from("episode_media").delete().eq("anime_id", id);
  if (m.error) return toast(m.error.message, "err");
  const { error } = await sb.from("custom_animes").delete().eq("id", id);
  if (error) return toast(error.message, "err");
  if (ceAnime?.id === id) { ceAnime = null; $("ceCard").classList.add("hidden"); }
  toast("Obra apagada", "ok"); loadCatalog(); loadMedia();
};

// Episódios de uma obra própria (ficam em episode_media, igual aos players da aba Mídias)
window.openCustomEps = async id => {
  ceAnime = customs.find(x => x.id === id); if (!ceAnime) return;
  $("ceTitle").textContent = `Episódios · ${ceAnime.title}`; $("ceCard").classList.remove("hidden");
  await loadCustomEps();
  const next = ceRows.length ? Math.max(...ceRows.filter(r => r.season === +$("ceSeason").value).map(r => r.number), 0) + 1 : 1;
  const movie = ceAnime.format === "movie";
  document.querySelectorAll("#ceCard .ce-ep").forEach(x => x.classList.toggle("hidden", movie));
  $("ceTitle").textContent = movie ? `Filme · ${ceAnime.title}` : `Episódios · ${ceAnime.title}`;
  $("ceAdd").textContent = movie ? "Salvar player do filme" : "Salvar episódio";
  $("ceHint").textContent = movie ? "Cole o link do filme. Salvar de novo no mesmo idioma troca o link." : "Salvar o mesmo episódio e idioma de novo troca o link.";
  if (movie) $("ceSeason").value = 1;
  $("ceNum").value = movie ? 1 : next; $("ceUrl").value = "";
  $("ceCard").scrollIntoView({ behavior: "smooth", block: "start" });
};
async function loadCustomEps(){
  if (!ceAnime) return;
  const { data, error } = await sb.from("episode_media").select("*").eq("anime_id", ceAnime.id).order("season").order("number").limit(5000);
  if (error) return toast(error.message, "err");
  ceRows = data || [];
  const cm = ceAnime.format === "movie";
  $("ceBody").innerHTML = ceRows.map(m => `<tr><td style="white-space:nowrap">${cm ? (ceRows.some(x => x.number !== 1) ? `Parte ${m.number}` : "Filme") : `T${m.season} · Ep ${pad2(m.number)}`}</td><td>${AUD[m.audio] || esc(m.audio)}</td>
    <td><span class="tag ${m.kind === "embed" ? "adm" : "t-ok"}">${kindName(m.kind)}</span></td>
    <td class="mono" style="max-width:260px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap" title="${esc(m.url)}">${esc(m.url)}</td>
    <td style="white-space:nowrap;text-align:right"><button class="btn g s" onclick="editCustomEp(${m.id})">Editar</button><button class="btn r s" onclick="delCustomEp(${m.id})">Apagar</button></td></tr>`).join("")
    || '<tr><td colspan="5" class="empty">Nenhum episódio ainda. Sem episódios a obra aparece, mas não tem o que assistir.</td></tr>';
}
$("ceUrl").oninput = () => { const v = $("ceUrl").value.trim().toLowerCase(); if (pcRef(v)) $("ceKind").value = "pcloud"; else if (/\.(mp4|m3u8|webm)(\?|$)/.test(v)) $("ceKind").value = "video"; };
$("ceAdd").onclick = async () => {
  if (!ceAnime) return;
  const cm = ceAnime.format === "movie";
  const season = cm ? 1 : Math.round(+$("ceSeason").value), number = cm ? 1 : Math.round(+$("ceNum").value), url = $("ceUrl").value.trim();
  if (!(season >= 1 && season <= 99) || !(number >= 0 && number <= 99999)) return toast("Temporada ou episódio inválido", "err");
  if (!/^https:\/\/\S{6,}$/.test(url) || url.length > 1000) return toast("Cole um link válido começando com https://", "err");
  if ($("ceKind").value === "pcloud" && !pcRef(url)) return toast("Link do pCloud inválido: use o link compartilhado (…pcloud.link/publink/show?code=…)", "err");
  const row = { anime_id: ceAnime.id, anime_title: ceAnime.title.slice(0, 200), season, number, episode_id: `${ceAnime.id}_${season}_${number}`,
    audio: $("ceAudio").value, kind: $("ceKind").value, url, note: "obra própria", updated_at: new Date().toISOString() };
  const { error } = await sb.from("episode_media").upsert(row, { onConflict: "anime_id,season,number,audio" });
  if (error) return toast(error.message, "err");
  toast(cm ? "Player do filme salvo" : `Episódio ${pad2(number)} salvo`, "ok");
  $("ceUrl").value = ""; if (ceAnime.format !== "movie") $("ceNum").value = number + 1;
  await loadCustomEps(); loadCatalog(); loadMedia();
};
window.editCustomEp = id => {
  const m = ceRows.find(x => x.id === id); if (!m) return;
  $("ceSeason").value = m.season; $("ceNum").value = m.number; $("ceAudio").value = m.audio; $("ceKind").value = m.kind; $("ceUrl").value = m.url;
  $("ceUrl").focus(); toast("Troque o link e clique em Salvar episódio");
};
window.delCustomEp = async id => {
  if (!confirm("Apagar este episódio?")) return;
  const { error } = await sb.from("episode_media").delete().eq("id", id);
  if (error) return toast(error.message, "err");
  toast("Episódio apagado", "ok"); await loadCustomEps(); loadCatalog(); loadMedia();
};
