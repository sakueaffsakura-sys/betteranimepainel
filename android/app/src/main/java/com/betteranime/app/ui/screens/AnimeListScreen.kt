package com.betteranime.app.ui.screens

import androidx.compose.runtime.rememberUpdatedState

import androidx.compose.runtime.snapshotFlow

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.CatalogRef
import com.betteranime.app.data.CatalogListApiSource
import com.betteranime.app.ui.components.ArtworkSkeleton
import com.betteranime.app.data.HomeCatalog
import com.betteranime.app.data.ScheduleSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import com.betteranime.app.ui.components.BATopBar
import com.betteranime.app.ui.components.CatalogPoster
import com.betteranime.app.ui.components.StripedScreen
import com.betteranime.app.ui.theme.BAColors

private val letters = listOf("#") + ('A'..'Z').map { it.toString() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnimeListScreen(onMenu: () -> Unit, onSearch: () -> Unit, onOpenAnime: (CatalogRef) -> Unit, films: Boolean = false) {
    var letter by remember { mutableStateOf<String?>(null) }
    var genre by remember { mutableStateOf<String?>(null) }
    var showGenres by remember { mutableStateOf(false) }

    val context = LocalContext.current
    var local by remember(films) { mutableStateOf(if (films) emptyList() else HomeCatalog.entries(context)) }
    // Paginação recomeça ao trocar o gênero: o filtro de gênero é feito pela API.
    var remotePages by remember(films, genre) { mutableStateOf<Map<Int, List<CatalogRef>>>(emptyMap()) }
    var page by remember(films, genre) { mutableStateOf(1) }
    var nextPage by remember(films, genre) { mutableStateOf<Int?>(null) }
    var retry by remember(films, genre) { mutableStateOf(0) }
    var loading by remember(films, genre) { mutableStateOf(true) }
    var failure by remember(films, genre) { mutableStateOf<String?>(null) }
    var incomplete by remember(films, genre) { mutableStateOf(false) }
    // Lista oficial de gêneros da API (vem junto de qualquer página).
    var apiGenres by remember(films) { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(films) {
        if (!films) {
            HomeCatalog.refresh(context.applicationContext)
            local = HomeCatalog.entries(context)
        }
    }
    LaunchedEffect(films) {
        if (!films) {
            ScheduleSource.load(context.applicationContext)
            local = HomeCatalog.entries(context)
        }
    }
    LaunchedEffect(films, genre, page, retry) {
        loading = true
        failure = null
        val result = CatalogListApiSource.load(context.applicationContext, films, page, genre)
        if (result.genres.isNotEmpty() && result.genres != apiGenres) apiGenres = result.genres
        if (result.failure != null) {
            failure = result.failure
        } else {
            remotePages = remotePages + (page to result.items.map { it.ref })
            nextPage = result.nextPage
            incomplete = result.incomplete
        }
        loading = false
    }
    // Ordem estável: páginas na ordem em que chegam (novas vão para o fim, nada "pula" de lugar
    // enquanto a pessoa rola); obras só do cache local entram depois das da API.
    // Com gênero escolhido, só entram obras que a API devolveu para ele (o cache local não sabe gênero).
    val entries = remember(remotePages, local, genre) {
        (remotePages.toSortedMap().values.flatten() + (if (genre == null) local else emptyList())).groupBy { it.path }.values.map { refs ->
            val first = refs.first()
            first.copy(imageUrl = refs.firstOrNull { it.title == first.title && it.imageUrl.isNotBlank() }?.imageUrl.orEmpty())
        }
    }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    // Páginas carregadas seguidas sem nenhum item novo no filtro atual: evita baixar o catálogo inteiro
    // quando a letra/gênero escolhido quase não tem obras.
    var emptyStreak by remember(films, letter, genre) { mutableStateOf(0) }
    var lastFilteredCount by remember(films, letter, genre) { mutableStateOf(0) }
    val genres = apiGenres
    val list = entries.filter { a ->
        when (letter) {
            null -> true
            "#" -> a.title.firstOrNull()?.isLetter() != true
            else -> a.title.firstOrNull()?.uppercase() == letter
        }
    }
    // Filmes são poucos (~17 páginas): com uma letra escolhida, carrega tudo para o resultado ficar completo.
    val loadAllForLetter = films && letter != null

    StripedScreen {
        Column(Modifier.fillMaxSize()) {
            BATopBar(onMenu, onSearch)
            if (films) Text("FILMES", color = Color.White, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            // Carregamento infinito: ao chegar a ~3 fileiras do fim, busca a próxima página sozinho.
            val currentList = rememberUpdatedState(list)
            LaunchedEffect(gridState, films, genre, loadAllForLetter) {
                // Reemite após cada página: se a tela continua perto do fim, carrega a seguinte.
                snapshotFlow {
                    val info = gridState.layoutInfo
                    val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                    (loadAllForLetter || last >= info.totalItemsCount - 7) && !loading && failure == null && nextPage != null &&
                        (loadAllForLetter || emptyStreak < 6)
                }.collect { shouldLoad -> if (shouldLoad) nextPage?.let { page = it; loading = true } }
            }
            LaunchedEffect(remotePages.size) {
                // Conta páginas que não trouxeram nada para o filtro ativo.
                emptyStreak = if (letter == null && genre == null) 0
                    else if (currentList.value.size == lastFilteredCount) emptyStreak + 1 else 0
                lastFilteredCount = currentList.value.size
            }
            // TV: capas do tamanho das da Netflix (umas 6 por linha). Antes eram só 2 por linha e cada capa ocupava meia tela.
            val tvGrid = com.betteranime.app.data.Perf.tv
            LazyVerticalGrid(
                columns = if (tvGrid) GridCells.Adaptive(128.dp) else GridCells.Fixed(2),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 9.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // alfabeto
                item(span = { GridItemSpan(maxLineSpan) }) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(9.5.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(9.5.dp),
                        maxItemsInEachRow = 8
                    ) {
                        letters.forEach { l ->
                            Box(
                                Modifier
                                    .size(28.dp)
                                    .background(
                                        if (letter == l) Color(0xFF2B4BD0) else BAColors.Accent
                                    )
                                    .clickable { letter = if (letter == l) null else l },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(l, color = Color.White, fontSize = 18.sp)
                            }
                        }
                    }
                }
                // pesquisa por gênero
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        Modifier
                            .padding(top = 10.dp, bottom = 4.dp)
                            .fillMaxWidth()
                            .height(33.dp)
                            .background(BAColors.Accent, RoundedCornerShape(2.dp))
                            .clickable { showGenres = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (genre == null) "PESQUISA POR GÊNERO" else "GÊNERO: ${genre!!.uppercase()}",
                            color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium
                        )
                    }
                }
                if (list.isEmpty() && !loading && failure == null && !incomplete && nextPage == null) item(span = { GridItemSpan(maxLineSpan) }) { Text("Nenhuma obra disponível.", color = BAColors.TextDim) }
                items(list, key = { it.path }) { anime ->
                    CatalogPoster(anime, onClick = { onOpenAnime(anime) }, expand = true)
                }
                if (loading) {
                    items(if (tvGrid) 6 else 2) { ArtworkSkeleton(Modifier.fillMaxWidth().aspectRatio(103f / 160f)) }
                } else {
                    if (failure != null || incomplete) item(span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            Text(failure ?: "Algumas obras não puderam ser verificadas.", color = BAColors.TextDim)
                            TextButton(onClick = { retry++ }) { Text("Tentar novamente") }
                        }
                    }
                    // O botão só aparece se o filtro passou várias páginas sem resultado novo.
                    if (failure == null && nextPage != null && emptyStreak >= 6) item(span = { GridItemSpan(maxLineSpan) }) {
                        TextButton(onClick = { emptyStreak = 0; nextPage?.let { page = it; loading = true } }, modifier = Modifier.fillMaxWidth()) {
                            Text("Continuar procurando para o filtro")
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Spacer(Modifier.navigationBarsPadding().height(1.dp))
                }
            }
        }
    }

    if (showGenres) {
        AlertDialog(
            onDismissRequest = { showGenres = false },
            confirmButton = { TextButton(onClick = { genre = null; showGenres = false }) { Text("Limpar") } },
            title = { Text("Gênero") },
            text = {
                // Rolável: são 24 gêneros.
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                    if (genres.isEmpty()) Text("Carregando gêneros…", color = BAColors.TextDim)
                    genres.forEach { g ->
                        Text(
                            g, color = Color.White, fontSize = 18.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { genre = g; showGenres = false }
                                .padding(vertical = 10.dp)
                        )
                    }
                }
            }
        )
    }
}
