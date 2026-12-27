// VIP, códigos, editor dos planos, prévia igual ao app e Mercado Pago.
// ---------- VIP e códigos ----------
let vipCodes = [], vpPlans = [], vpCfg = {}, vpPrev = { mode: "in", tab: "mes", page: 0, annual: false };
const VP_DEF_BEN = ["Sem anúncios em todo o app", "Sem anúncio antes dos episódios", "Selo 👑 VIP no seu perfil", "Ajuda a manter o Better Anime no ar"];
const vpMoney = v => "R$ " + Number(v || 0).toLocaleString("pt-BR", { minimumFractionDigits: 2, maximumFractionDigits: 2 }).replace(/,00$/, "");
const vpIsVid = u => /\.(mp4|webm)(\?|$)/i.test(u || "");
async function loadVip(){ loadedAt.vip = Date.now();
  const [{ data: c }, { data: codes, error }] = await Promise.all([
    sb.from("app_config").select("vip_price_month,vip_price_year,vip_buy_link,vip_trial_days,vip_plans,vip_bg_url,vip_title,vip_subtitle,vip_accent,vip_terms,pay_mode").eq("id", 1).single(),
    sb.from("vip_codes").select("*").order("created_at", { ascending: false }).limit(300)]);
  if (c) { vpCfg = c;
    $("vpLink").value = c.vip_buy_link || ""; $("vpTrial").value = c.vip_trial_days; $("vpBg").value = c.vip_bg_url || "";
    $("vpTitle").value = c.vip_title || ""; $("vpSub").value = c.vip_subtitle || ""; $("vpTerms").value = c.vip_terms || "";
    $("vpAccent").value = /^#[0-9a-f]{6}$/i.test(c.vip_accent || "") ? c.vip_accent : "#3d7bff"; $("vpMode").value = c.pay_mode || "link";
    vpPlans = JSON.parse(JSON.stringify(Array.isArray(c.vip_plans) ? c.vip_plans : []));
    vpRenderPlans(); vpModeUI(); vpRender(); }
  loadMp();
  if (error) return toast(error.message);
  vipCodes = codes || [];
  $("vcBody").innerHTML = vipCodes.map((v, i) => `<tr><td class="mono">${esc(v.code)}</td><td>${v.days}</td><td>${v.uses}/${v.max_uses}</td>
      <td>${v.expires_at ? new Date(v.expires_at).toLocaleDateString("pt-BR") : "—"}</td><td style="font-size:12px;color:var(--mut)">${esc(v.note)}</td>
      <td style="white-space:nowrap"><button class="btn g" data-copy="${esc(v.code)}" style="margin:0">Copiar</button> <button class="btn g" data-vcoff="${i}" style="margin:0">${v.active ? "Desativar" : "Ativar"}</button></td></tr>`).join("")
    || '<tr><td colspan="6" class="empty">Nenhum código ainda.</td></tr>';
}

// ----- Editor dos planos -----
function vpRenderPlans(){
  $("vpPlans").innerHTML = vpPlans.map((p, i) => `<div class="vpPlan" data-i="${i}">
    <div class="ph"><b>${esc(p.name || "Plano")} · ${p.period === "ano" ? "Anual" : "Mensal"}${p.active === false ? " · <span style='color:var(--mut)'>escondido</span>" : ""}</b>
      <button class="btn g mini" data-pmv="-1" title="Subir">↑</button><button class="btn g mini" data-pmv="1" title="Descer">↓</button>
      <button class="btn g mini" data-pdup>Duplicar</button><button class="btn g mini" data-pdel style="color:#f87171">Apagar</button></div>
    <div class="row"><div><label>Nome</label><input data-f="name" value="${esc(p.name || "")}" maxlength="30"></div>
      <div><label>Aba</label><select data-f="period"><option value="mes" ${p.period !== "ano" ? "selected" : ""}>Mensal</option><option value="ano" ${p.period === "ano" ? "selected" : ""}>Anual</option></select></div>
      <div><label>Meses de VIP que dá</label><input data-f="months" type="number" min="1" max="36" value="${p.months || 1}"></div></div>
    <div class="row"><div><label>Preço (R$)</label><input data-f="price" type="number" min="0" step="0.01" value="${p.price ?? ""}"></div>
      <div><label>Preço antigo riscado (opcional)</label><input data-f="old_price" type="number" min="0" step="0.01" value="${p.old_price ?? ""}"></div>
      <div><label>Depois do preço</label><input data-f="note" value="${esc(p.note || "")}" placeholder="/mês, por 4 meses, / ano" maxlength="30"></div></div>
    <div class="row"><div><label>Selo em cima</label><input data-f="badge" value="${esc(p.badge || "")}" placeholder="4 MESES PROMOCIONAL" maxlength="30"></div>
      <div><label>Texto do botão</label><input data-f="button" value="${esc(p.button || "")}" placeholder="Assinar agora" maxlength="40"></div>
      <div><label style="display:flex;gap:8px;align-items:center;margin-top:30px"><input data-f="active" type="checkbox" style="width:auto" ${p.active !== false ? "checked" : ""}> Mostrar no app</label></div></div>
    <label>Personagem do cartão (PNG sem fundo fica melhor)</label>
    <div style="display:flex;gap:8px;align-items:center"><input data-f="image" value="${esc(p.image || "")}" placeholder="https://… ou envie" style="flex:1">
      <label class="btn g mini" style="cursor:pointer">Enviar<input data-pimg type="file" accept="image/png,image/webp,image/jpeg" hidden></label></div>
    <label>Benefícios</label>
    ${(p.benefits || []).map((b, j) => `<div class="vpBen" data-j="${j}"><button class="ok ${b.ok !== false ? "y" : "n"}" data-bok title="Incluso ou não">${b.ok !== false ? "✓" : "✗"}</button>
      <input type="text" data-bt value="${esc(b.t || "")}" maxlength="90"><button class="btn g mini" data-bmv="-1">↑</button><button class="btn g mini" data-bmv="1">↓</button><button class="btn g mini" data-bdel>✕</button></div>`).join("")}
    <button class="btn g mini" data-badd style="margin-top:4px">+ Benefício</button>
  </div>`).join("") || '<p class="note">Nenhum plano. Clique em + Novo plano.</p>';
}
const vpPlanAt = el => vpPlans[+el.closest(".vpPlan").dataset.i];
$("vpPlans").addEventListener("input", e => {
  const t = e.target, p = vpPlanAt(t); if (!p) return;
  if (t.dataset.f) { const f = t.dataset.f;
    p[f] = t.type === "checkbox" ? t.checked : ["price", "old_price", "months"].includes(f) ? (t.value === "" ? null : +t.value) : t.value;
    if (f === "period" && !p.months) p.months = t.value === "ano" ? 12 : 1;
  }
  if (t.dataset.bt !== undefined) p.benefits[+t.closest(".vpBen").dataset.j].t = t.value;
  vpRender();
});
$("vpPlans").addEventListener("change", e => { if (e.target.dataset.f === "period" || e.target.dataset.f === "active") vpRenderPlans(); });
$("vpPlans").addEventListener("click", e => {
  const t = e.target.closest("button"); if (!t) return; const box = t.closest(".vpPlan"); const i = +box.dataset.i, p = vpPlans[i];
  const j = t.closest(".vpBen") ? +t.closest(".vpBen").dataset.j : -1;
  if (t.dataset.pmv) { const k = i + +t.dataset.pmv; if (k < 0 || k >= vpPlans.length) return; [vpPlans[i], vpPlans[k]] = [vpPlans[k], vpPlans[i]]; }
  else if (t.dataset.pdel !== undefined) { if (!confirm(`Apagar o plano ${p.name}?`)) return; vpPlans.splice(i, 1); }
  else if (t.dataset.pdup !== undefined) { const c = JSON.parse(JSON.stringify(p)); c.id = p.id + "-" + Math.random().toString(36).slice(2, 6); c.name += " (cópia)"; vpPlans.splice(i + 1, 0, c); }
  else if (t.dataset.bok !== undefined) p.benefits[j].ok = p.benefits[j].ok === false;
  else if (t.dataset.bdel !== undefined) p.benefits.splice(j, 1);
  else if (t.dataset.bmv) { const k = j + +t.dataset.bmv; if (k < 0 || k >= p.benefits.length) return; [p.benefits[j], p.benefits[k]] = [p.benefits[k], p.benefits[j]]; }
  else if (t.dataset.badd !== undefined) (p.benefits = p.benefits || []).push({ t: "", ok: true });
  else return;
  vpRenderPlans(); vpRender();
  if (t.dataset.badd !== undefined) { const ins = $("vpPlans").querySelector(`.vpPlan[data-i="${i}"]`).querySelectorAll("[data-bt]"); ins[ins.length - 1]?.focus(); }
});
$("vpPlans").addEventListener("change", async e => {
  const f = e.target.closest("[data-pimg]"); if (!f || !f.files[0]) return; const p = vpPlanAt(f);
  if (f.files[0].size > 3 * 1024 * 1024) return toast("Imagem acima de 3 MB");
  try { toast("Enviando…"); p.image = await upAppearance(f.files[0], "vip-plano"); vpRenderPlans(); vpRender(); toast("Imagem enviada. Clique em Salvar."); }
  catch (err) { toast(err.message); }
});
$("vpAddPlan").onclick = () => {
  const ano = vpPrev.tab === "ano";
  vpPlans.push({ id: "plano-" + Math.random().toString(36).slice(2, 8), period: ano ? "ano" : "mes", name: ano ? "VIP Anual" : "VIP", months: ano ? 12 : 1,
    price: ano ? 119 : 12, old_price: null, badge: "", note: ano ? "/ano" : "/mês", image: "", button: "Assinar agora", active: true,
    benefits: VP_DEF_BEN.map(t => ({ t, ok: true })) });
  vpRenderPlans(); vpRender();
};
["vpBg", "vpTitle", "vpSub", "vpTerms", "vpAccent"].forEach(id => $(id).addEventListener("input", vpRender));
$("vpBgClear").onclick = () => { $("vpBg").value = ""; vpRender(); };
$("vpBgFile").onchange = async e => { const f = e.target.files[0]; e.target.value = ""; if (!f) return;
  try { toast("Enviando fundo…");
    $("vpBg").value = (/^video\//.test(f.type) || /gif$/i.test(f.type)) ? await bnUpload(f) : (f.size > 3 * 1024 * 1024 ? (() => { throw new Error("Imagem acima de 3 MB"); })() : await upAppearance(f, "vip-fundo"));
    vpRender(); toast("Fundo enviado. Clique em Salvar."); } catch (err) { toast(err.message); } };

// ----- Prévia igual ao app -----
$("vpPrevMode").addEventListener("click", e => { const b = e.target.closest("button"); if (!b) return;
  $("vpPrevMode").querySelectorAll("button").forEach(x => x.classList.toggle("on", x === b)); vpPrev.mode = b.dataset.m; vpRender(); });
function vpPriceHtml(p){ return `${p.old_price > 0 ? `<s>${vpMoney(p.old_price)}</s>` : ""}${vpMoney(p.price)} <small>${esc((p.note || (p.period === "ano" ? "/ano" : "/mês")).trim())}</small>`; }
function vpBgHtml(u){ if (!/^https:\/\//.test(u)) return `<div class="vpBgL" style="background:linear-gradient(#1b2450,#000)"></div>`;
  return vpIsVid(u) ? `<div class="vpBgL"><video src="${esc(u)}" autoplay muted loop playsinline></video></div>` : `<div class="vpBgL" style="background-image:url('${esc(u)}')"></div>`; }
function vpRender(){
  const el = $("vpPrev"); const A = $("vpAccent").value; el.style.setProperty("--vpA", A);
  const plans = vpPlans.filter(p => p.active !== false && p.price > 0);
  const bg = $("vpBg").value.trim(), terms = esc($("vpTerms").value.trim());
  const keep = el.scrollTop;
  if (vpPrev.mode === "in") {
    const periods = ["mes", "ano"].filter(x => plans.some(p => p.period === x)); if (!periods.includes(vpPrev.tab)) vpPrev.tab = periods[0] || "mes";
    const shown = plans.filter(p => (p.period || "mes") === vpPrev.tab); vpPrev.page = Math.min(vpPrev.page, Math.max(0, shown.length - 1));
    const p = shown[vpPrev.page];
    el.innerHTML = `${vpBgHtml(bg)}<div class="vpTop"><i>✕</i>Better Anime VIP</div>
      ${periods.length > 1 ? `<div class="vpTabs">${periods.map(x => `<div data-tab="${x}" class="${x === vpPrev.tab ? "on" : ""}">${x === "ano" ? "Anual" : "Mensal"}</div>`).join("")}</div>` : ""}
      ${shown.length > 1 ? `<div class="vpDots">${shown.map((_, i) => `<span data-pg="${i}" class="${i === vpPrev.page ? "on" : ""}"></span>`).join("")}</div>` : `<div style="height:20px"></div>`}
      ${p ? `<div class="vpCard" data-next>${p.badge ? `<div class="vpBadge">${esc(p.badge.toUpperCase())}</div>` : ""}
        <div class="vpArt">${/^https:\/\//.test(p.image || "") ? `<img src="${esc(p.image)}">` : "👑"}</div>
        <div class="vpName">${esc(p.name)}</div><div class="vpPrice">${vpPriceHtml(p)}</div>
        ${(p.benefits || []).filter(b => b.t).map(b => `<div class="vpLi ${b.ok === false ? "n" : ""}"><b>${b.ok === false ? "✕" : "✓"}</b><span>${esc(b.t)}</span></div>`).join("")}</div>`
        : `<p style="position:relative;text-align:center;color:#9a9aa3;padding:40px">Nenhum plano nesta aba.</p>`}
      ${terms ? `<div class="vpFine">${terms}</div>` : `<div style="height:80px"></div>`}
      <div class="vpBtn"><div>${esc(p?.button || "Assinar agora")}</div></div>`;
  } else {
    const hasM = plans.some(p => p.period !== "ano"), hasY = plans.some(p => p.period === "ano");
    const shown = plans.filter(p => (p.period === "ano") === vpPrev.annual); const list = shown.length ? shown : plans;
    const min = plans.length ? Math.min(...plans.map(p => p.period === "ano" ? p.price / 12 : p.price)) : 0;
    el.innerHTML = `<div class="vpHero">${vpBgHtml(bg)}<div class="vpHead"><b>Better Anime</b><span>Entrar</span></div></div>
      <div class="vpPanel"><div class="vpH1">${esc($("vpTitle").value || "Deixe-se levar pelo anime")}</div>
        ${plans.length ? `<div class="vpH2">A partir de ${vpMoney(min)}/mês</div>` : ""}
        <div class="vpSub">${esc($("vpSub").value)}</div>
        ${hasM && hasY ? `<div class="vpPill">${[false, true].map(y => `<div data-yr="${y ? 1 : 0}" class="${vpPrev.annual === y ? "on" : ""}">${y ? "Anual" : "Mensal"}${plans.some(p => (p.period === "ano") === y && p.old_price > 0) ? "<small>Oferta disponível</small>" : ""}</div>`).join("")}</div>` : `<div style="height:14px"></div>`}
        ${list.map(p => `<div class="vpLC"><div class="t"><b>${esc(p.name)}</b>${p.badge ? `<span>${esc(p.badge.toUpperCase())} ✦</span>` : ""}</div>
          <div class="vpPrice">${vpPriceHtml(p)}</div>
          ${(p.benefits || []).filter(b => b.t && b.ok !== false).map(b => `<div class="vpLi"><b>✓</b><span>${esc(b.t)}</span></div>`).join("")}
          <div class="go">Aproveite esta oferta</div>${terms ? `<div class="f">${terms}</div>` : ""}</div>`).join("")}
        <div style="color:var(--vpA);font-weight:700;font-size:13px;padding:6px">Já tem conta? Entrar</div></div><div style="height:20px"></div>`;
  }
  el.scrollTop = keep;
}
$("vpPrev").addEventListener("click", e => {
  const t = e.target.closest("[data-tab],[data-pg],[data-yr],[data-next]"); if (!t) return;
  if (t.dataset.tab) { vpPrev.tab = t.dataset.tab; vpPrev.page = 0; }
  else if (t.dataset.pg) vpPrev.page = +t.dataset.pg;
  else if (t.dataset.yr) vpPrev.annual = t.dataset.yr === "1";
  else { const n = vpPlans.filter(p => p.active !== false && p.price > 0 && (p.period || "mes") === vpPrev.tab).length; vpPrev.page = n ? (vpPrev.page + 1) % n : 0; }
  vpRender();
});

$("vpSave").onclick = async () => {
  const bg = $("vpBg").value.trim();
  if (bg && !/^https:\/\//.test(bg)) return toast("O fundo precisa ser um link https://");
  const ids = new Set(); const plans = [];
  for (const p of vpPlans) {
    const name = (p.name || "").trim(); if (!name) return toast("Tem plano sem nome");
    if (!(+p.price > 0)) return toast(`Coloque o preço do plano ${name}`);
    if (p.old_price && +p.old_price <= +p.price) return toast(`No plano ${name}, o preço antigo tem que ser maior que o preço`);
    let id = (p.id || name).toString().toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "").slice(0, 30) || "plano";
    while (ids.has(id)) id += "-2"; ids.add(id);
    plans.push({ id, period: p.period === "ano" ? "ano" : "mes", name, months: Math.max(1, Math.min(36, +p.months || (p.period === "ano" ? 12 : 1))),
      price: Math.round(+p.price * 100) / 100, old_price: +p.old_price > 0 ? Math.round(+p.old_price * 100) / 100 : null,
      badge: (p.badge || "").trim(), note: (p.note || "").trim(), image: /^https:\/\//.test(p.image || "") ? p.image.trim() : "",
      button: (p.button || "").trim() || "Assinar agora", active: p.active !== false,
      benefits: (p.benefits || []).map(b => ({ t: (b.t || "").trim(), ok: b.ok !== false })).filter(b => b.t) });
  }
  const firstM = plans.find(p => p.active && p.period === "mes"), firstY = plans.find(p => p.active && p.period === "ano");
  const b = $("vpSave"); b.disabled = true;
  await saveCfg({ vip_plans: plans, vip_bg_url: bg, vip_title: $("vpTitle").value.trim(), vip_subtitle: $("vpSub").value.trim(),
    vip_terms: $("vpTerms").value.trim(), vip_accent: $("vpAccent").value, vip_trial_days: Math.max(0, Math.min(30, +$("vpTrial").value || 0)),
    // Preço por mês/ano que vale para a comissão dos parceiros (códigos antigos).
    ...(firstM ? { vip_price_month: +(firstM.price / firstM.months).toFixed(2) } : {}), ...(firstY ? { vip_price_year: firstY.price } : {}) }, "Tela de assinatura salva");
  b.disabled = false; vpPlans = plans; vpRenderPlans(); vpRender();
};

// ----- Modo assinatura / Mercado Pago -----
function vpModeUI(){ const m = $("vpMode").value; $("vpLinkBox").classList.toggle("hidden", m !== "link"); $("vpMpBox").classList.toggle("hidden", m !== "mp"); }
$("vpMode").onchange = vpModeUI;
$("mpHook").value = SUPABASE_URL + "/functions/v1/mp-webhook";
$("mpHookCopy").onclick = () => { navigator.clipboard.writeText($("mpHook").value); toast("Copiado"); };
$("vpModeSave").onclick = async () => {
  const m = $("vpMode").value, link = $("vpLink").value.trim();
  if (m === "link" && !/^https:\/\//.test(link)) return toast("O link precisa começar com https://");
  if (m === "mp" && !mpState.has_access) return toast("Salve o Access Token do Mercado Pago primeiro");
  await saveCfg({ pay_mode: m, vip_buy_link: link }, m === "mp" ? "Mercado Pago ligado" : m === "off" ? "Assinatura pausada" : "Modo link salvo");
};
let mpState = {};
async function loadMp(){
  const [{ data, error }, { data: pays }] = await Promise.all([sb.rpc("admin_mp_status"),
    sb.from("mp_payments").select("mp_id,user_id,plan_id,amount,status,created_at").order("created_at", { ascending: false }).limit(30)]);
  if (error) { $("mpStatus").textContent = error.message; return; }
  mpState = data || {};
  $("mpStatus").className = "mpStatus " + (mpState.has_access ? "ok" : "no");
  $("mpStatus").innerHTML = mpState.has_access
    ? `✅ Chave salva: <span class="mono">${esc(mpState.access_hint)}</span>${mpState.sandbox ? " · <b>modo teste</b>" : ""} · últimos 30 dias: <b>${vpMoney(mpState.paid_30d)}</b> em ${mpState.count_30d} pagamento(s)`
    : "⚠ Nenhuma chave salva. Pegue em mercadopago.com.br/developers → Suas integrações → Credenciais de produção.";
  $("mpPublic").value = mpState.public_key || ""; $("mpSandbox").checked = !!mpState.sandbox;
  const st = { approved: "✅ Aprovado", pending: "⏳ Pendente", in_process: "⏳ Em análise", rejected: "❌ Recusado", cancelled: "Cancelado", refunded: "↩ Devolvido", valor_divergente: "⚠ Valor diferente" };
  $("mpBody").innerHTML = (pays || []).map(x => `<tr><td style="white-space:nowrap">${new Date(x.created_at).toLocaleString("pt-BR")}</td><td class="mono" style="font-size:11px">${esc(x.user_id.slice(0, 8))}…</td>
    <td>${esc(x.plan_id)}</td><td>${vpMoney(x.amount)}</td><td>${esc(st[x.status] || x.status)}</td></tr>`).join("") || '<tr><td colspan="5" class="empty">Nenhum pagamento ainda.</td></tr>';
}
$("mpSave").onclick = async () => {
  const acc = $("mpAccess").value.trim(), pub = $("mpPublic").value.trim();
  if (acc && !/^(APP_USR|TEST)-[\w-]{20,}$/.test(acc)) return toast("Access Token parece errado (começa com APP_USR- ou TEST-)");
  if (pub && !/^(APP_USR|TEST)-[\w-]{10,}$/.test(pub)) return toast("Public Key parece errada");
  const { error } = await sb.rpc("admin_set_mp_keys", { p_access: acc, p_public: pub, p_sandbox: $("mpSandbox").checked });
  if (error) return toast(error.message);
  $("mpAccess").value = ""; toast("Chaves salvas"); loadMp();
};
$("mpClear").onclick = async () => { if (!confirm("Apagar as chaves do Mercado Pago? O botão Assinar para de funcionar até salvar de novo.")) return;
  const { error } = await sb.rpc("admin_clear_mp_keys"); if (error) return toast(error.message);
  if ($("vpMode").value === "mp") await saveCfg({ pay_mode: "off" }, "Chaves apagadas e assinatura pausada");
  loadMp(); loadVip(); };
$("vcCreate").onclick = async () => {
  const exp = $("vcExp").value ? new Date($("vcExp").value + "T23:59:59").toISOString() : null;
  const { data, error } = await sb.rpc("admin_create_vip_codes", { p_count: +$("vcCount").value || 1, p_days: +$("vcDays").value || 30,
    p_max_uses: +$("vcUses").value || 1, p_expires: exp, p_note: $("vcNote").value.trim(), p_prefix: $("vcPrefix").value.trim() });
  if (error) return toast(error.message);
  $("vcOut").value = (data || []).join("\n"); $("vcOut").classList.remove("hidden");
  toast(`${(data || []).length} código(s) criado(s)`); loadVip();
};
$("vcBody").addEventListener("click", async e => {
  const b = e.target.closest("[data-vcoff]"); if (!b) return;
  const v = vipCodes[+b.dataset.vcoff];
  const { error } = await sb.from("vip_codes").update({ active: !v.active }).eq("id", v.id);
  if (error) return toast(error.message); toast(v.active ? "Código desativado" : "Código ativado"); loadVip();
});
