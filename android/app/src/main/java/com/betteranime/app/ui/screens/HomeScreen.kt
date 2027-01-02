package com.betteranime.app.ui.screens

import androidx.compose.foundation.lazy.itemsIndexed
import com.betteranime.app.ui.components.focusRing
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.AppState
import com.betteranime.app.data.ArtCache
import com.betteranime.app.data.HomeCatalog
import com.betteranime.app.ui.components.RemoteArt
import com.betteranime.app.ui.components.ArtworkSkeleton
import com.betteranime.app.data.OnlineRelease
import com.betteranime.app.ui.components.BATopBar
import com.betteranime.app.ui.components.CompactCoverLabel
import com.betteranime.app.ui.components.CatalogPoster
import com.betteranime.app.ui.components.CatalogCover
import com.betteranime.app.data.CatalogRef
import com.betteranime.app.data.WatchEntry
import com.betteranime.app.data.CatalogEpisode
import com.betteranime.app.data.CatalogPlayback
import com.betteranime.app.data.EpisodeArtworkSource
import com.betteranime.app.ui.components.PosterLabel
import com.betteranime.app.ui.components.StripedScreen
import com.betteranime.app.ui.theme.BAColors
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onMenu: () -> Unit,
    onSearch: () -> Unit,
    onOpenRemote: (CatalogRef) -> Unit,
    onResume: (WatchEntry) -> Unit,
    onPlay: (CatalogRef, CatalogEpisode, String) -> Unit,
    onOpenManga: (com.betteranime.app.data.Cloud.MangaCard) -> Unit = {},
    onMangas: () -> Unit = {},
    onReadManga: (com.betteranime.app.data.Cloud.MangaCard) -> Unit = {},
) {
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    // TV: capas no tamanho de app de TV (umas 7 por tela), em vez de 3 por tela como no celular.
    val tvHome = com.betteranime.app.data.Perf.tv
    val posterWidth = if (tvHome) 124.dp else ((screenWidth - 50.dp) / 3f).coerceIn(85.dp, 150.dp)
    val releaseWidth = if (tvHome) 270.dp else ((screenWidth - 30.dp) * 0.77f).coerceIn(190.dp, 360.dp)
    val bannerHeight = ((screenWidth - 30.dp) * 0.565f).coerceIn(130.dp, 260.dp)
    val homeScroll = rememberScrollState()
    var pulling by remember { mutableStateOf(false) }
    var pullTick by remember { mutableIntStateOf(0) }
    StripedScreen {
        Column(Modifier.fillMaxSize()) {
            BATopBar(onMenu, onSearch)
            // Puxar para baixo atualiza lançamentos, populares e banners na hora.
            androidx.compose.material3.pulltorefresh.PullToRefreshBox(
                isRefreshing = pulling, onRefresh = { pulling = true; pullTick++ }, modifier = Modifier.fillMaxSize()
            ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(homeScroll)
                    .navigationBarsPadding()
            ) {
                Spacer(Modifier.height(24.dp))

                // ---------- Banner ----------
                val context = LocalContext.current
                var catalog by remember { mutableStateOf(HomeCatalog.initial(context)) }
                var catalogLoading by remember { mutableStateOf(true) }
                var selectedRelease by remember { mutableStateOf<OnlineRelease?>(null) }
                val onlineBanners = catalog.banners
                val onlinePopular = catalog.popular
                val onlineReleases = catalog.releases
                // Capa de cada lançamento pelo título: um mapa só (antes juntava as listas e procurava em cada card).
                val heroByTitle = remember(onlinePopular, onlineBanners) {
                    (onlineBanners.asReversed() + onlinePopular.asReversed()).associateBy { it.title }
                }
                var refreshEpoch by remember { mutableIntStateOf(0) }
                val homeLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
                LaunchedEffect(Unit) {
                    while (true) {
                        // Em segundo plano não atualiza (antes baixava o catálogo a cada 2 min com o app fechado).
                        if (homeLifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                            try { val fresh = HomeCatalog.refresh(context.applicationContext); if (fresh != catalog) catalog = fresh }
                            finally { catalogLoading = false }
                            refreshEpoch++
                            // Economia de dados: atualiza sozinho a cada 10 min (puxar para baixo continua na hora).
                            delay(if (com.betteranime.app.data.DataSaver.active) 600_000 else 120_000)
                        } else delay(5_000)
                    }
                }
                // Internet voltou: atualiza a tela inicial sozinho.
                var wasOffline by remember { mutableStateOf(false) }
                LaunchedEffect(com.betteranime.app.data.Net.online) {
                    if (!com.betteranime.app.data.Net.online) wasOffline = true
                    else if (wasOffline) { wasOffline = false; pullTick++ }
                }
                LaunchedEffect(pullTick) {
                    if (pullTick == 0) return@LaunchedEffect
                    try {
                        runCatching { HomeCatalog.refresh(context.applicationContext) }.getOrNull()?.let { if (it != catalog) catalog = it }
                        refreshEpoch++
                    } finally { pulling = false; catalogLoading = false }
                }
                LaunchedEffect(catalog.banners, catalog.popular) {
                    ArtCache.prefetch(context.applicationContext, (catalog.banners + catalog.popular).map { it.imageUrl })
                }
                val bannerCount = onlineBanners.size
                val pager = rememberPagerState(pageCount = { bannerCount })
                val slideScope = rememberCoroutineScope()
                // TV: com o controle em cima do banner, ele não passa sozinho e ◀ ▶ trocam o banner.
                var bannerFocused by remember { mutableStateOf(false) }
                LaunchedEffect(pager, AppState.slideAutoPlay, bannerCount) {
                    if (!AppState.slideAutoPlay) return@LaunchedEffect
                    while (true) {
                        delay(4000)
                        // Modo leve: com a tela rolada para baixo (banner fora da vista), não troca o banner à toa.
                        val bannerVisible = !com.betteranime.app.data.Perf.lite || homeScroll.value < 600
                        if (!pager.isScrollInProgress && bannerCount > 1 && !bannerFocused && bannerVisible)
                            pager.animateScrollToPage((pager.currentPage + 1) % bannerCount)
                    }
                }
                if (bannerCount > 0) Box(
                    Modifier
                        .padding(horizontal = 15.dp)
                        .fillMaxWidth()
                        .height(bannerHeight)
                        .background(BAColors.Surface)
                ) {
                    HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                        val remote = onlineBanners.getOrNull(page)
                        Box(
                            Modifier
                                .fillMaxSize()
                                .focusRing(RoundedCornerShape(8.dp), grow = 1.01f)
                                .onFocusChanged { bannerFocused = it.hasFocus }
                                .onPreviewKeyEvent { e ->
                                    if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    val to = when (e.key) {
                                        androidx.compose.ui.input.key.Key.DirectionLeft -> pager.currentPage - 1
                                        androidx.compose.ui.input.key.Key.DirectionRight -> pager.currentPage + 1
                                        else -> return@onPreviewKeyEvent false
                                    }
                                    // No primeiro banner, ◀ vai para o menu; no último, ▶ não sai do banner.
                                    if (to < 0) return@onPreviewKeyEvent false
                                    if (to < bannerCount) slideScope.launch { pager.animateScrollToPage(to) }
                                    true
                                }
                                .clickable {
                                    if (remote != null) onOpenRemote(CatalogRef(remote.title, remote.path, imageUrl = remote.imageUrl))
                                }
                        ) {
                            if (remote != null) {
                                RemoteArt(remote.imageUrl, remote.title, Modifier.fillMaxSize(), skeleton = true)
                            }
                            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, Color(0x9910121A)))))
                        }
                    }
                    Row(
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 12.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.5.dp)
                    ) {
                        (0 until bannerCount).forEach { i ->
                            Box(
                                Modifier
                                    .size(10.dp)
                                    .clickable { slideScope.launch { pager.animateScrollToPage(i) } }
                                    .clip(CircleShape)
                                    .background(
                                        if (i == pager.currentPage) Color(0xFF0A84FF) else Color(0xFF7A7A80)
                                    )
                            )
                        }
                    }
                    PosterLabel(
                        onlineBanners.getOrNull(pager.currentPage)?.title.orEmpty(),
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(start = 95.dp, end = 8.dp, bottom = 4.dp),
                        fontSize = 12.sp
                    )
                } else if (catalogLoading) {
                    ArtworkSkeleton(Modifier.padding(horizontal = 15.dp).fillMaxWidth().height(bannerHeight))
                }

                // ---------- Continue assistindo ----------
                // Recalcula só quando o histórico muda (antes refazia a cada atualização da tela).
                val continuing by remember { androidx.compose.runtime.derivedStateOf {
                    AppState.history.filter { !it.hidden && it.positionMs > 0 && it.positionMs < it.durationMs }.distinctBy { it.ref.path }
                } }
                if (continuing.isNotEmpty()) {
                    if (bannerCount > 0) Spacer(Modifier.height(43.dp))
                    HomeSectionTitle("CONTINUE ASSISTINDO")
                    Spacer(Modifier.height(17.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 15.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(continuing, key = { it.ref.path }) { entry ->
                            ContinueCard(entry, posterWidth,
                                onClick = { onResume(entry) }, onRemove = { AppState.hideContinue(entry) })
                        }
                    }
                }

                // ---------- Continuar lendo (mangás) ----------
                HomeContinueReading(posterWidth, onContinue = onReadManga, onOpen = onOpenManga)

                // ---------- Salas ao vivo (assistir junto) ----------
                LiveRoomsSection(cardWidth = (releaseWidth * 0.86f).coerceIn(200.dp, 320.dp), refreshKey = pullTick)

                // ---------- Lançamentos ----------
                Spacer(Modifier.height(24.dp))
                HomeSectionTitle("LANÇAMENTOS")
                Spacer(Modifier.height(17.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 15.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (onlineReleases.isNotEmpty()) {
                        items(onlineReleases, key = { it.key }, contentType = { "lancamento" }) { rel ->
                            val detailHero = heroByTitle[rel.title]
                            val ref = rel.detailPath?.let { CatalogRef(rel.title, it, imageUrl = detailHero?.imageUrl.orEmpty()) }
                            ReleaseCardContent(
                                title = rel.title, episode = rel.episode, cardWidth = releaseWidth,
                                art = { modifier ->
                                    ReleaseEpisodeArt(rel, ref, modifier, refreshEpoch)
                                },
                                onPlay = { if (ref != null) selectedRelease = rel },
                                onOpenDetail = ref?.let { item -> { onOpenRemote(item) } },
                                playLabel = "Assistir episódio ${rel.episode}",
                                favoriteLabel = ref?.let { if (AppState.isFavorite(it)) "Remover dos favoritos" else "Favoritar" },
                                onFavorite = ref?.let { item -> { AppState.toggleFavorite(item) } }

                            )
                        }
                    } else if (catalogLoading) {
                        items(2) {
                            ArtworkSkeleton(Modifier.width(releaseWidth).aspectRatio(248f / 159f))
                        }
                    }
                }
                selectedRelease?.let { rel ->
                    val path = rel.detailPath
                    if (path != null) {
                        val cover = (onlinePopular + onlineBanners).firstOrNull { it.path == path }?.imageUrl.orEmpty()
                        val ref = CatalogRef(rel.title, path, imageUrl = cover)
                        val episode = CatalogEpisode(rel.episode, "", rel.language, rel.season, rel.episodeId)
                        val availability by androidx.compose.runtime.produceState(com.betteranime.app.data.PlaybackAvailability(emptyList()), ref.path, rel.episode, rel.season, rel.episodeId) {
                            value = CatalogPlayback.inspect(context, ref, rel.episode, rel.season, rel.episodeId)
                        }
                        val authorized = availability.sources.map { it.language }.distinct()
                        val languages = episodeLanguageOptions(rel.language)
                        EpisodeOptionsDialog(
                            onDismiss = { selectedRelease = null },
                            onConfirm = { language, _, _ -> selectedRelease = null; onPlay(ref, episode, language) },
                            languages = languages,
                            authorizedLanguages = authorized,
                            availabilityKnown = availability.verified,
                            ref = ref, episode = episode
                        )
                    }
                }

                // ---------- Favoritos ----------
                if (AppState.favorites.isNotEmpty()) {
                    Spacer(Modifier.height(24.dp))
                    HomeSectionTitle("FAVORITOS")
                    Spacer(Modifier.height(17.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 15.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(AppState.favorites.toList(), key = { it.path }) { ref ->
                            CatalogPoster(ref, onClick = { onOpenRemote(ref) }, cardWidth = posterWidth, skeleton = true)
                        }
                    }
                }

                // ---------- Últimos mangás ----------
                HomeMangaRow(posterWidth, onOpen = onOpenManga, onAll = onMangas)

                // ---------- Mais populares ----------
                Spacer(Modifier.height(24.dp))
                HomeSectionTitle("MAIS POPULARES")
                Spacer(Modifier.height(17.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 15.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (onlinePopular.isNotEmpty()) {
                        // Top 10: os dez primeiros ganham o número da posição no canto da capa.
                        itemsIndexed(onlinePopular, key = { _, it -> it.path }) { i, a ->
                            val ref = CatalogRef(a.title, a.path, imageUrl = a.imageUrl)
                            Box {
                                CatalogPoster(ref, onClick = { onOpenRemote(ref) }, cardWidth = posterWidth, skeleton = true)
                                if (i < 10) Box(Modifier.padding(5.dp).clip(RoundedCornerShape(6.dp))
                                    .background(if (i < 3) Color(0xE6F5C542) else Color(0xCC0D0E16)).padding(horizontal = 7.dp, vertical = 2.dp)) {
                                    Text("#${i + 1}", color = if (i < 3) Color(0xFF231A00) else Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    } else if (catalogLoading) {
                        items(3) {
                            ArtworkSkeleton(Modifier.width(posterWidth).aspectRatio(2f / 3f))
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
            }
        }
    }
}

/** Carrega somente a imagem referente à temporada e ao episódio exibidos. */
@Composable
private fun ReleaseEpisodeArt(release: OnlineRelease, ref: CatalogRef?, modifier: Modifier, refreshEpoch: Int) {
    val context = LocalContext.current
    var image by remember(ref?.path, release.season, release.episode, release.episodeId, release.episodeImageUrl) {
        mutableStateOf(release.episodeImageUrl.ifBlank {
            ref?.let { EpisodeArtworkSource.snapshot(context, it, release.season, release.episode, release.episodeId) }.orEmpty()
        })
    }
    var loading by remember(ref?.path, release.season, release.episode, release.episodeId, release.episodeImageUrl) {
        mutableStateOf(ref != null && image.isBlank())
    }
    LaunchedEffect(ref?.path, release.season, release.episode, release.episodeId, release.episodeImageUrl, refreshEpoch) {
        try {
            if (ref != null && image.isBlank()) {
                loading = true
                image = EpisodeArtworkSource.load(context.applicationContext, ref, release.season, release.episode, release.episodeId)
            }
        } finally { loading = false }
    }
    if (image.isNotBlank()) {
        RemoteArt(image, "${release.title} — Episódio ${release.episode}", modifier, skeleton = true)
    } else if (loading) {
        ArtworkSkeleton(modifier)
    } else if (release.imageUrl.isNotBlank()) {
        RemoteArt(release.imageUrl, "${release.title} — Episódio ${release.episode}", modifier, skeleton = true)
    } else {
        Box(modifier.background(BAColors.Surface), contentAlignment = Alignment.Center) {
            Text("Imagem do episódio indisponível", fontSize = 10.sp, color = BAColors.TextDim)
        }
    }
}

@Composable
private fun ContinueCard(entry: WatchEntry, cardWidth: Dp, onClick: () -> Unit, onRemove: () -> Unit) {
    val progress = (entry.positionMs.toFloat() / entry.durationMs.coerceAtLeast(1)).coerceIn(0f, 1f)
    val label = (if (entry.episode.season > 1) "T${entry.episode.season} • " else "") + "Episódio ${entry.episode.number}"
    CatalogPoster(entry.ref, onClick = onClick, cardWidth = cardWidth, subtitle = label, progress = progress,
        progressDone = AppState.isWatched(entry.ref, entry.episode.number, entry.episode.season),
        extraActions = listOf("Tirar de Continue assistindo" to onRemove))
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ReleaseCardContent(
    title: String, episode: Int, cardWidth: Dp, art: @Composable (Modifier) -> Unit,
    onOpenDetail: (() -> Unit)?, onPlay: () -> Unit, playLabel: String,
    favoriteLabel: String?, onFavorite: (() -> Unit)?
) {
    var menu by remember { mutableStateOf(false) }
    // Dimensionamento pelo cartão, em vez de uma etiqueta de tamanho fixo.
    val titleSize = (cardWidth.value * 0.043f).coerceIn(10f, 14f).sp
    val episodeSize = (cardWidth.value * 0.040f).coerceIn(10f, 13f).sp
    val menuSize = (cardWidth * 0.093f).coerceIn(22.dp, 30.dp)
    Box(
        Modifier
            .width(cardWidth)
            .aspectRatio(248f / 159f)
            .focusRing(RoundedCornerShape(6.dp))
            // TV: segurar OK abre o menu do cartão; o ⋮ não para o controle (um clique por cartão).
            .then(if (com.betteranime.app.data.Perf.tv) Modifier.combinedClickable(enabled = onOpenDetail != null, onClick = onPlay, onLongClick = { menu = true })
                else Modifier.clickable(enabled = onOpenDetail != null, onClick = onPlay))
    ) {
        art(Modifier.matchParentSize())

        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = 4.dp, end = 3.dp)
        ) {
            Box(
                Modifier
                    .size(menuSize)
                    .focusProperties { canFocus = !com.betteranime.app.data.Perf.tv }
                    .background(Color(0xCC202025), RoundedCornerShape(3.dp))
                    .clickable { menu = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.MoreVert, "Mais", tint = Color(0xFFDDDDE2), modifier = Modifier.size(menuSize * 0.78f))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(playLabel) }, enabled = onOpenDetail != null, onClick = { menu = false; onPlay() })
                if (onOpenDetail != null) DropdownMenuItem(text = { Text("Ver detalhes") }, onClick = { menu = false; onOpenDetail() })
                if (favoriteLabel != null && onFavorite != null) DropdownMenuItem(
                    text = { Text(favoriteLabel) },
                    onClick = { menu = false; onFavorite() }
                )
            }
        }

        Column(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 4.dp, bottom = 4.dp)
                .widthIn(max = cardWidth * 0.58f)
                .background(Color(0xBD24242C), RoundedCornerShape(5.dp))
                .padding(horizontal = 5.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                title, color = Color(0xFFEDEDF0), fontSize = titleSize,
                lineHeight = titleSize * 1.18f, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Text(
                "Episódio $episode", color = Color(0xFFD5D5DB), fontSize = episodeSize,
                lineHeight = episodeSize * 1.18f, textAlign = TextAlign.End,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HomeSectionTitle(title: String) {
    Column(Modifier.padding(start = 15.dp)) {
        Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Normal)
        Box(Modifier.padding(top = 3.dp).width(47.dp).height(2.dp).background(BAColors.Underline))
    }
}
