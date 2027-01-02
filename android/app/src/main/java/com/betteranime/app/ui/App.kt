package com.betteranime.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.statusBars
import com.betteranime.app.data.AppState
import com.betteranime.app.data.CatalogRef
import com.betteranime.app.ui.screens.AuthFlow
import com.betteranime.app.ui.screens.SplashScreen
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.delay
import com.betteranime.app.ui.screens.LibraryScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.width
import com.betteranime.app.ui.screens.AccountScreen
import com.betteranime.app.ui.screens.AnimeListScreen
import com.betteranime.app.ui.screens.CalendarScreen
import com.betteranime.app.ui.screens.CatalogPlayerScreen
import com.betteranime.app.ui.screens.OnlineDetailScreen
import com.betteranime.app.ui.screens.DrawerContent
import com.betteranime.app.ui.screens.HistoryScreen
import com.betteranime.app.ui.screens.HomeScreen
import com.betteranime.app.ui.screens.SearchScreen
import com.betteranime.app.ui.screens.SeasonScreen
import com.betteranime.app.ui.screens.SettingsScreen
import com.betteranime.app.ui.screens.DownloadsScreen
import com.betteranime.app.ui.theme.BAColors
import kotlinx.coroutines.launch
import androidx.lifecycle.repeatOnLifecycle

@Composable
fun BetterAnimeApp() {
    // A pilha fica acima do gate do painel: avisos, atualização de perfil ou configuração
    // não recriam a navegação nem devolvem o usuário para a tela inicial.
    val nav = remember { AppNavigator() }
    com.betteranime.app.ui.screens.CloudGate { BetterAnimeContent(nav) }
}

@Composable
private fun BetterAnimeContent(nav: AppNavigator) {
    var showSplash by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        if (showSplash) {
            // Antes esperava 1 s fixo; agora só o tempo de a primeira tela ficar pronta.
            delay(350)
            showSplash = false
        }
    }
    if (showSplash) {
        SplashScreen()
        return
    }
    if (!AppState.signedIn) {
        AuthFlow()
        return
    }
    // Primeira vez com perfis: cria o perfil (nome, foto e senha opcional).
    if (AppState.needsProfileSetup) {
        com.betteranime.app.ui.screens.ProfileSetupScreen()
        return
    }
    // Vários perfis na conta (ou perfil com senha): pergunta quem vai assistir (cada perfil tem a sua lista).
    if (AppState.choosingProfile) {
        com.betteranime.app.ui.screens.ProfilesFlow()
        return
    }
    val route = nav.current
    // Relatório de falhas: guarda em que tela estava e manda as falhas guardadas assim que entra.
    CrashScreen(route)
    LaunchedEffect(com.betteranime.app.data.Cloud.userId) { com.betteranime.app.data.CrashReporter.sendPending() }
    val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    // Guarda rolagem/estado só das telas ainda na pilha; telas fechadas liberam a memória.
    val kept = remember { mutableSetOf<String>() }
    val stackKeys = nav.stack.map { it.toString() }.toSet()
    LaunchedEffect(stackKeys) {
        (kept - stackKeys).forEach { holder.removeState(it) }
        kept.retainAll(stackKeys); kept.addAll(stackKeys)
    }

    // O player ocupa uma raiz independente. O menu e a tela anterior saem da
    // composição durante a reprodução, sem offsets do drawer ao girar.
    val activity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    SiteNav.open = { path -> nav.push(Route.Site(path)) }
    SiteNav.replace = { path -> nav.replaceTop(Route.Site(path)) }
    SiteNav.notices = { nav.push(Route.Notices) }
    SiteNav.vip = { nav.push(Route.Vip) }
    SiteNav.history = { nav.push(Route.History) }
    // Veio de uma notificação de convite: abre a sala (depois de entrar na conta).
    val pendingPath = SiteNav.pending
    LaunchedEffect(pendingPath, AppState.signedIn, AppState.choosingProfile) {
        if (pendingPath != null && AppState.signedIn && !AppState.choosingProfile) {
            SiteNav.pending = null
            nav.push(Route.Site(pendingPath))
        }
    }
    // Veio do "Continuar assistindo" da tela inicial da TV: abre o player no episódio (depois de entrar no perfil).
    val pendingResume = SiteNav.pendingResume
    LaunchedEffect(pendingResume, AppState.signedIn, AppState.choosingProfile) {
        if (pendingResume != null && AppState.signedIn && !AppState.choosingProfile) {
            SiteNav.pendingResume = null
            AppState.history.firstOrNull { com.betteranime.app.data.WatchNext.key(it) == pendingResume }
                ?.let { nav.push(Route.CatalogPlayer(it.ref, it.episode, it.language)) }
        }
    }
    // "Online" para os amigos enquanto o app está aberto (na página do site, o próprio site avisa).
    OnlineHeartbeat(paused = route is Route.Site)
    if (route is Route.Site) {
        key(route) { com.betteranime.app.ui.screens.SiteScreen(route.path, onClose = { nav.back(route) }) }
        return
    }
    // Leitor de mangá: tela cheia própria (sem menu nem banner).
    if (route is Route.MangaReader) {
        BackHandler(enabled = nav.canGoBack) { nav.back(route) }
        key(route) {
            com.betteranime.app.ui.screens.MangaReaderScreen(route.slug, route.n, route.page,
                onBack = { nav.back(route) },
                onOpenWork = {
                    val work = Route.MangaDetail(route.slug)
                    if (nav.stack.getOrNull(nav.stack.lastIndex - 1) == work) nav.back(route) else nav.replaceTop(work)
                },
                onHome = { nav.goTopLevel(Route.Home) })
        }
        return
    }
    if (route is Route.CatalogPlayer) {
        BackHandler(enabled = nav.canGoBack) { nav.back(route) }
        // A cada N episódios assistidos, o anúncio aparece antes do próximo episódio começar.
        var adDone by remember(route) { mutableStateOf(!com.betteranime.app.data.Ads.dueBeforeEpisode()) }
        // Intervalo com card + banner (padrão); sem banner disponível, anúncio de tela cheia.
        // Logo após abrir o app a Unity ainda está iniciando: espera ficar pronta antes de escolher o formato.
        var adMode by remember(route) { mutableStateOf<String?>(null) }
        LaunchedEffect(route) {
            if (!adDone) {
                com.betteranime.app.data.Ads.awaitReady()
                adMode = if (com.betteranime.app.data.Ads.useBreak) "break" else "full"
            }
        }
        LaunchedEffect(route, adMode) { if (!adDone && adMode == "full") com.betteranime.app.data.Ads.showBeforeEpisode(activity) { adDone = true } }
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
            if (adDone) key(route) { CatalogPlayerScreen(route.ref, route.episode, route.language, onBack = { nav.back(route) }) }
            else if (adMode == "break") com.betteranime.app.ui.components.AdBreakScreen(route.ref, route.episode, route.language,
                onDone = { adDone = true }, onLeave = { nav.back(route) }, onFallback = { adMode = "full" })
            else androidx.compose.material3.CircularProgressIndicator(Modifier.align(androidx.compose.ui.Alignment.Center), color = androidx.compose.ui.graphics.Color.White)
        }
        return
    }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    // TV: menu fixo de ícones à esquerda (no lugar do menu de arrastar do celular).
    val tv = remember { com.betteranime.app.ui.components.Tv.isTv(context) }
    val railFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    // TV: ao trocar de tela (pelo menu ou abrindo uma obra), o controle vai para a tela nova. Antes ficava preso
    // no menu da esquerda, que abria por cima do conteúdo.
    var railFocused by remember { mutableStateOf(false) }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(route) {
        if (!tv) return@LaunchedEffect
        delay(450)
        if (railFocused) runCatching { focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Right) }
    }

    BackHandler(enabled = drawerState.isOpen || nav.canGoBack) {
        if (drawerState.isOpen) scope.launch { drawerState.close() } else nav.back(route)
    }
    // Voltar na tela inicial: na TV pergunta antes de sair; no celular, toque duas vezes para sair.
    var exitAsk by remember { mutableStateOf(false) }
    var lastBack by remember { mutableLongStateOf(0L) }
    BackHandler(enabled = !drawerState.isOpen && !nav.canGoBack) {
        if (tv) exitAsk = true
        else {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastBack < 2000) activity?.finish()
            else { lastBack = now; android.widget.Toast.makeText(context, "Toque em voltar de novo para sair", android.widget.Toast.LENGTH_SHORT).show() }
        }
    }
    if (exitAsk) ExitDialog(onExit = { exitAsk = false; activity?.finish() }, onStay = { exitAsk = false })

    val openMenu: () -> Unit = { if (tv) runCatching { railFocus.requestFocus() } else scope.launch { drawerState.open() } }
    val openSearch: () -> Unit = { nav.push(Route.Search) }
    val openAnime: (CatalogRef) -> Unit = { nav.push(Route.OnlineDetail(it)) }
    val resume: (com.betteranime.app.data.WatchEntry) -> Unit = { nav.push(Route.CatalogPlayer(it.ref, it.episode, it.language)) }

    val screen: @Composable () -> Unit = {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().background(BAColors.Background)) {
        com.betteranime.app.ui.components.OfflineBar()
        // Com a faixa "Sem internet" no topo, as telas não repetem o espaço da barra de status.
        Box(Modifier.weight(1f).fillMaxSize().then(if (!com.betteranime.app.data.Net.online)
            Modifier.consumeWindowInsets(androidx.compose.foundation.layout.WindowInsets.statusBars) else Modifier)) {
            holder.SaveableStateProvider(route.toString()) { key(route) { when (route) {
                Route.Favorites -> LibraryScreen("Favoritos", AppState.favorites.toList(), openMenu, openSearch, openAnime,
                    mangas = com.betteranime.app.ui.screens.MangaRepo.library?.saved.orEmpty(), onOpenManga = { nav.push(Route.MangaDetail(it.slug)) })
                Route.Completed -> LibraryScreen("Completos", AppState.completed.toList(), openMenu, openSearch, openAnime)
                Route.Home -> HomeScreen(openMenu, openSearch, openAnime, resume, onPlay = { ref, episode, language -> nav.push(Route.CatalogPlayer(ref, episode, language)) },
                    onOpenManga = { nav.push(Route.MangaDetail(it.slug)) }, onMangas = { nav.goTopLevel(Route.Mangas) },
                    onReadManga = { c -> nav.push(Route.MangaReader(c.slug, c.readN ?: "1", if (c.readN != null) c.readPage else 0)) })
                Route.Mangas -> com.betteranime.app.ui.screens.MangaListScreen(openMenu,
                    onSearch = { com.betteranime.app.ui.screens.pendingSearchFilter = "manga"; openSearch() },
                    onOpen = { nav.push(Route.MangaDetail(it.slug)) })
                is Route.MangaDetail -> com.betteranime.app.ui.screens.MangaDetailScreen(route.slug, onBack = { nav.back(route) },
                    onRead = { n, page -> nav.push(Route.MangaReader(route.slug, n, page)) })
                Route.Season -> SeasonScreen(openMenu, openSearch, openAnime)
                Route.AnimeList -> AnimeListScreen(openMenu, openSearch, openAnime)
                Route.Films -> AnimeListScreen(openMenu, openSearch, openAnime, films = true)
                Route.Calendar -> CalendarScreen(openMenu, openSearch, onOpenRemote = { nav.push(Route.OnlineDetail(CatalogRef(it.title, it.path))) })
                Route.History -> HistoryScreen(openMenu, openSearch, resume)
                Route.Notices -> com.betteranime.app.ui.screens.NoticesScreen(onBack = { nav.back(route) })
                Route.Vip -> com.betteranime.app.ui.screens.VipScreen(onBack = { nav.back(route) })
                Route.Search -> SearchScreen(onBack = { nav.back(route) }, onOpenAnime = openAnime,
                    onOpenManga = { nav.push(Route.MangaDetail(it.slug)) })
                Route.Account -> AccountScreen(openMenu, openSearch)
                Route.Settings -> SettingsScreen(openMenu, openSearch, onDownloads = { nav.push(Route.Downloads) })
                Route.Downloads -> DownloadsScreen(openMenu, openSearch) { ref, episode, language -> nav.push(Route.CatalogPlayer(ref, episode, language)) }
                is Route.OnlineDetail -> OnlineDetailScreen(route.hero, onPlayer = { ep, language -> nav.push(Route.CatalogPlayer(route.hero, ep, language)) })
                is Route.CatalogPlayer, is Route.Site, is Route.MangaReader -> Unit // Tratados na raiz exclusiva acima.
            } } }
            // Tema natalino: neve por cima das telas (não no player), sem bloquear toques.
            com.betteranime.app.ui.components.SnowOverlay(Modifier.matchParentSize())
        }
        // Banner Unity fixo embaixo (fora do player e da Home; nunca para VIP).
        if (route != Route.Home) com.betteranime.app.ui.components.BannerAd()
        }
    }
    if (tv) Box(Modifier.fillMaxSize()) {
        androidx.compose.foundation.layout.Row(Modifier.fillMaxSize()) {
            // Fundo só na faixa do menu (antes pintava a tela inteira por baixo das telas, que já têm fundo).
            androidx.compose.foundation.layout.Spacer(Modifier.width(com.betteranime.app.ui.components.TvRailWidth).fillMaxSize().background(BAColors.Background))
            Box(Modifier.weight(1f).fillMaxSize()) { screen() }
        }
        com.betteranime.app.ui.components.TvNavRail(route, railFocus, onNavigate = { nav.goTopLevel(it) }, onSearch = { nav.push(Route.Search) },
            modifier = Modifier.onFocusChanged { railFocused = it.hasFocus })
    } else ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = route !is Route.OnlineDetail && route !is Route.MangaDetail,
        drawerContent = {
            DrawerContent(
                current = route,
                onNavigate = {
                    scope.launch { drawerState.close() }
                    nav.goTopLevel(it)
                },
                onLogout = { AppState.logout() }
            )
        }
    ) { screen() }
    // Pedido de avaliação para quem ainda não avaliou (5 dias depois de instalar; só na tela inicial).
    com.betteranime.app.ui.components.RateRequest(active = route == Route.Home && !drawerState.isOpen)
}

/** TV: confirma antes de fechar o app pelo botão voltar (o foco já fica em "Continuar"). */
@Composable
private fun ExitDialog(onExit: () -> Unit, onStay: () -> Unit) {
    val stay = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { delay(80); runCatching { stay.requestFocus() } }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onStay,
        containerColor = androidx.compose.ui.graphics.Color(0xFF16171F),
        title = { androidx.compose.material3.Text("Sair do Better Anime?", color = androidx.compose.ui.graphics.Color.White) },
        text = { androidx.compose.material3.Text("Você pode voltar quando quiser: o app guarda onde você parou.", color = androidx.compose.ui.graphics.Color(0xFFB4B8C7)) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onExit) { androidx.compose.material3.Text("Sair", color = androidx.compose.ui.graphics.Color(0xFFFF6B7A)) } },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onStay, modifier = Modifier.focusRequester(stay)) {
                androidx.compose.material3.Text("Continuar", color = androidx.compose.ui.graphics.Color.White)
            }
        },
    )
}

/** Avisa o banco a cada 45 s que a conta está online (só com o app na tela). */
@Composable
private fun OnlineHeartbeat(paused: Boolean) {
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(AppState.signedIn, paused) {
        if (!AppState.signedIn || paused) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                com.betteranime.app.data.Cloud.touchPresence()
                delay(45_000)
            }
        }
    }
}

/** Nome da tela atual no relatório de falhas (sem dados do usuário). */
@Composable
private fun CrashScreen(route: Route) {
    LaunchedEffect(route) { com.betteranime.app.data.CrashReporter.screen = route.javaClass.simpleName }
}
