// Botão de baixar (animes e filmes).
// ---------- Botão de baixar (animes / filmes) ----------
["dlAnime","dlFilms"].forEach(id => $(id).onchange = async e => {
  const col = id === "dlAnime" ? "downloads_anime" : "downloads_films";
  const { error } = await sb.from("app_config").update({ [col]: e.target.checked, updated_at: new Date().toISOString() }).eq("id", 1);
  if (error) { e.target.checked = !e.target.checked; toast("Erro: " + error.message); return; }
  toast((e.target.checked ? "Botão de baixar ligado" : "Botão de baixar desligado") + (id === "dlAnime" ? " nos animes" : " nos filmes") + " (salvo)", "ok");
});
