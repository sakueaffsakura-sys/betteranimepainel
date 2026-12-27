// Adicionar fotos em massa por link ou pasta.
// ---------- Adicionar em massa por link ----------
const AV_BULK_MAX = 2000;
// Um link por linha (aceita também separados por espaço ou vírgula). "www.site.com/x.jpg" vira https://; http:// vira https://.
function avParseLinks(text){
  const seen = new Set(), ok = [], bad = []; let dup = 0;
  // Cada linha: os pedaços com ponto são links; uma linha só de palavras conta como inválida.
  const tokens = [];
  for (const line of text.split(/[\r\n]+/)) {
    const parts = line.split(/[\s,;]+/).filter(Boolean), links = parts.filter(t => t.includes("."));
    if (links.length) tokens.push(...links); else if (line.trim()) bad.push(line.trim());
  }
  for (let raw of tokens) {
    raw = raw.trim().replace(/^["'<(]+|[">)]+$/g, ""); if (!raw) continue;
    let u = raw;
    if (/^\/\//.test(u)) u = "https:" + u;
    else if (/^http:\/\//i.test(u)) u = "https://" + u.slice(7);
    else if (!/^https:\/\//i.test(u)) u = "https://" + u;
    let url;
    try { url = new URL(u); } catch { bad.push(raw); continue; }
    if (url.protocol !== "https:" || !url.hostname.includes(".")) { bad.push(raw); continue; }
    const href = url.href;
    if (seen.has(href)) { dup++; continue; }
    seen.add(href); ok.push(href);
  }
  return { ok, bad, dup };
}
function avBulkTarget(){
  const name = $("avBulkName").value.trim();
  return avGroups.find(x => x.name.trim().toLowerCase() === name.toLowerCase()) || null;
}
function avBulkCount(){
  const el = $("avBulkCount"); if (!el) return;
  const { ok, bad, dup } = avParseLinks($("avBulkLinks").value);
  const g = avBulkTarget(), have = new Set(g ? g.avatar_images.map(im => im.url) : []);
  const inCol = ok.filter(u => have.has(u)).length;
  const name = $("avBulkName").value.trim();
  if (!ok.length && !bad.length) { el.textContent = name ? (g ? `Coluna "${g.name}" (${g.avatar_images.length} foto(s)). Cole os links embaixo.` : `A coluna "${name}" será criada.`) : ""; return; }
  el.textContent = `${ok.length - inCol} link(s) novo(s)` + (inCol ? ` · ${inCol} já na coluna` : "") + (dup ? ` · ${dup} repetido(s)` : "")
    + (bad.length ? ` · ${bad.length} inválido(s)` : "") + (name ? (g ? ` → coluna "${g.name}"` : ` → nova coluna "${name}"`) : "");
}
$("avBulkLinks").addEventListener("input", avBulkCount);
$("avBulkName").addEventListener("input", avBulkCount);
$("avBulkClear").onclick = () => { $("avBulkLinks").value = ""; $("avBulkGrid").innerHTML = ""; $("avBulkProg").classList.add("hidden"); avBulkCount(); };

// A foto abre? (carrega a imagem, até 15 s)
function avProbe(url){
  return new Promise(res => {
    const im = new Image(); let done = false;
    const end = ok => { if (!done) { done = true; clearTimeout(t); res(ok && im.naturalWidth > 0); } };
    const t = setTimeout(() => end(false), 15000);
    im.onload = () => end(true); im.onerror = () => end(false);
    im.referrerPolicy = "no-referrer"; im.src = url;
  });
}
// Copia a foto para o armazenamento (precisa que o site dela permita); null se não deu.
async function avCopy(url, gid){
  try {
    const r = await fetch(url, { mode: "cors", credentials: "omit", referrerPolicy: "no-referrer" });
    if (!r.ok) return null;
    const blob = await r.blob();
    if (blob.size > 15 * 1024 * 1024) return null;
    const { blob: out, hash, ext } = await avPrepare(new File([blob], "foto", { type: blob.type || "image/jpeg" }));
    const path = `g${gid}/${hash}.${ext}`;
    const pub = sb.storage.from(AV_BUCKET).getPublicUrl(path).data.publicUrl;
    const { error } = await sb.storage.from(AV_BUCKET).upload(path, out, { contentType: out.type, cacheControl: "31536000", upsert: true });
    return error ? null : pub;
  } catch { return null; }
}
async function avPool(items, n, fn){
  const queue = items.map((x, i) => [x, i]);
  await Promise.all(Array.from({ length: Math.min(n, queue.length) }, async () => {
    while (queue.length) { const [x, i] = queue.shift(); await fn(x, i); }
  }));
}
$("avBulkPrev").onclick = async () => {
  const { ok } = avParseLinks($("avBulkLinks").value);
  if (!ok.length) { toast("Cole pelo menos um link de foto"); return; }
  const list = ok.slice(0, 300);
  $("avBulkGrid").innerHTML = list.map((u, i) => `<div class="avItem" id="avPv${i}" title="${esc(u)}"><img src="${esc(u)}" referrerpolicy="no-referrer" loading="lazy" alt="" onerror="this.style.borderColor='#e5484d';this.style.opacity='.35';this.parentNode.title='Não abriu: '+this.parentNode.title"></div>`).join("")
    + (ok.length > list.length ? `<p class="note" style="width:100%">Prévia das primeiras ${list.length} de ${ok.length}.</p>` : "");
};
$("avBulkBtn").onclick = async () => {
  const btn = $("avBulkBtn");
  const name = $("avBulkName").value.trim();
  if (!name) { toast("Escreva o nome da coluna"); $("avBulkName").focus(); return; }
  const { ok, bad } = avParseLinks($("avBulkLinks").value);
  if (!ok.length) { toast(bad.length ? "Nenhum link válido (use links de imagem, um por linha)" : "Cole pelo menos um link de foto"); return; }
  if (ok.length > AV_BULK_MAX) { toast(`São ${ok.length} links; adicione no máximo ${AV_BULK_MAX} por vez`); return; }
  const copy = $("avBulkCopy").checked, skip = $("avBulkSkip").checked;
  btn.disabled = true;
  const prog = $("avBulkProg"), bar = $("avBulkBar"), txt = $("avBulkTxt"); prog.classList.remove("hidden");
  let done = 0, copied = 0, linked = 0, broken = 0, already = 0;
  const tick = () => { bar.style.width = `${Math.round(done / ok.length * 100)}%`; txt.textContent = `Conferindo ${done} de ${ok.length}… (${copied + linked} prontas${broken ? `, ${broken} não abriram` : ""}${already ? `, ${already} já estavam` : ""})`; };
  tick();
  try {
    let g = avBulkTarget();
    if (!g) {
      const pos = avGroups.length ? Math.max(...avGroups.map(x => x.position)) + 1 : 0;
      const { data, error } = await sb.from("avatar_groups").insert({ name: name.slice(0, 40), position: pos }).select("id,name,position").single();
      if (error) throw error;
      g = { ...data, avatar_images: [] }; avGroups.push(g);
    }
    const have = new Set(g.avatar_images.map(im => im.url));
    const result = new Array(ok.length).fill(null);
    await avPool(ok, 6, async (url, i) => {
      try {
        if (have.has(url)) { already++; return; }
        if (copy) {
          const pub = await avCopy(url, g.id);
          if (pub) { if (have.has(pub)) already++; else { result[i] = pub; copied++; } return; }
        }
        if (skip && !(await avProbe(url))) { broken++; return; }
        result[i] = url; linked++;
      } finally { done++; tick(); }
    });
    // Mantém a ordem em que os links foram colados; tira cópias iguais.
    const urls = [...new Set(result.filter(Boolean))].filter(u => !have.has(u));
    for (let k = 0; k < urls.length; k += 500) await avInsert(g.id, urls.slice(k, k + 500)).then(() => g.avatar_images.push(...urls.slice(k, k + 500).map(url => ({ url, position: 0, id: 0 }))));
    const msg = `${urls.length} foto(s) adicionada(s) em "${g.name}"` + (copied && copy ? ` (${copied} copiadas, ${linked} como link)` : "")
      + (broken ? `, ${broken} não ${broken === 1 ? "abriu" : "abriram"}` : "") + (already ? `, ${already} já ${already === 1 ? "estava" : "estavam"} na coluna` : "") + (bad.length ? `, ${bad.length} link(s) inválido(s)` : "");
    txt.textContent = "Pronto: " + msg + ".";
    toast(msg, broken || bad.length ? "warn" : "ok");
    if (urls.length) { $("avBulkLinks").value = ""; $("avBulkGrid").innerHTML = ""; }
  } catch (e) {
    toast("Erro ao adicionar: " + (e.message || e), "err");
    txt.textContent = "Erro: " + (e.message || e);
  } finally {
    bar.style.width = "100%"; btn.disabled = false;
    loadAvatars();
  }
};
window.avUpload = async (gid, input) => {
  const files = [...input.files]; input.value = ""; if (!files.length) return;
  const g = avGroups.find(x => x.id === gid);
  await avImport([{ gid, name: g ? g.name : "", files }]);
};
const AV_SIZE = 256, AV_MAX = 2000;
const isImg = f => /^image\//.test(f.type) || /\.(jpe?g|png|webp|gif|bmp|avif)$/i.test(f.name);
// Recorta no meio em quadrado e reduz para 256×256 (WEBP; JPEG se o navegador não fizer WEBP).
async function avPrepare(file){
  const bmp = await createImageBitmap(file);
  const side = Math.min(bmp.width, bmp.height);
  const c = document.createElement("canvas"); c.width = c.height = AV_SIZE;
  const x = c.getContext("2d"); x.imageSmoothingQuality = "high";
  x.drawImage(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side, 0, 0, AV_SIZE, AV_SIZE);
  bmp.close?.();
  let blob = await new Promise(r => c.toBlob(r, "image/webp", 0.88));
  if (!blob || blob.type !== "image/webp") blob = await new Promise(r => c.toBlob(r, "image/jpeg", 0.9));
  if (!blob) throw new Error("não abriu");
  const bytes = new Uint8Array(await blob.arrayBuffer());
  let hash;
  if (crypto.subtle) hash = [...new Uint8Array(await crypto.subtle.digest("SHA-256", bytes))].slice(0, 12).map(b => b.toString(16).padStart(2, "0")).join("");
  else { // sem crypto.subtle (página fora de https): FNV-1a de 64 bits
    let h = 0xcbf29ce484222325n; for (const b of bytes) { h ^= BigInt(b); h = (h * 0x100000001b3n) & 0xffffffffffffffffn; }
    hash = h.toString(16).padStart(16, "0");
  }
  return { blob, hash, ext: blob.type === "image/webp" ? "webp" : "jpg" };
}
// Cada lote: { gid } de uma coluna existente ou { name } para criar/achar a coluna pelo nome.
async function avImport(batches){
  batches = batches.map(b => ({ ...b, files: b.files.filter(isImg) })).filter(b => b.files.length);
  const total = batches.reduce((n, b) => n + b.files.length, 0);
  if (!total) { toast("Nenhuma imagem encontrada (use JPG, PNG, WEBP ou GIF)"); return; }
  if (total > AV_MAX) { toast(`São ${total} fotos; envie no máximo ${AV_MAX} por vez`); return; }
  const prog = $("avProg"), bar = $("avBar"), txt = $("avProgTxt");
  prog.classList.remove("hidden");
  let done = 0, added = 0, skipped = 0, failed = 0, why = "";
  const tick = () => { bar.style.width = `${Math.round(done / total * 100)}%`; txt.textContent = `Enviando ${done} de ${total}… (${added} novas, ${skipped} repetidas${failed ? `, ${failed} com erro` : ""})`; };
  tick();
  try {
    for (const b of batches) {
      let g = b.gid ? avGroups.find(x => x.id === b.gid) : avGroups.find(x => x.name.trim().toLowerCase() === b.name.trim().toLowerCase());
      if (!g) {
        const pos = avGroups.length ? Math.max(...avGroups.map(x => x.position)) + 1 : 0;
        const { data, error } = await sb.from("avatar_groups").insert({ name: b.name.slice(0, 40) || "Fotos", position: pos }).select("id,name,position").single();
        if (error) throw error;
        g = { ...data, avatar_images: [] }; avGroups.push(g);
      }
      const have = new Set(g.avatar_images.map(im => im.url));
      const urls = [];
      const queue = b.files.toSorted((x, y) => x.name.localeCompare(y.name, "pt-BR", { numeric: true }));
      const work = async () => {
        while (queue.length) {
          const f = queue.shift();
          try {
            const { blob, hash, ext } = await avPrepare(f);
            const path = `g${g.id}/${hash}.${ext}`;
            const url = sb.storage.from(AV_BUCKET).getPublicUrl(path).data.publicUrl;
            if (have.has(url) || urls.includes(url)) { skipped++; continue; }
            const { error } = await sb.storage.from(AV_BUCKET).upload(path, blob, { contentType: blob.type, cacheControl: "31536000", upsert: true });
            if (error) throw error;
            urls.push(url); added++;
          } catch (e) { failed++; why = (e && e.message) || String(e); }
          finally { done++; tick(); }
        }
      };
      await Promise.all(Array.from({ length: 4 }, work));
      if (urls.length) {
        // Mantém a ordem dos nomes dos arquivos.
        await avInsert(g.id, urls);
        g.avatar_images.push(...urls.map(url => ({ url, position: 0, id: 0 })));
      }
    }
    toast(`${added} foto(s) adicionada(s)${skipped ? `, ${skipped} repetida(s) pulada(s)` : ""}${failed ? `, ${failed} não abriram` : ""}`, failed ? "warn" : "ok");
  } catch (e) {
    toast("Erro ao enviar: " + (e.message || e), "err");
  } finally {
    txt.textContent = `Pronto: ${added} novas, ${skipped} repetidas${failed ? `, ${failed} não abriram (${why})` : ""}.`;
    bar.style.width = "100%";
    loadAvatars();
  }
}
// Pasta escolhida: cada subpasta vira uma coluna; fotos soltas vão para a coluna com o nome da pasta.
function avGroupByFolder(files){
  const map = new Map();
  for (const f of files) {
    const parts = (f.webkitRelativePath || f._path || f.name).split("/").filter(Boolean);
    const name = parts.length >= 3 ? parts[parts.length - 2] : parts.length === 2 ? parts[0] : "Fotos";
    if (!map.has(name)) map.set(name, []);
    map.get(name).push(f);
  }
  return [...map].map(([name, list]) => ({ name, files: list }));
}
$("avFolder").onchange = e => { const files = [...e.target.files]; e.target.value = ""; if (files.length) avImport(avGroupByFolder(files)); };
$("avFiles").onchange = e => {
  const files = [...e.target.files]; e.target.value = ""; if (!files.length) return;
  const name = (prompt("Nome da coluna para estas fotos (se já existir, elas entram nela)", "Fotos") || "").trim();
  if (name) avImport([{ name, files }]);
};
// Arrastar pasta ou fotos para o cartão.
async function avReadEntry(entry, path){
  if (entry.isFile) return [await new Promise((ok, no) => entry.file(f => { f._path = path + f.name; ok(f); }, no))];
  const reader = entry.createReader(), out = [];
  for (;;) {
    const batch = await new Promise((ok, no) => reader.readEntries(ok, no));
    if (!batch.length) break;
    for (const e of batch) out.push(...await avReadEntry(e, path + entry.name + "/"));
  }
  return out;
}
const drop = $("avDrop");
["dragenter","dragover"].forEach(ev => drop.addEventListener(ev, e => { e.preventDefault(); drop.style.outline = "2px dashed var(--ac,#4a77f0)"; }));
["dragleave","drop"].forEach(ev => drop.addEventListener(ev, () => { drop.style.outline = ""; }));
drop.addEventListener("drop", async e => {
  e.preventDefault();
  const entries = [...e.dataTransfer.items].map(i => i.webkitGetAsEntry?.()).filter(Boolean);
  let files = [];
  if (entries.length) for (const en of entries) files.push(...await avReadEntry(en, ""));
  else files = [...e.dataTransfer.files];
  if (!files.length) return;
  const folder = entries.some(en => en.isDirectory);
  if (folder) avImport(avGroupByFolder(files));
  else { const name = (prompt("Nome da coluna para estas fotos", "Fotos") || "").trim(); if (name) avImport([{ name, files }]); }
});
