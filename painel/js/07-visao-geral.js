// Visão geral (cartões, gráfico e listas da página inicial).
// ---------- Visão geral ----------
let cfgCache = null;
const SHORT = { abandono:"Abandono", bloqueador:"Bloqueador", app_modificado:"APK mod." };
const ago = d => { const s = (Date.now() - new Date(d)) / 1000; if (!d || isNaN(s)) return ""; return s < 60 ? "agora" : s < 3600 ? Math.floor(s/60)+" min" : s < 86400 ? Math.floor(s/3600)+" h" : Math.floor(s/86400)+" d"; };
const avHtml = (url, name) => url ? `<img src="${esc(url)}" loading="lazy" alt="" class="av">` : `<span class="av">${esc((name||"?")[0].toUpperCase())}</span>`;
function perDay(list, field){
  const days = Array(14).fill(0), start = new Date(); start.setHours(0,0,0,0); start.setDate(start.getDate()-13);
  for (const x of list) { const d = Math.floor((new Date(x[field]) - start) / 864e5); if (d >= 0 && d < 14) days[d]++; }
  return days;
}
function spark(id, data, color){
  const el = $(id); if (!el) return; const max = Math.max(1, ...data);
  const pts = data.map((v,i) => `${(i*100/13).toFixed(1)},${(28 - v*24/max).toFixed(1)}`).join(" ");
  el.innerHTML = `<defs><linearGradient id="g${id}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${color}" stop-opacity=".35"/><stop offset="1" stop-color="${color}" stop-opacity="0"/></linearGradient></defs>
    <polygon points="0,30 ${pts} 100,30" fill="url(#g${id})"/><polyline points="${pts}" fill="none" stroke="${color}" stroke-width="1.6" vector-effect="non-scaling-stroke" stroke-linejoin="round"/>`;
}
function drawActivity(){
  const u = perDay(users, "created_at"), c = perDay(cmts, "created_at"), max = Math.max(1, ...u, ...c);
  const labels = [...Array(14)].map((_,i) => { const d = new Date(); d.setDate(d.getDate()-13+i); return d.toLocaleDateString("pt-BR",{day:"2-digit",month:"2-digit"}); });
  $("chart14").innerHTML = u.map((v,i) => `<div class="bc" title="${labels[i]}: ${v} usuário(s), ${c[i]} comentário(s)">
    <div class="bp"><i style="height:${v*100/max}%;background:linear-gradient(#86adff,#3d6df2)"></i><i style="height:${c[i]*100/max}%;background:linear-gradient(#ff7d95,#ff3d64)"></i></div>
    <span>${i%2 ? "" : labels[i]}</span></div>`).join("");
  spark("spUsers", u, "#5b8cff"); spark("spCmts", c, "#2ecc71");
}
function renderHome(){
  const now = Date.now();
  if (users.length) {
    $("kUsers").textContent = users.length;
    const week = users.filter(u => now - new Date(u.created_at) < 7*864e5).length;
    $("kUsersSub").textContent = week ? `+${week} nos últimos 7 dias` : "nenhum novo esta semana";
    const vip = users.filter(u => u.validity && new Date(u.validity) > now);
    $("kVip").textContent = vip.length;
    const soon = vip.filter(u => new Date(u.validity) - now < 7*864e5).length;
    $("kVipSub").textContent = soon ? `${soon} vencem em 7 dias` : `${users.length ? Math.round(vip.length*100/users.length) : 0}% das contas`;
    $("hUsers").innerHTML = users.slice(0,5).map(u => `<div class="fi">${avHtml(u.avatar_url,u.name)}<div><b>${esc(u.name||"—")}</b><p>${esc(u.email)}</p></div><time>${ago(u.created_at)}</time></div>`).join("");
  }
  const open = alerts.filter(a => !a.resolved);
  $("kAlerts").textContent = open.length;
  $("hAlerts").innerHTML = open.slice(0,5).map(a => `<div class="fi"><span class="tag t-${esc(a.reason_code)}" style="flex:none">${esc(SHORT[a.reason_code]||a.reason_code)}</span><div><b>${esc(a.name)}</b><p>${esc(a.reason)}</p></div><time>${ago(a.created_at)}</time></div>`).join("")
    || '<div class="empty" style="padding:18px">Nenhum aviso em aberto. 🎉</div>';
  const day = cmts.filter(c => now - new Date(c.created_at) < 864e5);
  $("kCmts").textContent = day.length;
  $("kCmtsSub").textContent = cmts.length ? `${cmts.length} no total recente` : "";
  $("hCmts").innerHTML = cmts.slice(0,5).map(c => `<div class="fi">${avHtml(c.author_avatar,c.author_name)}<div><b>${esc(c.author_name)}</b><p>${esc(c.body)}</p></div><time>${ago(c.created_at)}</time></div>`).join("")
    || '<div class="empty" style="padding:18px">Nenhum comentário ainda.</div>';
  drawActivity();
  const c = cfgCache;
  if (c) {
    $("verChip").textContent = "app v" + (c.latest_version_code || "—");
    const row = (k, v) => `<span>${k}</span><b>${v}</b>`;
    $("hCfg").innerHTML = row("Versão publicada", c.latest_version_code || "—") +
      row("Atualização obrigatória", c.update_required ? "Sim" : "Não") +
      row("Anúncio entre episódios", c.unity_ad_unit ? `a cada ${c.ad_every_episodes || 5} (Ajudar mais: ${c.help_more_every || 3})` : "desligado") +
      row("Banner", c.unity_banner_unit || "desligado") +
      row("Tema", c.seasonal_theme === "natal" ? "Natal ❄️" : "Padrão") +
      row("Modo de teste de anúncios", c.unity_test_mode ? "Ligado" : "Desligado");
  }
}
