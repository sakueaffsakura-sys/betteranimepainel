// TMDB: busca de dados das obras (título, sinopse, gêneros, ano, duração, classificação, capa e fundo).
// A busca passa pelo servidor (função "tmdb"), que usa a chave salva pelo administrador:
// a equipe (uploader) usa sem ver a chave. Só o botão "Testar" usa direto a chave digitada.
let tmdbKeyVal = "", tmdbFound = [];

async function loadTmdbKey(){
  if (!me?.is_admin) return; // só o admin lê e troca a chave
  const { data } = await sb.from("admin_settings").select("value").eq("key", "tmdb_key").maybeSingle();
  tmdbKeyVal = data?.value || "";
  $("tmdbKey").value = tmdbKeyVal;
  $("tmdbState").textContent = tmdbKeyVal ? "Chave salva." : "Sem chave.";
}

// Pedido ao TMDB pelo servidor (com a chave salva).
async function tmdb(path, params = {}){
  const { data, error } = await sb.functions.invoke("tmdb", { body: { path, params } });
  if (error) { let m = error.message; try { m = (await error.context.json()).error || m; } catch {} throw new Error(m); }
  return data;
}
// Teste direto com uma chave ainda não salva. v3 (32 caracteres) vai na URL; v4 (token longo) no cabeçalho.
async function tmdbDirect(key, path, params = {}){
  const u = new URL("https://api.themoviedb.org/3" + path);
  u.searchParams.set("language", "pt-BR");
  for (const [k, v] of Object.entries(params)) u.searchParams.set(k, v);
  const v4 = key.length > 40;
  if (!v4) u.searchParams.set("api_key", key);
  const r = await fetch(u, { headers: v4 ? { Authorization: "Bearer " + key, Accept: "application/json" } : { Accept: "application/json" } });
  if (r.status === 401) throw new Error("Chave do TMDB inválida.");
  if (!r.ok) throw new Error("TMDB respondeu " + r.status);
  return r.json();
}
const tmdbImg = (p, size) => p ? `https://image.tmdb.org/t/p/${size}${p}` : "";
const tmdbYear = x => (x.first_air_date || x.release_date || "").slice(0, 4);

// Link ou ID do TMDB colado ("themoviedb.org/tv/123", "tv/123" ou só o número).
function tmdbRef(q, fallbackType){
  const m = /themoviedb\.org\/(tv|movie)\/(\d+)/.exec(q) || /^(tv|movie)\/(\d+)$/.exec(q.trim());
  if (m) return { type: m[1], id: m[2] };
  if (/^\d{1,9}$/.test(q.trim())) return { type: fallbackType, id: q.trim() };
  return null;
}
// Procura série e filme juntos (ou só um tipo). Resultado: até 12 obras com _type.
async function tmdbSearch(q, type){
  const ref = tmdbRef(q, type || "tv");
  if (ref) return [{ ...(await tmdb(`/${ref.type}/${ref.id}`)), _type: ref.type }];
  if (type) return ((await tmdb(`/search/${type}`, { query: q })).results || []).slice(0, 12).map(x => ({ ...x, _type: type }));
  const r = await tmdb("/search/multi", { query: q });
  return (r.results || []).filter(x => x.media_type === "tv" || x.media_type === "movie").slice(0, 12).map(x => ({ ...x, _type: x.media_type }));
}

// Gêneros do TMDB no jeito do catálogo: sem "Animação" (tudo é anime) e com os pares separados.
const GENRE_SPLIT = { "Ação & Aventura": ["Ação", "Aventura"], "Ficção científica & Fantasia": ["Ficção científica", "Fantasia"],
  "Sci-Fi & Fantasy": ["Ficção científica", "Fantasia"], "Action & Adventure": ["Ação", "Aventura"], "Guerra & Política": ["Guerra", "Política"],
  "War & Politics": ["Guerra", "Política"], "Kids": ["Infantil"] };
function tmdbGenres(list){
  const out = [];
  for (const g of list || []) for (const n of GENRE_SPLIT[g.name] || [g.name]) if (n && n !== "Animação" && n !== "Animation" && !out.includes(n)) out.push(n);
  return out.slice(0, 12);
}
// Classificação indicativa do Brasil (L, 10, 12, 14, 16, 18), se o TMDB tiver.
function tmdbAge(d, movie){
  const br = movie ? (d.release_dates?.results || []).find(r => r.iso_3166_1 === "BR")?.release_dates?.find(x => x.certification)?.certification
    : (d.content_ratings?.results || []).find(r => r.iso_3166_1 === "BR")?.rating;
  const v = String(br || "").toUpperCase().replace(/^A/, "");
  return ["L", "10", "12", "14", "16", "18"].includes(v) ? v : "";
}
// Detalhes completos de uma obra, com sinopse em inglês quando não houver em português.
async function tmdbDetails(type, id){
  const movie = type === "movie";
  const d = await tmdb(`/${type}/${id}`, { append_to_response: movie ? "release_dates" : "content_ratings" });
  if (!d.overview) { try { d.overview = (await tmdb(`/${type}/${id}`, { language: "en-US" })).overview || ""; d._en = !!d.overview; } catch {} }
  return d;
}

$("tmdbSave").onclick = async () => {
  const v = $("tmdbKey").value.trim();
  if (v && !/^[A-Za-z0-9._-]{20,1500}$/.test(v)) return toast("Essa chave não parece válida", "err");
  const { error } = await sb.from("admin_settings").upsert({ key: "tmdb_key", value: v, updated_at: new Date().toISOString() }, { onConflict: "key" });
  if (error) return toast(error.message, "err");
  tmdbKeyVal = v; $("tmdbState").textContent = v ? "Chave salva." : "Sem chave."; toast("Chave do TMDB salva", "ok");
};
$("tmdbTest").onclick = async () => {
  const typed = $("tmdbKey").value.trim();
  try {
    if (typed && typed !== tmdbKeyVal) await tmdbDirect(typed, "/configuration"); // chave nova, ainda não salva
    else await tmdb("/configuration"); // a chave salva, pelo servidor (o mesmo caminho que a equipe usa)
    $("tmdbState").textContent = "Chave funcionando ✓"; toast("TMDB respondeu, chave OK", "ok");
  } catch (e) { $("tmdbState").textContent = e.message; toast(e.message, "err"); }
};
$("tmdbGo").onclick = async () => {
  const q = $("tmdbQ").value.trim(); if (!q) return;
  const box = $("tmdbRes"); box.innerHTML = '<p class="note">Buscando…</p>';
  try {
    tmdbFound = await tmdbSearch(q, $("tmdbType").value);
    if (tmdbFound.length === 1 && tmdbRef(q, "tv")) $("tmdbType").value = tmdbFound[0]._type;
    box.innerHTML = tmdbFound.map((x, i) => `<button type="button" onclick="pickTmdb(${i})"><img src="${esc(tmdbImg(x.poster_path, "w185"))}" alt="" loading="lazy"><span>${esc(x.name || x.title)} ${tmdbYear(x)}</span></button>`).join("")
      || '<p class="note">Nada encontrado no TMDB. Tente o nome original (japonês ou inglês) ou cole o link da obra no TMDB.</p>';
  } catch (e) { box.innerHTML = `<p class="note">${esc(e.message)}</p>`; }
};
$("tmdbQ").onkeydown = e => { if (e.key === "Enter") { e.preventDefault(); $("tmdbGo").click(); } };

window.pickTmdb = async i => {
  const base = tmdbFound[i]; if (!base) return;
  $("tmdbRes").innerHTML = '<p class="note">Pegando os dados…</p>';
  try {
    const movie = base._type === "movie";
    const d = await tmdbDetails(base._type, base.id);
    const name = d.name || d.title || "", orig = d.original_name || d.original_title || "";
    $("cTitle").value = name.slice(0, 200);
    $("cAlt").value = (orig !== name ? orig : "").slice(0, 200);
    $("cFormat").value = movie ? "movie" : "series";
    $("cSyn").value = (d.overview || "").slice(0, 3000);
    $("cGenres").value = tmdbGenres(d.genres).join(", ");
    const y = tmdbYear(d); if (y) $("cYear").value = y;
    const rt = movie ? d.runtime : (d.episode_run_time || [])[0] || d.last_episode_to_air?.runtime; if (rt) $("cRuntime").value = rt;
    if (!movie) $("cStatus").value = d.in_production ? "Em lançamento" : "Completo";
    const age = tmdbAge(d, movie); if (age) $("cAge").value = age;
    if (d.poster_path) $("cPoster").value = tmdbImg(d.poster_path, "w500");
    if (d.backdrop_path) $("cBackdrop").value = tmdbImg(d.backdrop_path, "w1280");
    // Já existe obra própria com esse nome? Avisa antes de criar outra igual.
    const same = (typeof customs !== "undefined" ? customs : []).find(c => fold(c.title) === fold(name) && c.id !== cEditing?.id);
    const seasons = !movie && d.number_of_seasons ? ` · ${d.number_of_seasons} temporada(s), ${d.number_of_episodes || "?"} episódios no TMDB` : "";
    $("tmdbRes").innerHTML = `<p class="note">Preenchido com "${esc(name)}"${esc(seasons)}. ${d._en ? " A sinopse veio em inglês (não tem em português no TMDB): traduza se quiser." : ""} Confira e clique em Salvar obra.</p>`
      + (same ? `<p class="note" style="color:#ffcf6b">Atenção: já existe a obra própria "${esc(same.title)}". <a href="#" onclick="document.getElementById('cDlg').close();openObra('${esc(same.id)}');return false">Abrir ela</a></p>` : "");
  } catch (e) { $("tmdbRes").innerHTML = `<p class="note">${esc(e.message)}</p>`; toast(e.message, "err"); }
};

// Abre "Adicionar obra" já preenchido com uma obra do TMDB (usado pela Central de envio).
async function newCustomFromTmdb(item){
  cEditing = null; fillCustom(null);
  $("tmdbQ").value = item.name || item.title || ""; $("tmdbType").value = item._type;
  tmdbFound = [item]; $("cDlg").showModal();
  await pickTmdb(0);
}
