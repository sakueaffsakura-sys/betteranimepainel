// Navegação: abas, carregamento sob demanda, menu e busca no menu.
// Dados de cada aba: carrega na primeira visita e atualiza se tiver mais de 1 minuto.
const LOADERS = { stats: () => loadStats(), audit: () => loadAudit(), intros: () => loadIntros(), reports: () => loadReports(),
  media: () => loadMedia(), catalog: () => loadCatalog(), notif: () => { loadNotifs(); loadScheduled(); }, cmts: () => loadComments(),
  users: () => loadUsers(), alerts: () => loadAlerts(), avatars: () => loadAvatars(), banners: () => loadBanners(), crash: () => loadCrashes(),
  vip: () => loadVip(), team: () => loadStaff(), queue: () => loadQueue(), up: () => loadUp(), partners: () => loadPartners(), partner: () => loadPartnerMe() };
const loadedAt = {};
function ensure(t, force){
  const f = LOADERS[t]; if (!f || !me) return;
  if (!force && loadedAt[t] && Date.now() - loadedAt[t] < 60000) return;
  loadedAt[t] = Date.now(); f();
}

const TABS = ["home","stats","users","alerts","notif","cmts","reports","look","avatars","banners","intros","media","obra","catalog","ads","keys","upd","crash","audit","team","partners","partner","vip","queue","up"];
function go(t){
  const b = document.querySelector(`.side nav button[data-t="${t}"]`); if (!b) return;
  document.querySelectorAll(".side nav button").forEach(x => x.classList.toggle("on", x===b));
  document.querySelectorAll("#bnav button[data-t]").forEach(x => x.classList.toggle("on", x.dataset.t === (t === "obra" ? "media" : t)));
  TABS.forEach(x => $("t-"+x).classList.toggle("hidden", x!==t));
  const sec = $("t-"+t); sec.classList.remove("fade"); void sec.offsetWidth; sec.classList.add("fade");
  const label = b.querySelector("span").textContent;
  $("pageTitle").textContent = label; $("crumb").textContent = label;
  $("side").classList.remove("open"); $("scrim").classList.remove("open");
  scrollTo({ top: 0 }); try { history.replaceState(null, "", "#" + t); } catch {}
  ensure(t);
}
window.addEventListener("hashchange", () => { const t = location.hash.slice(1); if (me && TABS.includes(t) && $("t-" + t).classList.contains("hidden")) go(t); });
document.querySelectorAll(".side nav button").forEach(b => b.onclick = () => go(b.dataset.t));
document.querySelectorAll("#bnav button").forEach(b => b.onclick = () => b.dataset.menu ? $("menuBtn").click() : go(b.dataset.t));
document.addEventListener("click", e => { const g = e.target.closest("[data-go]"); if (g) { e.preventDefault(); go(g.dataset.go); } });
$("menuBtn").onclick = () => { $("side").classList.add("open"); $("scrim").classList.add("open"); };
// Busca no menu: digite parte do nome (sem acento) e Enter abre a primeira opção. Atalho: tecla "/".
const fold = v => String(v || "").normalize("NFD").replace(/\p{M}/gu, "").toLowerCase().trim();
function filterNav(){
  const q = fold($("navQ").value); let first = null;
  document.querySelectorAll(".side nav > *").forEach(el => {
    if (el.classList.contains("ngroup")) return;
    const hit = el.dataset.t !== "obra" && (!q || fold(el.textContent).includes(q));
    el.classList.toggle("nhide", !hit); if (hit && !first) first = el;
  });
  document.querySelectorAll(".side nav .ngroup").forEach(g => {
    let n = g.nextElementSibling, any = false;
    while (n && !n.classList.contains("ngroup")) { if (!n.classList.contains("nhide")) any = true; n = n.nextElementSibling; }
    g.classList.toggle("nhide", !any);
  });
  return first;
}
$("navQ").oninput = filterNav;
$("navQ").onkeydown = e => {
  if (e.key === "Enter") { const f = filterNav(); if (f) { go(f.dataset.t); $("navQ").value = ""; filterNav(); $("navQ").blur(); } }
  if (e.key === "Escape") { $("navQ").value = ""; filterNav(); $("navQ").blur(); }
};
document.addEventListener("keydown", e => {
  const typing = /INPUT|TEXTAREA|SELECT/.test(document.activeElement?.tagName || "") || document.querySelector("dialog[open]");
  if (!me || typing) return;
  if (e.key === "/" || ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "k")) {
    e.preventDefault(); if (innerWidth <= 960) $("menuBtn").click(); $("navQ").focus();
  }
});
$("scrim").onclick = () => { $("side").classList.remove("open"); $("scrim").classList.remove("open"); };
