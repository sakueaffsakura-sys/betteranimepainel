// Equipe (cargos) e parceiros (comissões e pagamentos).
let staffRows = [];
function stTabsUI(sel){
  $("stTabs").innerHTML = STAFF_TABS.map(([k, l]) => `<label style="display:flex;gap:6px;align-items:center;margin:0"><input type="checkbox" value="${k}" ${sel.includes(k) ? "checked" : ""} style="width:auto"> ${l}</label>`).join("");
}
stTabsUI(STAFF_PRESET.moderador);
$("stRole").onchange = () => stTabsUI(STAFF_PRESET[$("stRole").value] || []);
async function loadStaff(){ loadedAt.team = Date.now();
  const { data, error } = await sb.rpc("admin_staff");
  if (error) return toast(error.message);
  staffRows = data || [];
  const lab = Object.fromEntries(STAFF_TABS);
  $("stBody").innerHTML = staffRows.map((r, i) => `<tr><td>${esc(r.name)}<div class="note" style="margin:0">${esc(r.email)}</div></td>
      <td><span class="tag adm">${esc(ROLE_LABEL[r.role] || r.role)}</span></td>
      <td style="font-size:12px;color:var(--mut)">${(r.tabs || []).map(t => esc(lab[t] || t)).join(", ") || "—"}</td>
      <td style="white-space:nowrap">${new Date(r.created_at).toLocaleDateString("pt-BR")}</td>
      <td style="white-space:nowrap"><button class="btn g" data-stedit="${i}" style="margin:0">Editar</button> <button class="btn g" data-stdel="${i}" style="margin:0">Tirar</button></td></tr>`).join("")
    || '<tr><td colspan="5" class="empty">Ninguém na equipe ainda.</td></tr>';
}
$("stSave").onclick = async () => {
  const tabs = [...$("stTabs").querySelectorAll("input:checked")].map(x => x.value);
  const { data, error } = await sb.rpc("admin_set_staff", { p_email: $("stEmail").value.trim(), p_role: $("stRole").value, p_tabs: tabs });
  if (error) return toast(error.message); if (data) return toast(data);
  toast("Equipe atualizada"); $("stEmail").value = ""; loadStaff();
};
$("stBody").addEventListener("click", async e => {
  const ed = e.target.closest("[data-stedit]"), del = e.target.closest("[data-stdel]");
  if (ed) { const r = staffRows[+ed.dataset.stedit]; $("stEmail").value = r.email; $("stRole").value = r.role; stTabsUI(r.tabs || []); scrollTo({ top: 0, behavior: "smooth" }); }
  if (del) { const r = staffRows[+del.dataset.stdel]; if (!confirm(`Tirar ${r.email} da equipe?`)) return;
    const { error } = await sb.rpc("admin_remove_staff", { p_user: r.user_id }); if (error) return toast(error.message); toast("Removido da equipe"); loadStaff(); }
});

let partnerRows = [], editingPartner = null;
const brl = v => "R$ " + Number(v || 0).toLocaleString("pt-BR", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
async function loadPartners(){ loadedAt.partners = Date.now();
  const [{ data, error }, prices] = await Promise.all([sb.rpc("admin_partners"), sb.from("admin_settings").select("value").eq("key","vip_prices").maybeSingle()]);
  if (error) return toast(error.message);
  try { const pr = JSON.parse(prices.data?.value || "{}"); if (pr.mensal) $("paPm").textContent = pr.mensal; if (pr.anual) $("paPy").textContent = pr.anual; } catch {}
  partnerRows = data || [];
  $("paList").innerHTML = partnerRows.map((r, i) => {
    const due = Number(r.earned) - Number(r.paid);
    return `<div class="card" style="margin-bottom:12px">
      <div style="display:flex;justify-content:space-between;gap:10px;flex-wrap:wrap;align-items:flex-start">
        <div><b style="font-size:16px">${esc(r.name || r.code)}</b> <span class="tag adm mono">${esc(r.code)}</span> ${r.active ? '<span class="tag t-ok">ativo</span>' : '<span class="tag">pausado</span>'}
          <div class="note" style="margin:4px 0 0">${esc(r.email || "sem conta ligada")} · comissão ${Number(r.commission_pct)}% · link betteranime.org/?ref=${esc(r.code)}</div></div>
        <div style="display:flex;gap:6px;flex-wrap:wrap"><button class="btn g" data-paedit="${i}" style="margin:0">Editar</button>
          <button class="btn g" data-patoggle="${i}" style="margin:0">${r.active ? "Pausar código" : "Ativar código"}</button></div></div>
      <div class="kpis" style="margin-top:12px">
        <div class="kpi"><b>${r.uses}</b><span>Usaram o código</span></div>
        <div class="kpi"><b>${r.subs}</b><span>Ativaram assinatura</span></div>
        <div class="kpi"><b class="money">${brl(r.earned_month)}</b><span>Comissão no mês</span></div>
        <div class="kpi"><b class="money">${brl(due)}</b><span>A pagar</span><small>total ${brl(r.earned)} · pago ${brl(r.paid)}</small></div></div>
      <div style="display:flex;gap:8px;flex-wrap:wrap;align-items:end;margin-top:10px">
        <div><label>Valor pago (R$)</label><input type="number" min="0" step="0.01" id="paAmt${i}" value="${due > 0 ? due.toFixed(2) : ""}" style="width:140px"></div>
        <div style="flex:1;min-width:180px"><label>Observação</label><input id="paNote${i}" placeholder="Pix de dezembro"></div>
        <button class="btn" data-papay="${i}" style="margin:0">Marcar como pago</button></div>
    </div>`;
  }).join("") || '<div class="card empty">Nenhum parceiro ainda. Crie o primeiro acima.</div>';
}
function paForm(r){
  editingPartner = r ? r.id : null;
  $("paFormTitle").textContent = r ? "Editar parceiro " + r.code : "Novo parceiro";
  $("paCode").value = r?.code || ""; $("paName").value = r?.name || ""; $("paEmail").value = r?.email || "";
  $("paPct").value = r ? Number(r.commission_pct) : 20; $("paActive").checked = r ? r.active : true;
  $("paCancel").classList.toggle("hidden", !r);
}
$("paCancel").onclick = () => paForm(null);
$("paReload").onclick = loadPartners;
async function savePartner(r, overrides){
  const v = { p_id: r?.id ?? editingPartner, p_code: $("paCode").value, p_name: $("paName").value.trim(), p_email: $("paEmail").value.trim(),
    p_pct: +$("paPct").value, p_active: $("paActive").checked, ...overrides };
  const { data, error } = await sb.rpc("admin_save_partner", v);
  if (error) return toast(error.message); if (data) return toast(data);
  toast("Parceiro salvo"); paForm(null); loadPartners();
}
$("paSave").onclick = () => savePartner(null, {});
$("paList").addEventListener("click", async e => {
  const ed = e.target.closest("[data-paedit]"), tg = e.target.closest("[data-patoggle]"), pay = e.target.closest("[data-papay]");
  if (ed) { paForm(partnerRows[+ed.dataset.paedit]); scrollTo({ top: 0, behavior: "smooth" }); }
  if (tg) { const r = partnerRows[+tg.dataset.patoggle];
    savePartner(r, { p_id: r.id, p_code: r.code, p_name: r.name, p_email: r.email || "", p_pct: Number(r.commission_pct), p_active: !r.active }); }
  if (pay) { const i = +pay.dataset.papay, r = partnerRows[i], amt = +$("paAmt" + i).value;
    if (!(amt > 0)) return toast("Coloque o valor pago.");
    if (!confirm(`Registrar pagamento de ${brl(amt)} para ${r.name || r.code}?`)) return;
    const { data, error } = await sb.rpc("admin_pay_partner", { p_id: r.id, p_amount: amt, p_note: $("paNote" + i).value.trim() });
    if (error) return toast(error.message); if (data) return toast(data); toast("Pagamento registrado"); loadPartners(); }
});

async function loadPartnerMe(){ loadedAt.partner = Date.now();
  const { data, error } = await sb.rpc("partner_dashboard");
  if (error) { $("pmBody").innerHTML = `<div class="card empty">${esc(error.message)}</div>`; return; }
  const list = data || [];
  $("pmBody").innerHTML = list.map(d => {
    const due = Number(d.earned) - Number(d.paid);
    return `<div class="card"><div style="display:flex;justify-content:space-between;gap:10px;flex-wrap:wrap">
        <div><b style="font-size:18px">${esc(d.name || d.code)}</b> <span class="tag adm mono">${esc(d.code)}</span> ${d.active ? '<span class="tag t-ok">ativo</span>' : '<span class="tag">pausado</span>'}
        <div class="note" style="margin:4px 0 0">Seu link: <span class="mono">betteranime.org/?ref=${esc(d.code)}</span> · comissão ${Number(d.pct)}%</div></div>
        <button class="btn g" data-copy="https://betteranime.org/?ref=${esc(d.code)}" style="margin:0">Copiar link</button></div>
      <div class="kpis" style="margin-top:14px">
        <div class="kpi"><b>${d.uses}</b><span>Usaram seu código</span><small>${d.uses_month} neste mês</small></div>
        <div class="kpi"><b>${d.subs}</b><span>Ativaram assinatura</span><small>${d.monthly} mensal · ${d.yearly} anual</small></div>
        <div class="kpi"><b class="money">${brl(d.earned_month)}</b><span>Comissão neste mês</span><small>${d.subs_month} assinatura(s) no mês</small></div>
        <div class="kpi"><b class="money">${brl(due)}</b><span>A receber</span><small>total ${brl(d.earned)} · recebido ${brl(d.paid)}</small></div></div></div>
      <div class="card"><h3 style="margin-top:0">Últimos 6 meses</h3>
        ${(d.history || []).map(h => `<div style="display:flex;justify-content:space-between;gap:10px;flex-wrap:wrap;padding:8px 0;border-bottom:1px solid var(--line)"><b>${esc(h.month.split("-").reverse().join("/"))}</b><span style="color:var(--mut)">${h.uses} usaram · ${h.subs} assinatura(s)</span><b>${brl(h.earned)}</b></div>`).join("")}</div>
      <div class="card"><h3 style="margin-top:0">Pagamentos recebidos</h3>
        ${(d.payouts || []).map(x => `<div style="display:flex;justify-content:space-between;padding:6px 0;border-bottom:1px solid var(--line)"><span>${new Date(x.paid_at).toLocaleDateString("pt-BR")} ${esc(x.note || "")}</span><b>${brl(x.amount)}</b></div>`).join("") || '<p class="note">Nenhum pagamento ainda.</p>'}</div>`;
  }).join("") || '<div class="card empty">Esta conta ainda não tem código de parceiro. Fale com o administrador.</div>';
}
$("pmReload").onclick = loadPartnerMe;
document.addEventListener("click", e => { const c = e.target.closest("[data-copy]"); if (c) { navigator.clipboard?.writeText(c.dataset.copy); toast("Link copiado"); } });
