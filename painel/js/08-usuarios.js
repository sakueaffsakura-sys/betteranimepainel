// Usuários: lista, filtros, VIP, edição e verificação.
// ---------- Usuários ----------
async function loadUsers(){ loadedAt.users = Date.now();
  const { data, error } = await sb.from("profiles").select("*").order("created_at",{ascending:false});
  if (error) return toast(error.message);
  users = data; renderUsers();
  const now = Date.now();
  $("sTot").textContent = users.length;
  $("sVip").textContent = users.filter(u => u.validity && new Date(u.validity) > now).length;
  $("sExp").textContent = users.filter(u => u.validity && new Date(u.validity) <= now).length;
  renderHome();
  $("ntTo").innerHTML = '<option value="">Todos os usuários</option>' + users.map(u => `<option value="${u.id}">${esc(u.name)} — ${esc(u.email)}</option>`).join("");
}
// Filtro, ordenação e páginas da lista de usuários
let uFilter = "all", uSort = { k:"created_at", dir:-1 }, uPage = 0;
const U_PAGE = 25;
function filteredUsers(){
  const q = $("q").value.toLowerCase().trim(), now = Date.now();
  const st = u => !u.validity ? "free" : new Date(u.validity) > now ? "vip" : "exp";
  return users.filter(u => (!q || (u.name+" "+u.email+" "+u.id).toLowerCase().includes(q))
      && (uFilter === "all" || (uFilter === "adm" ? u.is_admin : uFilter === "ver" ? !!u.verified : uFilter === "rated" ? !!u.rated_app_at : uFilter === "norate" ? !u.rated_app_at : st(u) === uFilter)))
    .sort((a,b) => { const x = a[uSort.k] ?? "", y = b[uSort.k] ?? ""; return (x > y ? 1 : x < y ? -1 : 0) * uSort.dir; });
}
function renderUsers(){
  const now = Date.now(), list = filteredUsers(), pages = Math.max(1, Math.ceil(list.length / U_PAGE));
  uPage = Math.min(uPage, pages - 1);
  $("uCount").textContent = list.length === users.length ? `(${users.length})` : `(${list.length} de ${users.length})`;
  document.querySelectorAll("#uSeg button").forEach(b => b.classList.toggle("on", b.dataset.f === uFilter));
  document.querySelectorAll("th.sort").forEach(th => th.dataset.dir = th.dataset.s === uSort.k ? (uSort.dir > 0 ? "▲" : "▼") : "");
  $("uBody").innerHTML = list.slice(uPage*U_PAGE, uPage*U_PAGE + U_PAGE).map(u => {
    const v = u.validity ? new Date(u.validity) : null;
    const left = v ? Math.ceil((v - now) / 864e5) : 0;
    const tag = !v ? '<span class="tag free">Grátis</span>' : v > now ? `<span class="tag vip" title="${left} dia(s) restantes">VIP até ${fmt(v)}</span>` : `<span class="tag exp">Venceu ${fmt(v)}</span>`;
    const av = u.avatar_url ? `<img src="${esc(u.avatar_url)}" loading="lazy" alt="" class="av">` : `<span class="av">${esc((u.name||"?")[0].toUpperCase())}</span>`;
    return `<tr><td style="white-space:nowrap">${av}${esc(u.name)}${u.verified?' <span class="vbadge" title="Conta verificada">'+VERIFIED_SVG+'</span>':''} ${u.is_admin?'<span class="tag adm">admin</span>':''}${u.rated_app_at?`<span class="tag t-ok" title="Respondeu que avaliou em ${fmt(u.rated_app_at)}">★ avaliou</span>`:''}</td><td>${esc(u.email)}</td>
      <td class="mono" title="${u.id}" style="cursor:copy" onclick="navigator.clipboard?.writeText('${u.id}');toast('ID copiado')">${u.id.slice(0,8)}…</td><td>${tag}</td>
      <td style="white-space:nowrap;color:var(--mut)">${u.created_at ? fmt(u.created_at) : "—"}</td>
      <td style="white-space:nowrap;text-align:right"><button class="btn g s" title="Adicionar 30 dias de VIP" onclick="addVip('${u.id}',30)">+30d VIP</button><button class="btn g s" title="${u.verified ? "Tirar o selo azul" : "Dar o selo azul de conta verificada"}" onclick="toggleVerified('${u.id}')">${u.verified ? "Tirar selo" : "Verificar"}</button><button class="btn g s" onclick="edit('${u.id}')">Editar</button><button class="btn r s" onclick="del('${u.id}')">Apagar</button></td></tr>`;
  }).join("") || '<tr><td colspan="6" class="empty">Nenhum usuário encontrado.</td></tr>';
  $("uPager").innerHTML = pages > 1 ? `<button class="btn g s" ${uPage? "":"disabled"} onclick="uPage--;renderUsers()">‹ Anterior</button><span>Página ${uPage+1} de ${pages}</span><button class="btn g s" ${uPage<pages-1? "":"disabled"} onclick="uPage++;renderUsers()">Próxima ›</button>` : "";
}
document.querySelectorAll("#uSeg button").forEach(b => b.onclick = () => { uFilter = b.dataset.f; uPage = 0; renderUsers(); });
document.querySelectorAll("th.sort").forEach(th => th.onclick = () => { uSort = { k: th.dataset.s, dir: uSort.k === th.dataset.s ? -uSort.dir : 1 }; renderUsers(); });
const VERIFIED_SVG = '<svg viewBox="0 0 24 24" width="15" height="15" aria-label="Conta verificada" style="vertical-align:-2px"><path fill="#1d9bf0" d="M12 1.5l2.6 1.9 3.2-.1 1 3 2.6 1.9-1 3.1 1 3.1-2.6 1.9-1 3-3.2-.1L12 22.5l-2.6-1.9-3.2.1-1-3L2.6 15.8l1-3.1-1-3.1 2.6-1.9 1-3 3.2.1z"/><path fill="none" stroke="#fff" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" d="M7.5 12.3l3 3 6-6.3"/></svg>';
window.toggleVerified = async id => {
  const u = users.find(x => x.id === id); if (!u) return;
  const { error } = await sb.from("profiles").update({ verified: !u.verified }).eq("id", id);
  if (error) return toast(error.message, "err");
  toast(u.verified ? `${u.name}: selo removido` : `${u.name}: conta verificada`, "ok"); loadUsers();
};
window.addVip = async (id, days) => {
  const u = users.find(x => x.id === id); if (!u) return;
  const base = u.validity && new Date(u.validity) > Date.now() ? new Date(u.validity) : new Date();
  base.setDate(base.getDate() + days);
  const { error } = await sb.from("profiles").update({ validity: base.toISOString() }).eq("id", id);
  if (error) return toast(error.message, "err");
  toast(`${u.name || u.email}: VIP até ${fmt(base)}`, "ok"); loadUsers(); loadNotifs();
};
$("uCsv").onclick = () => {
  const rows = [["nome","email","id","vip_ate","admin","verificado","criado"]].concat(filteredUsers().map(u => [u.name, u.email, u.id, u.validity || "", u.is_admin ? "sim" : "", u.verified ? "sim" : "", u.created_at || ""]));
  const csv = "\ufeff" + rows.map(r => r.map(v => `"${String(v).replace(/"/g,'""')}"`).join(";")).join("\n");
  const a = Object.assign(document.createElement("a"), { href: URL.createObjectURL(new Blob([csv], { type:"text/csv" })), download: `usuarios-${new Date().toISOString().slice(0,10)}.csv` });
  a.click(); URL.revokeObjectURL(a.href);
};
let qT; $("q").oninput = () => { clearTimeout(qT); qT = setTimeout(() => { uPage = 0; renderUsers(); }, 120); };
$("nBtn").onclick = async () => {
  try { await fn({ action:"create", name:$("nName").value.trim(), email:$("nEmail").value.trim(), password:$("nPass").value, validity:endOfDay($("nVal").value) });
    toast("Usuário criado"); ["nName","nEmail","nPass","nVal"].forEach(i=>$(i).value=""); loadUsers(); loadNotifs(); } catch(e){ toast(e.message) }
};
window.edit = id => { editing = users.find(u => u.id===id); $("dT").textContent = "Editar " + editing.name;
  $("dName").value = editing.name; $("dEmail").value = editing.email; $("dPass").value = ""; $("dVal").value = toDate(editing.validity); $("dAdm").checked = editing.is_admin; $("dVer").checked = !!editing.verified; $("dlg").showModal(); };
$("dClose").onclick = () => $("dlg").close();
$("d30").onclick = () => { const base = editing.validity && new Date(editing.validity) > Date.now() ? new Date(editing.validity) : new Date(); base.setDate(base.getDate()+30); $("dVal").value = toDate(base); };
$("dSave").onclick = async () => {
  try {
    const u = editing, email = $("dEmail").value.trim();
    if (email !== u.email) await fn({ action:"email", id:u.id, email });
    if ($("dPass").value) await fn({ action:"password", id:u.id, password:$("dPass").value });
    const { error } = await sb.from("profiles").update({ name:$("dName").value.trim(), validity:endOfDay($("dVal").value), is_admin: u.id===me.id ? true : $("dAdm").checked, verified: $("dVer").checked }).eq("id", u.id);
    if (error) throw error; $("dlg").close(); toast("Salvo"); loadUsers(); loadNotifs();
  } catch(e){ toast(e.message) }
};
window.del = async id => { const u = users.find(x=>x.id===id); if (!confirm(`Apagar ${u.email}? Não dá para desfazer.`)) return;
  try { await fn({ action:"delete", id }); toast("Apagado"); loadUsers(); } catch(e){ toast(e.message) } };
