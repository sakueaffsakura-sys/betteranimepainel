// Avisos de anúncios e estatísticas.
// ---------- Avisos de anúncios ----------
const REASON = { abandono:"Fechou durante o anúncio", bloqueador:"Possível bloqueador", app_modificado:"Possível app modificado" };
let alerts = [];
async function loadAlerts(){ loadedAt.alerts = Date.now();
  const { data, error } = await sb.from("ad_alerts").select("*").order("created_at",{ascending:false}).limit(300);
  if (error) return;
  alerts = data || []; renderAlerts(); renderHome();
}
function renderAlerts(){
  const f = $("aFilter").value, open = alerts.filter(a => !a.resolved);
  const b = $("aBadge"); b.textContent = open.length; b.classList.toggle("hidden", !open.length);
  $("aOpen").textContent = open.length;
  $("aAband").textContent = open.filter(a => a.reason_code==="abandono").length;
  $("aBlock").textContent = open.filter(a => a.reason_code==="bloqueador").length;
  $("aMod").textContent = open.filter(a => a.reason_code==="app_modificado").length;
  const rows = alerts.filter(a => f==="all" || (f==="open" ? !a.resolved : a.resolved));
  $("aBody").innerHTML = rows.map(a => `<tr><td style="white-space:nowrap">${new Date(a.created_at).toLocaleString("pt-BR")}</td><td>${esc(a.name)}</td><td>${esc(a.email)}</td>
    <td class="reason"><span class="tag t-${esc(a.reason_code)}">${esc(REASON[a.reason_code]||a.reason_code)}</span><small>${esc(a.reason)}</small></td>
    <td style="white-space:nowrap">${a.resolved ? '<span class="tag t-ok">Resolvido</span>' : `<button class="btn g s" onclick="resolveA(${a.id})">Resolver</button>`}<button class="btn r s" onclick="delA(${a.id})">Apagar</button></td></tr>`).join("")
    || '<tr><td colspan="5" class="empty">Nenhum aviso.</td></tr>';
}
$("aFilter").onchange = renderAlerts;
window.resolveA = async id => { const { error } = await sb.from("ad_alerts").update({ resolved:true }).eq("id", id); if (error) return toast(error.message); loadAlerts(); };
window.delA = async id => { if (!confirm("Apagar este aviso?")) return; await sb.from("ad_alerts").delete().eq("id", id); loadAlerts(); };
// Atualiza a cada minuto só com a aba do navegador visível.
setInterval(() => { if (me && !document.hidden) loadAlerts(); }, 60000);

// ---------- Estatísticas ----------
let statDays = 7;
async function loadStats(){
  const { data, error } = await sb.rpc("admin_stats", { p_days: statDays });
  if (error) return toast(error.message, "err");
  const t = data.totals || {};
  $("sPlays").textContent = t.plays ?? 0; $("sWatched").textContent = t.watched ?? 0; $("sAds").textContent = t.ads ?? 0; $("sUsers").textContent = t.users ?? 0;
  const top = data.top || [], maxTop = Math.max(1, ...top.map(x => x.plays));
  $("sTop").innerHTML = top.map((x,i) => `<div class="fi"><span class="rank">${i+1}</span><div style="flex:1;min-width:0"><b>${esc(x.title || x.path)}</b>
    <div class="meter"><i style="width:${x.plays*100/maxTop}%"></i></div></div><time>${x.plays} ep · ${x.users} pessoa(s)</time></div>`).join("")
    || '<div class="empty">Sem dados ainda. Os números aparecem quando a v53 estiver nos celulares.</div>';
  const hrs = Array(24).fill(0); (data.hours || []).forEach(h => hrs[h.hour] = h.plays); const mh = Math.max(1, ...hrs);
  $("sHours").innerHTML = hrs.map((v,h) => `<div class="bc" title="${h}h: ${v}"><div class="bp"><i style="height:${v*100/mh}%;width:70%;max-width:12px;background:linear-gradient(#ffb36b,#ff6a3d)"></i></div><span>${h%3 ? "" : h+"h"}</span></div>`).join("");
  const act = data.active || [], ma = Math.max(1, ...act.map(a => a.users));
  $("sActive").innerHTML = act.map(a => `<div class="bc" title="${a.day}: ${a.users}"><div class="bp"><i style="height:${a.users*100/ma}%;width:60%;max-width:16px;background:linear-gradient(#86adff,#3d6df2)"></i></div><span>${a.day.slice(8)}/${a.day.slice(5,7)}</span></div>`).join("")
    || '<div class="empty" style="grid-column:1/-1">Sem dados ainda.</div>';
  $("sActive").style.gridTemplateColumns = `repeat(${Math.max(act.length,1)},1fr)`;
}
document.querySelectorAll("#sDays button").forEach(b => b.onclick = () => {
  statDays = +b.dataset.d; document.querySelectorAll("#sDays button").forEach(x => x.classList.toggle("on", x===b)); loadStats();
});
