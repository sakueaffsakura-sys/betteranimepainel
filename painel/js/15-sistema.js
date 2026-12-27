// Registro, manutenção, backup e falhas do app.
// ---------- Registro ----------
let auditRows = [];
async function loadAudit(){
  const { data, error } = await sb.from("admin_audit").select("*").order("created_at",{ascending:false}).limit(300);
  if (error) return; auditRows = data || []; renderAudit();
}
function renderAudit(){
  const q = $("lgQ").value.toLowerCase();
  const det = d => Object.entries(d||{}).map(([k,v]) => `${esc(k)}: ${esc(typeof v === "string" && /^\d{4}-\d\d-\d\dT/.test(v) ? new Date(v).toLocaleDateString("pt-BR") : (typeof v === "object" ? JSON.stringify(v) : v))}`).join(" · ");
  $("lgBody").innerHTML = auditRows.filter(r => !q || (r.actor_email+r.action+r.target).toLowerCase().includes(q)).map(r =>
    `<tr><td style="white-space:nowrap">${new Date(r.created_at).toLocaleString("pt-BR")}</td><td>${esc(r.actor_email)}</td><td><span class="tag adm">${esc(r.action)}</span></td>
     <td>${esc(r.target)}</td><td style="color:var(--mut);font-size:12px;max-width:380px">${det(r.details)}</td></tr>`).join("")
    || '<tr><td colspan="5" class="empty">Nenhuma ação registrada ainda.</td></tr>';
}
$("lgQ").oninput = renderAudit; $("aReload").onclick = loadAudit;

// ---------- Manutenção e backup ----------
$("mtBtn").onclick = () => {
  if ($("mtOn").checked && !confirm("Ligar a manutenção? O app fica bloqueado para todos (menos administradores) até você desligar.")) return;
  saveCfg({ maintenance: $("mtOn").checked, maintenance_message: $("mtMsg").value.trim() || "Estamos fazendo uma manutenção rápida." },
    $("mtOn").checked ? "Manutenção ligada" : "Manutenção desligada");
};
$("wmBtn").onclick = () => {
  const n = Math.max(0, Math.min(600, Math.round(+$("wmSec").value || 0)));
  saveCfg({ watermark_seconds: n }, n ? `Logo nos primeiros ${n} s de cada episódio` : "Marca d'água desligada");
};
$("bkBtn").onclick = async () => {
  const tables = ["profiles","viewer_profiles","user_library","profile_library","custom_animes","episode_media","anime_intros","blocked_animes",
    "pcloud_folders","profile_banners","avatar_images","avatar_groups","referral_partners","referrals","referral_payouts","vip_events","vip_codes",
    "staff_members","notifications","episode_comments","follows","app_config"];
  const out = { criado_em: new Date().toISOString(), tabelas: {} };
  $("bkBtn").disabled = true;
  try {
    for (const t of tables) {
      $("bkInfo").textContent = "Lendo " + t + "…";
      const rows = [];
      for (let from = 0; ; from += 1000) {
        const { data, error } = await sb.from(t).select("*").range(from, from + 999);
        if (error) { rows.push({ erro: error.message }); break; }
        rows.push(...(data || [])); if (!data || data.length < 1000) break;
      }
      out.tabelas[t] = rows;
    }
    const blob = new Blob([JSON.stringify(out)], { type: "application/json" });
    const a = document.createElement("a"); a.href = URL.createObjectURL(blob);
    a.download = "backup-betteranime-" + new Date().toISOString().slice(0, 10) + ".json"; a.click();
    $("bkInfo").textContent = "Backup baixado (" + Math.round(blob.size / 1024) + " KB).";
  } finally { $("bkBtn").disabled = false; }
};

// ---------- Falhas do app ----------
let crashGroups = [];
async function loadCrashes(){ loadedAt.crash = Date.now();
  const { data, error } = await sb.rpc("admin_crash_groups", { p_days: +$("crDays").value || 14 });
  if (error) { $("crList").innerHTML = `<div class="card empty">${esc(error.message)}</div>`; return; }
  crashGroups = data || []; renderCrashes();
}
function renderCrashes(){
  const day = Date.now() - 86400000, recent = crashGroups.filter(g => new Date(g.last_at).getTime() > day).length;
  $("crBadge").textContent = recent; $("crBadge").classList.toggle("hidden", !recent);
  $("crList").innerHTML = crashGroups.map((g, i) => `<div class="card" style="margin-bottom:12px">
      <div style="display:flex;gap:10px;align-items:flex-start;justify-content:space-between;flex-wrap:wrap">
        <div style="min-width:0;flex:1"><b style="word-break:break-word">${esc(g.error || g.signature)}</b>
          <div class="note" style="margin:4px 0 0">${esc(g.signature)}</div></div>
        <div style="display:flex;gap:6px;flex-wrap:wrap"><span class="tag adm">${g.total}x</span><span class="tag">${g.users} conta(s)</span>
          <span class="tag">última: ${new Date(g.last_at).toLocaleString("pt-BR")}</span></div></div>
      <div class="note" style="margin:8px 0 0">Versões: ${esc(g.versions || "-")} · Celulares: ${esc((g.devices || "").replace(/[{}"]/g, ""))}</div>
      <details style="margin-top:8px"><summary style="cursor:pointer;color:var(--mut)">Ver detalhes do erro</summary>
        <pre class="mono" style="white-space:pre-wrap;font-size:11px;max-height:320px;overflow:auto;background:rgba(0,0,0,.25);padding:10px;border-radius:8px">${esc(g.stack)}</pre></details>
      <div style="margin-top:8px"><button class="btn g" data-crdel="${i}" style="margin:0">Marcar como resolvida (apagar)</button></div>
    </div>`).join("") || '<div class="card empty">Nenhuma falha nesse período. 🎉</div>';
}
$("crList").addEventListener("click", async e => {
  const b = e.target.closest("[data-crdel]"); if (!b) return;
  const g = crashGroups[+b.dataset.crdel]; if (!g || !confirm("Apagar todas as falhas deste grupo?")) return;
  const { error } = await sb.rpc("admin_delete_crashes", { p_signature: g.signature });
  if (error) return toast(error.message); toast("Falha marcada como resolvida"); loadCrashes();
});
$("crReload").onclick = loadCrashes; $("crDays").onchange = loadCrashes;
