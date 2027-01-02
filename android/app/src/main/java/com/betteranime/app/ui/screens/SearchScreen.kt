package com.betteranime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.CatalogRef
import com.betteranime.app.data.Cloud
import com.betteranime.app.data.DetailSource
import com.betteranime.app.data.HomeCatalog
import com.betteranime.app.data.SearchApiSource
import com.betteranime.app.data.SearchHit
import com.betteranime.app.ui.components.CatalogCover
import com.betteranime.app.ui.components.tvFieldEscape
import com.betteranime.app.ui.theme.BAColors
import kotlinx.coroutines.delay

/** Filtro com que a próxima pesquisa abre ("manga" quando vem da tela de Mangás). */
var pendingSearchFilter: String? = null

/** Resultado da pesquisa: anime (catálogo) ou mangá (obras do site). */
private sealed class Found(val title: String, val key: String) {
    class Anime(val hit: SearchHit) : Found(hit.ref.title, "a:" + hit.ref.path)
    class Manga(val card: Cloud.MangaCard) : Found(card.title, "m:" + card.slug)
}

/** Nome igual primeiro, depois o que começa com o termo, depois palavra que começa com o termo. */
private fun searchRank(title: String, needle: String): Int {
    val t = SearchApiSource.fold(title)
    return when {
        needle.isBlank() -> 5
        t == needle -> 0
        t.startsWith(needle) -> 1
        t.split(' ').any { it.startsWith(needle) } -> 2
        t.contains(needle) -> 3
        else -> 4
    }
}

private val ChipLine = Color(0xFF3A3A40)
private val SubText = Color(0xFF9A9AA4)

/**
 * Pesquisa (modelo enviado): campo no topo, filtros Tudo / Animes / Mangás, e cada resultado com capa,
 * etiqueta do formato (MANGÁ, MANHWA, COMIC, SHOUJO, YAOI...), título e ano · episódios ou capítulos.
 * Em Mangás, sem digitar nada, mostra as obras mais lidas (e dá para escolher o formato).
 */
@Composable
fun SearchScreen(onBack: () -> Unit, onOpenAnime: (CatalogRef) -> Unit, onOpenManga: (Cloud.MangaCard) -> Unit = {}) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(pendingSearchFilter.also { pendingSearchFilter = null } ?: "all") } // all | anime | manga
    var mangaKind by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val context = LocalContext.current
    val tv = remember { com.betteranime.app.ui.components.Tv.isTv(context) }
    // Pesquisas recentes (as 8 últimas que abriram uma obra).
    val searchPrefs = remember { context.getSharedPreferences("search", android.content.Context.MODE_PRIVATE) }
    var recent by remember { mutableStateOf(searchPrefs.getString("recent", "").orEmpty().split('\n').filter { it.isNotBlank() }) }
    fun saveRecent(list: List<String>) { recent = list; searchPrefs.edit().putString("recent", list.joinToString("\n")).apply() }
    fun keepRecent(q: String) { q.trim().takeIf { it.length >= 2 }?.let { t -> saveRecent((listOf(t) + recent.filterNot { it.equals(t, true) }).take(8)) } }
    val voice = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { query = it }
    }
    LaunchedEffect(Unit) { MangaRepo.loadHome() }

    // ---------- Animes: catálogo do aparelho + API ----------
    var entries by remember { mutableStateOf<List<Pair<String, CatalogRef>>>(emptyList()) }
    LaunchedEffect(Unit) {
        suspend fun load() = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            SearchApiSource.approved(context).map { SearchApiSource.fold(it.title) to it }
        }
        entries = load()
        HomeCatalog.refresh(context.applicationContext)
        entries = load()
    }
    val term = query.trim()
    val needle = SearchApiSource.fold(term)
    var remotePages by remember(term) { mutableStateOf<Map<Int, List<SearchHit>>>(emptyMap()) }
    var nextPage by remember(term) { mutableStateOf<Int?>(null) }
    var requestedPage by remember(term) { mutableIntStateOf(1) }
    var animeLoading by remember(term) { mutableStateOf(false) }
    var animeFailed by remember(term) { mutableStateOf<String?>(null) }
    var retry by remember(term) { mutableIntStateOf(0) }
    LaunchedEffect(term, requestedPage, retry) {
        if (term.isBlank() || !SearchApiSource.configured(context)) { animeLoading = false; return@LaunchedEffect }
        animeLoading = true; animeFailed = null
        if (requestedPage == 1) delay(250)
        val page = SearchApiSource.load(context.applicationContext, term, requestedPage)
        if (page == null || page.failure != null) animeFailed = page?.failure ?: "Consulta indisponível"
        else { remotePages = remotePages + (requestedPage to page.items); nextPage = page.nextPage }
        animeLoading = false
    }
    val animes = remember(term, remotePages, entries) {
        val words = needle.split(' ').filter { it.isNotBlank() }
        val local = if (words.isEmpty()) emptyList() else entries.filter { (t, _) -> words.all { t.contains(it) } }.map { SearchHit(it.second) }
        if (term.isBlank()) emptyList() else (remotePages.toSortedMap().values.flatten() + local).groupBy { it.ref.path }.values.map { hits ->
            val first = hits.first()
            val art = hits.firstOrNull { it.ref.title == first.ref.title && it.ref.imageUrl.isNotBlank() }?.ref?.imageUrl.orEmpty()
            first.copy(ref = first.ref.copy(imageUrl = art), year = first.year.ifBlank { hits.firstNotNullOfOrNull { h -> h.year.ifBlank { null } }.orEmpty() })
        }
    }

    // ---------- Mangás: obras do site (sem +18 no app) ----------
    val browseKind = filter == "manga"
    var mangas by remember(term, mangaKind) { mutableStateOf<List<Cloud.MangaCard>>(emptyList()) }
    var mangaPage by remember(term, mangaKind) { mutableIntStateOf(0) }
    var mangaPages by remember(term, mangaKind) { mutableIntStateOf(1) }
    var mangaWant by remember(term, mangaKind) { mutableIntStateOf(1) }
    var mangaLoading by remember(term, mangaKind) { mutableStateOf(false) }
    var mangaFailed by remember(term, mangaKind) { mutableStateOf(false) }
    LaunchedEffect(term, mangaKind, mangaWant, browseKind) {
        if (term.isBlank() && !browseKind) { mangaLoading = false; return@LaunchedEffect }
        mangaLoading = true; mangaFailed = false
        if (mangaWant == 1) delay(250)
        runCatching { Cloud.mangaList(mangaWant, term, mangaKind, if (term.isBlank()) "populares" else "recentes") }
            .onSuccess { r -> MangaRepo.remember(r.items); mangas = if (mangaWant == 1) r.items else (mangas + r.items).distinctBy { it.slug }
                mangaPage = r.page; mangaPages = r.pages }
            .onFailure { mangaFailed = true }
        mangaLoading = false
    }

    val found: List<Found> = remember(animes, mangas, filter, needle) {
        val a = if (filter == "manga") emptyList() else animes.map { Found.Anime(it) }
        val m = if (filter == "anime") emptyList() else mangas.map { Found.Manga(it) }
        if (needle.isBlank()) a + m else (a + m).sortedBy { searchRank(it.title, needle) }
    }
    val loading = (filter != "manga" && animeLoading) || (filter != "anime" && mangaLoading)
    val accent = BAColors.AccentLight
    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (!tv) runCatching { fieldFocus.requestFocus() } }

    Column(Modifier.fillMaxSize().background(Color(0xFF0E0E10)).statusBarsPadding().navigationBarsPadding().imePadding()) {
        // ---------- Campo ----------
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { focus.clearFocus(); onBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Color.White, modifier = Modifier.size(28.dp))
            }
            Row(Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(27.dp)).background(Color(0xFF1C1C20)).padding(start = 18.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Search, null, tint = Color.White, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text("Pesquisar anime ou mangá", color = Color(0xFF6E6E78), fontSize = 17.sp)
                    BasicTextField(query, { query = it.take(80) }, singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 18.sp),
                        cursorBrush = SolidColor(accent), modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus).tvFieldEscape())
                }
                if (query.isEmpty()) {
                    val micFocus = remember { FocusRequester() }
                    if (tv) LaunchedEffect(Unit) { runCatching { micFocus.requestFocus() } }
                    Box(Modifier.size(if (tv) 44.dp else 38.dp).focusRequester(micFocus).clip(CircleShape).clickable {
                        val i = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Fale o nome da obra")
                        runCatching { voice.launch(i) }.onFailure {
                            android.widget.Toast.makeText(context, "Busca por voz não disponível neste aparelho.", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }, contentAlignment = Alignment.Center) { Icon(Icons.Filled.Mic, "Pesquisar por voz", tint = Color(0xFFB9BCC8), modifier = Modifier.size(22.dp)) }
                } else Box(Modifier.size(36.dp).clip(CircleShape).background(Color(0xFF34343C)).clickable { query = "" }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, "Limpar pesquisa", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
        // ---------- Tudo / Animes / Mangás ----------
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("all" to "Tudo", "anime" to "Animes", "manga" to "Mangás").forEach { (k, label) ->
                val on = filter == k
                Box(Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(if (on) Color.White else Color.Transparent)
                    .border(1.dp, if (on) Color.White else ChipLine, RoundedCornerShape(22.dp)).clickable { filter = k }
                    .padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
                    Text(label, color = if (on) Color.Black else SubText, fontSize = 16.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }
        // ---------- Formatos dos mangás (Mangá, Manhwa, Comic, Shoujo, Yaoi...) ----------
        val kinds = mangaKindFilters(MangaRepo.home)
        if (filter == "manga") LazyRow(Modifier.padding(top = 10.dp), contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "todos") { KindChip("Todos", mangaKind == "") { mangaKind = "" } }
            items(kinds, key = { it.first }) { (k, label) -> KindChip(label, mangaKind == k) { mangaKind = if (mangaKind == k) "" else k } }
        }
        Spacer(Modifier.height(8.dp))

        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 16.dp)) {
            if (term.isBlank() && !browseKind) {
                if (recent.isNotEmpty()) item(key = "recentes") {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Pesquisas recentes", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text("Limpar", color = accent, fontSize = 13.sp, modifier = Modifier.clickable { saveRecent(emptyList()) }.padding(6.dp))
                        }
                        recent.forEach { r ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { query = r }.padding(vertical = 9.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.History, null, tint = Color(0xFF8E93A6), modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(12.dp))
                                Text(r, color = Color(0xFFD5D8E4), fontSize = 15.sp, modifier = Modifier.weight(1f))
                                Icon(Icons.Filled.Close, "Tirar", tint = Color(0xFF6E6E7A), modifier = Modifier.size(18.dp).clickable { saveRecent(recent - r) })
                            }
                        }
                    }
                }
            }
            items(found, key = { it.key }, contentType = { it::class.simpleName }) { f ->
                when (f) {
                    is Found.Anime -> AnimeRow(f.hit) { focus.clearFocus(); keepRecent(query); onOpenAnime(f.hit.ref) }
                    is Found.Manga -> MangaRow(f.card) { focus.clearFocus(); keepRecent(query); onOpenManga(f.card) }
                }
            }
            if (!loading && found.isEmpty() && (term.isNotBlank() || browseKind)) item(key = "vazio") {
                Text(if (animeFailed != null && mangaFailed) "Sem conexão. Tente de novo." else "Nada encontrado.", color = SubText, fontSize = 15.sp,
                    modifier = Modifier.padding(20.dp))
            }
            if (loading) item(key = "carregando") {
                Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = accent, strokeWidth = 2.dp)
                }
            } else {
                val moreAnime = filter != "manga" && nextPage != null
                val moreManga = filter != "anime" && mangaPage in 1 until mangaPages
                if (animeFailed != null && filter != "manga" && animes.isEmpty() && term.isNotBlank()) item(key = "falha") {
                    TextButton(onClick = { retry++ }, modifier = Modifier.padding(horizontal = 8.dp)) { Text("Animes não carregaram • Tentar de novo", color = accent) }
                }
                if (moreAnime || moreManga) item(key = "mais") {
                    TextButton(onClick = {
                        if (moreAnime) requestedPage = nextPage ?: requestedPage
                        if (moreManga) mangaWant = mangaPage + 1
                    }, modifier = Modifier.fillMaxWidth().padding(8.dp)) { Text("Carregar mais", color = accent, fontSize = 15.sp) }
                }
            }
        }
    }
}

@Composable
private fun KindChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(if (selected) MangaAccent else Color(0xFF1C1C20))
        .clickable(onClick = onClick).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (selected) Color.White else Color(0xFFCFCFD6), fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun ResultRow(cover: @Composable (Modifier) -> Unit, badge: String?, title: String, subtitle: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Box(Modifier.width(96.dp).aspectRatio(0.69f).clip(RoundedCornerShape(10.dp))) {
                cover(Modifier.fillMaxSize())
                if (badge != null) KindBadge(badge, Modifier.align(Alignment.TopStart).padding(6.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f).padding(top = 8.dp)) {
                Text(title, color = Color.White, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotBlank()) Text(subtitle, color = SubText, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF232328)))
    }
}

@Composable
private fun AnimeRow(hit: SearchHit, onClick: () -> Unit) {
    val context = LocalContext.current
    val a = hit.ref
    val info by produceState<com.betteranime.app.data.CatalogDetail?>(null, a.path) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { DetailSource.snapshot(context, a) }
    }
    val year = hit.year.ifBlank { info?.year.orEmpty() }
    val eps = info?.episodes?.size ?: 0
    val sub = listOfNotNull(year.ifBlank { null }, when {
        info?.isMovie == true -> "Filme"
        eps > 0 -> "$eps episódio" + if (eps > 1) "s" else ""
        else -> null
    }).joinToString(" · ")
    ResultRow({ m -> CatalogCover(a.copy(imageUrl = a.imageUrl.ifBlank { info?.imageUrl.orEmpty() }), m) },
        if (info?.isMovie == true) "Filme" else "Anime", a.title, sub, onClick)
}

@Composable
private fun MangaRow(card: Cloud.MangaCard, onClick: () -> Unit) {
    val year = card.lastAt?.let { java.util.Calendar.getInstance().apply { timeInMillis = it }.get(java.util.Calendar.YEAR).toString() }
    val sub = listOfNotNull(year, if (card.chapters > 0) "${card.chapters} capítulo" + (if (card.chapters > 1) "s" else "") else null).joinToString(" · ")
    ResultRow({ m -> MangaArt(card.cover, m) }, card.kindLabel.ifBlank { "Mangá" }, card.title, sub, onClick)
}
