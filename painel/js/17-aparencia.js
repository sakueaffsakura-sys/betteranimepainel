// Aparência do app e do site.
// ---------- Aparência ----------
let look = { bg_image_url:"", bg_dim:35, bg_stripe_color:"#1B3A6B", logo_url:"", seasonal_theme:"none", snow_amount:40 }, bgFile = null, logoFile = null;
function stripes(color){ return `repeating-linear-gradient(135deg,transparent 0 3.3px,${color}61 3.3px 4.5px),linear-gradient(180deg,#0e1a33,#0b1328 60%,#12121a)`; }
function previewLook(){
  const bg = bgFile ? URL.createObjectURL(bgFile) : look.bg_image_url;
  const st = $("pvStripes");
  if (bg) { st.style.background = `url("${bg}") center/cover`; $("pvDim").style.opacity = look.bg_dim/100; }
  else { st.style.background = stripes(look.bg_stripe_color); $("pvDim").style.opacity = 0; }
  const lg = logoFile ? URL.createObjectURL(logoFile) : look.logo_url;
  $("pvLogo").src = lg || ""; $("pvLogo").style.display = lg ? "" : "none"; $("pvLogoTxt").style.display = lg ? "none" : "";
  $("lDimV").textContent = look.bg_dim + "%";
  $("lSnowV").textContent = look.snow_amount;
  const snow = $("pvSnow");
  if (look.seasonal_theme !== "natal") { snow.innerHTML = ""; return; }
  const n = Math.round(look.snow_amount / 3);
  if (snow.childElementCount !== n) snow.innerHTML = Array.from({length:n}, () => {
    const sz = 6 + Math.random()*12, dur = 6 + Math.random()*8;
    return `<i style="left:${Math.random()*100}%;width:${sz}px;height:${sz}px;opacity:${.5+Math.random()*.5};--dx:${(Math.random()-.5)*40}px;animation-duration:${dur}s;animation-delay:-${Math.random()*dur}s"></i>`;
  }).join("");
}
function fillLook(c){
  look = { bg_image_url:c.bg_image_url||"", bg_dim:c.bg_dim??35, bg_stripe_color:c.bg_stripe_color||"#1B3A6B", logo_url:c.logo_url||"",
           seasonal_theme:c.seasonal_theme||"none", snow_amount:c.snow_amount||40 };
  $("lSeason").value = look.seasonal_theme; $("lSnow").value = look.snow_amount;
  $("lDim").value = look.bg_dim; $("lStripe").value = look.bg_stripe_color; previewLook(); brandLogo();
  ["discord","facebook","instagram","twitter","site"].forEach(k => $("lk"+k[0].toUpperCase()+k.slice(1)).value = c["link_"+k] || "");
  fillSite(c);
}
function brandLogo(){ document.querySelectorAll(".brand i").forEach(i => { i.innerHTML = look.logo_url ? `<img src="${esc(look.logo_url)}" style="width:100%;height:100%;object-fit:contain">` : "BA"; i.style.background = look.logo_url ? "#101018" : ""; }); }
$("lDim").oninput = e => { look.bg_dim = +e.target.value; previewLook(); };
$("lSeason").onchange = e => { look.seasonal_theme = e.target.value; previewLook(); };
$("lSnow").oninput = e => { look.snow_amount = +e.target.value; previewLook(); };
$("lStripe").oninput = e => { look.bg_stripe_color = e.target.value.toUpperCase(); previewLook(); };
$("lBgFile").onchange = e => { const f = e.target.files[0]; if (f && f.size > 3*1024*1024) { toast("Imagem acima de 3 MB"); e.target.value=""; return; } bgFile = f || null; previewLook(); };
$("lLogoFile").onchange = e => { const f = e.target.files[0]; if (f && f.size > 3*1024*1024) { toast("Imagem acima de 3 MB"); e.target.value=""; return; } logoFile = f || null; previewLook(); };
$("lBgReset").onclick = () => { bgFile = null; $("lBgFile").value = ""; look.bg_image_url = ""; previewLook(); toast("Clique em Salvar para aplicar"); };
$("lLogoReset").onclick = () => { logoFile = null; $("lLogoFile").value = ""; look.logo_url = ""; previewLook(); toast("Clique em Salvar para aplicar"); };
// ---------- Aparência do site ----------
let site = { site_logo_url:"", site_bg:"natal", site_bg_dim:80, site_color:"natal", site_snow:true, site_snow_amount:40 }, sLogoFile = null, sBgFile = null, sBgMode = "natal";
function previewSite(){
  const bgUrl = sBgFile ? URL.createObjectURL(sBgFile) : (sBgMode === "img" && site.site_bg.startsWith("https://") ? site.site_bg : "");
  const bg = $("sPvBg");
  if (sBgMode === "natal") { bg.style.background = 'url("site-natal.jpg") center/cover'; bg.style.opacity = 1 - site.site_bg_dim/100; }
  else if (sBgMode === "img" && bgUrl) { bg.style.background = `url("${bgUrl}") center/cover`; bg.style.opacity = 1 - site.site_bg_dim/100; }
  else { bg.style.background = 'url("site-xfundo2.webp") center/cover'; bg.style.opacity = 1 - site.site_bg_dim/100; }
  $("sPvLogo").src = sLogoFile ? URL.createObjectURL(sLogoFile) : (site.site_logo_url || "site-logo.png");
  const red = site.site_color === "natal";
  $("sPvBtn").style.background = red ? "#b31b1b" : "#0d2fa7";
  $("sPvBtn").style.boxShadow = `0 0 14px ${red ? "rgba(148,7,66,.8)" : "rgba(15,7,148,.8)"}`;
  $("sDimV").textContent = site.site_bg_dim + "%";
  $("sSnowV").textContent = site.site_snow_amount;
  $("sBgImgBox").style.display = sBgMode === "img" ? "" : "none";
  const snow = $("sPvSnow"), n = site.site_snow ? Math.round(site.site_snow_amount / 4) : 0;
  if (snow.childElementCount !== n) snow.innerHTML = Array.from({length:n}, () => {
    const dur = 4 + Math.random()*5;
    return `<i style="left:${Math.random()*100}%;animation-duration:${dur}s;animation-delay:-${Math.random()*dur}s">❄</i>`;
  }).join("");
}
function fillSite(c){
  site = { site_logo_url:c.site_logo_url||"", site_bg:c.site_bg||"natal", site_bg_dim:c.site_bg_dim??80, site_color:c.site_color==="padrao"?"padrao":"natal",
           site_snow:c.site_snow ?? true, site_snow_amount:c.site_snow_amount||40 };
  sBgMode = site.site_bg.startsWith("https://") ? "img" : (site.site_bg === "listras" ? "listras" : "natal");
  $("sBg").value = sBgMode; $("sDim").value = site.site_bg_dim; $("sColor").value = site.site_color;
  $("sSnow").checked = site.site_snow; $("sSnowAmt").value = site.site_snow_amount; previewSite();
}
$("sBg").onchange = e => { sBgMode = e.target.value; previewSite(); };
$("sDim").oninput = e => { site.site_bg_dim = +e.target.value; previewSite(); };
$("sColor").onchange = e => { site.site_color = e.target.value; previewSite(); };
$("sSnow").onchange = e => { site.site_snow = e.target.checked; previewSite(); };
$("sSnowAmt").oninput = e => { site.site_snow_amount = +e.target.value; previewSite(); };
$("sLogoFile").onchange = e => { const f = e.target.files[0]; if (f && f.size > 3*1024*1024) { toast("Imagem acima de 3 MB"); e.target.value=""; return; } sLogoFile = f || null; previewSite(); };
$("sBgFile").onchange = e => { const f = e.target.files[0]; if (f && f.size > 3*1024*1024) { toast("Imagem acima de 3 MB"); e.target.value=""; return; } sBgFile = f || null; previewSite(); };
$("sLogoReset").onclick = () => { sLogoFile = null; $("sLogoFile").value = ""; site.site_logo_url = ""; previewSite(); toast("Clique em Salvar para aplicar"); };

async function upAppearance(file, prefix){
  const byName = { jpg:"image/jpeg", jpeg:"image/jpeg", png:"image/png", webp:"image/webp" };
  const nameExt = (file.name.split(".").pop() || "").toLowerCase();
  const type = /^image\/(jpeg|png|webp)$/.test(file.type) ? file.type : byName[nameExt];
  if (!type) throw new Error("Formato não suportado (use JPG, PNG ou WEBP)");
  const ext = type.split("/")[1].replace("jpeg","jpg");
  const path = `${prefix}-${Date.now()}.${ext}`;
  // Nome novo a cada envio: o app e o navegador nunca mostram a imagem antiga do cache.
  const { error } = await sb.storage.from("appearance").upload(path, file, { contentType:type, cacheControl:"31536000" });
  if (error) throw error;
  return sb.storage.from("appearance").getPublicUrl(path).data.publicUrl;
}
$("lSave").onclick = async () => {
  const b = $("lSave"); b.disabled = true; b.textContent = "Salvando…";
  try {
    if (bgFile) look.bg_image_url = await upAppearance(bgFile, "fundo");
    if (logoFile) look.logo_url = await upAppearance(logoFile, "logo");
    if (sBgMode === "img" && !sBgFile && !site.site_bg.startsWith("https://")) throw new Error("Escolha a imagem de fundo do site (ou outro tipo de fundo)");
    if (sLogoFile) site.site_logo_url = await upAppearance(sLogoFile, "site-logo");
    if (sBgMode === "img" && sBgFile) site.site_bg = await upAppearance(sBgFile, "site-fundo");
    else if (sBgMode !== "img") site.site_bg = sBgMode;
    bgFile = logoFile = sLogoFile = sBgFile = null; $("lBgFile").value = $("lLogoFile").value = $("sLogoFile").value = $("sBgFile").value = "";
    const links = {};
    for (const k of ["discord","facebook","instagram","twitter","site"]) {
      const v = $("lk"+k[0].toUpperCase()+k.slice(1)).value.trim();
      if (v && !v.startsWith("https://")) throw new Error(`O link de ${k} precisa começar com https://`);
      links["link_"+k] = v;
    }
    await saveCfg({ bg_image_url:look.bg_image_url, bg_dim:look.bg_dim, bg_stripe_color:look.bg_stripe_color, logo_url:look.logo_url, seasonal_theme:look.seasonal_theme, snow_amount:look.snow_amount, ...links,
                    site_logo_url:site.site_logo_url, site_bg:site.site_bg, site_bg_dim:site.site_bg_dim, site_color:site.site_color, site_snow:site.site_snow, site_snow_amount:site.site_snow_amount }, "Aparência salva");
    previewLook(); previewSite(); brandLogo();
  } catch(e) { toast("Erro: " + e.message); }
  b.disabled = false; b.textContent = "Salvar aparência";
};
