// Fotos de perfil e banners do perfil.
// ---------- Fotos de perfil (colunas) ----------
let avGroups = [];
// ---------- Banners do perfil ----------
const BN_BUCKET = "banner-gallery", BN_W = 1500, BN_H = 500, BN_MAX = 300;
let banners = [];
async function loadBanners(){
  const [{ data, error }, used] = await Promise.all([
    sb.from("profile_banners").select("id,url,title,position,active,created_at").order("position").order("id"),
    sb.from("profiles").select("banner_url").neq("banner_url", "").limit(10000)
  ]);
  if (error) { $("bnGrid").innerHTML = `<div class="empty">Erro: ${esc(error.message)}</div>`; return; }
  banners = data || [];
  const uses = {}; for (const r of used.data || []) uses[r.banner_url] = (uses[r.banner_url] || 0) + 1;
  $("bnTotal").textContent = banners.length ? `(${banners.length}, ${banners.filter(b => b.active).length} visíveis)` : "";
  $("bnGrid").innerHTML = banners.map((b, i) => `<div class="bnItem ${b.active ? "" : "off"}">
      ${bnIsVideoUrl(b.url) ? `<video src="${esc(b.url)}" muted loop autoplay playsinline preload="metadata"></video>` : `<img src="${esc(b.url)}" alt="" loading="lazy" referrerpolicy="no-referrer">`}
      <div class="bnBar"><span>${uses[b.url] ? `${uses[b.url]} conta(s) usando` : "Ninguém usando"}${b.active ? "" : " · oculto"}</span>
        <button class="btn s g" title="Mover para a esquerda" ${i ? "" : "disabled"} onclick="bnMove(${b.id},-1)">◀</button>
        <button class="btn s g" title="Mover para a direita" ${i < banners.length - 1 ? "" : "disabled"} onclick="bnMove(${b.id},1)">▶</button>
        <button class="btn s g" onclick="bnToggle(${b.id})">${b.active ? "Ocultar" : "Mostrar"}</button>
        <button class="btn s r" onclick="bnDel(${b.id})">Apagar</button></div></div>`).join("")
    || '<div class="empty">Nenhum banner ainda. Envie imagens do PC ou cole links acima.</div>';
}
$("bnReload").onclick = () => loadBanners();
window.bnMove = async (id, dir) => {
  const i = banners.findIndex(b => b.id === id), j = i + dir; if (i < 0 || j < 0 || j >= banners.length) return;
  const list = banners.slice(); [list[i], list[j]] = [list[j], list[i]];
  for (const [k, b] of list.entries()) {
    if (b.position === k) continue;
    const { error } = await sb.from("profile_banners").update({ position: k }).eq("id", b.id);
    if (error) return toast(error.message, "err");
  }
  loadBanners();
};
window.bnToggle = async id => {
  const b = banners.find(x => x.id === id); if (!b) return;
  const { error } = await sb.from("profile_banners").update({ active: !b.active }).eq("id", id);
  if (error) return toast(error.message, "err"); toast(b.active ? "Banner oculto" : "Banner visível", "ok"); loadBanners();
};
window.bnDel = async id => {
  const b = banners.find(x => x.id === id); if (!b) return;
  if (!confirm("Apagar este banner? Quem usa volta para a capa padrão.")) return;
  const { error } = await sb.from("profile_banners").delete().eq("id", id);
  if (error) return toast(error.message, "err");
  const mine = sb.storage.from(BN_BUCKET).getPublicUrl("x").data.publicUrl.replace(/x$/, "");
  if (b.url.startsWith(mine)) await sb.storage.from(BN_BUCKET).remove([b.url.slice(mine.length)]);
  toast("Banner apagado", "ok"); loadBanners();
};
// Corta no meio em 3:1 e salva 1500×500 (webp; jpg se o navegador não fizer webp).
async function bnPrepare(file){
  const bmp = await createImageBitmap(file);
  let sw = bmp.width, sh = Math.round(bmp.width / 3);
  if (sh > bmp.height) { sh = bmp.height; sw = sh * 3; }
  const c = document.createElement("canvas"); c.width = BN_W; c.height = BN_H;
  const x = c.getContext("2d"); x.imageSmoothingQuality = "high";
  x.drawImage(bmp, (bmp.width - sw) / 2, (bmp.height - sh) / 2, sw, sh, 0, 0, BN_W, BN_H);
  bmp.close?.();
  let blob = await new Promise(r => c.toBlob(r, "image/webp", 0.86));
  if (!blob || blob.type !== "image/webp") blob = await new Promise(r => c.toBlob(r, "image/jpeg", 0.88));
  if (!blob) throw new Error("não abriu");
  const bytes = new Uint8Array(await blob.arrayBuffer());
  let hash;
  if (crypto.subtle) hash = [...new Uint8Array(await crypto.subtle.digest("SHA-256", bytes))].slice(0, 12).map(b => b.toString(16).padStart(2, "0")).join("");
  else { let h = 0xcbf29ce484222325n; for (const b of bytes) { h ^= BigInt(b); h = (h * 0x100000001b3n) & 0xffffffffffffffffn; } hash = h.toString(16).padStart(16, "0"); }
  return { blob, hash, ext: blob.type === "image/webp" ? "webp" : "jpg" };
}
const bnIsVideoUrl = u => /\.(mp4|webm|mov|m4v)(\?|#|$)/i.test(u);
const bnIsVideoFile = f => /^video\//.test(f.type) || /\.(mp4|webm|m4v)$/i.test(f.name);
// GIF e WebP animado vão do jeito que estão (cortar no canvas tiraria a animação).
async function bnIsAnimated(file){
  const head = new Uint8Array(await file.slice(0, 64 * 1024).arrayBuffer());
  const txt = (a, b) => String.fromCharCode(...head.slice(a, b));
  if (txt(0, 4) === "GIF8") return "gif";
  if (txt(0, 4) === "RIFF" && txt(8, 12) === "WEBP" && txt(12, 16) === "VP8X" && (head[20] & 0x02)) return "webp";
  return "";
}
async function bnHash(bytes){
  if (crypto.subtle) return [...new Uint8Array(await crypto.subtle.digest("SHA-256", bytes))].slice(0, 12).map(b => b.toString(16).padStart(2, "0")).join("");
  let h = 0xcbf29ce484222325n; for (const b of bytes) { h ^= BigInt(b); h = (h * 0x100000001b3n) & 0xffffffffffffffffn; } return h.toString(16).padStart(16, "0");
}
async function bnUpload(file){
  // Vídeo (MP4/WebM): vai inteiro, com o som.
  if (bnIsVideoFile(file)) {
    if (file.size > 30 * 1024 * 1024) throw new Error("vídeo maior que 30 MB");
    const bytes = new Uint8Array(await file.arrayBuffer());
    const webm = /webm/i.test(file.type) || /\.webm$/i.test(file.name);
    const type = webm ? "video/webm" : "video/mp4";
    const path = `${await bnHash(bytes)}.${webm ? "webm" : "mp4"}`;
    const { error } = await sb.storage.from(BN_BUCKET).upload(path, new Blob([bytes], { type }), { contentType: type, cacheControl: "31536000", upsert: true });
    if (error) throw error;
    return sb.storage.from(BN_BUCKET).getPublicUrl(path).data.publicUrl;
  }
  const anim = await bnIsAnimated(file);
  if (anim) {
    if (file.size > 8 * 1024 * 1024) throw new Error("GIF maior que 8 MB");
    const bytes = new Uint8Array(await file.arrayBuffer());
    const path = `${await bnHash(bytes)}.${anim}`;
    const { error } = await sb.storage.from(BN_BUCKET).upload(path, new Blob([bytes], { type: anim === "gif" ? "image/gif" : "image/webp" }),
      { contentType: anim === "gif" ? "image/gif" : "image/webp", cacheControl: "31536000", upsert: true });
    if (error) throw error;
    return sb.storage.from(BN_BUCKET).getPublicUrl(path).data.publicUrl;
  }
  const { blob, hash, ext } = await bnPrepare(file);
  const path = `${hash}.${ext}`;
  const { error } = await sb.storage.from(BN_BUCKET).upload(path, blob, { contentType: blob.type, cacheControl: "31536000", upsert: true });
  if (error) throw error;
  return sb.storage.from(BN_BUCKET).getPublicUrl(path).data.publicUrl;
}
function bnProgress(done, total, text){
  $("bnProg").classList.remove("hidden");
  $("bnBar").style.width = `${total ? Math.round(done / total * 100) : 100}%`; $("bnTxt").textContent = text;
}
// Salva no fim da lista, na ordem, sem repetir o que já existe.
async function bnSave(urls){
  await loadBanners();
  const have = new Set(banners.map(b => b.url));
  const fresh = [...new Set(urls)].filter(u => u && !have.has(u));
  let pos = banners.length ? Math.max(...banners.map(b => b.position)) + 1 : 0;
  if (fresh.length) {
    const { error } = await sb.from("profile_banners").insert(fresh.map(url => ({ url, position: pos++ })));
    if (error) throw error;
  }
  return { added: fresh.length, repeated: urls.length - fresh.length };
}
async function bnImportFiles(files){
  files = [...files].filter(f => isImg(f) || bnIsVideoFile(f));
  if (!files.length) return toast("Nenhuma imagem ou vídeo (use JPG, PNG, WEBP, GIF ou MP4)");
  if (files.length > BN_MAX) return toast(`Envie no máximo ${BN_MAX} por vez`);
  let done = 0, failed = 0; const urls = new Array(files.length).fill(null);
  bnProgress(0, files.length, `Enviando 0 de ${files.length}…`);
  await avPool(files, 3, async (f, i) => {
    try { urls[i] = await bnUpload(f); } catch { failed++; }
    done++; bnProgress(done, files.length, `Enviando ${done} de ${files.length}…${failed ? ` (${failed} com erro)` : ""}`);
  });
  try {
    const { added, repeated } = await bnSave(urls.filter(Boolean));
    const msg = `${added} banner(s) adicionado(s)` + (repeated ? `, ${repeated} repetido(s)` : "") + (failed ? `, ${failed} não abriram` : "");
    bnProgress(1, 1, "Pronto: " + msg + "."); toast(msg, failed ? "warn" : "ok");
  } catch (e) { bnProgress(1, 1, "Erro: " + e.message); toast("Erro: " + e.message, "err"); }
  loadBanners();
}
$("bnFiles").onchange = e => { const f = e.target.files; if (f?.length) bnImportFiles(f); e.target.value = ""; };
const bnDrop = $("bnDrop");
bnDrop.addEventListener("dragover", e => { e.preventDefault(); bnDrop.classList.add("over"); });
bnDrop.addEventListener("dragleave", () => bnDrop.classList.remove("over"));
bnDrop.addEventListener("drop", e => { e.preventDefault(); bnDrop.classList.remove("over"); if (e.dataTransfer?.files?.length) bnImportFiles(e.dataTransfer.files); });
// O vídeo abre? (carrega só o começo, até 15 s)
function bnProbeVideo(url){
  return new Promise(res => {
    const v = document.createElement("video"); let done = false;
    const end = ok => { if (!done) { done = true; clearTimeout(t); v.removeAttribute("src"); v.load(); res(ok); } };
    const t = setTimeout(() => end(false), 15000);
    v.muted = true; v.preload = "metadata";
    v.onloadedmetadata = () => end(v.videoWidth > 0); v.onerror = () => end(false);
    v.src = url;
  });
}
function bnCountLinks(){
  const { ok, bad, dup } = avParseLinks($("bnLinks").value);
  const have = new Set(banners.map(b => b.url)), inList = ok.filter(u => have.has(u)).length;
  $("bnCount").textContent = !ok.length && !bad.length ? "" : `${ok.length - inList} link(s) novo(s)` + (inList ? ` · ${inList} já na lista` : "")
    + (dup ? ` · ${dup} repetido(s)` : "") + (bad.length ? ` · ${bad.length} inválido(s)` : "");
}
$("bnLinks").addEventListener("input", bnCountLinks);
$("bnClear").onclick = () => { $("bnLinks").value = ""; bnCountLinks(); };
$("bnAddLinks").onclick = async () => {
  const { ok, bad } = avParseLinks($("bnLinks").value);
  if (!ok.length) return toast(bad.length ? "Nenhum link válido (um link de imagem por linha)" : "Cole pelo menos um link");
  if (ok.length > BN_MAX) return toast(`Adicione no máximo ${BN_MAX} por vez`);
  const copy = $("bnCopy").checked, skip = $("bnSkip").checked, btn = $("bnAddLinks");
  btn.disabled = true;
  const have = new Set(banners.map(b => b.url)), urls = new Array(ok.length).fill(null);
  let done = 0, copied = 0, linked = 0, broken = 0, already = 0;
  const tick = () => bnProgress(done, ok.length, `Conferindo ${done} de ${ok.length}…${broken ? ` (${broken} não ${broken === 1 ? "abriu" : "abriram"})` : ""}`);
  tick();
  await avPool(ok, 4, async (url, i) => {
    try {
      if (have.has(url)) { already++; return; }
      if (bnIsVideoUrl(url)) {
        if (skip && !(await bnProbeVideo(url))) { broken++; return; }
        urls[i] = url; linked++; return;
      }
      if (copy) {
        try {
          const r = await fetch(url, { mode: "cors", credentials: "omit", referrerPolicy: "no-referrer" });
          if (r.ok) { const blob = await r.blob(); if (blob.size <= 8 * 1024 * 1024) { urls[i] = await bnUpload(new File([blob], "banner", { type: blob.type || "image/jpeg" })); copied++; return; } }
        } catch {}
      }
      if (skip && !(await avProbe(url))) { broken++; return; }
      urls[i] = url; linked++;
    } finally { done++; tick(); }
  });
  try {
    const { added, repeated } = await bnSave(urls.filter(Boolean));
    const msg = `${added} banner(s) adicionado(s)` + (copy && copied ? ` (${copied} copiados, ${linked} como link)` : "")
      + (repeated + already ? `, ${repeated + already} já estavam` : "")
      + (broken ? `, ${broken} não ${broken === 1 ? "abriu" : "abriram"}` : "") + (bad.length ? `, ${bad.length} inválido(s)` : "");
    bnProgress(1, 1, "Pronto: " + msg + "."); toast(msg, broken || bad.length ? "warn" : "ok");
    if (added) { $("bnLinks").value = ""; bnCountLinks(); }
  } catch (e) { bnProgress(1, 1, "Erro: " + e.message); toast("Erro: " + e.message, "err"); }
  btn.disabled = false; loadBanners();
};

async function loadAvatars(){
  const { data, error } = await sb.from("avatar_groups").select("id,name,position,avatar_images(id,url,position)").order("position").order("id");
  if (error) { $("avGroups").innerHTML = `<div class="empty">Erro: ${esc(error.message)}</div>`; return; }
  avGroups = (data || []).map(g => ({ ...g, avatar_images: (g.avatar_images || []).sort((a,b) => a.position - b.position || a.id - b.id) }));
  renderAvatars();
}
function renderAvatars(){
  $("avNames").innerHTML = avGroups.map(g => `<option value="${esc(g.name)}"></option>`).join("");
  avBulkCount();
  if (!avGroups.length) { $("avGroups").innerHTML = `<div class="card"><div class="empty">Nenhuma coluna ainda. Crie a primeira acima.</div></div>`; return; }
  $("avGroups").innerHTML = avGroups.map((g, gi) => `<div class="card">
    <div class="avHead"><h3>${esc(g.name)} <small style="color:var(--mut);font-weight:400">· ${g.avatar_images.length} foto(s)</small></h3>
      <button class="btn s g" onclick="avMoveGroup(${g.id},-1)" ${gi===0?"disabled":""} title="Subir">↑</button>
      <button class="btn s g" onclick="avMoveGroup(${g.id},1)" ${gi===avGroups.length-1?"disabled":""} title="Descer">↓</button>
      <button class="btn s g" onclick="avRename(${g.id})">Renomear</button>
      <button class="btn s g" onclick="avAddLink(${g.id})">Colar links</button>
      <label class="btn s g" style="cursor:pointer" title="Enviar todas as fotos de uma pasta para esta coluna">Enviar pasta<input type="file" webkitdirectory directory multiple hidden onchange="avUpload(${g.id}, this)"></label>
      <button class="btn s" style="background:#e5484d" onclick="avDelGroup(${g.id})">Apagar coluna</button></div>
    <div class="avGrid">${g.avatar_images.map((im, ii) => `<div class="avItem"><img src="${esc(im.url)}" loading="lazy" alt="">
        <button onclick="avDelImg(${im.id})" title="Apagar foto">×</button>
        <span class="mv"><button onclick="avMoveImg(${g.id},${im.id},-1)" ${ii===0?"disabled":""} title="Para a esquerda">‹</button><button onclick="avMoveImg(${g.id},${im.id},1)" ${ii===g.avatar_images.length-1?"disabled":""} title="Para a direita">›</button></span></div>`).join("")}
      <label class="avAdd" title="Adicionar fotos">+<input type="file" accept="image/*" multiple hidden onchange="avUpload(${g.id}, this)"></label>
    </div></div>`).join("");
}
$("avNewBtn").onclick = async () => {
  const name = $("avNewName").value.trim(); if (!name) { toast("Dê um nome à coluna"); return; }
  const pos = avGroups.length ? Math.max(...avGroups.map(g => g.position)) + 1 : 0;
  const { error } = await sb.from("avatar_groups").insert({ name, position: pos });
  if (error) { toast("Erro: " + error.message); return; }
  $("avNewName").value = ""; toast("Coluna criada", "ok"); loadAvatars();
};
window.avRename = async id => {
  const g = avGroups.find(x => x.id === id); const name = (prompt("Novo nome da coluna", g.name) || "").trim(); if (!name || name === g.name) return;
  const { error } = await sb.from("avatar_groups").update({ name: name.slice(0,40) }).eq("id", id);
  if (error) toast("Erro: " + error.message); else { toast("Coluna atualizada", "ok"); loadAvatars(); }
};
window.avDelGroup = async id => {
  const g = avGroups.find(x => x.id === id);
  if (!confirm(`Apagar a coluna "${g.name}" e as ${g.avatar_images.length} foto(s) dela? Quem já usa uma dessas fotos fica sem ela.`)) return;
  const { error } = await sb.from("avatar_groups").delete().eq("id", id);
  if (error) { toast("Erro: " + error.message); return; }
  await avRemoveFiles(g.avatar_images.map(im => im.url));
  toast("Coluna apagada", "ok"); loadAvatars();
};
window.avMoveGroup = async (id, dir) => {
  const i = avGroups.findIndex(x => x.id === id), j = i + dir; if (j < 0 || j >= avGroups.length) return;
  [avGroups[i], avGroups[j]] = [avGroups[j], avGroups[i]];
  await Promise.all(avGroups.map((g, k) => sb.from("avatar_groups").update({ position: k }).eq("id", g.id)));
  loadAvatars();
};
window.avMoveImg = async (gid, id, dir) => {
  const list = avGroups.find(x => x.id === gid).avatar_images, i = list.findIndex(x => x.id === id), j = i + dir;
  if (j < 0 || j >= list.length) return;
  [list[i], list[j]] = [list[j], list[i]];
  await Promise.all(list.map((im, k) => sb.from("avatar_images").update({ position: k }).eq("id", im.id)));
  loadAvatars();
};
window.avDelImg = async id => {
  if (!confirm("Apagar esta foto? Quem já usa fica sem ela.")) return;
  const im = avGroups.flatMap(g => g.avatar_images).find(x => x.id === id);
  const { error } = await sb.from("avatar_images").delete().eq("id", id);
  if (error) { toast("Erro: " + error.message); return; }
  if (im) await avRemoveFiles([im.url]);
  toast("Foto apagada", "ok"); loadAvatars();
};
// Fotos guardadas no armazenamento (bucket avatar-gallery, pasta g<coluna>/): apaga o arquivo junto.
const AV_BUCKET = "avatar-gallery";
async function avRemoveFiles(urls){
  const mark = `/storage/v1/object/public/${AV_BUCKET}/`;
  const paths = urls.filter(u => u.includes(mark)).map(u => decodeURIComponent(u.split(mark)[1].split("?")[0]));
  if (paths.length) await sb.storage.from(AV_BUCKET).remove(paths).catch(() => undefined);
}
async function avInsert(gid, urls){
  const g = avGroups.find(x => x.id === gid);
  let pos = g.avatar_images.length ? Math.max(...g.avatar_images.map(x => x.position)) + 1 : 0;
  const { error } = await sb.from("avatar_images").insert(urls.map(url => ({ group_id: gid, url, position: pos++ })));
  if (error) throw error;
}
// "Colar links" de uma coluna: abre o cartão de adicionar em massa já com o nome dela.
window.avAddLink = gid => {
  const g = avGroups.find(x => x.id === gid); if (!g) return;
  $("avBulkName").value = g.name; avBulkCount();
  $("avBulk").scrollIntoView({ behavior: "smooth", block: "start" });
  setTimeout(() => $("avBulkLinks").focus(), 300);
};
