// Aberturas (pular abertura por anime).
// ---------- Aberturas ----------
const mmss = v => { const p = String(v).trim().split(":").map(Number); if (p.some(isNaN)) return NaN; return p.length === 2 ? p[0]*60 + p[1] : p[0]; };
const fmtS = s => `${Math.floor(s/60)}:${String(s%60).padStart(2,"0")}`;
function animePath(v){ v = v.trim(); try { if (v.startsWith("http")) v = new URL(v).pathname; } catch {} return v.replace(/\/+$/,""); }
async function loadIntros(){
  const { data, error } = await sb.from("anime_intros").select("*").order("updated_at",{ascending:false});
  if (error) return;
  $("iBody").innerHTML = (data||[]).map(r => `<tr><td>${esc(r.title||"—")}</td><td class="mono">${esc(r.anime_path)}</td><td><span class="tag t-ok">${fmtS(r.start_sec)} → ${fmtS(r.end_sec)}</span></td>
    <td style="color:var(--mut)">${new Date(r.updated_at).toLocaleDateString("pt-BR")}</td>
    <td style="white-space:nowrap;text-align:right"><button class="btn g s" onclick='editIntro(${JSON.stringify(r).replace(/'/g,"&#39;")})'>Editar</button><button class="btn r s" onclick="delIntro('${esc(r.anime_path)}')">Apagar</button></td></tr>`).join("")
    || '<tr><td colspan="5" class="empty">Nenhuma abertura marcada.</td></tr>';
}
window.editIntro = r => { $("iPath").value = r.anime_path; $("iTitle").value = r.title; $("iStart").value = fmtS(r.start_sec); $("iEnd").value = fmtS(r.end_sec); scrollTo({top:0,behavior:"smooth"}); };
window.delIntro = async p => { if (!confirm("Apagar a abertura deste anime?")) return; await sb.from("anime_intros").delete().eq("anime_path", p); toast("Abertura apagada", "ok"); loadIntros(); };
$("iSave").onclick = async () => {
  const path = animePath($("iPath").value), a = mmss($("iStart").value), b = mmss($("iEnd").value);
  if (!/^\/[A-Za-z0-9\/_-]{2,180}$/.test(path)) return toast("Caminho do anime inválido", "err");
  if (isNaN(a) || isNaN(b) || b - a < 5 || b - a > 240) return toast("Tempo inválido: a abertura deve ter de 5 s a 4 min", "err");
  const { error } = await sb.from("anime_intros").upsert({ anime_path: path, title: $("iTitle").value.trim(), start_sec: a, end_sec: b, updated_at: new Date().toISOString() });
  if (error) return toast(error.message, "err");
  toast("Abertura salva", "ok"); ["iPath","iTitle","iStart","iEnd"].forEach(i => $(i).value = ""); loadIntros();
};
