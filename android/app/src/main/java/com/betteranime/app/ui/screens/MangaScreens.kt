package com.betteranime.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.ui.focus.focusProperties
import com.betteranime.app.ui.components.focusRing
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.AppState
import com.betteranime.app.data.Cloud
import com.betteranime.app.data.MangaImages
import com.betteranime.app.ui.components.ArtworkSkeleton
import com.betteranime.app.ui.components.BATopBar
import com.betteranime.app.ui.components.PageTitle
import com.betteranime.app.ui.components.StripedScreen
import com.betteranime.app.ui.components.tvFieldEscape
import com.betteranime.app.ui.theme.BAColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Azul dos mangás (o laranja dos prints virou o azul do Better Anime). */
val MangaAccent = Color(0xFF3D7BFF)

/**
 * Formatos que o site usa (mesma lista do painel). Hentai fica fora do app por causa da Play Store;
 * o servidor também já não manda obras +18 para o app.
 */
val MangaKinds: List<Pair<String, String>> = listOf(
    "Manga" to "Mangá", "Manhwa" to "Manhwa", "Manhua" to "Manhua", "Webtoon" to "Webtoon", "Comic" to "Comic",
    "HQ" to "HQ", "Shoujo" to "Shoujo", "Yaoi" to "Yaoi", "Yuri" to "Yuri", "One-shot" to "One-shot",
    "Doujinshi" to "Doujinshi", "Novel" to "Novel", "English" to "Em inglês"
)

/** Formatos para os filtros: os que têm obras primeiro (ordem do site), depois o resto da lista fixa. */
fun mangaKindFilters(home: Cloud.MangaHome?): List<Pair<String, String>> {
    val have = home?.kinds.orEmpty().filter { it.first != "Hentai" }
    return (have + MangaKinds.filter { k -> have.none { it.first == k.first } })
}

/** Etiqueta do formato na capa (modelo enviado): fundo preto, letras brancas em maiúsculas. */
@Composable
fun KindBadge(label: String, modifier: Modifier = Modifier) {
    Text(label.uppercase(java.util.Locale("pt", "BR")), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp,
        maxLines = 1, modifier = modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xE6000000)).padding(horizontal = 7.dp, vertical = 3.dp))
}

/** Dados dos mangás guardados enquanto o app está aberto (a Home e as telas mostram na hora). */
object MangaRepo {
    var home by mutableStateOf<Cloud.MangaHome?>(null); private set
    var library by mutableStateOf<Cloud.MangaLibrary?>(null); private set
    private var homeAt = 0L
    private var libraryOwner: String? = null
    /** Última versão de cada obra vista (cabeçalho da tela da obra aparece na hora). */
    val cards = mutableMapOf<String, Cloud.MangaCard>()
    /** Para gravar o progresso mesmo depois de sair do leitor. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun remember(list: List<Cloud.MangaCard>) = list.forEach { cards[it.slug] = it }

    suspend fun loadHome(force: Boolean = false): Cloud.MangaHome? {
        if (!force && home != null && System.currentTimeMillis() - homeAt < 5 * 60_000) return home
        runCatching { Cloud.mangaHome() }.onSuccess { h ->
            home = h; homeAt = System.currentTimeMillis(); remember(h.latest); remember(h.popular); remember(h.news)
        }
        return home
    }

    suspend fun loadLibrary(): Cloud.MangaLibrary? {
        val owner = AppState.profileId ?: Cloud.userId
        if (owner != libraryOwner) library = null
        runCatching { Cloud.mangaLibrary(AppState.profileId) }.onSuccess { l ->
            library = l; libraryOwner = owner; remember(l.saved); remember(l.reading)
        }
        return library
    }

    fun setSaved(card: Cloud.MangaCard, on: Boolean) {
        val l = library ?: return
        library = l.copy(saved = if (on) listOf(card) + l.saved.filterNot { it.slug == card.slug } else l.saved.filterNot { it.slug == card.slug })
    }

    /** Salvar / tirar dos salvos (aparece em Favoritos). Volta atrás se a internet falhar. */
    fun toggleSave(card: Cloud.MangaCard, on: Boolean) {
        val l = library ?: Cloud.MangaLibrary(emptyList(), emptyList())
        library = l
        setSaved(card, on)
        val profile = AppState.profileId
        scope.launch { runCatching { Cloud.mangaSave(profile, card.slug, on) }.onFailure { setSaved(card, !on) } }
    }

    fun isSaved(slug: String) = library?.saved?.any { it.slug == slug } == true

    fun forget(slug: String) {
        val l = library ?: return
        library = l.copy(reading = l.reading.filterNot { it.slug == slug })
        val profile = AppState.profileId
        scope.launch { runCatching { Cloud.mangaForget(profile, slug) } }
    }

    /** Leu um capítulo: sobe para o começo do "Continuar lendo" na hora. */
    fun markReading(card: Cloud.MangaCard, n: String, page: Int) {
        val l = library ?: Cloud.MangaLibrary(emptyList(), emptyList())
        library = l.copy(reading = listOf(card.copy(readN = n, readPage = page)) + l.reading.filterNot { it.slug == card.slug })
    }
}

/** Capa de mangá (do CDN da obra). */
@Composable
fun MangaArt(url: String, modifier: Modifier = Modifier, width: Int = 360, contentScale: ContentScale = ContentScale.Crop) {
    val context = LocalContext.current
    var bitmap by remember(url, width) { mutableStateOf(MangaImages.peekCover(url, width)) }
    var failed by remember(url, width) { mutableStateOf(url.isBlank()) }
    LaunchedEffect(url, width) {
        if (bitmap == null && url.isNotBlank()) {
            bitmap = MangaImages.cover(context.applicationContext, url, width)
            failed = bitmap == null
        }
    }
    Box(modifier.background(BAColors.Surface), contentAlignment = Alignment.Center) {
        val b = bitmap
        if (b != null) Image(remember(b) { b.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = contentScale)
        else if (!failed) ArtworkSkeleton(Modifier.fillMaxSize())
        else Icon(Icons.AutoMirrored.Outlined.MenuBook, null, tint = BAColors.TextDim, modifier = Modifier.size(28.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MangaCoverCard(card: Cloud.MangaCard, onClick: () -> Unit, modifier: Modifier = Modifier, subtitle: String? = null,
                   onLongClick: (() -> Unit)? = null) {
    Column(modifier.clip(RoundedCornerShape(6.dp)).combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp))) {
            MangaArt(card.cover, Modifier.fillMaxSize())
            if (card.kindLabel.isNotBlank()) KindBadge(card.kindLabel, Modifier.padding(5.dp))
        }
        Spacer(Modifier.height(5.dp))
        Text(card.title, color = Color.White, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp))
        val sub = subtitle ?: card.lastN?.let { "Cap. $it" }
        if (sub != null) Text(sub, color = BAColors.TextDim, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp))
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun MangaChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(if (selected) MangaAccent else BAColors.Surface)
        .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp)) {
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

/**
 * Capa de mangá no mesmo modelo das capas de anime (CatalogPoster): capa 2:3, etiqueta do formato,
 * título, linha de baixo com o capítulo e o menu ⋮. [progress] desenha a barrinha do "Continuar lendo".
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MangaPoster(card: Cloud.MangaCard, onClick: () -> Unit, modifier: Modifier = Modifier, cardWidth: androidx.compose.ui.unit.Dp = 103.dp,
                expand: Boolean = false, subtitle: String? = null, progress: Float? = null,
                extraActions: List<Pair<String, () -> Unit>> = emptyList(), onDetails: (() -> Unit)? = null) {
    var menu by remember { mutableStateOf(false) }
    val tv = com.betteranime.app.data.Perf.tv
    Column(modifier.then(if (expand) Modifier.fillMaxWidth() else Modifier.width(cardWidth))) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).focusRing(RoundedCornerShape(4.dp)).clip(RoundedCornerShape(4.dp))
            .then(if (tv) Modifier.combinedClickable(onClick = onClick, onLongClick = { menu = true }) else Modifier.clickable(onClick = onClick))) {
            MangaArt(card.cover, Modifier.matchParentSize())
            if (card.kindLabel.isNotBlank()) KindBadge(card.kindLabel, Modifier.padding(5.dp))
            if (progress != null) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x99000000))) {
                Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(BAColors.AccentLight))
            }
        }
        Text(card.title, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, lineHeight = 17.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 7.dp).focusProperties { canFocus = false }.clickable(onClick = onClick))
        Row(Modifier.fillMaxWidth().height(24.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(subtitle ?: card.lastN?.let { "Capítulo $it" }.orEmpty(), color = Color(0xFFA3A3AE), fontSize = 12.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Box {
                Box(Modifier.size(width = 26.dp, height = 24.dp).focusProperties { canFocus = !tv }.clip(RoundedCornerShape(12.dp)).clickable { menu = true },
                    contentAlignment = Alignment.CenterEnd) {
                    Icon(Icons.Filled.MoreVert, "Mais opções de ${card.title}", tint = Color(0xFFD8D8E0), modifier = Modifier.size(20.dp))
                }
                androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = Color(0xFF22222C)) {
                    @Composable fun item(label: String, action: () -> Unit) = androidx.compose.material3.DropdownMenuItem(
                        text = { Text(label, color = Color.White, fontSize = 14.sp) }, onClick = { menu = false; action() })
                    item("Ver detalhes", onDetails ?: onClick)
                    val saved = MangaRepo.isSaved(card.slug)
                    item(if (saved) "Remover dos favoritos" else "Adicionar aos favoritos") { MangaRepo.toggleSave(card, !saved) }
                    extraActions.forEach { (label, action) -> item(label, action) }
                }
            }
        }
    }
}

/** Letras A–Z e # (mesmo quadro da lista de animes). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LetterPicker(letter: String?, onPick: (String?) -> Unit) {
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(9.5.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(9.5.dp), maxItemsInEachRow = 8) {
        (listOf("#") + ('A'..'Z').map { it.toString() }).forEach { l ->
            Box(Modifier.size(28.dp).background(if (letter == l) Color(0xFF2B4BD0) else BAColors.Accent)
                .clickable { onPick(if (letter == l) null else l) }, contentAlignment = Alignment.Center) {
                Text(l, color = Color.White, fontSize = 18.sp)
            }
        }
    }
}

/** Barra azul "PESQUISA POR ..." (mesmo botão da lista de animes). */
@Composable
fun FilterBar(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.fillMaxWidth().height(33.dp).background(BAColors.Accent, RoundedCornerShape(2.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) {
        Text(label, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp))
    }
}

/** Tela "Mangás" no modelo das telas de Animes e Filmes: letras, gênero, formato e a grade de capas. */
@Composable
fun MangaListScreen(onMenu: () -> Unit, onSearch: () -> Unit, onOpen: (Cloud.MangaCard) -> Unit) {
    val tv = com.betteranime.app.data.Perf.tv
    var letter by rememberSaveable { mutableStateOf<String?>(null) }
    var genre by rememberSaveable { mutableStateOf<String?>(null) }
    var kind by rememberSaveable { mutableStateOf("") }
    var pick by remember { mutableStateOf<String?>(null) } // "genero" | "formato"
    var items by remember { mutableStateOf<List<Cloud.MangaCard>>(emptyList()) }
    var page by remember { mutableIntStateOf(0) }
    var pages by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { MangaRepo.loadHome() }
    LaunchedEffect(AppState.profileId) { MangaRepo.loadLibrary() }

    // Com letra escolhida a lista vai em ordem alfabética; sem letra, as atualizadas primeiro.
    suspend fun load(p: Int) {
        loading = true; error = null
        runCatching { Cloud.mangaList(p, "", kind, if (letter != null) "az" else "recentes", letter.orEmpty(), genre.orEmpty()) }
            .onSuccess { r -> MangaRepo.remember(r.items); items = if (p == 1) r.items else (items + r.items).distinctBy { it.slug }
                page = p; pages = r.pages }
            .onFailure { error = if (it is java.io.IOException) "Sem conexão." else (it.message ?: "Não foi possível carregar.") }
        loading = false
    }
    LaunchedEffect(letter, genre, kind, retry) { items = emptyList(); page = 0; load(1) }
    val grid = rememberLazyGridState()
    val nearEnd by remember { derivedStateOf { (grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= grid.layoutInfo.totalItemsCount - 7 } }
    LaunchedEffect(nearEnd, page, pages, loading) { if (nearEnd && !loading && error == null && page in 1 until pages) load(page + 1) }

    StripedScreen {
        Column(Modifier.fillMaxSize()) {
            BATopBar(onMenu, onSearch)
            Text("MANGÁS", color = Color.White, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            LazyVerticalGrid(
                columns = if (tv) GridCells.Adaptive(128.dp) else GridCells.Fixed(2), state = grid, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 9.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "letras") { LetterPicker(letter) { letter = it } }
                item(span = { GridItemSpan(maxLineSpan) }, key = "filtros") {
                    Column(Modifier.padding(top = 10.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterBar(genre?.let { "GÊNERO: ${it.uppercase()}" } ?: "PESQUISA POR GÊNERO") { pick = "genero" }
                        val kindName = mangaKindFilters(MangaRepo.home).firstOrNull { it.first == kind }?.second
                        FilterBar(kindName?.let { "FORMATO: ${it.uppercase()}" } ?: "PESQUISA POR FORMATO") { pick = "formato" }
                    }
                }
                if (items.isEmpty() && !loading && error == null) item(span = { GridItemSpan(maxLineSpan) }, key = "vazio") {
                    Text("Nenhuma obra disponível.", color = BAColors.TextDim)
                }
                items(items, key = { it.slug }) { c -> MangaPoster(c, onClick = { onOpen(c) }, expand = true) }
                if (loading) items(if (tv) 6 else 2, key = { "sk$it" }) { ArtworkSkeleton(Modifier.fillMaxWidth().aspectRatio(103f / 160f)) }
                else if (error != null) item(span = { GridItemSpan(maxLineSpan) }, key = "erro") {
                    Column {
                        Text(error!!, color = BAColors.TextDim)
                        TextButton(onClick = { retry++ }) { Text("Tentar novamente") }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "fim") { Spacer(Modifier.navigationBarsPadding().height(1.dp)) }
            }
        }
    }

    pick?.let { which ->
        val options: List<Pair<String, String>> = if (which == "genero") MangaRepo.home?.genres.orEmpty().map { it to it } else mangaKindFilters(MangaRepo.home)
        AlertDialog(
            onDismissRequest = { pick = null },
            confirmButton = { TextButton(onClick = { if (which == "genero") genre = null else kind = ""; pick = null }) { Text("Limpar") } },
            title = { Text(if (which == "genero") "Gênero" else "Formato") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                    if (options.isEmpty()) Text("Carregando…", color = BAColors.TextDim)
                    options.forEach { (value, label) ->
                        Text(label, color = Color.White, fontSize = 18.sp, modifier = Modifier.fillMaxWidth()
                            .clickable { if (which == "genero") genre = value else kind = value; pick = null }.padding(vertical = 10.dp))
                    }
                }
            }
        )
    }
}

/**
 * "CONTINUAR LENDO" da tela inicial (igual ao "Continue assistindo"): capa com a barrinha de quanto já leu,
 * capítulo onde parou e, no ⋮, tirar da lista.
 */
@Composable
fun HomeContinueReading(posterWidth: androidx.compose.ui.unit.Dp, onContinue: (Cloud.MangaCard) -> Unit, onOpen: (Cloud.MangaCard) -> Unit) {
    LaunchedEffect(AppState.profileId) { MangaRepo.loadLibrary() }
    val reading = MangaRepo.library?.reading.orEmpty()
    if (reading.isEmpty()) return
    Spacer(Modifier.height(24.dp))
    Column(Modifier.padding(start = 15.dp)) {
        Text("CONTINUAR LENDO", color = Color.White, fontSize = 17.sp)
        Box(Modifier.padding(top = 3.dp).width(47.dp).height(2.dp).background(BAColors.Underline))
    }
    Spacer(Modifier.height(17.dp))
    LazyRow(contentPadding = PaddingValues(horizontal = 15.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(reading, key = { "ler" + it.slug }) { c ->
            val read = c.readN?.toDoubleOrNull()
            val last = c.lastN?.toDoubleOrNull()
            val progress = if (read != null && last != null && last > 0) (read / last).toFloat() else null
            MangaPoster(c, onClick = { onContinue(c) }, cardWidth = posterWidth, subtitle = c.readN?.let { "Capítulo $it" } ?: "Começar",
                progress = progress, onDetails = { onOpen(c) }, extraActions = listOf("Tirar de Continuar lendo" to { MangaRepo.forget(c.slug) }))
        }
    }
}

/** Linha "ÚLTIMOS MANGÁS" da tela inicial. */
@Composable
fun HomeMangaRow(posterWidth: androidx.compose.ui.unit.Dp, onOpen: (Cloud.MangaCard) -> Unit, onAll: () -> Unit) {
    LaunchedEffect(Unit) { MangaRepo.loadHome() }
    val list = MangaRepo.home?.latest.orEmpty()
    if (list.isEmpty()) return
    Spacer(Modifier.height(24.dp))
    Row(Modifier.fillMaxWidth().padding(end = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.padding(start = 15.dp).weight(1f)) {
            Text("ÚLTIMOS MANGÁS", color = Color.White, fontSize = 17.sp)
            Box(Modifier.padding(top = 3.dp).width(47.dp).height(2.dp).background(BAColors.Underline))
        }
        Text("Ver todos", color = BAColors.AccentLight, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onAll).padding(6.dp))
    }
    Spacer(Modifier.height(14.dp))
    LazyRow(contentPadding = PaddingValues(horizontal = 15.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list, key = { it.slug }) { c -> MangaPoster(c, onClick = { onOpen(c) }, cardWidth = posterWidth) }
    }
}

private fun relative(ms: Long?): String {
    if (ms == null || ms <= 0) return ""
    val d = (System.currentTimeMillis() - ms) / 1000
    return when {
        d < 3600 -> "há ${(d / 60).coerceAtLeast(1)} min"
        d < 86400 -> "há ${d / 3600} h"
        d < 86400 * 30 -> "há ${d / 86400} dia" + if (d / 86400 > 1) "s" else ""
        else -> java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale("pt", "BR")).format(java.util.Date(ms))
    }
}

private fun views(n: Int) = when {
    n >= 1_000_000 -> String.format(java.util.Locale("pt", "BR"), "%.1f mi", n / 1_000_000f)
    n >= 1_000 -> String.format(java.util.Locale("pt", "BR"), "%.1f mil", n / 1_000f)
    else -> n.toString()
}

/** Tela da obra: capa, sinopse, salvar, continuar e a lista de capítulos. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MangaDetailScreen(slug: String, onBack: () -> Unit, onRead: (String, Int) -> Unit) {
    var detail by remember(slug) { mutableStateOf<Cloud.MangaDetail?>(null) }
    var lib by remember(slug) { mutableStateOf<Cloud.MangaLib?>(null) }
    var error by remember(slug) { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var newestFirst by rememberSaveable { mutableStateOf(true) }
    var fullSynopsis by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val card = detail?.card ?: MangaRepo.cards[slug]
    LaunchedEffect(slug, retry, AppState.profileId) {
        error = null
        runCatching { Cloud.manga(slug, AppState.profileId) }
            .onSuccess { (d, l) -> detail = d; lib = l; MangaRepo.cards[slug] = d.card }
            .onFailure { error = when {
                it is java.io.IOException -> "Sem conexão."
                (it as? Cloud.CloudError)?.status == 404 -> "Esta obra não está disponível no app."
                else -> "Não foi possível abrir a obra."
            } }
    }
    val chapters = detail?.chapters.orEmpty().let { if (newestFirst) it else it.reversed() }
    val read = lib?.read.orEmpty()
    Box(Modifier.fillMaxSize().background(BAColors.Background)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item(key = "head") {
                Box(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().height(230.dp)) {
                        val banner = card?.banner?.ifBlank { null } ?: card?.cover.orEmpty()
                        MangaArt(banner, Modifier.fillMaxSize(), width = 720)
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x66000000), Color(0x33000000), BAColors.Background))))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 136.dp, start = 16.dp, end = 16.dp), verticalAlignment = Alignment.Bottom) {
                        MangaArt(card?.cover.orEmpty(), Modifier.width(112.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f).padding(bottom = 4.dp)) {
                            Text(card?.title.orEmpty(), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp, maxLines = 4,
                                overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(6.dp))
                            Text(listOfNotNull(card?.kindLabel, card?.status?.ifBlank { null }).joinToString(" • "), color = BAColors.TextSecondary, fontSize = 13.sp)
                            if (card != null) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                                Icon(Icons.Outlined.Visibility, null, tint = BAColors.TextDim, modifier = Modifier.size(14.dp))
                                Text(" ${views(card.views)} • ${card.chapters} capítulos", color = BAColors.TextDim, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            item(key = "actions") {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                    if (error != null) {
                        Text(error!!, color = Color(0xFFFF8A8A), fontSize = 14.sp, modifier = Modifier.clickable { retry++ }.padding(vertical = 10.dp))
                    }
                    val d = detail
                    if (d != null && d.chapters.isNotEmpty()) {
                        val last = lib?.lastN?.takeIf { n -> d.chapters.any { it.n == n } }
                        val first = d.chapters.last().n
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(8.dp)).background(MangaAccent)
                                .clickable { if (last != null) onRead(last, lib?.lastPage ?: 0) else onRead(first, 0) }, contentAlignment = Alignment.Center) {
                                Text(if (last != null) "Continuar · Cap. $last" else "Começar a ler · Cap. $first", color = Color.White,
                                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.width(10.dp))
                            val saved = lib?.saved == true
                            Column(Modifier.clip(RoundedCornerShape(8.dp)).background(BAColors.Surface).clickable {
                                val on = !saved
                                lib = (lib ?: Cloud.MangaLib(false, null, 0, emptySet())).copy(saved = on)
                                MangaRepo.setSaved(d.card, on)
                                scope.launch { runCatching { Cloud.mangaSave(AppState.profileId, slug, on) }.onFailure { lib = lib?.copy(saved = !on); MangaRepo.setSaved(d.card, !on) } }
                            }.padding(horizontal = 14.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder, null, tint = if (saved) MangaAccent else Color.White, modifier = Modifier.size(22.dp))
                                Text(if (saved) "Salvo" else "Salvar", color = Color.White, fontSize = 11.sp)
                            }
                        }
                    } else if (d == null && error == null) {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(28.dp), color = Color.White, strokeWidth = 2.dp)
                        }
                    }
                    if (card != null && card.genres.isNotEmpty()) FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        card.genres.forEach { g ->
                            Text(g, color = BAColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(50))
                                .background(BAColors.Surface).padding(horizontal = 10.dp, vertical = 4.dp))
                        }
                    }
                    val synopsis = detail?.synopsis.orEmpty()
                    if (synopsis.isNotBlank()) {
                        Text(synopsis, color = BAColors.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp, maxLines = if (fullSynopsis) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 14.dp).clickable { fullSynopsis = !fullSynopsis })
                        if (!fullSynopsis && synopsis.length > 180) Text("Mostrar mais", color = BAColors.AccentLight, fontSize = 13.sp,
                            modifier = Modifier.clickable { fullSynopsis = true }.padding(vertical = 4.dp))
                    }
                    val alt = detail?.altTitles.orEmpty()
                    if (alt.isNotEmpty()) Text("Também conhecido como: " + alt.joinToString(" · "), color = BAColors.TextDim, fontSize = 12.sp,
                        modifier = Modifier.padding(top = 8.dp))
                    if (chapters.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Capítulos", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Row(Modifier.clip(RoundedCornerShape(6.dp)).clickable { newestFirst = !newestFirst }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.SwapVert, null, tint = BAColors.IconGrey, modifier = Modifier.size(18.dp))
                            Text(if (newestFirst) " Mais novos" else " Mais antigos", color = BAColors.IconGrey, fontSize = 12.sp)
                        }
                    }
                }
            }
            items(chapters, key = { "c" + it.n }) { c ->
                val isRead = c.n in read
                val current = c.n == lib?.lastN
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp).clip(RoundedCornerShape(6.dp))
                    .background(if (current) Color(0xFF1C2340) else BAColors.Surface)
                    .clickable { onRead(c.n, if (current) lib?.lastPage ?: 0 else 0) }.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Capítulo ${c.n}", color = if (isRead && !current) BAColors.TextDim else Color.White, fontSize = 15.sp,
                            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal)
                        val sub = listOf(c.title, relative(c.at)).filter { it.isNotBlank() }.joinToString(" • ")
                        if (sub.isNotBlank()) Text(sub, color = BAColors.TextDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (current) Text("Lendo", color = MangaAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    else if (isRead) Icon(Icons.Filled.CheckCircle, "Lido", tint = BAColors.TextDim, modifier = Modifier.size(18.dp))
                }
            }
        }
        IconButton(onClick = onBack, modifier = Modifier.statusBarsPadding().padding(6.dp).clip(RoundedCornerShape(50)).background(Color(0x66000000))) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Color.White)
        }
    }
}
