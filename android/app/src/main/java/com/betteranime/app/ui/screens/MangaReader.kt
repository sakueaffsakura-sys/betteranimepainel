package com.betteranime.app.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.AppState
import com.betteranime.app.data.Cloud
import com.betteranime.app.data.MangaImages
import com.betteranime.app.ui.theme.BAColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Escolhas do leitor, guardadas neste aparelho. */
object MangaPrefs {
    var paged by mutableStateOf(false); private set
    var rtl by mutableStateOf(true); private set
    var infinite by mutableStateOf(true); private set
    var autoHide by mutableStateOf(true); private set
    var keepOn by mutableStateOf(true); private set
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        val p = context.getSharedPreferences("manga_reader", Context.MODE_PRIVATE)
        paged = p.getBoolean("paged", false); rtl = p.getBoolean("rtl", true); infinite = p.getBoolean("infinite", true)
        autoHide = p.getBoolean("auto_hide", true); keepOn = p.getBoolean("keep_on", true)
        loaded = true
    }

    fun set(context: Context, paged: Boolean = this.paged, rtl: Boolean = this.rtl, infinite: Boolean = this.infinite,
            autoHide: Boolean = this.autoHide, keepOn: Boolean = this.keepOn) {
        this.paged = paged; this.rtl = rtl; this.infinite = infinite; this.autoHide = autoHide; this.keepOn = keepOn
        context.getSharedPreferences("manga_reader", Context.MODE_PRIVATE).edit()
            .putBoolean("paged", paged).putBoolean("rtl", rtl).putBoolean("infinite", infinite)
            .putBoolean("auto_hide", autoHide).putBoolean("keep_on", keepOn).apply()
    }
}

private class Chap(val data: Cloud.MangaChapter) {
    var reactions by mutableStateOf(data.reactions)
    val comments = CommentsState(data.commentsKey)
}

/** Itens da rolagem: título do capítulo (no modo ∞), fatias das páginas, texto (novel) e o fim do capítulo. */
private sealed class RItem(val key: String, val chap: Int)
private class HeaderItem(chap: Int, val n: String) : RItem("h:$n", chap)
private class PageItem(chap: Int, n: String, val page: Int, val slice: Int, val url: String, val info: MangaImages.Info?) : RItem("p:$n:$page:$slice", chap)
private class TextItem(chap: Int, n: String, val text: String) : RItem("t:$n", chap)
private class EndItem(chap: Int, n: String) : RItem("e:$n", chap)

private val BarBg = Color(0xFF0D0D10)
private val PillBg = Color(0xF21A1A1F)

/**
 * Leitor de mangá (modelo enviado): barra com voltar, obra, "Cap. N", ∞ (próximo capítulo sozinho), salvar,
 * olho (esconder as barras ao rolar) e início; "Ver mais opções"; páginas uma embaixo da outra; barra flutuante
 * embaixo (anterior, lista de capítulos, comentários, modo, próximo); no fim: Anterior/Próximo, voltar para a obra,
 * reações e comentários.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MangaReaderScreen(slug: String, startN: String, startPage: Int, onBack: () -> Unit, onOpenWork: () -> Unit, onHome: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext
    val tv = com.betteranime.app.data.Perf.tv
    remember { MangaPrefs.load(app) }
    val scope = rememberCoroutineScope()
    val chapters = remember { mutableStateListOf<Chap>() }
    val infos = remember { mutableStateMapOf<String, MangaImages.Info>() }
    val failed = remember { mutableStateMapOf<String, Boolean>() }
    var openReq by remember { mutableStateOf(startN to startPage) }
    var retry by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var appending by remember { mutableStateOf(false) }
    var pendingPage by remember { mutableStateOf<Int?>(null) }
    var bars by remember { mutableStateOf(true) }
    var options by remember { mutableStateOf(false) }
    var chapterSheet by remember { mutableStateOf(false) }
    var commentsFor by remember { mutableStateOf<Chap?>(null) }
    var detail by remember { mutableStateOf<Cloud.MangaDetail?>(null) }
    var saved by remember { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var boxWidth by remember { mutableIntStateOf(0) }
    val paged = MangaPrefs.paged
    val infinite = MangaPrefs.infinite && !paged
    val autoHide = MangaPrefs.autoHide && !tv

    val view = LocalView.current
    DisposableEffect(MangaPrefs.keepOn) {
        view.keepScreenOn = MangaPrefs.keepOn
        onDispose { view.keepScreenOn = false }
    }

    // Lista de capítulos e "salvo" (para a folha de capítulos e o marcador).
    LaunchedEffect(slug, AppState.profileId) {
        runCatching { Cloud.manga(slug, AppState.profileId) }.onSuccess { (d, l) -> detail = d; saved = l?.saved == true; MangaRepo.cards[slug] = d.card }
    }

    fun storeInfo(url: String) {
        if (infos.containsKey(url)) return
        MangaRepo.scope.launch {
            val i = MangaImages.info(app, url)
            withContext(Dispatchers.Main) { if (i != null) { infos[url] = i; failed.remove(url) } else failed[url] = true }
        }
    }

    LaunchedEffect(openReq, retry) {
        val (n, page) = openReq
        loading = true; error = null; scale = 1f; offsetX = 0f
        runCatching { Cloud.mangaChapter(slug, n) }
            .onSuccess { d ->
                chapters.clear(); chapters.add(Chap(d)); MangaRepo.cards[slug] = d.manga
                pendingPage = page.coerceIn(0, (d.pages.size - 1).coerceAtLeast(0))
                d.pages.drop((page - 1).coerceAtLeast(0)).take(6).forEach { storeInfo(it) }
            }
            .onFailure { error = when {
                it is java.io.IOException -> "Sem conexão. Toque para tentar de novo."
                (it as? Cloud.CloudError)?.status == 404 -> "Este capítulo não está disponível."
                else -> "Não foi possível abrir o capítulo. Toque para tentar de novo."
            } }
        loading = false
    }

    val items by remember {
        derivedStateOf {
            buildList {
                chapters.forEachIndexed { ci, c ->
                    val n = c.data.n
                    if (ci > 0) add(HeaderItem(ci, n))
                    if (c.data.pages.isEmpty()) add(TextItem(ci, n, c.data.text))
                    c.data.pages.forEachIndexed { pi, url ->
                        val info = infos[url]
                        if (info == null) add(PageItem(ci, n, pi, 0, url, null))
                        else for (s in 0 until info.slices) add(PageItem(ci, n, pi, s, url, info))
                    }
                    add(EndItem(ci, n))
                }
            }
        }
    }
    val list = rememberLazyListState()
    val pager = rememberPagerState { (chapters.firstOrNull()?.data?.pages?.size ?: 0) + 1 }

    // Capítulo e página que estão na tela.
    val position by remember {
        derivedStateOf {
            if (MangaPrefs.paged) 0 to pager.currentPage
            else when (val it = items.getOrNull(list.firstVisibleItemIndex)) {
                is PageItem -> it.chap to it.page
                is EndItem -> it.chap to ((chapters.getOrNull(it.chap)?.data?.pages?.size ?: 1) - 1).coerceAtLeast(0)
                null -> 0 to 0
                else -> it.chap to 0
            }
        }
    }
    val current = chapters.getOrNull(position.first)

    // Vai para a página onde parou (depois de abrir o capítulo).
    LaunchedEffect(pendingPage, items.size, paged) {
        val p = pendingPage ?: return@LaunchedEffect
        if (chapters.isEmpty()) return@LaunchedEffect
        if (paged) pager.scrollToPage(p.coerceIn(0, (pager.pageCount - 1).coerceAtLeast(0)))
        else {
            val i = items.indexOfFirst { it is PageItem && it.chap == 0 && it.page == p && it.slice == 0 }
            list.scrollToItem(if (p == 0) 0 else i.coerceAtLeast(0))
        }
        pendingPage = null
    }

    // Baixa as páginas perto da que está na tela (duas antes, oito depois).
    LaunchedEffect(Unit) {
        snapshotFlow { position }.distinctUntilChanged().collectLatest { (ci, pi) ->
            val c = chapters.getOrNull(ci) ?: return@collectLatest
            c.data.pages.drop((pi - 2).coerceAtLeast(0)).take(10).forEach { storeInfo(it) }
            if (pi >= c.data.pages.size - 4) chapters.getOrNull(ci + 1)?.data?.pages?.take(3)?.forEach { storeInfo(it) }
        }
    }

    // Grava onde parou (capítulo e página) um pouco depois de parar de rolar.
    LaunchedEffect(current?.data?.n, position.second) {
        val c = current ?: return@LaunchedEffect
        delay(1800)
        val page = position.second
        MangaRepo.markReading(c.data.manga, c.data.n, page)
        val profile = AppState.profileId
        MangaRepo.scope.launch { runCatching { Cloud.mangaProgress(profile, slug, c.data.n, page) } }
    }

    // Modo ∞: chegando no fim, o próximo capítulo entra embaixo.
    LaunchedEffect(infinite) {
        if (!infinite) return@LaunchedEffect
        snapshotFlow { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= list.layoutInfo.totalItemsCount - 3 }
            .distinctUntilChanged().collect { near ->
                val last = chapters.lastOrNull() ?: return@collect
                val next = last.data.next ?: return@collect
                if (!near || appending || loading || chapters.size > 12) return@collect
                appending = true
                runCatching { Cloud.mangaChapter(slug, next) }.onSuccess { d ->
                    if (chapters.none { it.data.n == d.n }) chapters.add(Chap(d))
                    d.pages.take(4).forEach { storeInfo(it) }
                }
                appending = false
            }
    }

    // Esconde as barras ao rolar para baixo e mostra ao rolar para cima.
    val hideOnScroll = remember(autoHide) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (autoHide && !options) { if (available.y < -6f) bars = false else if (available.y > 10f) bars = true }
                return Offset.Zero
            }
        }
    }

    fun openChapter(n: String) { options = false; chapterSheet = false; openReq = n to 0 }
    fun goNext() {
        val c = current ?: return
        val next = c.data.next ?: return
        val i = items.indexOfFirst { it is HeaderItem && it.n == next }
        if (!paged && i >= 0) scope.launch { list.animateScrollToItem(i) } else openChapter(next)
    }
    fun goPrev() { current?.data?.prev?.let { openChapter(it) } }
    fun react(c: Chap, r: String) {
        val old = c.reactions
        val mine = if (old.mine == r) null else r
        fun adj(k: String) = old.count(k) + (if (k == mine) 1 else 0) - (if (k == old.mine) 1 else 0)
        c.reactions = Cloud.MangaReactions(adj("like"), adj("love"), adj("fire"), adj("dislike"),
            old.total + (if (mine != null) 1 else 0) - (if (old.mine != null) 1 else 0), mine)
        scope.launch { runCatching { Cloud.mangaReact(slug, c.data.n, r) }.onSuccess { c.reactions = it }.onFailure { c.reactions = old } }
    }

    val density = LocalDensity.current
    val conf = LocalConfiguration.current
    val screenW = with(density) { conf.screenWidthDp.dp.roundToPx() }
    val screenH = with(density) { conf.screenHeightDp.dp.roundToPx() }
    val listFocus = remember { FocusRequester() }
    LaunchedEffect(tv, loading) { if (tv && !loading) runCatching { listFocus.requestFocus() } }

    Box(Modifier.fillMaxSize().background(Color.Black).onSizeChanged { boxWidth = it.width }) {
        when {
            loading && chapters.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            error != null && chapters.isEmpty() -> Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(error!!, color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.clickable { retry++ }.padding(12.dp))
                Text("Voltar", color = BAColors.AccentLight, fontSize = 15.sp, modifier = Modifier.clickable(onClick = onBack).padding(12.dp))
            }
            paged -> {
                val c = chapters.first()
                HorizontalPager(pager, Modifier.fillMaxSize(), reverseLayout = MangaPrefs.rtl, beyondViewportPageCount = 1,
                    userScrollEnabled = scale == 1f, key = { it }) { i ->
                    if (i < c.data.pages.size) {
                        val url = c.data.pages[i]
                        LaunchedEffect(url) { storeInfo(url) }
                        val active = pager.currentPage == i
                        // Toques: bordas viram a página; meio mostra/esconde as barras; dois toques ampliam.
                        PagedImage(infos[url], failed[url] == true, screenW, screenH, onRetry = { failed.remove(url); storeInfo(url) },
                            scale = if (active) scale else 1f, offsetX = if (active) offsetX else 0f,
                            modifier = Modifier.pointerInput(MangaPrefs.rtl) {
                                detectTapGestures(
                                    onTap = { o ->
                                        val w = size.width
                                        val forward = if (MangaPrefs.rtl) o.x < w * 0.3f else o.x > w * 0.7f
                                        val back = if (MangaPrefs.rtl) o.x > w * 0.7f else o.x < w * 0.3f
                                        when {
                                            scale > 1f -> bars = !bars
                                            forward -> scope.launch { pager.animateScrollToPage((pager.currentPage + 1).coerceAtMost(pager.pageCount - 1)) }
                                            back -> scope.launch { pager.animateScrollToPage((pager.currentPage - 1).coerceAtLeast(0)) }
                                            else -> bars = !bars
                                        }
                                    },
                                    onDoubleTap = { if (scale > 1f) { scale = 1f; offsetX = 0f } else scale = 2f },
                                )
                            }.then(if (active && scale > 1f) Modifier.pointerInput(scale) {
                                detectDragGestures { ch, drag -> ch.consume(); val max = boxWidth * (scale - 1f) / 2f; offsetX = (offsetX + drag.x).coerceIn(-max, max) }
                            } else Modifier))
                    } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(top = 96.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        EndOfChapter(c, onPrev = ::goPrev, onNext = ::goNext, onWork = onOpenWork, onReact = { r -> react(c, r) },
                            onComments = { commentsFor = c })
                    }
                }
            }
            else -> {
                val topPad = with(density) { (androidx.compose.foundation.layout.WindowInsets.statusBars.getTop(this)).toDp() } + 100.dp
                LazyColumn(
                    state = list,
                    modifier = Modifier.fillMaxSize()
                        .nestedScroll(hideOnScroll)
                        .pointerInput(Unit) {
                            // Dois dedos: zoom. Com zoom, um dedo também arrasta para os lados (a rolagem continua normal).
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                do {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val pressed = event.changes.count { it.pressed }
                                    if (pressed >= 2) {
                                        scale = (scale * event.calculateZoom()).coerceIn(1f, 3f)
                                        val max = boxWidth * (scale - 1f) / 2f
                                        offsetX = (offsetX + event.calculatePan().x).coerceIn(-max, max)
                                        event.changes.forEach { it.consume() }
                                    } else if (scale > 1f) {
                                        val max = boxWidth * (scale - 1f) / 2f
                                        offsetX = (offsetX + event.calculatePan().x).coerceIn(-max, max)
                                    }
                                } while (event.changes.any { it.pressed })
                                if (scale < 1.05f) { scale = 1f; offsetX = 0f }
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { bars = !bars; if (!bars) options = false },
                                onDoubleTap = { if (scale > 1f) { scale = 1f; offsetX = 0f } else scale = 2f })
                        }
                        .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offsetX }
                        .focusRequester(listFocus).focusable()
                        .onPreviewKeyEvent { e ->
                            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (e.key) {
                                Key.DirectionDown -> { scope.launch { list.animateScrollBy(screenH * 0.7f) }; true }
                                Key.DirectionUp -> if (list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0) false
                                    else { scope.launch { list.animateScrollBy(-screenH * 0.7f) }; true }
                                Key.DirectionRight -> { goNext(); true }
                                Key.DirectionLeft -> { goPrev(); true }
                                else -> false
                            }
                        },
                    contentPadding = PaddingValues(top = topPad, bottom = 120.dp),
                ) {
                    items(items, key = { it.key }, contentType = { it::class.simpleName }) { item ->
                        when (item) {
                            is HeaderItem -> Column(Modifier.fillMaxWidth().padding(vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.width(60.dp).height(2.dp).background(MangaAccent))
                                Text("Capítulo ${item.n}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                            }
                            is PageItem -> {
                                val info = item.info
                                if (info == null) {
                                    LaunchedEffect(item.url) { storeInfo(item.url) }
                                    Box(Modifier.fillMaxWidth().aspectRatio(0.68f).background(Color(0xFF0B0B0E))
                                        .then(if (failed[item.url] == true) Modifier.clickable { failed.remove(item.url); storeInfo(item.url) } else Modifier),
                                        contentAlignment = Alignment.Center) {
                                        if (failed[item.url] == true) Text("Página ${item.page + 1} não carregou.\nToque para tentar de novo.",
                                            color = BAColors.TextDim, fontSize = 13.sp, textAlign = TextAlign.Center)
                                        else CircularProgressIndicator(Modifier.size(26.dp), color = Color(0x88FFFFFF), strokeWidth = 2.dp)
                                    }
                                } else PageSlice(info, item.slice, screenW)
                            }
                            is TextItem -> Text(remember(item.text) { htmlText(item.text) }, color = Color(0xFFE8E8EC), fontSize = 17.sp, lineHeight = 27.sp,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp))
                            is EndItem -> {
                                val c = chapters.getOrNull(item.chap)
                                if (c != null) {
                                    val last = item.chap == chapters.lastIndex
                                    EndOfChapter(c, onPrev = { c.data.prev?.let { openChapter(it) } },
                                        onNext = { c.data.next?.let { n -> val i = items.indexOfFirst { it is HeaderItem && it.n == n }
                                            if (i >= 0) scope.launch { list.animateScrollToItem(i) } else openChapter(n) } },
                                        onWork = onOpenWork, onReact = { r -> react(c, r) },
                                        onComments = if (infinite || chapters.size > 1) ({ commentsFor = c }) else null,
                                        loadingNext = infinite && last && c.data.next != null)
                                }
                            }
                        }
                    }
                    // Comentários logo abaixo do fim do capítulo (sem o modo ∞).
                    val only = chapters.singleOrNull()
                    if (!infinite && only != null) {
                        item(key = "comments-title") {
                            LaunchedEffect(only) { only.comments.loadIfNeeded() }
                            Text("Comentários", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 10.dp))
                        }
                        commentItems(only.comments, onSend = { scope.launch { only.comments.post() } },
                            onDelete = { c -> scope.launch { only.comments.delete(c) } }, onLike = { c -> scope.launch { only.comments.like(c) } })
                    }
                }
            }
        }

        // ---------- Barra de cima ----------
        AnimatedVisibility(bars || chapters.isEmpty(), enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)) {
            Column(Modifier.fillMaxWidth().background(BarBg).statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Voltar", tint = Color.White, modifier = Modifier.size(30.dp)) }
                    IconButton(onClick = onOpenWork) { Icon(Icons.AutoMirrored.Outlined.MenuBook, "Ver a obra", tint = Color.White) }
                    Text(current?.let { "Cap. ${it.data.n}" } ?: "Cap. $startN", color = MangaAccent, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, modifier = Modifier.padding(start = 4.dp).weight(1f).clickable { chapterSheet = true })
                    IconButton(onClick = { MangaPrefs.set(app, infinite = !MangaPrefs.infinite) }) {
                        Icon(Icons.Filled.AllInclusive, "Próximo capítulo sozinho", tint = if (infinite) MangaAccent else Color.White)
                    }
                    IconButton(onClick = {
                        val d = detail ?: return@IconButton
                        val on = !saved; saved = on; MangaRepo.setSaved(d.card, on)
                        scope.launch { runCatching { Cloud.mangaSave(AppState.profileId, slug, on) }.onFailure { saved = !on; MangaRepo.setSaved(d.card, !on) } }
                    }) { Icon(if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder, "Salvar", tint = if (saved) MangaAccent else Color.White) }
                    IconButton(onClick = { MangaPrefs.set(app, autoHide = !MangaPrefs.autoHide) }) {
                        Icon(if (MangaPrefs.autoHide) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, "Esconder as barras ao rolar",
                            tint = if (MangaPrefs.autoHide) MangaAccent else Color.White)
                    }
                    IconButton(onClick = onHome) { Icon(Icons.Outlined.Home, "Início", tint = Color.White) }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF1E1E24)))
                Row(Modifier.fillMaxWidth().clickable { options = !options }.padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.MoreHoriz, null, tint = BAColors.IconGrey, modifier = Modifier.size(20.dp))
                    Text("  Ver mais opções  ", color = BAColors.IconGrey, fontSize = 15.sp)
                    Icon(if (options) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = BAColors.IconGrey, modifier = Modifier.size(20.dp))
                }
                AnimatedVisibility(options, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    ReaderOptions(app, onMode = { toPaged -> if (toPaged != MangaPrefs.paged) { val p = position.second; MangaPrefs.set(app, paged = toPaged); pendingPage = p } })
                }
            }
        }

        // ---------- Barra flutuante de baixo ----------
        AnimatedVisibility(bars && chapters.isNotEmpty(), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)) {
            Row(Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 14.dp).fillMaxWidth().widthIn(max = 520.dp)
                .height(62.dp).clip(RoundedCornerShape(31.dp)).background(PillBg).border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(31.dp)),
                horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                val c = current
                IconButton(onClick = ::goPrev, enabled = c?.data?.prev != null) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Capítulo anterior", tint = Color.White,
                        modifier = Modifier.size(30.dp).alpha(if (c?.data?.prev != null) 1f else 0.3f))
                }
                Row(Modifier.clip(RoundedCornerShape(20.dp)).clickable { chapterSheet = true }.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Outlined.FormatListBulleted, "Capítulos", tint = Color.White)
                    Text("  Cap. ${c?.data?.n ?: startN}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                }
                IconButton(onClick = { commentsFor = c }) { Icon(Icons.Outlined.ChatBubbleOutline, "Comentários", tint = Color.White) }
                IconButton(onClick = {
                    val p = position.second
                    MangaPrefs.set(app, paged = !MangaPrefs.paged)
                    pendingPage = p
                    android.widget.Toast.makeText(context, if (MangaPrefs.paged) "Modo páginas" else "Modo rolagem", android.widget.Toast.LENGTH_SHORT).show()
                }) { Icon(Icons.Outlined.Layers, "Trocar modo de leitura", tint = Color.White) }
                IconButton(onClick = ::goNext, enabled = c?.data?.next != null) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Próximo capítulo", tint = Color.White,
                        modifier = Modifier.size(30.dp).alpha(if (c?.data?.next != null) 1f else 0.3f))
                }
            }
        }
    }

    // ---------- Lista de capítulos ----------
    if (chapterSheet) ModalBottomSheet(onDismissRequest = { chapterSheet = false }, containerColor = Color(0xFF131318)) {
        val all = detail?.chapters.orEmpty()
        val now = current?.data?.n
        val sheetList = rememberLazyListState(initialFirstVisibleItemIndex = all.indexOfFirst { it.n == now }.coerceAtLeast(0))
        Text(detail?.card?.title.orEmpty(), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 8.dp))
        if (all.isEmpty()) Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp), state = sheetList, contentPadding = PaddingValues(bottom = 24.dp)) {
            items(all, key = { it.n }) { ch ->
                val on = ch.n == now
                Row(Modifier.fillMaxWidth().clickable { openChapter(ch.n) }.background(if (on) Color(0xFF1C2340) else Color.Transparent)
                    .padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Capítulo ${ch.n}", color = if (on) MangaAccent else Color.White, fontSize = 15.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
                    if (ch.title.isNotBlank()) Text(ch.title, color = BAColors.TextDim, fontSize = 12.sp, maxLines = 1,
                        modifier = Modifier.widthIn(max = 180.dp))
                }
            }
        }
    }

    // ---------- Comentários ----------
    commentsFor?.let { c ->
        ModalBottomSheet(onDismissRequest = { commentsFor = null }, containerColor = Color(0xFF131318)) {
            LaunchedEffect(c) { c.comments.loadIfNeeded() }
            Text("Comentários · Cap. ${c.data.n}", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp).padding(horizontal = 12.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                commentItems(c.comments, onSend = { scope.launch { c.comments.post() } },
                    onDelete = { x -> scope.launch { c.comments.delete(x) } }, onLike = { x -> scope.launch { c.comments.like(x) } })
                if (c.comments.loading && c.comments.comments.isEmpty()) item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                    }
                }
            }
        }
    }
}

private fun htmlText(s: String): String = androidx.core.text.HtmlCompat.fromHtml(s.replace("\n", "<br>"), androidx.core.text.HtmlCompat.FROM_HTML_MODE_LEGACY)
    .toString().replace(Regex("\n{3,}"), "\n\n").trim()

/** Uma fatia de página (as páginas compridas viram várias fatias, uma embaixo da outra, sem espaço entre elas). */
@Composable
private fun PageSlice(info: MangaImages.Info, index: Int, screenW: Int) {
    var bitmap by remember(info.file.path, index, screenW) { mutableStateOf(MangaImages.peek(MangaImages.sliceKey(info, index, screenW))) }
    LaunchedEffect(info.file.path, index, screenW) { if (bitmap == null) bitmap = MangaImages.slice(info, index, screenW) }
    val aspect = info.width.toFloat() / info.sliceHeight(index).coerceAtLeast(1)
    Box(Modifier.fillMaxWidth().aspectRatio(aspect).background(Color(0xFF0B0B0E))) {
        bitmap?.let { b -> Image(remember(b) { b.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
    }
}

/** Página inteira na tela (modo Páginas). */
@Composable
private fun PagedImage(info: MangaImages.Info?, failed: Boolean, screenW: Int, screenH: Int, onRetry: () -> Unit, scale: Float, offsetX: Float,
                       modifier: Modifier = Modifier) {
    var bitmap by remember(info?.file?.path) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(info?.file?.path) { if (info != null) bitmap = MangaImages.fit(info, screenW, screenH) }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val b = bitmap
        when {
            b != null -> Image(remember(b) { b.asImageBitmap() }, null, Modifier.fillMaxSize()
                .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offsetX }, contentScale = ContentScale.Fit)
            failed -> Text("A página não carregou.\nToque para tentar de novo.", color = BAColors.TextDim, fontSize = 13.sp,
                textAlign = TextAlign.Center, modifier = Modifier.clickable(onClick = onRetry).padding(20.dp))
            else -> CircularProgressIndicator(Modifier.size(28.dp), color = Color(0x88FFFFFF), strokeWidth = 2.dp)
        }
    }
}

@Composable
private fun EndOfChapter(c: Chap, onPrev: () -> Unit, onNext: () -> Unit, onWork: () -> Unit, onReact: (String) -> Unit,
                         onComments: (() -> Unit)?, loadingNext: Boolean = false) {
    Column(Modifier.fillMaxWidth().widthIn(max = 560.dp).padding(horizontal = 16.dp, vertical = 24.dp)) {
        Row(Modifier.fillMaxWidth()) {
            val hasPrev = c.data.prev != null
            Row(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF17171B))
                .then(if (hasPrev) Modifier.clickable(onClick = onPrev) else Modifier).alpha(if (hasPrev) 1f else 0.45f),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = BAColors.IconGrey)
                Text(" Anterior", color = BAColors.IconGrey, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.width(12.dp))
            val hasNext = c.data.next != null
            Row(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(12.dp)).background(if (hasNext) MangaAccent else Color(0xFF17171B))
                .then(if (hasNext) Modifier.clickable(onClick = onNext) else Modifier),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text(if (hasNext) "Próximo " else "Último capítulo", color = if (hasNext) Color.White else BAColors.TextDim, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                if (hasNext) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White)
            }
        }
        Text("Voltar para a obra", color = BAColors.TextDim, fontSize = 16.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 22.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onWork).padding(10.dp))
        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Reações", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("${c.reactions.total} total", color = BAColors.TextDim, fontSize = 15.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("like" to "👍", "love" to "❤️", "fire" to "🔥", "dislike" to "👎").forEach { (k, emoji) ->
                val mine = c.reactions.mine == k
                Column(Modifier.weight(1f).height(86.dp).clip(RoundedCornerShape(16.dp)).background(if (mine) Color(0xFF1C2340) else Color(0xFF17171B))
                    .border(1.dp, if (mine) MangaAccent else Color(0xFF26262C), RoundedCornerShape(16.dp)).clickable { onReact(k) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(emoji, fontSize = 26.sp)
                    Text(c.reactions.count(k).toString(), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (onComments != null) Row(Modifier.fillMaxWidth().padding(top = 16.dp).height(48.dp).clip(RoundedCornerShape(12.dp))
            .border(1.dp, Color(0xFF2A2A31), RoundedCornerShape(12.dp)).clickable(onClick = onComments),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.ChatBubbleOutline, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Text("  Comentários do capítulo", color = Color.White, fontSize = 15.sp)
        }
        if (loadingNext) Box(Modifier.fillMaxWidth().padding(top = 24.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(22.dp), color = Color(0x88FFFFFF), strokeWidth = 2.dp)
        }
    }
}

@Composable
private fun ReaderOptions(app: Context, onMode: (Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color(0xFF111115)).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("Modo de leitura", color = BAColors.TextSecondary, fontSize = 13.sp)
        Row(Modifier.padding(top = 6.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Seg("Rolagem", !MangaPrefs.paged) { onMode(false) }
            Seg("Páginas", MangaPrefs.paged) { onMode(true) }
        }
        if (MangaPrefs.paged) {
            Text("Direção das páginas", color = BAColors.TextSecondary, fontSize = 13.sp)
            Row(Modifier.padding(top = 6.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Seg("Direita → esquerda", MangaPrefs.rtl) { MangaPrefs.set(app, rtl = true) }
                Seg("Esquerda → direita", !MangaPrefs.rtl) { MangaPrefs.set(app, rtl = false) }
            }
        }
        SwitchRow("Próximo capítulo sozinho (∞)", MangaPrefs.infinite) { MangaPrefs.set(app, infinite = it) }
        SwitchRow("Esconder as barras ao rolar", MangaPrefs.autoHide) { MangaPrefs.set(app, autoHide = it) }
        SwitchRow("Manter a tela ligada", MangaPrefs.keepOn) { MangaPrefs.set(app, keepOn = it) }
        Text("Dica: toque duas vezes na página (ou use dois dedos) para ampliar.", color = BAColors.TextDim, fontSize = 12.sp,
            modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Seg(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(label, color = Color.White, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected) MangaAccent else Color(0xFF22222A))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp))
}

@Composable
private fun SwitchRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(on, onChange, colors = SwitchDefaults.colors(checkedTrackColor = MangaAccent, checkedThumbColor = Color.White))
    }
}
