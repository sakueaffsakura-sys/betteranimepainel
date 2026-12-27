// Fila de envio e sugestões dos usuários.
// ---------- Fila de envio ----------
let queueRows = [], queueFilter = "pendente";
const Q_PRI = { 1: "Alta", 2: "Normal", 3: "Baixa" }, Q_AUDIO = { legendado: "Legendado", dublado: "Dublado", ambos: "Dub + Leg" };
async function loadQueue(){ loadedAt.queue = Date.now();
  const { data, error } = await sb.from("upload_tasks").select("*").order("status").order("priority").order("created_at").limit(300);
  if (error) return toast(error.message);
  queueRows = data || [];
  const pend = queueRows.filter(r => r.status !== "feito").length;
  $("qBadge").textContent = pend; $("qBadge").classList.toggle("hidden", !pend);
  const list = queueRows.filter(r => queueFilter === "all" || (queueFilter === "feito" ? r.status === "feito" : r.status !== "feito"));
  $("qList").innerHTML = list.map(r => `<div class="card" style="margin-bottom:10px;${r.status === "feito" ? "opacity:.6" : ""}">
      <div style="display:flex;justify-content:space-between;gap:10px;flex-wrap:wrap;align-items:flex-start">
        <div><b>${esc(r.anime_title)}</b> ${r.episodes ? `<span class="tag">${esc(r.episodes)}</span>` : ""} <span class="tag adm">${Q_AUDIO[r.audio] || r.audio}</span>
          <span class="tag ${r.priority === 1 ? "t-bad" : ""}">${Q_PRI[r.priority]}</span> <span class="tag">${r.status === "fazendo" ? "fazendo" : r.status}</span>
          ${r.note ? `<div class="note" style="margin:4px 0 0">${esc(r.note)}</div>` : ""}
          <div class="note" style="margin:2px 0 0">Adicionado ${new Date(r.created_at).toLocaleDateString("pt-BR")}${r.done_at ? " · feito " + new Date(r.done_at).toLocaleDateString("pt-BR") : ""}</div></div>
        <div style="display:flex;gap:6px;flex-wrap:wrap">
          ${r.status === "pendente" ? `<button class="btn g" data-qst="fazendo" data-qid="${r.id}" style="margin:0">Estou fazendo</button>` : ""}
          ${r.status !== "feito" ? `<button class="btn" data-qst="feito" data-qid="${r.id}" style="margin:0">Feito ✓</button>` : `<button class="btn g" data-qst="pendente" data-qid="${r.id}" style="margin:0">Reabrir</button>`}
          ${r.anime_id ? `<button class="btn g" onclick="openObra('${esc(r.anime_id)}')" style="margin:0">Abrir obra</button>` : ""}
          <button class="btn g" data-qdel="${r.id}" style="margin:0">Apagar</button></div></div></div>`).join("")
    || '<div class="card empty">Nada na fila. Tudo em dia!</div>';
}
$("qSeg").addEventListener("click", e => { const b = e.target.closest("button[data-f]"); if (!b) return;
  queueFilter = b.dataset.f; $("qSeg").querySelectorAll("button").forEach(x => x.classList.toggle("on", x === b)); loadQueue(); });
$("qAdd").onclick = async () => {
  const title = $("qTitle").value.trim(); if (!title) return toast("Coloque o nome do anime");
  const link = $("qLink").value.trim(), animeId = link ? idFromInput(link) || (/^ba_[a-z0-9]{9}$/.test(link) ? link : "") : "";
  if (link && !animeId) return toast("Esse link não parece de uma obra (…/anime/ID)", "err");
  const { error } = await sb.from("upload_tasks").insert({ anime_title: title, episodes: $("qEps").value.trim(), audio: $("qAudio").value,
    priority: +$("qPri").value, note: $("qNote").value.trim(), anime_id: animeId || "" });
  if (error) return toast(error.message); toast("Adicionado na fila"); $("qTitle").value = $("qEps").value = $("qNote").value = $("qLink").value = ""; loadQueue();
};
$("qList").addEventListener("click", async e => {
  const st = e.target.closest("[data-qst]"), del = e.target.closest("[data-qdel]");
  if (st) { const v = st.dataset.qst;
    const patch = { status: v, done_at: v === "feito" ? new Date().toISOString() : null, done_by: v === "feito" ? me.id : null, assigned_to: v === "fazendo" ? me.id : undefined };
    const { error } = await sb.from("upload_tasks").update(patch).eq("id", +st.dataset.qid); if (error) return toast(error.message); loadQueue(); }
  if (del) { if (!confirm("Apagar da fila?")) return; const { error } = await sb.from("upload_tasks").delete().eq("id", +del.dataset.qdel); if (error) return toast(error.message); loadQueue(); }
});

// ---------- Sugestões dos usuários ----------
const SG_KIND = { ideia: "💡 Ideia", anime: "🎬 Pedido de anime", problema: "🐞 Problema" };
let sgRows = [];
async function loadSuggestions(){
  const { data, error } = await sb.from("suggestions").select("*, profiles(name)").order("created_at", { ascending: false }).limit(200);
  if (error) return;
  sgRows = data || [];
  $("sgBody").innerHTML = sgRows.map((r, i) => `<tr style="${r.status === "feita" ? "opacity:.55" : ""}"><td style="white-space:nowrap">${new Date(r.created_at).toLocaleDateString("pt-BR")}</td>
      <td>${SG_KIND[r.kind] || r.kind}</td><td style="max-width:420px">${esc(r.body)}</td><td>${esc(r.profiles?.name || "—")}</td>
      <td><select data-sg="${i}" style="max-width:120px"><option value="nova" ${r.status === "nova" ? "selected" : ""}>Nova</option><option value="vista" ${r.status === "vista" ? "selected" : ""}>Vista</option><option value="feita" ${r.status === "feita" ? "selected" : ""}>Feita</option></select></td></tr>`).join("")
    || '<tr><td colspan="5" class="empty">Nenhuma sugestão ainda.</td></tr>';
}
