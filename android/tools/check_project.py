"""Validação estática dos recursos locais e referências Android. Não substitui o build."""
from pathlib import Path
import re, json, shutil, subprocess, xml.etree.ElementTree as ET
base = Path(__file__).resolve().parents[1]
src = base / "app/src/main"
kotlin = list((src / "java").rglob("*.kt"))
assert kotlin
resources = {}
for p in (src / "res").glob("*/*"):
    if not p.is_file():
        continue
    key = p.parent.name.split("-")[0]
    resources.setdefault(key, set()).add(p.stem)
    if p.suffix == ".xml":
        ET.parse(p)
for f in kotlin:
    for kind, name in re.findall(r"(?<!android\.)\bR\.(drawable|raw|mipmap)\.(\w+)", f.read_text()):
        assert name in resources.get(kind, set()), (f, kind, name)
manifest = ET.parse(src / "AndroidManifest.xml")
assert [e.get("{http://schemas.android.com/apk/res/android}name") for e in manifest.findall("uses-permission")] == ["android.permission.INTERNET", "android.permission.POST_NOTIFICATIONS", "android.permission.FOREGROUND_SERVICE", "android.permission.FOREGROUND_SERVICE_DATA_SYNC"]
assert manifest.find("application").get("{http://schemas.android.com/apk/res/android}usesCleartextTraffic") == "false"

raw = src / "res/raw"
assert {p.name for p in raw.iterdir()} == {"authorized_media.json", "catalog_routes.json", "schedule_approved.json"}
assert json.loads((raw / "authorized_media.json").read_text()) == {"authorizedHosts": ["akumast.net"], "useEpisodeApi": True, "endpoint": "", "sources": []}
assert not any(p.name.startswith(("cover_", "banner_", "demo_")) for p in (src / "res").rglob("*"))
assert not any(p.name in {"DemoData.kt", "VideoQuality.kt", "PlayerScreen.kt", "Models.kt"} for p in kotlin)
all_code = "\n".join(f.read_text() for f in kotlin)
assert not any(t in all_code.lower() for t in ["demonstração", "demo_", "testar player", "demo.byid", "android.resource://", "demo.all"])
for k in ["hero", "popular", "releases"]:
    assert f"backup.getString" not in all_code
assert 'home_catalog_v24' in all_code and 'schedule_live_v24' in all_code
assert 'CatalogPlayback.inspect(' in all_code and 'Mídia indisponível' in all_code
assert 'asset?.let { ExoPlayer.Builder' in all_code
assert 'media3-exoplayer-hls:1.3.1' in (base / "app/build.gradle.kts").read_text()
assert "?: 52" in (base / "app/build.gradle.kts").read_text()
print(f"OK: {len(kotlin)} arquivos Kotlin; referências aos recursos, JSON de mídia vazio, ausência de recursos e fluxos de teste, manifesto e versão verificados.")

screens = src / "java/com/betteranime/app/ui/screens"
home = (screens / "HomeScreen.kt").read_text()
player = (screens / "CatalogPlayerScreen.kt").read_text()
assert "catalog.status" not in home and 'Text("Atualizar"' not in home
assert [home.index(f'HomeSectionTitle("{title}")') for title in ("CONTINUE ASSISTINDO", "LANÇAMENTOS", "FAVORITOS", "MAIS POPULARES")] == sorted(home.index(f'HomeSectionTitle("{title}")') for title in ("CONTINUE ASSISTINDO", "LANÇAMENTOS", "FAVORITOS", "MAIS POPULARES"))
assert "MOSTRAR COMENTÁRIOS" in player and "items(episodes" in player
assert "useController = false" in player and "player.duration" in player and "DURATION_MS" not in player
assert "WindowInsetsControllerCompat" in player
print("OK: composição visual e controles conforme referências, sem preenchimento fictício.")


# V27: visibilidade de seções e opções exclusivamente informadas pelo episódio.
assert 'if (continuing.isNotEmpty()) {' in home
assert 'if (AppState.favorites.isNotEmpty()) {' in home
assert home.index('if (continuing.isNotEmpty()) {') < home.index('HomeSectionTitle("CONTINUE ASSISTINDO")')
assert home.index('if (AppState.favorites.isNotEmpty()) {') < home.index('HomeSectionTitle("FAVORITOS")')
assert '!it.hidden && it.positionMs > 0 && it.positionMs < it.durationMs' in home
dialog = (screens / "EpisodeOptionsDialog.kt").read_text()
assert 'confirmed.ifEmpty { languages.filter { it in valid }.distinct() }' in dialog
assert 'requestedLanguage.takeIf { it in offered } ?: offered.firstOrNull().orEmpty()' in dialog
assert 'OptionGroup("Idioma :", offered, language)' in dialog
for screen in ("HomeScreen.kt", "DetailScreen.kt", "CatalogPlayerScreen.kt"):
    assert 'episodeLanguageOptions(' in (screens / screen).read_text()
print("OK: seções vazias condicionais e seleção dinâmica de idiomas.")


# V28: os cards de lançamentos não reutilizam a capa da obra.
art = (src / "java/com/betteranime/app/data/EpisodeArtworkSource.kt").read_text()
assert 'img[appimagefallback="episode"]' in (src / 'java/com/betteranime/app/data/DetailSource.kt').read_text()
assert 'obj.optInt("season") != season' in art and 'item.optInt("number") != episode' in art
assert 'HeroSource.imageAllowed(it)' in art and 'Semaphore(3)' in art
assert 'ReleaseEpisodeArt(rel, ref, modifier, refreshEpoch)' in home
assert 'RemoteArt(rel.imageUrl, rel.title, modifier)' not in home
assert 'EpisodeArtworkSource.load(context.applicationContext, ref, release.season, release.episode, release.episodeId)' in home
print("OK: miniaturas específicas por temporada e episódio, sem trocar a capa da obra.")


# V29: extração de temporadas e isolamento dos episódios.
detail_source = (src / "java/com/betteranime/app/data/DetailSource.kt").read_text()
detail_screen = (screens / "DetailScreen.kt").read_text()
state = (src / "java/com/betteranime/app/data/AppState.kt").read_text()
playback = (src / "java/com/betteranime/app/data/CatalogPlayback.kt").read_text()
assert "aria-controls" in detail_source and "menu?.querySelectorAll('button')" in detail_source
assert 'SeasonSelector(seasons, selectedSeason, onSeason)' in detail_screen
assert 'season != requestedSeason' in detail_source
assert 'item.season == season' in detail_screen and 'episode.season == episode.season' in player
assert 'watchedKey(ref, season)' in state and 'it.episode.season == ep.season' in state
assert 'item.optInt("season", 1) != season' in playback
assert 'appendQueryParameter("season", season.toString())' in playback
print("OK: seletor real de temporadas e isolamento da reprodução e do histórico.")


# V30: skeleton somente enquanto carrega, com dimensões originais.
skeleton = (src / "java/com/betteranime/app/ui/components/ArtworkSkeleton.kt").read_text()
remote = (src / "java/com/betteranime/app/ui/components/RemoteArt.kt").read_text()
assert 'rememberInfiniteTransition' in skeleton and 'RepeatMode.Reverse' in skeleton
assert 'ArtworkSkeleton' in home and 'CircularProgressIndicator' not in home
assert 'else if (loading && skeleton) ArtworkSkeleton' in remote
assert 'finally { catalogLoading = false }' in home
assert 'ArtworkSkeleton(Modifier.width(releaseWidth).aspectRatio(248f / 159f))' in home
assert 'ArtworkSkeleton(Modifier.width(posterWidth).aspectRatio(103f / 160f))' in home
print("OK: carregamento skeleton na Home, preservando as dimensões originais.")


# V31: carregamento mais rápido.
heroSrc = (src / "java/com/betteranime/app/data/HeroSource.kt").read_text()
artCache = (src / "java/com/betteranime/app/data/ArtCache.kt").read_text()
catalog = (src / "java/com/betteranime/app/data/HomeCatalog.kt").read_text()
assert 'delay(150)' in heroSrc and 'woff2?' in heroSrc
assert 'inFlight.putIfAbsent' in artCache and 'fun prefetch(' in artCache and 'Bitmap.CompressFormat' not in artCache
assert 'fun warmUp(' in catalog and 'inFlight' in catalog
assert 'HomeCatalog.warmUp(this)' in (src / "java/com/betteranime/app/MainActivity.kt").read_text()
assert 'ArtCache.prefetch(' in home
print("OK: V31 — pré-carregamento, downloads compartilhados e cache sem recompressão.")


# V32: telas de boas-vindas, login e registro conforme os prints.
login = (screens / "LoginScreen.kt").read_text()
app_ui = (src / "java/com/betteranime/app/ui/App.kt").read_text()
for text in ("Junte-se a nós!", "Bem-vindo", "Registre-se!", "Confirmar Senha", "Esqueci minha senha...", "Registrar", "Iniciar sessão"):
    assert text in login, text
assert "AuthFlow()" in app_ui and "LoginScreen(" not in app_ui
assert "fun register(" in state and "fun signIn(" in state and "Cloud.signIn" in state
assert "GoogleSignIn" not in all_code and "discord.com" not in all_code.lower()
for name in ("ic_auth_user", "ic_auth_lock", "ic_google_g", "ic_discord"):
    assert name in resources.get("drawable", set()), name
print("OK: V32 — boas-vindas, login e registro; conta no Supabase do painel; Google/Discord apenas visuais.")


# V33: seleção de faixas de vídeo reais, não resolução fixa inventada.
assert 'group.isTrackSupported(index)' in player and 'format.height > 0' in player
assert 'onTracksChanged(tracks: Tracks)' in player and 'onVideoSizeChanged(videoSize: VideoSize)' in player
assert 'clearOverridesOfType(C.TRACK_TYPE_VIDEO)' in player and 'TrackSelectionOverride(option.group, listOf(option.index))' in player
assert 'qualities.forEach { height ->' in player and 'enabled = hasMedia && qualities.isNotEmpty()' in player
assert 'qualityMenuOpen' in player and '!qualityMenuOpen' in player
print("OK: V33 — qualidade automática e resoluções reais, com troca de faixa sem recriar o player.")


# V34: API Home real, com normalização, filtros e alternativa pelo DOM.
home_api = (src / "java/com/betteranime/app/data/HomeApiSource.kt").read_text()
assert 'https://api.animefire.one/home?v=3' in home_api
for field in ('"hero"', '"carousels"', '"new-episodes"', '"most-liked"', '"backdrop_src"', 'PosterUrls.preferred(item)', '"episodeId"'):
    assert field in home_api
assert 'HomeCatalog.approvedHeroTitles' in home_api and 'ReleaseSource.allowed' in home_api and 'PopularSource.allowed' in home_api
assert 'HomeApiSource.load(context, approvedRoutes(context))?.let { accept(it) }' in catalog and 'if (updated.size < 3)' in catalog
http = (src / 'java/com/betteranime/app/data/MetadataHttp.kt').read_text()
assert 'status != 200' in http and 'MAX_BYTES' in http
print("OK: V34 — API Home preferencial, dados filtrados e alternativa de metadados.")


# V35: detalhes e miniaturas pela API.
detail_api = (src / "java/com/betteranime/app/data/AnimeDetailApiSource.kt").read_text()
for field in ('"age_rating"', 'PosterUrls.preferred(hero)', '"still_src"', '"seasons"', '"episodes"', '"audio"'):
    assert field in detail_api
assert '"/anime/$id" == ref.path' in detail_api and 'age !in 0..14' in detail_api
assert 'AnimeDetailApiSource.load(hero)' in detail_source
assert 'DetailSource.load(context, ref, season,' in art and 'imageUrl.orEmpty()' in art
assert 'MetadataHttp.get' in home_api and 'MetadataHttp.request' in detail_api
print("OK: V35 — detalhes, episódios, temporadas e miniaturas pelo JSON da obra.")


# V36: mídias dinâmicas, sem URLs de streams gravadas no projeto.
episode_api = (src / "java/com/betteranime/app/data/EpisodeApiSource.kt").read_text()
assert 'https://api.animefire.one/episode/' in episode_api
assert 'stream.optBoolean("is_offline", true)' in episode_api
assert 'item.optString("id") != id' in episode_api and 'item.optInt("season") != season' in episode_api
assert 'it.uri.host?.lowercase() in hosts' in playback
assert 'AuthorizedMedia(it.uri, it.hls, it.language, it.qualities)' in playback
assert 'cfg.optBoolean("useEpisodeApi", false)' in playback
assert 'availabilityKnown = availability.verified' in player
assert 'if (availabilityKnown) confirmed' in dialog
assert 'https://akumast.net/i/' not in all_code
print("OK: V36 — episódio, idiomas de streams online e fontes HLS dinâmicas autorizadas.")


# V37: carregamento, erros e tentativa manual de mídia renovada.
assert 'Player.STATE_BUFFERING' in player and 'exception.errorCodeName' in player
assert 'Tentar novamente' in player and 'forceRefresh = generation > 0' in player
assert 'if (force) cache.remove(key)' in episode_api
assert 'result.first != attempt' in player and 'val player = remember(asset)' in player
schedule_api = (src / "java/com/betteranime/app/data/ScheduleApiSource.kt").read_text()
assert 'optJSONArray("animes")' in schedule_api and 'optJSONObject("next_air")' in schedule_api
assert 'LocalDate.parse(date).dayOfWeek.value % 7' in schedule_api
assert 'approved[title] != path' in schedule_api
assert 'schedule_api_endpoint' in (src / "res/values/catalog_api.xml").read_text()
print("OK: V37 — retry do player, estados de mídia, programação preparada sem endpoint inventado.")


# V38: leitura paginada da pesquisa e busca local instantânea.
search_api = (src / "java/com/betteranime/app/data/SearchApiSource.kt").read_text()
search_screen = (src / "java/com/betteranime/app/ui/screens/SimpleScreens.kt").read_text()
assert 'https://api.animefire.one/animes/pesquisar' in search_api
assert 'optJSONArray("data")' in search_api and 'optInt("last_page"' in search_api
assert 'approved[title] == path' in search_api and 'URLEncoder.encode' in search_api
assert 'search_api_query_parameter' in (src / "res/values/catalog_api.xml").read_text()
assert 'SearchApiSource.approved(context)' in search_screen and 'delay(350)' in search_screen
assert 'hit.audio.ifBlank' in search_screen and 'hit.year.ifBlank' in search_screen
print("OK: V38 — pesquisa local, parser remoto, paginação e metadados reais.")

# V39: miniaturas verificadas, carregamento sem segunda leitura HTML.
assert 'artworkEpisode = episode' in art and 'artworkEpisodeId = episodeId' in art
assert 'hasArtwork(value, artworkEpisode, artworkEpisodeId)' in detail_source
assert 'release.episodeImageUrl.ifBlank' in home
assert 'item.optString("still_src")' in home_api
assert 'it.episodeId == episodeId' in art
print("OK: V39 — still por episódio, HTML explícito e cache sem poster de substituição.")

# V40 — revalidação e diagnóstico de episódios.
assert 'needsRefresh(catalogEpisode)' in playback
assert 'force = forceRefresh' in playback and 'force = true' in playback
assert 'PlaybackIssue.EPISODE_MISMATCH' in playback and 'PlaybackIssue.API_UNAVAILABLE' in playback
assert 'PlaybackIssue.NO_ONLINE_STREAM' in playback and 'PlaybackIssue.SOURCE_NOT_ALLOWED' in playback
assert 'unavailableReason' in player and 'forceRefresh = generation > 0' in player
print("OK: V40 — revalidação de IDs, retry completo e diagnóstico do player.")

# V41 — pesquisa ativada, novos resultados somente após verificação.
assert '>q</string>' in (src / "res/values/catalog_api.xml").read_text()
assert 'AnimeDetailApiSource.rating(ref)' in search_api
assert 'age != null && age in 0..14' in search_api
assert 'listOf("BR", "JP", "US")' in search_api
assert 'Semaphore(4)' in search_api and 'ratings.put' in search_api
assert 'page.incomplete' in search_screen
print("OK: V41 — pesquisa remota habilitada, filtros e avisos de verificação.")

# V42 — integrações revisadas, agenda com validação e contagem real.
assert 'https://api.animefire.one/animes/lancamentos?v=3' in (src / "res/values/catalog_api.xml").read_text()
assert 'validEndpoint(endpoint)' in schedule_api
assert 'uri.path == "/animes/lancamentos" && uri.rawQuery == "v=3"' in schedule_api
schedule = (src / "java/com/betteranime/app/data/ScheduleSource.kt").read_text()
assert 'ScheduleApiSource.load(endpoint, approvedPaths)' in schedule
comment = (src / "java/com/betteranime/app/data/CommentCountApiSource.kt").read_text()
assert 'https://api.animefire.one/comments/episode/' in comment and '/count?v=3' in comment
assert 'CommentCountApiSource.load(current.episodeId)' in player
assert 'useEpisodeApi' in (src / "res/raw/authorized_media.json").read_text()
print("OK: V42 — calendário ativado com validação, contagem de comentários e integrações revisadas.")

assert 'val endpoint = context.getString(R.string.schedule_api_endpoint)' in schedule
assert 'HeroSource.readMetadata(context, PAGE, script)' in schedule
print("OK: V43 — rota de calendário confirmada e alternativa preservada.")

assert 'MetadataHttp.request(requestUrl(query, page))' in search_api
assert 'failureMessage' in search_screen
assert 'if (page == 1) "" else "&page=$page"' in search_api
assert 'name !in approvedPaths' in home_api
assert 'delay(120_000)' in home
assert '2 * 60 * 1000L' in catalog
print("OK: V44 — atualização da Home, descoberta de erros e compatibilidade de pesquisa.")

assert 'missingRoutes(raw, approvedPaths)' in home_api
assert 'age != null && age in 0..14' in home_api
assert 'rememberVerifiedRoutes' in catalog
assert 'next.optString("still_src")' in art

app_source = (src / "java/com/betteranime/app/ui/App.kt").read_text()
assert app_source.index('if (route is Route.CatalogPlayer)') < app_source.index('ModalNavigationDrawer(')
assert 'R.layout.ba_player_view' in player and 'Modifier.matchParentSize().graphicsLayer' in player
assert 'app:surface_type="texture_view"' in (src / "res/layout/ba_player_view.xml").read_text()
assert 'activity?.requestedOrientation = previousOrientation' in player
print("OK: V45 — player isolado e superfície de vídeo ajustada à tela.")

assert 'HTTP $it' in player and 'InvalidResponseCodeException' in player
assert 'MetadataHttp.request(BASE + id + "?v=3")' in episode_api
assert 'cacheInfo' in playback and 'ageSeconds' in http
assert 'stream.optString("mime_type")' in episode_api
print("OK: V46 — diagnóstico separado de metadados e mídia, formato explícito e tela cheia.")

# V47 — detalhes válidos sem episódios, diagnóstico e limite de requisições.
assert 'if (items.isEmpty()) return@mapNotNull null' not in detail_api
assert 'if (result.restricted)' in detail_source
assert 'DetailSource.failure(hero, season)' in detail_screen
assert 'LaunchedEffect(key, season, retry)' in detail_screen
assert 'Semaphore(4)' in http and 'Retry-After' in http
assert 'releaseFeedEmpty' in catalog and 'releaseFeedEmpty' in home_api
assert 'approvedPaths[title] != path' in schedule
print("OK: V47 — detalhes, falhas HTTP, atualização e validação de cache.")

assert 'PosterUrls.preferred(anime)' in schedule_api
assert 'item.optString("poster")' in schedule
assert '.groupBy { it.path }' in catalog
cover_source = (src / "java/com/betteranime/app/data/CatalogPosterSource.kt").read_text()
assert 'AnimeDetailApiSource.poster(ref)' in cover_source
assert 'CatalogCover(ref' in (src / "java/com/betteranime/app/ui/components/Common.kt").read_text()
assert 'CatalogCover(a.copy' in search_screen
print("OK: V48 — capas do catálogo, calendário e resolução por obra.")

poster_urls = (src / "java/com/betteranime/app/data/PosterUrls.kt").read_text()
assert 'poster_srcset' in poster_urls and 'poster_src' in poster_urls
assert 'file(it) == name' in poster_urls
assert 'PosterUrls.preferred(item)' in search_api and 'PosterUrls.preferred(item)' in home_api
assert 'PosterUrls.preferred(hero)' in detail_api
assert 'PosterUrls.candidates(url)' in cover_source and 'attempted.add(candidate)' in cover_source
assert 'age != null && age in 0..14' in search_api
print("OK: V49 — variantes de poster da mesma obra, recuperação e compatibilidade de pesquisa.")

list_api = (src / "java/com/betteranime/app/data/CatalogListApiSource.kt").read_text()
list_screen = (src / "java/com/betteranime/app/ui/screens/AnimeListScreen.kt").read_text()
assert 'https://api.animefire.one/animes/filmes' in list_api
assert 'MetadataHttp.request("$endpoint?page=$page")' in list_api
assert 'SearchApiSource.verify(context, result)' in list_api
assert 'meta.optString("path") != expectedPath' in search_api
assert 'listOf("BR", "US", "JP")' in search_api
assert 'CatalogListApiSource.load' in list_screen and 'Carregar mais' in list_screen
assert 'Route.Films -> AnimeListScreen' in app_source
print("OK: V50 — catálogo paginado, filmes, títulos alternativos e validação preservada.")

assert 'return "$ENDPOINT?q=$term&v=3$suffix"' in search_api
assert 'normalize(it, query, page, ENDPOINT)' in search_api
assert 'receivedCount = data.length()' in search_api and 'restrictedCount = decisions.count' in search_api
assert 'remotePages = remotePages + (requestedPage to page.items)' in search_screen
assert 'resultNotice' in search_screen
print("OK: V51 — GET de pesquisa confirmado, paginação, diagnósticos separados e validação preservada.")


# V52: Supabase do painel — login, VIP, notificações, Unity Ads e atualização obrigatória.
cloud = (src / "java/com/betteranime/app/data/Cloud.kt").read_text()
gate = (screens / "CloudOverlay.kt").read_text()
assert "/auth/v1/token?grant_type=password" in cloud and "/rest/v1/notifications" in cloud and "/rest/v1/app_config" in cloud
assert "BuildConfig.VERSION_CODE" in gate and "updateRequired" in gate and "UpdateScreen" in gate
assert "AppState.isVip" in (src / "java/com/betteranime/app/data/Ads.kt").read_text()
assert "buildConfig = true" in (base / "app/build.gradle.kts").read_text() and "unity-ads" in (base / "app/build.gradle.kts").read_text()
print("OK: V52 — painel Supabase: login, VIP, notificações, Unity Ads e atualização obrigatória.")

# V53: navegação protegida, cache de rede e monitoramento de anúncios.
nav_src = (src / "java/com/betteranime/app/ui/Navigation.kt").read_text()
assert "fun back(from: Route? = null)" in nav_src and "GUARD_MS" in nav_src
assert "inflight" in (src / "java/com/betteranime/app/data/MetadataHttp.kt").read_text()
ads_src = (src / "java/com/betteranime/app/data/Ads.kt").read_text()
assert '"abandoned"' in ads_src and "NET_CAPABILITY_VALIDATED" in ads_src
print("OK: V53 — navegação protegida, cache de rede e monitoramento de anúncios.")
