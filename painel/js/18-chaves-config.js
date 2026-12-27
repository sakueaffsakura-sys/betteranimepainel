// Chaves e configuração do app.
// ---------- Chaves ----------
async function loadSecrets(){
  const { data, error } = await sb.rpc("secrets_status");
  const st = $("kSecretSt"), row = (data||[]).find(r => r.name === "cloudinary_api_secret");
  if (error) { st.textContent = "erro"; st.className = "tag exp"; return; }
  st.textContent = row?.configured ? "configurado ✓ " + new Date(row.updated_at).toLocaleDateString("pt-BR") : "não configurado";
  st.className = "tag " + (row?.configured ? "t-ok" : "exp");
  for (const [name, el] of [["turn_key_id","tKeySt"],["turn_api_token","tTokSt"]]) {
    const r = (data||[]).find(x => x.name === name);
    $(el).textContent = r?.configured ? "configurado ✓ " + new Date(r.updated_at).toLocaleDateString("pt-BR") : "não configurado";
    $(el).className = "tag " + (r?.configured ? "t-ok" : "exp");
  }
}
$("tSave").onclick = async () => {
  const id = $("tKeyId").value.trim(), tok = $("tToken").value.trim();
  if (!id && !tok) return toast("Cole o Turn Token ID e o API Token");
  if (id && !/^[A-Za-z0-9_-]{8,}$/.test(id)) return toast("Turn Token ID inválido");
  for (const [name, v] of [["turn_key_id", id], ["turn_api_token", tok]]) {
    if (!v) continue;
    const { error } = await sb.rpc("set_secret", { p_name: name, p_value: v });
    if (error) return toast(error.message, "err");
  }
  $("tKeyId").value = ""; $("tToken").value = ""; toast("Chaves do TURN salvas", "ok"); loadSecrets();
};
$("tDel").onclick = async () => {
  if (!confirm("Remover as chaves do TURN? A voz das salas volta a depender só da ligação direta.")) return;
  for (const name of ["turn_key_id","turn_api_token"]) await sb.rpc("set_secret", { p_name: name, p_value: "" });
  toast("Chaves do TURN removidas"); loadSecrets();
};
$("tTest").onclick = async () => {
  const st = $("tTestSt"); st.textContent = "Testando…";
  try {
    const { data, error } = await sb.functions.invoke("turn-credentials", { method: "POST", body: {} });
    if (error) throw error;
    st.textContent = data?.turn ? `TURN funcionando ✓ (${(data.iceServers||[]).length} servidor(es))` : `Sem TURN${data?.error ? " — " + data.error : " — chaves não configuradas"}${data?.error ? "" : ""}. Se acabou de salvar, espere até 1 hora.`;
  } catch (e) { st.textContent = "Erro: " + (e.message || e); }
};
$("kSave").onclick = async () => {
  const cloud = $("kCloud").value.trim(), key = $("kApiKey").value.trim(), secret = $("kSecret").value.trim();
  if (!/^[a-z0-9_-]+$/i.test(cloud)) return toast("Cloud name inválido");
  if (!/^[0-9]+$/.test(key)) return toast("API key deve ter só números");
  await saveCfg({ cloudinary_cloud_name: cloud, cloudinary_api_key: key }, "Chaves salvas");
  if (secret) {
    const { error } = await sb.rpc("set_secret", { p_name: "cloudinary_api_secret", p_value: secret });
    if (error) return toast(error.message);
    $("kSecret").value = ""; toast("Chaves e secret salvos");
  }
  loadSecrets();
};
$("kSecretDel").onclick = async () => {
  if (!confirm("Remover o API secret? O envio de fotos de perfil para até configurar de novo.")) return;
  const { error } = await sb.rpc("set_secret", { p_name: "cloudinary_api_secret", p_value: "" });
  toast(error ? error.message : "Secret removido"); loadSecrets();
};

// ---------- Config ----------
async function loadCfg(){
  const { data:c } = await sb.from("app_config").select("*").eq("id",1).single(); if (!c) return;
  fillLook(c); cfgCache = c; renderHome();
  $("dlAnime").checked = !!c.downloads_anime; $("dlFilms").checked = !!c.downloads_films;
  $("kCloud").value = c.cloudinary_cloud_name || ""; $("kApiKey").value = c.cloudinary_api_key || "";
  $("kUnity").textContent = c.unity_game_id ? `Game ${c.unity_game_id} • ${c.unity_ad_unit || "sem interstitial"} • ${c.unity_banner_unit || "sem banner"}` : "não configurado";
  loadSecrets();
  $("vipMsg").value = c.vip_message; $("uGame").value = c.unity_game_id; $("uUnit").value = c.unity_ad_unit; $("uTest").checked = c.unity_test_mode;
  $("uBanner").value = c.unity_banner_unit || ""; $("uEvery").value = c.ad_every_episodes || 5; $("uHelp").value = c.help_more_every || 3;
  $("uFormat").value = c.ad_format || "break"; $("uBreakSec").value = c.ad_break_seconds || 10;
  $("pVer").value = c.latest_version_code; $("pNotice").value = c.update_notice; $("pReq").checked = c.update_required;
  $("mtOn").checked = !!c.maintenance; $("mtMsg").value = c.maintenance_message || "";
  $("wmSec").value = c.watermark_seconds ?? 20;
}
async function saveCfg(patch, msg){ const { error } = await sb.from("app_config").update({ ...patch, updated_at:new Date().toISOString() }).eq("id",1); toast(error ? error.message : msg); }
$("vipBtn").onclick = () => saveCfg({ vip_message:$("vipMsg").value.trim() }, "Aviso VIP salvo");
$("uBtn").onclick = () => {
  const every = Math.min(50, Math.max(1, parseInt($("uEvery").value) || 5));
  saveCfg({ unity_game_id:$("uGame").value.trim(), unity_ad_unit:$("uUnit").value.trim(), unity_banner_unit:$("uBanner").value.trim(),
            ad_every_episodes: every, help_more_every: Math.min(50, Math.max(1, parseInt($("uHelp").value) || 3)),
            ad_format: $("uFormat").value, ad_break_seconds: Math.min(60, Math.max(5, parseInt($("uBreakSec").value) || 10)),
            unity_test_mode:$("uTest").checked }, "Unity Ads salvo");
};
$("pBtn").onclick = async () => {
  const v = parseInt($("pVer").value) || 0;
  if ($("pReq").checked && !confirm("Marcar a versão " + v + " como obrigatória?\n\nConfirme que ela já está disponível na Play Store; senão ninguém consegue usar o app.")) return;
  saveCfg({ latest_version_code: v, update_notice:$("pNotice").value.trim(), update_required:$("pReq").checked }, "Atualização salva");
};
// (o painel começa em 99-iniciar.js, depois de todos os arquivos carregados)
