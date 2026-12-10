package com.betteranime.app.ui.screens

import android.widget.Toast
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
    var query by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val context = LocalContext.current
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
    val local = entries.filter { SearchApiSource.matches(it.title, term) }.map { SearchHit(it) }
    val results = if (term.isBlank()) emptyList() else (remote + local).groupBy { it.ref.path }.values.map { hits ->
        val first = hits.first()
        val artwork = hits.firstOrNull { it.ref.title == first.ref.title && it.ref.imageUrl.isNotBlank() }?.ref?.imageUrl.orEmpty()
        first.copy(ref = first.ref.copy(imageUrl = artwork))
    }


    Column(
        Modifier.fillMaxSize().background(Color(0xFF141318))
            .statusBarsPadding().navigationBarsPadding().imePadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 16.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier.weight(1f).heightIn(min = 46.dp)
                    .background(Color(0xFF303030), RoundedCornerShape(8.dp))
                    .padding(start = 9.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Search, null, tint = Color(0xFF838383), modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(9.dp))
                Box(Modifier.weight(1f)) {
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Filled.Cancel, "Limpar pesquisa", tint = Color(0xFF858585), modifier = Modifier.size(20.dp))
                    }
                } else {
                    Spacer(Modifier.width(30.dp))
                }
            }
            Box(
                Modifier.border(1.dp, Color(0xFF686871), RoundedCornerShape(6.dp))
                    .clickable { focus.clearFocus(); onBack() }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Cancelar", color = Color.White, fontSize = 14.sp)
            }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(1.dp).background(Color(0xFF39393D)))
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            if (term.isNotBlank() && results.isEmpty() && !loading && !failed && !incomplete && nextPage == null) item {
                Text(resultNotice.ifBlank { "Nenhuma obra encontrada no catálogo disponível." }, color = BAColors.TextDim, modifier = Modifier.padding(16.dp))
            }
            items(results, key = { it.ref.path }) { hit ->
                val a = hit.ref
                val info = remember(a.path) { DetailSource.snapshot(context, a) }
                BoxWithConstraints(
                    Modifier.fillMaxWidth()
                        .background(Color(0xFF202020), RoundedCornerShape(4.dp))
                        .clickable { focus.clearFocus(); onOpenAnime(a) }
                        .padding(horizontal = 17.dp, vertical = 10.dp)
                ) {
                    val coverWidth = (maxWidth * 0.38f).coerceAtMost(240.dp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CatalogCover(a.copy(imageUrl = a.imageUrl.ifBlank { info?.imageUrl.orEmpty() }), Modifier.width(coverWidth).aspectRatio(5f / 7f))
                        Column(Modifier.weight(1f).padding(top = 2.dp)) {
                            Text(a.title, color = Color.White, fontSize = 15.sp, lineHeight = 19.sp,
                                fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(13.dp))
                            SearchMetadata("Idioma:", hit.audio.ifBlank { info?.episodes?.firstOrNull()?.language.orEmpty() })
                            SearchMetadata("Ano:", hit.year.ifBlank { info?.year.orEmpty() })
                        }
                    }
                }
            }
            if (loading) item {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = BAColors.Accent)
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
private fun SearchMetadata(label: String, value: String) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(label) }
            if (value.isNotBlank()) append(" " + value)
        },
        color = Color(0xFFF0F0F0),
        fontSize = 11.sp,
        lineHeight = 15.sp
    )
}

@Composable
fun AccountScreen(onMenu: () -> Unit, onSearch: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(AppState.displayName) }
    StripedScreen {
        Column(Modifier.fillMaxSize().imePadding()) {
            BATopBar(onMenu, onSearch)
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(horizontal = 34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(32.dp))
                Icon(Icons.Filled.Person, "Perfil", tint = BAColors.MenuText, modifier = Modifier.size(96.dp))
                Spacer(Modifier.height(20.dp))
                Text("PERFIL LOCAL", color = BAColors.MenuText, fontSize = 19.sp)
                Spacer(Modifier.height(24.dp))
                Text("Usuário", color = BAColors.MenuText, modifier = Modifier.fillMaxWidth())
                AccountField(name, { name = it.take(40) }, "Nome de exibição")
                Text("Sem autenticação externa configurada.", color = BAColors.TextDim, modifier = Modifier.padding(vertical = 18.dp))
                TextButton(onClick = { AppState.updateProfile(name); Toast.makeText(context, "Perfil salvo", Toast.LENGTH_SHORT).show() }) { Text("Salvar") }
            }
        }
    }
}

@Composable
private fun AccountField(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    password: Boolean = false,
    readOnly: Boolean = false
) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 40.dp)
            .background(if (readOnly) Color(0xFF101010) else Color(0xFF151419), RoundedCornerShape(4.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) Text(hint, color = Color(0xFFB8B8BD), fontSize = 13.sp)
        BasicTextField(
            value = value, onValueChange = onChange, readOnly = readOnly, singleLine = true,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint },
            textStyle = TextStyle(color = Color(0xFFC9C9CE), fontSize = 13.sp),
            cursorBrush = SolidColor(Color.White),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else KeyboardType.Text)
        )
    }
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
fun SettingsScreen(onMenu: () -> Unit, onSearch: () -> Unit) {
    var confirmClear by remember { mutableStateOf(false) }
    StripedScreen {
        Column(Modifier.fillMaxSize()) {
            BATopBar(onMenu, onSearch)
            Spacer(Modifier.height(10.dp))
            PageTitle("Definições")
            Spacer(Modifier.height(24.dp))
            SwitchRow("Slide automático", AppState.slideAutoPlay, AppState::updateSlideAutoPlay)
            InfoRow("Notificações", "Serviço de notificações não configurado")
            TextButton(onClick = { confirmClear = true }, modifier = Modifier.padding(horizontal = 30.dp)) { Text("Limpar histórico local") }
            if (confirmClear) AlertDialog(
                onDismissRequest = { confirmClear = false },
                title = { Text("Limpar histórico?") },
                text = { Text("O histórico e a lista Continue assistindo serão apagados deste dispositivo.") },
                confirmButton = { TextButton(onClick = { AppState.clearHistory(); confirmClear = false }) { Text("Limpar") } },
                dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancelar") } }
            )
        }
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
