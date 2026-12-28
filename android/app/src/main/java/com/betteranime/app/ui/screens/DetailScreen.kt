package com.betteranime.app.ui.screens

import androidx.compose.material.icons.filled.Share
import com.betteranime.app.ui.components.focusRing
import com.betteranime.app.ui.components.tvFieldEscape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.R
import com.betteranime.app.data.AppState
import com.betteranime.app.data.CatalogEpisode
import com.betteranime.app.data.DetailSource
import com.betteranime.app.data.CatalogRef
import com.betteranime.app.data.CatalogPlayback
import android.graphics.Bitmap
import com.betteranime.app.ui.theme.BAColors

@Composable
fun OnlineDetailScreen(hero: CatalogRef, onPlayer: (CatalogEpisode, String) -> Unit) {
    val context = LocalContext.current
    val key = hero.path
    var season by androidx.compose.runtime.saveable.rememberSaveable(key) { mutableStateOf(1) }
    var detail by remember(key) { mutableStateOf(DetailSource.snapshot(context, hero, season)) }
    // Episódios que saíram há pouco (Lançamentos da tela inicial) para o selo NOVO.
    val recentReleases = remember(key) {
        runCatching { com.betteranime.app.data.HomeCatalog.initial(context).releases.filter { it.detailPath == hero.path }.map { it.season to it.episode }.toSet() }
            .getOrDefault(emptySet())
    }
    var availableSeasons by remember(key) { mutableStateOf(detail?.seasons.orEmpty()) }
    var coverBitmap by remember(key) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(key) { mutableStateOf(true) }
    var retry by remember(key) { mutableStateOf(0) }
    var failure by remember(key) { mutableStateOf<String?>(null) }
    var selected by remember(key) { mutableStateOf<CatalogEpisode?>(null) }
    LaunchedEffect(key, season, retry) {
        loading = true
        failure = null
        val cached = DetailSource.snapshot(context, hero, season)
        if (cached != null) detail = cached
        try {
            val result = DetailSource.load(context.applicationContext, hero, season, force = retry > 0)
            failure = DetailSource.failure(hero, season)
            if (result != null) {
                detail = result
                availableSeasons = result.seasons
            } else if (failure == "Obra fora da classificação permitida" || failure == "Identificação da obra divergente") {
                detail = null
                availableSeasons = emptyList()
            } else if (detail == null && failure == "Temporada não encontrada") {
                DetailSource.firstAvailable(context, hero)?.let {
                    detail = it
                    availableSeasons = it.seasons
                    season = it.season
                }
            }
        } finally { loading = false }
    }
    LaunchedEffect(detail?.imageUrl) {
        coverBitmap = detail?.let { DetailSource.cover(context.applicationContext, it) }
    }
    val item = detail
    // Internet voltou com a obra sem carregar: tenta de novo sozinho.
    LaunchedEffect(com.betteranime.app.data.Net.online) {
        if (com.betteranime.app.data.Net.online && detail == null && !loading && failure != null) retry++
    }
    if (item == null) {
        Box(Modifier.fillMaxSize().background(BAColors.SurfaceDark), contentAlignment = Alignment.Center) {
            if (loading) Column(Modifier.fillMaxSize()) {
                // Esqueleto no formato da tela (capa, título, sinopse e episódios) em vez de só uma rodinha.
                com.betteranime.app.ui.components.ArtworkSkeleton(Modifier.fillMaxWidth().height(240.dp))
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    com.betteranime.app.ui.components.ArtworkSkeleton(Modifier.fillMaxWidth(0.7f).height(24.dp))
                    com.betteranime.app.ui.components.ArtworkSkeleton(Modifier.fillMaxWidth(0.4f).height(14.dp))
                    Spacer(Modifier.height(6.dp))
                    repeat(3) { com.betteranime.app.ui.components.ArtworkSkeleton(Modifier.fillMaxWidth().height(12.dp)) }
                    Spacer(Modifier.height(10.dp))
                    repeat(5) { com.betteranime.app.ui.components.ArtworkSkeleton(Modifier.fillMaxWidth().height(50.dp)) }
                }
            }
            else Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Detalhes indisponíveis", color = BAColors.TextDim, fontSize = 16.sp)
                Text(failure ?: "Não foi possível carregar a obra.", color = BAColors.TextDim, fontSize = 13.sp)
                TextButton(onClick = { retry++ }) { Text("Tentar novamente", color = Color(0xFF9AAAF0)) }
            }
        }
        return
    }
    DetailContent(
        title = item.title, year = item.year.ifBlank { "—" }, quality = "—",
        // Filme: mostra "Filme • 49min" no lugar do dia de lançamento.
        releaseDay = if (item.isMovie) listOf("Filme", item.runtime).filter { it.isNotBlank() }.joinToString(" • ")
                     else item.day.ifBlank { "—" }, genre = item.genres.joinToString(" • ").ifBlank { "—" },
        views = "—", description = item.description,
        episodeList = if (item.season == season) item.episodes else emptyList(),
        seasons = availableSeasons.ifEmpty { item.seasons }, selectedSeason = season,
        onSeason = { chosen -> if (chosen != season) { selected = null; season = chosen; loading = true } },
        loadingEpisodes = loading && (item.season != season || item.episodes.isEmpty()),
        episodeFailure = failure, onRetryEpisodes = { retry++ },
        favorite = AppState.isFavorite(hero), completed = AppState.isCompleted(hero),
        onFavorite = { AppState.toggleFavorite(hero) },
        onCompleted = { AppState.toggleCompleted(hero) },
        onShare = {
            // Link do anime no site (quem tem o app abre no app; quem não tem, no site).
            val url = "https://betteranime.org" + hero.path
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                .putExtra(android.content.Intent.EXTRA_TEXT, "Assiste ${hero.title} comigo no Better Anime: $url")
            runCatching { context.startActivity(android.content.Intent.createChooser(send, "Compartilhar anime")) }
        },
        isWatched = { AppState.isWatched(hero, it, season) },
        isNew = { n -> recentReleases.contains(season to n) },
        toggleWatched = { AppState.toggleWatched(hero, it, season) },
        onEpisode = { selected = it },
        cover = { modifier ->
            val bitmap = coverBitmap ?: hero.preview
            if (bitmap != null) Image(remember(bitmap) { bitmap.asImageBitmap() }, item.title, modifier, contentScale = ContentScale.Crop)
            else com.betteranime.app.ui.components.CatalogCover(hero.copy(imageUrl = item.imageUrl.ifBlank { hero.imageUrl }), modifier)
        }
    )
    selected?.let { episode ->
        val availability by androidx.compose.runtime.produceState(com.betteranime.app.data.PlaybackAvailability(emptyList()), hero.path, episode.number, episode.season, episode.episodeId) {
            value = CatalogPlayback.inspect(context, hero, episode.number, episode.season, episode.episodeId)
        }
        val authorized = availability.sources.map { it.language }.distinct()
        val choices = episodeLanguageOptions(episode.language)
        EpisodeOptionsDialog(
            onDismiss = { selected = null },
            onConfirm = { language, _, _ -> selected = null; onPlayer(episode, language) },
            languages = choices,
            authorizedLanguages = authorized,
            availabilityKnown = availability.verified,
            ref = hero, episode = episode
        )
    }
}

@Composable
private fun DetailContent(
    title: String, year: String, quality: String, releaseDay: String, genre: String,
    views: String, description: String, episodeList: List<CatalogEpisode>,
    seasons: List<Int>, selectedSeason: Int, onSeason: (Int) -> Unit, loadingEpisodes: Boolean,
    episodeFailure: String?, onRetryEpisodes: () -> Unit,
    favorite: Boolean, completed: Boolean, onFavorite: () -> Unit, onCompleted: () -> Unit,
    onShare: () -> Unit = {},
    isWatched: (Int) -> Boolean, toggleWatched: (Int) -> Unit, onEpisode: (CatalogEpisode) -> Unit,
    isNew: (Int) -> Boolean = { false },
    cover: @Composable (Modifier) -> Unit
) {
    val context = LocalContext.current
    // TV: capa menor, porque a coluna de informações ocupa só 42% da tela.
    val tvLayout = remember { com.betteranime.app.ui.components.Tv.isTv(context) }
    val coverWidth = if (tvLayout) 132.dp else (LocalConfiguration.current.screenWidthDp.dp * 0.36f).coerceIn(102.dp, 180.dp)
    // Filme não tem temporada: some o seletor de temporada, a ordenação e a pesquisa; a linha vira "Assistir filme".
    val movie = releaseDay.startsWith("Filme")

    var numberAsc by remember { mutableStateOf(true) }
    var statusAsc by remember { mutableStateOf(true) }
    // TV: ao abrir a obra, o controle já fica no primeiro episódio (antes precisava apertar uma seta primeiro).
    val tv = remember { com.betteranime.app.ui.components.Tv.isTv(context) }
    val firstEpisodeFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var tvFocused by remember { mutableStateOf(false) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    LaunchedEffect(tv, episodeList.isNotEmpty()) {
        if (!tv || episodeList.isEmpty() || tvFocused) return@LaunchedEffect
        kotlinx.coroutines.delay(150)
        // Na TV o cabeçalho ocupa a tela inteira e o 1º episódio ainda nem existe na lista (antes o foco
        // falhava e ia parar no menu da esquerda). Rola até os episódios, deixando a temporada e a pesquisa
        // à vista, e só então põe o controle no 1º episódio. Tenta de novo enquanto a lista monta.
        // Celular: cabeçalho(0) e pesquisa(1). TV: temporada(0) e pesquisa(1) na coluna da direita; filme sem eles.
        val firstIndex = if (movie) (if (tv) 0 else 1) else 2
        if (listState.layoutInfo.visibleItemsInfo.none { it.index == firstIndex }) {
            runCatching {
                listState.scrollToItem(firstIndex)
                listState.scrollBy(-with(density) { 140.dp.toPx() })
            }
        }
        repeat(10) {
            androidx.compose.runtime.withFrameNanos { }
            val r = runCatching { firstEpisodeFocus.requestFocus() }
            if (r.isSuccess && (r.getOrNull() as? Boolean) != false) { tvFocused = true; return@LaunchedEffect }
            kotlinx.coroutines.delay(80)
        }
    }
    var query by remember(selectedSeason) { mutableStateOf("") }

    val episodes = episodeList
        .filter { query.isBlank() || "episódio %02d".format(it.number).contains(query.trim(), ignoreCase = true) || it.title.contains(query.trim(), ignoreCase = true) }
        .let { list ->
            val sorted = if (numberAsc) list.sortedBy { it.number } else list.sortedByDescending { it.number }
            // "ASC" = ordem natural; "DESC" = não assistidos primeiro
            if (statusAsc) sorted else sorted.sortedBy { isWatched(it.number) }
        }

    // Cabeçalho (título, botões, capa e sinopse), linha de temporada/ordem e lista de episódios:
    // no celular ficam um embaixo do outro; na TV ficam lado a lado (informações à esquerda, episódios à direita),
    // como nos apps de TV, sem precisar rolar a tela inteira para chegar aos episódios.
    val headerInfo: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    title, color = Color(0xFFD5DDEA), fontSize = 17.sp, lineHeight = 21.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Ano - $year    Qualidade - $quality",
                    color = Color(0xFFC8CDD8), fontSize = 11.sp, lineHeight = 15.sp
                )
                Text(
                    if (releaseDay.startsWith("Filme")) "Tipo - $releaseDay" else "Dia de Lançamento- $releaseDay",
                    color = Color(0xFFE2E6EE), fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(18.dp))
                Box(
                    Modifier
                        .border(BorderStroke(1.dp, Color(0xFF8E96A8)), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(genre, color = Color.White, fontSize = 14.sp)
                }
                Spacer(Modifier.height(24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    val fav = favorite
                    CircleButton(
                        bg = if (fav) Color(0xFFA8262E) else Color(0x663F4468),
                        ring = if (fav) Color(0xFFC95057) else Color.Transparent,
                        onClick = onFavorite
                    ) {
                        Icon(Icons.Filled.Favorite, "Favorito", tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                    val done = completed
                    CircleButton(
                        bg = if (done) Color(0xFF2E7D32) else Color(0x663F4468),
                        ring = if (done) Color(0xFF66BB6A) else Color.Transparent,
                        onClick = onCompleted
                    ) {
                        Icon(Icons.Filled.VisibilityOff, "Completo", tint = Color(0xFFDDE2EE), modifier = Modifier.size(26.dp))
                    }
                    CircleButton(bg = Color(0x663F4468), ring = Color.Transparent, onClick = onShare) {
                        Icon(Icons.Filled.Share, "Compartilhar", tint = Color(0xFFDDE2EE), modifier = Modifier.size(24.dp))
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                cover(Modifier.width(coverWidth).aspectRatio(263f / 368f))
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier
                        .border(BorderStroke(1.dp, Color(0xFF8E96A8)), RoundedCornerShape(14.dp))
                        .padding(horizontal = 9.dp, vertical = 8.dp)
                ) {
                    Text("Número Views: $views", color = Color.White, fontSize = 11.sp)
                }
            }
        }

        Spacer(Modifier.height(34.dp))
        Text(
            description, color = Color(0xFF9DA4B4), fontSize = 12.sp,
            lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 5.dp)
        )
    }
    val seasonRow: @Composable () -> Unit = {
        if (!movie) Row(
            Modifier.fillMaxWidth().padding(end = 4.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (seasons.isNotEmpty()) SeasonSelector(seasons, selectedSeason, onSeason)
            Spacer(Modifier.weight(1f))
            SortButton(Icons.Filled.FormatListNumbered, "Ordem dos episódios", if (numberAsc) "ASC" else "DESC") { numberAsc = !numberAsc }
            Spacer(Modifier.width(10.dp))
            SortButton(Icons.Filled.Sort, "Ordenar por status de visualização", if (statusAsc) "ASC" else "DESC") { statusAsc = !statusAsc }
        }
    }
    val episodeItems: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
        // ---------------- Pesquisa ----------------
        if (!movie) item {
            if (tv) {
                // TV: a pesquisa é só um botão. Descer passa direto para os episódios; a janela de pesquisa
                // (com o teclado) só abre se a pessoa apertar OK nele. Voltar fecha e aplica o que foi digitado.
                var searching by remember { mutableStateOf(false) }
                val buttonFocus = remember { androidx.compose.ui.focus.FocusRequester() }
                var refocus by remember { androidx.compose.runtime.mutableIntStateOf(0) }
                LaunchedEffect(refocus) { if (refocus > 0) { kotlinx.coroutines.delay(120); runCatching { buttonFocus.requestFocus() } } }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .focusRequester(buttonFocus)
                        .focusRing(RoundedCornerShape(8.dp), grow = 1.01f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { searching = true }
                        .background(BAColors.SearchField, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp)
                        .height(47.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Search, null, tint = Color(0xFF9A9AA0), modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(14.dp))
                    Text(if (query.isBlank()) "Pesquisar episódio (aperte OK)" else "Pesquisa: $query",
                        color = if (query.isBlank()) Color(0xFF8E8E94) else Color.White, fontSize = 16.sp, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (query.isNotBlank()) Text("OK para mudar", color = Color(0xFF8E8E94), fontSize = 13.sp)
                }
                if (searching) TvEpisodeSearchDialog(query) { result -> query = result; searching = false; refocus++ }
            } else Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .background(BAColors.SearchField, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp)
                    .height(47.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Search, null, tint = Color(0xFF9A9AA0), modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(14.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Pesquisa", color = Color(0xFF8E8E94), fontSize = 16.sp)
                    BasicTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // ---------------- Episódios ----------------
        if (episodeList.isEmpty() && loadingEpisodes) items(6, key = { "esqueleto$it" }) {
            com.betteranime.app.ui.components.ArtworkSkeleton(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).height(50.dp))
        }
        if (episodeList.isEmpty() && !loadingEpisodes) item {
            Box(Modifier.fillMaxWidth().height(72.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(episodeFailure ?: if (movie) "Filme indisponível no momento" else "Nenhum episódio disponível nesta temporada", color = BAColors.TextDim, fontSize = 13.sp)
                    TextButton(onClick = onRetryEpisodes) { Text("Tentar novamente", color = Color(0xFF9AAAF0)) }
                }
            }
        }
        items(episodes, key = { "${it.season}:${it.number}" }) { ep ->
            Column(Modifier.background(BAColors.Surface)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .then(if (ep === episodes.firstOrNull()) Modifier.focusRequester(firstEpisodeFocus) else Modifier)
                        .focusRing(RoundedCornerShape(4.dp), grow = 1.02f)
                        .clickable { onEpisode(ep) }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (!movie) "Episódio %02d".format(ep.number) else if (episodes.size > 1) "Parte ${ep.number}" else "Assistir filme",
                        color = Color(0xFFD3D3D8),
                        fontSize = 17.sp, modifier = Modifier.weight(1f, fill = false)
                    )
                    // Episódio que está nos Lançamentos da tela inicial: selo NOVO.
                    if (!movie && isNew(ep.number)) {
                        Spacer(Modifier.width(8.dp))
                        Text("NOVO", color = Color.White, fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFFE5484D)).padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    val seen = isWatched(ep.number)
                    Icon(
                        Icons.Filled.Check, "Assistido",
                        tint = if (seen) BAColors.Green else BAColors.CheckGrey,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable { toggleWatched(ep.number) }
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.5.dp).background(BAColors.Divider))
            }
        }
        item { Spacer(Modifier.navigationBarsPadding().height(8.dp)) }
    }

    Box(Modifier.fillMaxSize().background(BAColors.SurfaceDark)) {
        if (tv) Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(0.42f).fillMaxHeight()) {
                com.betteranime.app.ui.components.AppBackground(Modifier.matchParentSize())
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0x22090D17), Color(0xBB0B0E1B)))))
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(androidx.compose.foundation.rememberScrollState())
                        .padding(start = 18.dp, end = 14.dp, top = 22.dp, bottom = 20.dp)
                ) { headerInfo() }
            }
            LazyColumn(
                Modifier.weight(0.58f).fillMaxHeight(), state = listState,
                contentPadding = PaddingValues(top = 14.dp, end = 10.dp)
            ) {
                if (!movie) item { Box(Modifier.padding(start = 8.dp, end = 6.dp, bottom = 4.dp)) { seasonRow() } }
                episodeItems()
            }
        } else LazyColumn(Modifier.fillMaxSize(), state = listState) {

            // ---------------- Cabeçalho ----------------
            item {
                Box(Modifier.fillMaxWidth()) {
                    com.betteranime.app.ui.components.AppBackground(Modifier.matchParentSize())
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0x22090D17), Color(0xBB0B0E1B)))))
                    Column(
                        Modifier
                            .statusBarsPadding()
                            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 20.dp)
                    ) {
                        headerInfo()
                        Spacer(Modifier.height(24.dp))
                        seasonRow()
                    }
                }
            }
            episodeItems()
        }
    }

}

/** TV: janela de pesquisa de episódio (abre só com OK no botão). Voltar ou "Pesquisar" aplicam; "Limpar" tira o filtro. */
@Composable
private fun TvEpisodeSearchDialog(initial: String, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val field = remember { androidx.compose.ui.focus.FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(80); runCatching { field.requestFocus() }; keyboard?.show() }
    AlertDialog(
        onDismissRequest = { onDone(text.trim()) },
        containerColor = Color(0xFF16171F),
        title = { Text("Pesquisar episódio", color = Color.White) },
        text = {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(BAColors.SearchField).padding(horizontal = 12.dp, vertical = 14.dp)) {
                if (text.isEmpty()) Text("Número ou nome do episódio", color = Color(0xFF8E8E94), fontSize = 16.sp)
                BasicTextField(
                    value = text, onValueChange = { text = it.take(60) }, singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 17.sp),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { keyboard?.hide(); onDone(text.trim()) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(field).tvFieldEscape()
                )
            }
        },
        confirmButton = { TextButton(onClick = { onDone(text.trim()) }) { Text("Pesquisar", color = Color.White) } },
        dismissButton = { TextButton(onClick = { onDone("") }) { Text("Limpar", color = Color(0xFFFF6B7A)) } },
    )
}

@Composable
private fun SeasonSelector(seasons: List<Int>, selected: Int, onSelected: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    // Controle remoto: ao abrir, o foco já fica na temporada atual; ao escolher ou fechar, volta para este botão
    // (antes caía na pesquisa e o teclado abria sozinho).
    val selectorFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var refocus by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(refocus) { if (refocus > 0) { kotlinx.coroutines.delay(120); runCatching { selectorFocus.requestFocus() } } }
    Box {
        Row(
            Modifier.focusRequester(selectorFocus).clip(RoundedCornerShape(6.dp))
                .background(BAColors.SearchField)
                .clickable { expanded = true }
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Temporada $selected", color = Color(0xFFD5DDEA), fontSize = 14.sp)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Filled.KeyboardArrowDown, "Selecionar temporada", tint = Color(0xFFD5DDEA), modifier = Modifier.size(20.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false; refocus++ }) {
            val itemFocus = remember { androidx.compose.ui.focus.FocusRequester() }
            LaunchedEffect(Unit) { kotlinx.coroutines.delay(60); runCatching { itemFocus.requestFocus() } }
            seasons.forEach { season ->
                DropdownMenuItem(
                    text = { Text("Temporada $season") },
                    trailingIcon = { if (season == selected) Icon(Icons.Filled.Check, "Selecionada", tint = BAColors.Green) },
                    modifier = if (season == selected || (seasons.none { it == selected } && season == seasons.first()))
                        Modifier.focusRequester(itemFocus) else Modifier,
                    onClick = { expanded = false; refocus++; onSelected(season) }
                )
            }
        }
    }
}

@Composable
private fun CircleButton(bg: Color, ring: Color, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(43.dp)
            .clip(CircleShape)
            .background(bg)
            .border(3.dp, ring, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun SortButton(icon: ImageVector, description: String, label: String, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, "$description: $label", tint = Color(0xFF8E94A4), modifier = Modifier.size(26.dp))
        Text(label, color = Color(0xFF8E94A4), fontSize = 16.sp)
    }
}
