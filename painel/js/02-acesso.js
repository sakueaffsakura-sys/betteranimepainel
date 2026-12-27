// Equipe: quais abas cada cargo (moderador, uploader, parceiro) vê.
// ---------- Equipe e parceiros ----------
let access = { admin: true, tabs: [] };
// Abas que dá para liberar (a aba Obras inclui Catálogo e a página da obra).
const STAFF_TABS = [["media","Obras e catálogo"],["intros","Aberturas"],["cmts","Comentários"],["reports","Reportes"],["notif","Notificações"],["crash","Falhas do app"],["parceiro","Meu painel de parceiro"]];
const STAFF_PRESET = { moderador: ["cmts","reports","notif"], uploader: ["media","intros"], parceiro: ["parceiro"] };
const ROLE_LABEL = { moderador: "Moderador", uploader: "Uploader", parceiro: "Parceiro", admin: "Administrador" };
function staffTabsToPanel(tabs){
  const out = new Set();
  for (const t of tabs || []) {
    if (t === "media") ["up","media","catalog","obra","queue"].forEach(x => out.add(x));
    else if (t === "parceiro") out.add("partner");
    else out.add(t);
  }
  return out;
}
function bootStaff(p){
  const allowed = staffTabsToPanel(access.tabs);
  document.querySelectorAll(".side nav button[data-t]").forEach(b => { b.style.display = allowed.has(b.dataset.t) && b.dataset.t !== "obra" ? "" : "none"; });
  document.querySelectorAll(".side nav .ngroup").forEach(g => {
    let n = g.nextElementSibling, any = false;
    while (n && !n.classList.contains("ngroup")) { if (n.style.display !== "none") any = true; n = n.nextElementSibling; }
    g.style.display = any ? "" : "none";
  });
  document.querySelectorAll("#bnav button[data-t]").forEach(b => { b.style.display = allowed.has(b.dataset.t) ? "" : "none"; });
  $("meName").textContent = (p.name || "Equipe") + " · " + (ROLE_LABEL[access.role] || "");
  $("meAv").innerHTML = p.avatar_url ? `<img src="${esc(p.avatar_url)}" alt="">` : esc((p.name||p.email||"E")[0].toUpperCase());
  $("login").classList.add("hidden"); $("app").classList.remove("hidden");
  const start = (location.hash || "").slice(1);
  // Só o admin troca a chave do TMDB (a equipe usa a busca pelo servidor).
  $("tmdbCard")?.classList.add("hidden");
  const first = ["partner","up","queue","media","intros","cmts","reports","notif","crash"].find(t => allowed.has(t));
  if (!first) { toast("Nenhuma aba liberada ainda para esta conta."); return; }
  go(allowed.has(start) ? start : first);
}
