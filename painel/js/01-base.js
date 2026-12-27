// Base: Supabase, rede (barra de carregamento e tempo limite), ajudantes, login e entrada no painel.
const SUPABASE_URL = "https://rexhwwqjmblsmwfyfnwo.supabase.co";
const SUPABASE_KEY = "sb_publishable_cSHuHcGW0-zy9Wl4rA-15A_Nq4pNTkG";
// Toda chamada de rede passa por aqui: mostra a barra de carregamento no topo, deixa o botão
// clicado em "carregando" (sem clique duplo) e desiste depois de 20 s em vez de travar.
const net = { pending: 0, btn: null, t: 0 };
const rawFetch = window.fetch.bind(window);
function netUi(){
  document.body.classList.toggle("loading", net.pending > 0);
  if (!net.pending && net.btn) { const b = net.btn; net.btn = null; clearTimeout(net.t); setTimeout(() => b.classList.remove("busy"), 120); }
}
window.fetch = async (input, init = {}) => {
  net.pending++; netUi();
  // Envio de arquivo (APK, imagens) pode demorar: só pedidos comuns têm tempo limite.
  const url = String(input?.url ?? input), upload = /\/storage\/v1\/object/.test(url) && /POST|PUT/i.test(init.method || "");
  const ctl = new AbortController(), timer = upload ? 0 : setTimeout(() => ctl.abort(), 20000);
  if (init.signal) init.signal.addEventListener("abort", () => ctl.abort());
  try { return await rawFetch(input, { ...init, signal: ctl.signal }); }
  catch (e) { if (ctl.signal.aborted && !init.signal?.aborted) throw new Error("O servidor demorou demais para responder. Tente de novo."); throw e; }
  finally { clearTimeout(timer); net.pending--; netUi(); }
};
document.addEventListener("click", e => {
  const b = e.target.closest("button.btn, button.iconbtn"); if (!b || b.classList.contains("busy")) return;
  setTimeout(() => { if (net.pending && !net.btn) { net.btn = b; b.classList.add("busy"); net.t = setTimeout(() => { b.classList.remove("busy"); net.btn = null; }, 25000); } }, 0);
}, true);
const sb = supabase.createClient(SUPABASE_URL, SUPABASE_KEY, { global: { fetch: (...a) => window.fetch(...a) } });
const $ = id => document.getElementById(id);
const esc = s => String(s ?? "").replace(/[&<>"']/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
// Avisos rápidos com cor: verde (ok), vermelho (erro) ou neutro; erro fica mais tempo na tela.
const toast = (m, kind) => { const t=$("toast"); kind = kind || (/fora do ar|demorou|indispon|tente de novo mais tarde/i.test(m) ? "warn" : /erro|inválid|falh|não foi|negad|error/i.test(m) ? "err" : /salv|criad|enviad|atualiz|copiad|apagad|removid|bloquead|marcad/i.test(m) ? "ok" : "");
  t.textContent=m; t.className = "show " + kind; clearTimeout(t._h); t._h=setTimeout(()=>t.className = kind, kind === "err" || kind === "warn" ? 5000 : 2600); };
const fmt = d => d ? new Date(d).toLocaleDateString("pt-BR") : "—";
const toDate = d => d ? new Date(d).toISOString().slice(0,10) : "";
const endOfDay = v => v ? new Date(v+"T23:59:59-03:00").toISOString() : null;
let users = [], me = null, editing = null;

async function fn(body){
  const { data, error } = await sb.functions.invoke("admin-users", { body });
  if (error) { let m = error.message; try { m = (await error.context.json()).error || m } catch {} throw new Error(m); }
  return data;
}

$("lb").onclick = async () => {
  const { error } = await sb.auth.signInWithPassword({ email: $("le").value.trim(), password: $("lp").value });
  if (error) return toast("Login falhou: " + error.message); boot();
};
$("lr").onclick = async () => {
  const { error } = await sb.auth.signUp({ email: $("le").value.trim(), password: $("lp").value });
  if (error) return toast(error.message); toast("Conta criada. Se pedir confirmação, veja seu email."); boot();
};
// Sessão expirada ou encerrada em outra aba: volta para o login em vez de mostrar erros.
sb.auth.onAuthStateChange(ev => { if (ev === "SIGNED_OUT" && me) location.reload(); });
["le","lp"].forEach(id => $(id).addEventListener("keydown", e => { if (e.key === "Enter") $("lb").click(); }));
$("out").onclick = async () => { await sb.auth.signOut(); location.reload(); };

async function boot(){
  const { data: { session } } = await sb.auth.getSession();
  if (!session) return;
  const { data: p } = await sb.from("profiles").select("*").eq("id", session.user.id).single();
  // Equipe: moderador, uploader e parceiro entram só nas abas liberadas.
  const { data: acc } = await sb.rpc("my_panel_access");
  access = acc || { admin: !!p?.is_admin, tabs: [] };
  if (!p || (!p.is_admin && !access.role)) { toast("Esta conta não tem acesso ao painel."); await sb.auth.signOut(); return; }
  me = p; $("who").textContent = p.email;
  if (!p.is_admin) return bootStaff(p);
  $("meName").textContent = p.name || "Administrador";
  $("meAv").innerHTML = p.avatar_url ? `<img src="${esc(p.avatar_url)}" alt="">` : esc((p.name||p.email||"A")[0].toUpperCase());
  const h = new Date().getHours();
  $("hello").textContent = (h < 12 ? "Bom dia" : h < 18 ? "Boa tarde" : "Boa noite") + ", " + (p.name || "admin") + "!";
  const start = (location.hash || "").slice(1); if (TABS.includes(start)) go(start); $("login").classList.add("hidden"); $("app").classList.remove("hidden");
  // Só o que a Visão geral mostra carrega agora; cada aba carrega na primeira vez que abre.
  await Promise.all([loadUsers(), loadCfg(), loadAlerts(), loadComments()].map(p => p?.catch?.(() => {})));
  setTimeout(() => { loadReports(); loadNotifs(); loadCrashes(); }, 1200); // contadores do menu
}
