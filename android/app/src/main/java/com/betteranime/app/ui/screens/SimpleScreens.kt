package com.betteranime.app.ui.screens

import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import android.widget.Toast
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.produceState
import androidx.compose.foundation.background
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Edit
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import com.betteranime.app.ui.components.CatalogPoster
import com.betteranime.app.ui.components.RemoteArt
import com.betteranime.app.ui.components.CatalogCover
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.AppState
import com.betteranime.app.data.CatalogRef
import com.betteranime.app.data.HomeCatalog
import com.betteranime.app.data.DetailSource
import com.betteranime.app.data.SearchApiSource
import com.betteranime.app.data.SearchHit
import kotlinx.coroutines.delay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.filled.Person
import com.betteranime.app.ui.components.BATopBar
import com.betteranime.app.ui.components.PageTitle
import com.betteranime.app.ui.components.StripedScreen
import com.betteranime.app.ui.theme.BAColors

/** Pesquisa instantânea local e API configurável, com os cartões originais. */
@Composable
fun SearchScreen(onBack: () -> Unit, onOpenAnime: (CatalogRef) -> Unit) {
    val onOpenAnimeRaw = onOpenAnime
    var query by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val context = LocalContext.current
    // Pesquisas recentes (as 8 últimas que abriram um anime).
    val searchPrefs = remember { context.getSharedPreferences("search", android.content.Context.MODE_PRIVATE) }
    var recent by remember { mutableStateOf(searchPrefs.getString("recent", "").orEmpty().split('\n').filter { it.isNotBlank() }) }
    fun saveRecent(list: List<String>) { recent = list; searchPrefs.edit().putString("recent", list.joinToString("\n")).apply() }
    val openFromSearch: (CatalogRef) -> Unit = { ref ->
        query.trim().takeIf { it.length >= 2 }?.let { q -> saveRecent((listOf(q) + recent.filterNot { it.equals(q, true) }).take(8)) }
        onOpenAnimeRaw(ref)
    }
    // Busca por voz (microfone do Google).
    val voice = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { query = it }
    }
    var entries by remember { mutableStateOf(SearchApiSource.approved(context)) }
    LaunchedEffect(Unit) {
        HomeCatalog.refresh(context.applicationContext)
        entries = SearchApiSource.approved(context)
    }
    val term = query.trim()
    var remotePages by remember(term) { mutableStateOf<Map<Int, List<SearchHit>>>(emptyMap()) }
    val remote = remotePages.toSortedMap().values.flatten()
    var nextPage by remember(term) { mutableStateOf<Int?>(null) }
    var requestedPage by remember(term) { mutableStateOf(1) }
    var loading by remember(term) { mutableStateOf(SearchApiSource.configured(context) && term.isNotBlank()) }
    var failed by remember(term) { mutableStateOf(false) }
    var failureMessage by remember(term) { mutableStateOf("") }
    var incomplete by remember(term) { mutableStateOf(false) }
    var resultNotice by remember(term) { mutableStateOf("") }
    var retry by remember(term) { mutableStateOf(0) }
    LaunchedEffect(term, requestedPage, retry) {
        if (term.isBlank() || !SearchApiSource.configured(context)) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        failed = false
        if (requestedPage == 1) delay(350)
        val page = SearchApiSource.load(context.applicationContext, term, requestedPage)
        if (page == null || page.failure != null) {
            failed = true
            failureMessage = page?.failure ?: "Consulta indisponível"
        } else {
            remotePages = remotePages + (requestedPage to page.items)
            nextPage = page.nextPage
            incomplete = page.incomplete
            resultNotice = when {
                page.incomplete -> "A API respondeu, mas alguns resultados aguardam verificação."
                page.items.isEmpty() && page.restrictedCount > 0 -> "Nenhum resultado disponível para a classificação permitida."
                page.items.isEmpty() && page.ignoredCount > 0 -> "A API retornou dados que não correspondem à pesquisa ou estão incompletos."
                else -> ""
            }
        }
        loading = false
    }
    // Recalcula só quando o termo ou os resultados mudam (antes refazia a cada recomposição).
    val results = remember(term, remote, entries) {
        val local = entries.filter { SearchApiSource.matches(it.title, term) }.map { SearchHit(it) }
        if (term.isBlank()) emptyList() else (remote + local).groupBy { it.ref.path }.values.map { hits ->
            val first = hits.first()
            val artwork = hits.firstOrNull { it.ref.title == first.ref.title && it.ref.imageUrl.isNotBlank() }?.ref?.imageUrl.orEmpty()
            first.copy(ref = first.ref.copy(imageUrl = artwork))
        }
    }


    // Filtros da pesquisa: áudio, ano e ordem (sobre o que a pesquisa encontrou).
    var audioFilter by rememberSaveable { mutableStateOf("Todos") }
    var yearFilter by rememberSaveable { mutableStateOf("") }
    var sortBy by rememberSaveable { mutableStateOf("Relevância") }
    val years = remember(results) { results.mapNotNull { it.year.takeIf { y -> y.isNotBlank() } }.distinct().sortedDescending() }
    val shown = remember(results, audioFilter, yearFilter, sortBy) {
        results.filter { h ->
            (audioFilter == "Todos" || h.audio.contains(audioFilter)) && (yearFilter.isBlank() || h.year == yearFilter)
        }.let { l ->
            when (sortBy) {
                "Mais novos" -> l.sortedByDescending { it.year }
                "Mais antigos" -> l.sortedBy { it.year.ifBlank { "9999" } }
                "A–Z" -> l.sortedBy { it.ref.title.lowercase() }
                else -> l
            }
        }
    }

    // Layout do modelo enviado, na cor padrão do app (azul), sem o roxo.
    val accent = BAColors.AccentLight
    Column(
        Modifier.fillMaxSize().background(BAColors.Background)
            .statusBarsPadding().navigationBarsPadding().imePadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier.weight(1f).height(50.dp)
                    .background(Color(0xFF1E1E29), RoundedCornerShape(25.dp))
                    .padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Search, null, tint = Color(0xFF9A9AA6), modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text("Pesquisar anime", color = Color(0xFF6E6E7A), fontSize = 16.sp)
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 17.sp),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isEmpty()) {
                    // TV: o foco começa no microfone (OK = falar), para não abrir o teclado da TV.
                    val micFocus = remember { androidx.compose.ui.focus.FocusRequester() }
                    if (com.betteranime.app.ui.components.Tv.isTv(context)) LaunchedEffect(Unit) { runCatching { micFocus.requestFocus() } }
                    Box(
                        Modifier.size(if (com.betteranime.app.ui.components.Tv.isTv(context)) 44.dp else 36.dp)
                            .focusRequester(micFocus).clip(CircleShape).clickable {
                            val i = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                                .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Fale o nome do anime")
                            runCatching { voice.launch(i) }.onFailure {
                                android.widget.Toast.makeText(context, "Busca por voz não disponível neste aparelho.", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Filled.Mic, "Pesquisar por voz", tint = Color(0xFFB9BCC8), modifier = Modifier.size(22.dp)) }
                }
                if (query.isNotEmpty()) {
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(Color(0xFF3A3A46)).clickable { query = "" },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Filled.Close, "Limpar pesquisa", tint = Color.White, modifier = Modifier.size(20.dp)) }
                }
            }
            Box(
                Modifier.height(46.dp).clip(RoundedCornerShape(10.dp)).border(1.5.dp, accent, RoundedCornerShape(10.dp))
                    .clickable { focus.clearFocus(); onBack() }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Cancelar", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            }
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sem pesquisa: recentes e "Surpreenda-me".
            if (term.isBlank()) item(key = "inicio") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp))
                        .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0xFF2A4CF0), Color(0xFF7C5CFF))))
                        .clickable {
                            val pool = (HomeCatalog.initial(context).let { c -> (c.popular + c.banners).map { CatalogRef(it.title, it.path, imageUrl = it.imageUrl) } } + entries)
                                .distinctBy { it.path }
                            pool.randomOrNull()?.let { onOpenAnimeRaw(it) }
                                ?: android.widget.Toast.makeText(context, "Carregando o catálogo… tente de novo.", android.widget.Toast.LENGTH_SHORT).show()
                        }, contentAlignment = Alignment.Center) {
                        Text("🎲  Surpreenda-me", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    if (recent.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Pesquisas recentes", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text("Limpar", color = accent, fontSize = 13.sp, modifier = Modifier.clickable { saveRecent(emptyList()) }.padding(6.dp))
                        }
                        recent.forEach { r ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { query = r }.padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.History, null, tint = Color(0xFF8E93A6), modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(12.dp))
                                Text(r, color = Color(0xFFD5D8E4), fontSize = 15.sp, modifier = Modifier.weight(1f))
                                Icon(Icons.Filled.Close, "Tirar", tint = Color(0xFF6E6E7A), modifier = Modifier.size(18.dp)
                                    .clickable { saveRecent(recent - r) })
                            }
                        }
                    }
                }
            }
            if (results.isNotEmpty()) item(key = "filtros") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SearchChips(listOf("Todos", "Dublado", "Legendado"), audioFilter) { audioFilter = it }
                    SearchChips(listOf("Relevância", "Mais novos", "Mais antigos", "A–Z"), sortBy) { sortBy = it }
                    if (years.size > 1) SearchChips(listOf("Todos os anos") + years, yearFilter.ifBlank { "Todos os anos" }) {
                        yearFilter = if (it == "Todos os anos") "" else it
                    }
                    if (shown.size != results.size) Text("${shown.size} de ${results.size} resultado(s)", color = BAColors.TextDim, fontSize = 12.sp)
                }
            }
            if (term.isNotBlank() && results.isNotEmpty() && shown.isEmpty()) item {
                Text("Nenhum resultado com esses filtros.", color = BAColors.TextDim, modifier = Modifier.padding(16.dp))
            }
            if (term.isNotBlank() && results.isEmpty() && !loading && !failed && !incomplete && nextPage == null) item {
                Text(resultNotice.ifBlank { "Nenhuma obra encontrada no catálogo disponível." }, color = BAColors.TextDim, modifier = Modifier.padding(16.dp))
            }
            items(shown, key = { it.ref.path }) { hit ->
                val a = hit.ref
                // Detalhes salvos são lidos fora da tela (antes era na hora de desenhar: travava a rolagem).
                val info by produceState<com.betteranime.app.data.CatalogDetail?>(null, a.path) {
                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { DetailSource.snapshot(context, a) }
                }
                BoxWithConstraints(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF17171F))
                        .border(1.dp, Color(0xFF24242E), RoundedCornerShape(12.dp))
                        .clickable { focus.clearFocus(); openFromSearch(a) }
                        .padding(12.dp)
                ) {
                    val coverWidth = (maxWidth * 0.40f).coerceAtMost(240.dp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        CatalogCover(a.copy(imageUrl = a.imageUrl.ifBlank { info?.imageUrl.orEmpty() }),
                            Modifier.width(coverWidth).aspectRatio(0.74f).clip(RoundedCornerShape(6.dp)))
                        Column(Modifier.weight(1f).padding(top = 4.dp)) {
                            Text(a.title, color = Color.White, fontSize = 18.sp, lineHeight = 23.sp,
                                fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(14.dp))
                            SearchMetadata("Idioma:", hit.audio.ifBlank { info?.episodes?.firstOrNull()?.language.orEmpty() }, accent)
                            Spacer(Modifier.height(6.dp))
                            SearchMetadata("Ano:", hit.year.ifBlank { info?.year.orEmpty() }, Color(0xFFB8B8C2))
                        }
                    }
                }
            }
            if (loading) item {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = BAColors.AccentLight)
                }
            } else if (failed) item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(failureMessage, color = BAColors.TextDim, fontSize = 13.sp)
                    TextButton(onClick = { retry++ }) { Text("Tentar novamente", color = Color(0xFF9AAAF0)) }
                }
            } else {
                if (incomplete) item {
                    Text(resultNotice, color = BAColors.TextDim, modifier = Modifier.padding(horizontal = 12.dp))
                    TextButton(onClick = { retry++ }) { Text("Alguns resultados não puderam ser verificados • Tentar novamente") }
                }
                if (nextPage != null) item {
                    TextButton(onClick = { requestedPage = nextPage ?: requestedPage }) { Text("Carregar mais") }
                }
            }
        }
    }
}

@Composable
private fun SearchMetadata(label: String, value: String, valueColor: Color) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = Color(0xFFA6A6B2))) { append(label) }
            if (value.isNotBlank()) withStyle(SpanStyle(color = valueColor)) { append(" " + value) }
        },
        fontSize = 15.sp,
        lineHeight = 20.sp
    )
}


@Composable
private fun InfoRow(label: String, value: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 30.dp, vertical = 8.dp)
            .background(Color(0xFF4B4D55), RoundedCornerShape(6.dp))
            .padding(12.dp)
    ) {
        Text(label, color = Color(0xFFA0A2AA), fontSize = 14.sp)
        Text(value, color = Color.White, fontSize = 18.sp)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 30.dp, vertical = 8.dp)
            .background(Color(0xFF4B4D55), RoundedCornerShape(6.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun LibraryScreen(title: String, ids: List<CatalogRef>, onMenu: () -> Unit, onSearch: () -> Unit, onOpenAnime: (CatalogRef) -> Unit) {
    StripedScreen {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            BATopBar(onMenu, onSearch)
            Spacer(Modifier.height(16.dp))
            PageTitle(title)
            if (ids.isEmpty()) {
                Text("Nenhuma obra nesta lista.", color = BAColors.TextDim, modifier = Modifier.padding(25.dp))
            } else {
                LazyVerticalGrid(columns = GridCells.Adaptive(118.dp),
                    contentPadding = PaddingValues(15.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(ids, key = { it.path }) { ref -> CatalogPoster(ref, onClick = { onOpenAnime(ref) }, expand = true) }
                }
            }
        }
    }
}

/** Linha de botões de filtro da pesquisa (rola para o lado). */
@Composable
private fun SearchChips(options: List<String>, selected: String, onPick: (String) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options, key = { it }) { o ->
            val on = o == selected
            Box(Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) BAColors.AccentLight else Color(0xFF1E1E29))
                .border(1.dp, if (on) BAColors.AccentLight else Color(0xFF2C2C38), RoundedCornerShape(16.dp))
                .clickable { onPick(o) }.padding(horizontal = 14.dp, vertical = 7.dp)) {
                Text(o, color = if (on) Color.White else Color(0xFFB9BCC8), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
