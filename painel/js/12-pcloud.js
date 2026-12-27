// pCloud: importar pasta, vários links e pastas salvas.
// ---------- pCloud ----------
// O episódio guarda só o link compartilhado (arquivo, ou pasta + "#fileid=N"). O endereço do vídeo
// é pedido ao pCloud pelo navegador/app de quem assiste, na hora do play (o pCloud amarra o link ao IP).
const kindName = k => ({ embed: "Embed", partner: "Parceiro", pcloud: "pCloud" })[k] || "Vídeo";
const PC_API = ["https://api.pcloud.com", "https://eapi.pcloud.com"]; // EUA e Europa
function pcRef(url){
  try {
    const u = new URL(String(url).trim());
    if (u.protocol !== "https:" || !/(^|\.)pcloud\.(link|com)$/i.test(u.hostname)) return null;
    const code = u.searchParams.get("code");
    if (!code || !/^[A-Za-z0-9_-]{6,80}$/.test(code)) return null;
    const fileid = (/fileid=(\d+)/.exec(u.hash) || [])[1] || u.searchParams.get("fileid") || null;
    return { code, fileid };
  } catch { return null; }
}
const PC_ERR = { 7001: "link inválido", 7002: "link apagado", 7003: "link bloqueado pelo pCloud", 7004: "link sem tráfego (cota do mês acabou)", 7005: "link sem tráfego (cota do mês acabou)", 7010: "o link recusou o pedido (referer)" };
async function pcCall(method, params){
  let last = null;
  for (const host of PC_API) {
    const u = new URL(host + "/" + method);
    for (const [k, v] of Object.entries(params)) if (v != null && v !== "") u.searchParams.set(k, v);
    try {
      // Sem referer: links do pCloud recusam pedido vindo de outro site (erro 7010).
      const j = await (await fetch(u, { cache: "no-store", referrerPolicy: "no-referrer" })).json();
      if (j.result === 0) return j;
      last = j;
      if (j.result !== 7001 && j.result !== 7002) break; // link de outra região dá 7001/7002: tenta a outra
    } catch (e) { last = { error: e.message }; }
  }
  throw new Error("pCloud: " + (PC_ERR[last?.result] || last?.error || "não respondeu"));
}
async function pcResolve(url){
  const ref = pcRef(url); if (!ref) throw new Error("Link do pCloud inválido");
  const j = await pcCall("getpublinkdownload", { code: ref.code, fileid: ref.fileid });
  if (!j.hosts?.length || !j.path) throw new Error("pCloud não devolveu o vídeo");
  return { url: "https://" + j.hosts[0] + j.path, name: decodeURIComponent(j.path.split("/").pop() || "vídeo") };
}
$("pcTestBtn").onclick = async () => {
  const v = $("pcTestUrl").value.trim(); $("pcTestNote").textContent = "Testando…";
  try { const r = await pcResolve(v); $("pcTestNote").textContent = "Funcionando: " + r.name; window.open(r.url, "_blank", "noopener"); }
  catch (e) { $("pcTestNote").textContent = e.message; }
};

// Importar pasta: lê os vídeos da pasta compartilhada e cria um player por episódio.
const PC_VIDEO = /\.(mp4|m4v|webm|mov|mkv|m3u8)$/i;
// Lê temporada e episódio do nome de um arquivo de anime, ignorando tags entre [ ] e ( ).
function mediaName(raw) {
  let n = String(raw).normalize("NFC").replace(/\.(mp4|m4v|mkv|webm|mov|avi|m3u8|ts)$/i, "");
  const tags = [...n.matchAll(/[\[(【{]([^\])】}]*)[\])】}]/g)].map(m => m[1]).join(" ");
  n = n.replace(/[\[(【{][^\])】}]*[\])】}]/g, " ")
    .replace(/[_.]+/g, " ")
    .replace(/\b(\d{3,4}p|\d{3,4}x\d{3,4}|[xh] ?26[45]|hevc|avc|aac|ac3|flac|opus|\d{1,2} ?bits?|bd|bdrip|bluray|web(?:[ -]?dl|rip)?|dual|multi|jap|jp|pt(?:-?br)?|dub(?:lado)?|leg(?:endado)?|end|final|fim|19\d\d|20\d\d)\b/gi, " ")
    .replace(/\s+/g, " ").trim();
  let season = null, ep = null, strong = true, m;
  if ((m = /\bs(\d{1,2}) ?e(\d{1,4})\b/i.exec(n))) { season = +m[1]; ep = +m[2]; }
  else if ((m = /(?:^|\D)(\d{1,2}) ?x ?(\d{1,4})(?!\d)/i.exec(n))) { season = +m[1]; ep = +m[2]; }
  else if ((m = /\b(?:ep|eps|epis[oó]dio|episode|cap(?:[ií]tulo)?|e)\s*[-#]?\s*(\d{1,4})\b/i.exec(n))) ep = +m[1];
  else if ((m = /\s[-–—~]\s*(\d{1,4})(?:\s*v\d)?(?=\s|$)/.exec(" " + n))) ep = +m[1];
  else if ((m = /(?:^|\D)(\d{1,4})(?:\s*v\d)?(?!.*\d)/.exec(n))) { ep = +m[1]; strong = false; }
  if (season === null) {
    m = /\b(?:temporada|season|temp)\s*(\d{1,2})\b/i.exec(n) || /\b(\d{1,2})(?:st|nd|rd|th|ª|a)\s*(?:season|temporada)\b/i.exec(n) || /\bs(\d{1,2})\b/i.exec(n);
    if (m) season = +m[1];
  }
  const all = tags + " " + raw;
  const dual = /\b(dual|multi)\b/i.test(all);
  const audio = dual ? null : /\b(dub|dublado|pt-?br)\b/i.test(all) ? "dublado" : /\b(leg|legendado)\b/i.test(all) ? "legendado" : null;
  return { season, ep, strong, dual, audio };
}
const pcEpNumber = name => mediaName(name).ep;
let pcFiles = [], pcBase = "", pcCode = "", pcExisting = new Set(), pcUsed = new Set();
// Situação de cada arquivo: novo, arquivo já usado, episódio que já existe neste idioma, repetido dentro da pasta.
function pcStatus(){
  const audio = $("pcAudio").value, seen = new Set();
  return pcFiles.map(f => {
    const k = f.season + ":" + f.ep;
    if (!f.single && pcUsed.has(String(f.fileid))) return "usado";
    if (pcExisting.has(k + ":" + audio)) return "existe";
    if (seen.has(k)) return "repetido";
    seen.add(k); return "novo";
  });
}
const PC_ST = { novo: ['<span class="tag vip">novo</span>'], usado: ['<span class="tag free">arquivo já salvo</span>'],
  existe: ['<span class="tag exp">ep já existe</span>'], repetido: ['<span class="tag exp">repetido na pasta</span>'] };
// Vários links de uma vez: cada linha vira um episódio em sequência.
const blkKind = u => { new URL(u); return pcRef(u) ? "pcloud" : /\.(mp4|m4v|webm|m3u8)$/i.test(u.split(/[?#]/)[0]) ? "video" : "embed"; };
function blkRows(){
  const start = Math.round(+$("blkStart").value), lines = $("blkText").value.split(/\r?\n/).map(x => x.trim()).filter(Boolean);
  return lines.map((u, i) => {
    let ok = /^https:\/\/\S{6,}$/.test(u) && u.length <= 1000, kind = "";
    if (ok) { try { kind = blkKind(u); } catch { ok = false; } }
    return { url: u, ep: start + i, kind, ok };
  });
}
function renderBulk(){
  const rows = blkRows(), bad = rows.filter(r => !r.ok).length;
  // Um link só, do pCloud e sem arquivo escolhido: provavelmente é uma pasta. Oferece ler a pasta.
  const one = rows.length === 1 && rows[0].ok && rows[0].kind === "pcloud" && !pcRef(rows[0].url)?.fileid;
  $("blkFolder").classList.toggle("hidden", !one);
  $("blkBody").innerHTML = rows.map(r => `<tr><td>${r.ep}</td><td>${r.ok ? `<span class="tag ${r.kind === "embed" ? "adm" : "t-ok"}">${kindName(r.kind)}</span>` : '<span class="tag exp">Link inválido</span>'}</td><td class="mono" style="max-width:340px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap" title="${esc(r.url)}">${esc(r.url)}</td></tr>`).join("")
    || '<tr><td colspan="3" class="empty">Cole os links acima.</td></tr>';
  $("blkSave").disabled = !rows.length || bad > 0;
  $("blkSave").textContent = bad ? `${bad} link(s) inválido(s) — precisa começar com https://` : `Salvar ${rows.length} episódio${rows.length === 1 ? "" : "s"}`;
}
window.openBulk = () => {
  if (!mAnime) return;
  $("blkInfo").textContent = mAnime.title;
  $("blkSeason").value = $("mSeason").value || 1;
  const s = +$("blkSeason").value, last = Math.max(0, ...media.filter(m => m.anime_id === mAnime.id && m.season === s).map(m => m.number));
  $("blkStart").value = last + 1;
  $("blkNote").textContent = ""; renderBulk(); $("blkDlg").showModal(); $("blkText").focus();
};
["blkText", "blkStart"].forEach(id => $(id).addEventListener("input", renderBulk));
$("blkClose").onclick = () => $("blkDlg").close();
$("blkReadFolder").onclick = () => {
  const link = blkRows()[0]?.url; if (!link) return;
  const audio = $("blkAudio").value, season = $("blkSeason").value;
  $("blkDlg").close(); window.openPcImport();
  $("pcUrl").value = link; $("pcAudio").value = audio; $("pcSeason").value = season;
  $("pcRead").click();
};
$("blkSave").onclick = async () => {
  const season = Math.round(+$("blkSeason").value), audio = $("blkAudio").value, rows = blkRows();
  if (!(season >= 1 && season <= 99)) return toast("Temporada inválida", "err");
  if (!rows.length || rows.some(r => !r.ok || !(r.ep >= 0 && r.ep <= 99999))) return toast("Confira os links e o número do primeiro episódio", "err");
  const now = new Date().toISOString();
  const data = rows.map(r => {
    const ep = mEps.find(e => e.season === season && e.number === r.ep);
    return { anime_id: mAnime.id, anime_title: mAnime.title.slice(0, 200), season, number: r.ep, audio, kind: r.kind, url: r.url,
      episode_id: mAnime.own ? `${mAnime.id}_${season}_${r.ep}` : (ep?.id || null), note: "", updated_at: now };
  });
  $("blkSave").disabled = true; $("blkNote").textContent = "Salvando…";
  let skipped = 0;
  if (!$("blkReplace").checked) {
    const { data: ex } = await sb.from("episode_media").select("number").eq("anime_id", mAnime.id).eq("season", season).eq("audio", audio).limit(20000);
    const has = new Set((ex || []).map(m => m.number));
    const before = data.length;
    data.splice(0, data.length, ...data.filter(r => !has.has(r.number)));
    skipped = before - data.length;
    if (!data.length) { $("blkSave").disabled = false; $("blkNote").textContent = ""; return toast("Todos esses episódios já têm player neste idioma. Marque \"Substituir\" se quiser trocar.", "err"); }
  }
  for (let i = 0; i < data.length; i += 200) {
    const { error } = await sb.from("episode_media").upsert(data.slice(i, i + 200), { onConflict: "anime_id,season,number,audio" });
    if (error) { $("blkSave").disabled = false; $("blkNote").textContent = ""; return toast(error.message, "err"); }
  }
  $("blkDlg").close(); $("blkText").value = "";
  toast(`${data.length} episódios salvos (T${season} · Ep ${data[0].number}–${data[data.length - 1].number})${skipped ? ` · ${skipped} já existiam e foram pulados` : ""}`, "ok");
  await loadMedia(); openObra(mAnime.id);
};

window.openPcImport = () => {
  if (!mAnime) return;
  $("pcInfo").textContent = mAnime.movie ? `${mAnime.title} · Filme: cole o link do arquivo (ou da pasta com o filme)` : mAnime.title;
  $("pcSeason").value = mAnime.movie ? 1 : ($("mSeason").value || 1);
  $("pcSeasonBox").classList.toggle("hidden", !!mAnime.movie);
  $("pcKeepBox").classList.toggle("hidden", !!mAnime.movie); $("pcKeep").checked = !mAnime.movie;
  $("pcNote").textContent = ""; $("pcSave").disabled = true; pcFiles = []; pcCode = "";
  $("pcBody").innerHTML = '<tr><td colspan="6" class="empty">Cole o link e clique em Ler pasta.</td></tr>';
  $("pcDlg").showModal();
};
$("pcClose").onclick = () => $("pcDlg").close();
$("pcRead").onclick = async () => {
  const link = $("pcUrl").value.trim(), ref = pcRef(link);
  if (!ref) return toast("Cole o link compartilhado da pasta (…pcloud.link/publink/show?code=…)", "err");
  $("pcNote").textContent = "Lendo pasta…";
  try {
    const j = await pcCall("showpublink", { code: ref.code });
    const out = [], walk = (items, dir) => {
      for (const it of items || []) {
        if (it.isfolder) walk(it.contents, dir ? dir + "/" + it.name : it.name);
        else if (PC_VIDEO.test(it.name) || String(it.contenttype || "").startsWith("video/")) out.push({ fileid: it.fileid, name: (dir ? dir + "/" : "") + it.name, size: it.size || 0 });
      }
    };
    if (!j.metadata?.isfolder) out.push({ fileid: j.metadata?.fileid, name: j.metadata?.name || "vídeo", size: j.metadata?.size || 0, single: true });
    else walk(j.metadata.contents, "");
    { const u = new URL(link); pcBase = `https://${u.hostname}${u.pathname}?code=${ref.code}`; pcCode = ref.code; }
    // O que já está salvo: episódios desta obra e arquivos deste link (para não repetir).
    const [ex, us] = await Promise.all([
      sb.from("episode_media").select("season,number,audio").eq("anime_id", mAnime.id).limit(20000),
      sb.from("episode_media").select("ref").eq("provider", "pcloud").eq("ref->>code", ref.code).limit(20000),
    ]);
    pcExisting = new Set((ex.data || []).map(m => `${m.season}:${m.number}:${m.audio}`));
    pcUsed = new Set((us.data || []).map(m => String(m.ref?.fileid ?? "")).filter(Boolean));
    // Idioma pelo nome da pasta (ex.: /animesdub/… ou /animesleg/…), quando der para saber.
    const rootName = String(j.metadata?.name || "") + " " + out.map(f => f.name).join(" ");
    const isDub = /animes\s*dub|\bdub(lado)?\b/i.test(rootName), isLeg = /animes\s*leg|\bleg(endado)?\b/i.test(rootName);
    if (isDub && !isLeg) $("pcAudio").value = "dublado"; else if (isLeg && !isDub) $("pcAudio").value = "legendado";
    const defSeason = Math.round(+$("pcSeason").value) || 1;
    // M3U8 (Renomeador 4): da pasta de cada episódio entra só o playlist principal (Ep1/1x1.m3u8), não os pedaços.
    const dirOf = n => n.includes("/") ? n.slice(0, n.lastIndexOf("/")) : "";
    const hlsDirs = new Set(out.filter(f => /\.m3u8$/i.test(f.name)).map(f => dirOf(f.name)));
    const eligible = out.filter(f => !/\.(ts|m4s|aac|vtt|srt)$/i.test(f.name) && (!hlsDirs.has(dirOf(f.name)) || (/\.m3u8$/i.test(f.name) && !/_(v|a\d+)\.m3u8$/i.test(f.name))));
    const sorted = eligible.filter(f => f.fileid).sort((a, b) => a.name.localeCompare(b.name, "pt", { numeric: true }));
    pcFiles = sorted.map((f, i) => {
      // Temporada e episódio pelas pastas (…/temporada1/episódio1/ap.mp4) ou pelo nome do arquivo.
      const parts = f.name.split("/"), file = parts.pop(), dirs = parts.join("/").normalize("NFC").replace(/[_.]+/g, " ");
      const sm = /(?:temporada|season|temp)\s*[-#]?\s*(\d{1,2})/i.exec(dirs) || /\bs(\d{1,2})\b/i.exec(dirs);
      const em = /(?:epis[oó]dio|episode|ep|cap[ií]tulo)\s*[-#]?\s*(\d{1,5})/i.exec(dirs);
      // Nome do arquivo primeiro ("Black Clover - 080 [BD 1080p][DUAL]", "1x10", "S01E05", "Ep 05");
      // as tags entre [ ] e ( ) são ignoradas. Número solto no nome só vale se a pasta não disser o episódio.
      const fm = mediaName(file);
      const ep = fm.ep !== null && fm.strong ? fm.ep : em ? +em[1] : (fm.ep ?? (parts.length ? pcEpNumber(parts[parts.length - 1]) : null) ?? i + 1);
      const season = fm.season ?? (sm ? +sm[1] : defSeason);
      return mAnime.movie ? { ...f, season: 1, ep: 1, on: true, dual: fm.dual } : { ...f, season, ep, on: true, dual: fm.dual };
    });
    const st = pcStatus(); pcFiles.forEach((f, i) => { f.on = st[i] === "novo"; });
    renderPc();
    const nNew = st.filter(x => x === "novo").length;
    $("pcNote").textContent = pcFiles.length ? `${pcFiles.length} vídeos na pasta · ${nNew} novo${nNew === 1 ? "" : "s"}` : "Nenhum vídeo nesta pasta.";
  } catch (e) { $("pcNote").textContent = e.message; }
};
const mb = b => b >= 1e9 ? (b / 1e9).toFixed(2) + " GB" : Math.round(b / 1e6) + " MB";
function renderPc(){
  const st = pcStatus();
  const dup = new Set(), seen = new Set();
  const key = f => f.season + ":" + f.ep;
  for (const f of pcFiles) if (f.on) { if (seen.has(key(f))) dup.add(key(f)); seen.add(key(f)); }
  $("pcBody").innerHTML = pcFiles.map((f, i) => `<tr><td><input type="checkbox" ${f.on ? "checked" : ""} onchange="pcFiles[${i}].on=this.checked;renderPc()"></td>
    <td style="word-break:break-all">${esc(f.name)}${f.dual ? ' <span class="tag free">DUAL</span>' : ""}${/\.mkv$/i.test(f.name) ? '<div class="mono" style="color:#f5b74a">MKV pode não tocar no navegador; prefira MP4</div>' : ""}${/x ?265|hevc/i.test(f.name) ? '<div class="mono" style="color:#f5b74a">x265/HEVC não toca em alguns celulares e navegadores; x264 é mais seguro</div>' : ""}</td>
    <td style="white-space:nowrap">${mb(f.size)}</td>
    <td><input type="number" min="1" max="99" value="${f.season}" style="width:64px;margin:0" onchange="pcFiles[${i}].season=Math.round(+this.value);renderPc()"></td>
    <td><input type="number" min="0" max="99999" value="${f.ep}" style="width:80px;margin:0;${dup.has(key(f)) && f.on ? "border-color:#ff7b8a" : ""}" onchange="pcFiles[${i}].ep=Math.round(+this.value);renderPc()"></td><td style="white-space:nowrap">${PC_ST[st[i]][0]}</td></tr>`).join("")
    || '<tr><td colspan="6" class="empty">Nenhum vídeo.</td></tr>';
  const n = pcFiles.filter(f => f.on).length, keep = $("pcKeep").checked && pcCode && !pcFiles.some(f => f.single);
  $("pcSave").disabled = (!n && !keep) || dup.size > 0;
  $("pcSave").textContent = dup.size ? "Há episódios repetidos" : n ? `Salvar ${n} episódio${n === 1 ? "" : "s"}` : "Só guardar a pasta";
}
window.renderPc = renderPc;
$("pcAll").onchange = () => { for (const f of pcFiles) f.on = $("pcAll").checked; renderPc(); };
$("pcAudio").addEventListener("change", () => { if (!pcFiles.length) return; const st = pcStatus(); pcFiles.forEach((f, i) => { f.on = st[i] === "novo"; }); renderPc(); });
$("pcKeep").addEventListener("change", () => pcFiles.length && renderPc());
$("pcSave").onclick = async () => {
  const audio = $("pcAudio").value;
  const sel = pcFiles.filter(f => f.on);
  if (sel.some(f => !(f.season >= 1 && f.season <= 99))) return toast("Temporada inválida", "err");
  if (sel.some(f => !(f.ep >= 0 && f.ep <= 99999))) return toast("Número de episódio inválido", "err");
  const now = new Date().toISOString();
  const rows = sel.map(f => {
    const season = f.season;
    const ep = mEps.find(e => e.season === season && e.number === f.ep);
    return { anime_id: mAnime.id, anime_title: mAnime.title.slice(0, 200), season, number: f.ep, audio, kind: "pcloud",
      episode_id: mAnime.own ? `${mAnime.id}_${season}_${f.ep}` : (ep?.id || null),
      url: f.single ? pcBase : `${pcBase}#fileid=${f.fileid}`, note: ("pCloud: " + f.name).slice(0, 300), updated_at: now,
      provider: "pcloud", ref: { code: pcCode, fileid: f.single ? "" : String(f.fileid) } };
  });
  $("pcSave").disabled = true; $("pcNote").textContent = "Salvando…";
  let kept = false;
  if ($("pcKeep").checked && pcCode && !pcFiles.some(f => f.single)) {
    const season = Math.round(+$("pcSeason").value) || 1;
    const { error } = await sb.from("pcloud_folders").upsert({ anime_id: mAnime.id, anime_title: mAnime.title.slice(0, 200), url: pcBase, code: pcCode, audio, season, auto: true },
      { onConflict: "anime_id,code,audio" });
    if (error) toast("Não deu para guardar a pasta: " + error.message, "err"); else kept = true;
  }
  for (let i = 0; i < rows.length; i += 200) {
    const { error } = await sb.from("episode_media").upsert(rows.slice(i, i + 200), { onConflict: "anime_id,season,number,audio" });
    if (error) { $("pcSave").disabled = false; $("pcNote").textContent = ""; return toast(error.message, "err"); }
  }
  const sem = mAnime.own ? 0 : rows.filter(r => !r.episode_id).length;
  $("pcDlg").close();
  toast((rows.length ? `${rows.length} episódios do pCloud salvos${sem ? ` (${sem} não existem na API e só aparecem se a obra for própria)` : ""}` : "Pasta guardada")
    + (kept ? " · pasta guardada: episódios novos entram sozinhos" : ""), "ok");
  await loadMedia(); openObra(mAnime.id);
};

// ---------- Pastas do pCloud salvas (o servidor puxa os episódios novos a cada 5 min: função pcloud-sync) ----------
let pcFolders = [];
function pcFolderRow(f, withTitle){
  const when = f.last_sync ? "há " + ago(f.last_sync) : "ainda não";
  return `<tr>${withTitle ? `<td><a href="#" onclick="openObra('${esc(f.anime_id)}');return false">${esc(f.anime_title || f.anime_id)}</a></td>` : ""}
    <td><span class="tag ${f.audio === "dublado" ? "vip" : "free"}">${f.audio === "dublado" ? "Dub" : "Leg"}</span>${f.auto ? "" : ' <span class="tag exp">pausada</span>'}</td>
    <td class="mono" style="word-break:break-all">${esc(shortUrl(f.url))}</td>
    <td style="min-width:160px"><div>${when}</div><div class="note" style="margin:0">${esc(f.last_result || "")}</div></td>
    <td style="white-space:nowrap"><button class="btn s" onclick="pcSyncNow(${f.id})">Puxar agora</button>
      <button class="btn g s" onclick="pcToggle(${f.id},${!f.auto})">${f.auto ? "Pausar" : "Ativar"}</button>
      <button class="btn r s" onclick="pcDelFolder(${f.id})">Remover</button></td></tr>`;
}
async function loadPcFolders(){
  const { data, error } = await sb.from("pcloud_folders").select("*").order("created_at", { ascending: false }).limit(500);
  if (error) { $("pcFolders").innerHTML = `<p class="note">${esc(error.message)}</p>`; return; }
  pcFolders = data || []; renderPcFolders();
}
function renderPcFolders(){
  $("pcFolders").innerHTML = pcFolders.length
    ? `<div class="tbl"><table><thead><tr><th>Obra</th><th>Idioma</th><th>Pasta</th><th>Última olhada</th><th></th></tr></thead><tbody>${pcFolders.map(f => pcFolderRow(f, true)).join("")}</tbody></table></div>`
    : '<p class="note">Nenhuma pasta guardada. Abra uma obra → Importar pasta do pCloud, com "Guardar esta pasta" marcado.</p>';
  if (!mAnime || $("t-obra")?.classList.contains("hidden")) return;
  const mine = pcFolders.filter(f => f.anime_id === mAnime.id);
  $("oPc").innerHTML = mine.length ? `<div style="margin-top:12px"><b>Pastas do pCloud desta obra</b> <span class="note">(episódios novos entram sozinhos a cada 5 min)</span>
    <div class="tbl" style="margin-top:6px"><table><tbody>${mine.map(f => pcFolderRow(f, false)).join("")}</tbody></table></div></div>` : "";
}
window.pcSyncNow = async id => {
  const { data, error } = await sb.functions.invoke("pcloud-sync", { body: id ? { folder_id: id } : {} });
  if (error) return toast("Não deu para puxar: " + error.message, "err");
  const errs = (data?.folders || []).filter(f => /^erro/.test(f.result));
  toast(data?.added ? `${data.added} episódio${data.added === 1 ? "" : "s"} novo${data.added === 1 ? "" : "s"} puxado${data.added === 1 ? "" : "s"}` : errs.length ? errs[0].result : "Nada novo nas pastas", errs.length && !data?.added ? "err" : "ok");
  await loadPcFolders();
  if (data?.added) { await loadMedia(); if (mAnime && !$("t-obra").classList.contains("hidden")) openObra(mAnime.id); }
};
window.pcToggle = async (id, auto) => {
  const { error } = await sb.from("pcloud_folders").update({ auto }).eq("id", id);
  if (error) return toast(error.message, "err");
  toast(auto ? "Pasta ativada" : "Pasta pausada: não puxa mais sozinha", "ok"); loadPcFolders();
};
window.pcDelFolder = async id => {
  if (!confirm("Parar de olhar esta pasta? Os episódios já salvos continuam.")) return;
  const { error } = await sb.from("pcloud_folders").delete().eq("id", id);
  if (error) return toast(error.message, "err");
  toast("Pasta removida (episódios mantidos)", "ok"); loadPcFolders();
};
