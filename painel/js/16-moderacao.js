// Comentários, reportes, avaliações e notificações.
// ---------- Comentários ----------
let cmts = [];
async function loadComments(){ loadedAt.cmts = Date.now();
  const { data, error } = await sb.from("episode_comments").select("*").order("created_at",{ascending:false}).limit(200);
  if (error) return toast(error.message);
  cmts = data || []; renderComments(); renderHome();
}
function renderComments(){
  const q = $("cQ").value.toLowerCase();
  $("cBody").innerHTML = cmts.filter(c => !q || (c.author_name+c.body+c.episode_key).toLowerCase().includes(q)).map(c => {
    const [path, season, ep] = c.episode_key.split(":");
    return `<tr><td style="white-space:nowrap">${new Date(c.created_at).toLocaleString("pt-BR")}</td><td style="white-space:nowrap">${esc(c.author_name)}</td>
      <td style="max-width:420px">${esc(c.body)}</td><td class="mono">${esc(path)} T${esc(season)} E${esc(ep)}</td>
      <td><button class="btn r s" onclick="delC(${c.id})">Apagar</button></td></tr>`;
  }).join("") || '<tr><td colspan="5" class="empty">Nenhum comentário.</td></tr>';
}
$("cQ").oninput = renderComments; $("cReload").onclick = loadComments;
window.delC = async id => { if (!confirm("Apagar este comentário?")) return; const { error } = await sb.from("episode_comments").delete().eq("id", id); if (error) return toast(error.message); cmts = cmts.filter(c => c.id !== id); renderComments(); };

// ---------- Reportes e avaliações ----------
const REASONS = { nao_carrega:"Não carrega", travando:"Travando", audio_legenda:"Áudio/legenda", episodio_errado:"Episódio errado", qualidade:"Qualidade ruim", outro:"Outro" };
let reps = [];
const UR_REASON = { spam: "Spam", ofensivo: "Ofensivo", falso: "Conta falsa", conteudo: "Conteúdo impróprio", outro: "Outro" };
let userReps = [];
async function loadUserReports(){
  const { data, error } = await sb.rpc("admin_user_reports"); if (error) return;
  userReps = data || [];
  $("urBody").innerHTML = userReps.map((r, i) => `<tr style="${r.status === "resolvido" ? "opacity:.55" : ""}"><td style="white-space:nowrap">${new Date(r.created_at).toLocaleString("pt-BR")}</td>
      <td>${esc(r.reported_name)}${r.reported_email ? `<div class="note" style="margin:0">${esc(r.reported_email)}</div>` : ""}${r.total > 1 ? ` <span class="tag adm">${r.total} denúncias</span>` : ""}</td>
      <td><span class="tag">${esc(UR_REASON[r.reason] || r.reason)}</span></td><td style="font-size:12px;color:var(--mut);max-width:320px">${esc(r.details || "—")}</td>
      <td>${esc(r.reporter_name)}</td>
      <td style="white-space:nowrap"><a class="btn g" style="margin:0" target="_blank" rel="noopener" href="https://betteranime.org/u/${esc(r.reported)}">Ver perfil</a>
        ${r.status === "aberto" ? `<button class="btn g" data-urdone="${i}" style="margin:0">Resolver</button>` : ""}</td></tr>`).join("")
    || '<tr><td colspan="6" class="empty">Nenhuma denúncia.</td></tr>';
}
$("urBody").addEventListener("click", async e => {
  const b = e.target.closest("[data-urdone]"); if (!b) return;
  const { error } = await sb.from("user_reports").update({ status: "resolvido" }).eq("id", userReps[+b.dataset.urdone].id);
  if (error) return toast(error.message); toast("Denúncia resolvida"); loadUserReports();
});
$("sgBody").addEventListener("change", async e => {
  const sel = e.target.closest("[data-sg]"); if (!sel) return;
  const { error } = await sb.from("suggestions").update({ status: sel.value }).eq("id", sgRows[+sel.dataset.sg].id);
  toast(error ? error.message : "Sugestão atualizada");
});
async function loadReports(){ loadedAt.reports = Date.now(); loadUserReports(); loadSuggestions();
  const { data, error } = await sb.from("episode_reports").select("*, profiles(name,email)").order("created_at",{ascending:false}).limit(300);
  if (error) return toast(error.message, "err");
  reps = data || []; renderReports();
  const { data: rt } = await sb.rpc("admin_episode_ratings", { p_limit: 30 });
  $("rRated").textContent = (rt||[]).length;
  $("rtBody").innerHTML = (rt||[]).map(r => { const [path, season, ep] = r.episode_key.split(":");
    return `<tr><td>${esc(r.anime_title || path)}</td><td>T${esc(season)} E${esc(ep)}</td><td>${r.amei}</td><td>${r.gostei}</td><td>${r.nao_gostei}</td><td><b>${r.total}</b></td></tr>`; }).join("")
    || '<tr><td colspan="6" class="empty">Nenhuma avaliação ainda.</td></tr>';
}
function renderReports(){
  const f = $("rFilter").value, q = $("rQ").value.toLowerCase();
  const open = reps.filter(r => r.status === "aberto");
  $("rOpen").textContent = open.length;
  $("rDay").textContent = reps.filter(r => Date.now() - new Date(r.created_at) < 864e5).length;
  const cnt = {}; open.forEach(r => cnt[r.reason] = (cnt[r.reason]||0) + 1);
  const top = Object.entries(cnt).sort((a,b) => b[1]-a[1])[0]; $("rTop").textContent = top ? REASONS[top[0]] : "—";
  const b = $("rBadge"); b.textContent = open.length; b.classList.toggle("hidden", !open.length);
  $("rBody").innerHTML = reps.filter(r => (f === "all" || r.status === f) &&
      (!q || [r.anime_title, r.episode_label, r.details, r.profiles?.name, r.profiles?.email].join(" ").toLowerCase().includes(q))).map(r =>
    `<tr><td style="white-space:nowrap">${new Date(r.created_at).toLocaleString("pt-BR")}</td>
      <td style="white-space:nowrap">${esc(r.profiles?.name || "—")}<br><small class="muted">${esc(r.profiles?.email || "")}</small></td>
      <td><b>${esc(r.anime_title)}</b><br><small class="muted">${esc(r.episode_label)}${r.app_version ? " • v" + r.app_version : ""}</small></td>
      <td><span class="tag ${r.status === 'aberto' ? 'free' : 'vip'}">${esc(REASONS[r.reason] || r.reason)}</span></td>
      <td style="max-width:320px">${esc(r.details) || '<span class="muted">—</span>'}</td>
      <td style="white-space:nowrap">${r.status === "aberto" ? `<button class="btn s" onclick="resR(${r.id})">Resolver</button> ` : ""}<button class="btn r s" onclick="delR(${r.id})">Apagar</button></td></tr>`).join("")
    || '<tr><td colspan="6" class="empty">Nenhum reporte.</td></tr>';
}
$("rFilter").onchange = renderReports; $("rQ").oninput = renderReports; $("rReload").onclick = loadReports;
window.resR = async id => { const { error } = await sb.from("episode_reports").update({ status:"resolvido" }).eq("id", id);
  if (error) return toast(error.message, "err"); const r = reps.find(x => x.id === id); if (r) r.status = "resolvido"; renderReports(); toast("Marcado como resolvido"); };
window.delR = async id => { if (!confirm("Apagar este reporte?")) return; const { error } = await sb.from("episode_reports").delete().eq("id", id);
  if (error) return toast(error.message, "err"); reps = reps.filter(x => x.id !== id); renderReports(); };

// ---------- Notificações ----------
async function loadNotifs(){ loadedAt.notif = Date.now();
  // Cada conta só lê os avisos dela e os gerais; o painel vê todos por uma função só de admin.
  const { data, error } = await sb.rpc("admin_notifications", { p_limit: 100 });
  if (error) { $("ntBody").innerHTML = `<tr><td colspan="6" class="empty">Erro: ${esc(error.message)}</td></tr>`; return; }
  $("ntBody").innerHTML = (data||[]).map(n => `<tr><td>${new Date(n.created_at).toLocaleString("pt-BR")}</td><td><span class="tag ${n.kind==='vip'?'vip':'free'}">${esc(n.kind)}</span></td>
    <td>${esc(n.about)}</td><td>${esc(n.message)}</td><td>${n.user_id ? esc(n.email || n.name || "conta apagada") : "Todos"}</td><td><button class="btn r s" onclick="delN(${n.id})">Apagar</button></td></tr>`).join("") || '<tr><td colspan="6" class="empty">Nenhuma notificação.</td></tr>';
}
["ntAbout","ntMsg"].forEach(id => $(id).addEventListener("input", () => {
  $(id+"C").textContent = $(id).value.length + "/" + $(id).maxLength;
  $("ntPvT").textContent = $("ntAbout").value || "Sobre"; $("ntPvM").textContent = $("ntMsg").value || "A mensagem aparece aqui.";
}));
$("ntBtn").onclick = async () => {
  if (!$("ntAbout").value.trim() || !$("ntMsg").value.trim()) return toast("Preencha sobre e mensagem");
  const at = $("ntAt").value ? new Date($("ntAt").value) : null;
  if (at && at.getTime() > Date.now() + 30000) {
    const { error } = await sb.from("scheduled_notices").insert({ about:$("ntAbout").value.trim(), message:$("ntMsg").value.trim(), user_id:$("ntTo").value || null, publish_at: at.toISOString(), created_by: me.id });
    if (error) return toast(error.message);
    toast("Agendada para " + at.toLocaleString("pt-BR")); $("ntAbout").value = $("ntMsg").value = $("ntAt").value = ""; loadScheduled(); return;
  }
  const { error } = await sb.from("notifications").insert({ about:$("ntAbout").value.trim(), message:$("ntMsg").value.trim(), user_id:$("ntTo").value || null });
  if (error) return toast(error.message); toast("Enviada"); $("ntAbout").value = $("ntMsg").value = $("ntAt").value = ""; loadNotifs();
};
async function loadScheduled(){
  const { data } = await sb.from("scheduled_notices").select("*").is("sent_at", null).order("publish_at");
  $("ntSched").innerHTML = (data || []).length ? '<b style="font-size:13px">Agendadas</b>' + data.map(n => `<div style="display:flex;gap:8px;align-items:center;justify-content:space-between;padding:6px 0;border-bottom:1px solid var(--line)">
      <span style="font-size:13px">${new Date(n.publish_at).toLocaleString("pt-BR")} · <b>${esc(n.about)}</b></span>
      <button class="btn g" data-schdel="${n.id}" style="margin:0">Cancelar</button></div>`).join("") : "";
}
$("ntSched").addEventListener("click", async e => {
  const b = e.target.closest("[data-schdel]"); if (!b) return;
  const { error } = await sb.from("scheduled_notices").delete().eq("id", +b.dataset.schdel);
  if (error) return toast(error.message); toast("Agendamento cancelado"); loadScheduled();
});
window.delN = async id => {
  if (!confirm("Apagar esta notificação?")) return;
  const { error } = await sb.rpc("admin_delete_notification", { p_id: id });
  if (error) return toast(error.message, "err"); toast("Notificação apagada", "ok"); loadNotifs();
};
