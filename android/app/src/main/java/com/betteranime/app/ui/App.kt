package com.betteranime.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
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
import com.betteranime.app.ui.theme.BAColors
import kotlinx.coroutines.launch

@Composable
fun BetterAnimeApp() = com.betteranime.app.ui.screens.CloudGate { BetterAnimeContent() }

@Composable
private fun BetterAnimeContent() {
    var showSplash by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        if (showSplash) {
            delay(1000)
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
    val nav = remember { AppNavigator() }
    val route = nav.current

    // O player ocupa uma raiz independente. O menu e a tela anterior saem da
    // composição durante a reprodução, sem offsets do drawer ao girar.
    val activity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    LaunchedEffect(route) { if (route is Route.CatalogPlayer) com.betteranime.app.data.Ads.maybeShow(activity) }
    if (route is Route.CatalogPlayer) {
        BackHandler(enabled = nav.canGoBack) { nav.back() }
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
            CatalogPlayerScreen(route.ref, route.episode, route.language, onBack = { nav.back() })
        }
        return
    }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    BackHandler(enabled = drawerState.isOpen || nav.canGoBack) {
        if (drawerState.isOpen) scope.launch { drawerState.close() } else nav.back()
    }

    val openMenu: () -> Unit = { scope.launch { drawerState.open() } }
    val openSearch: () -> Unit = { nav.push(Route.Search) }
    val openAnime: (CatalogRef) -> Unit = { nav.push(Route.OnlineDetail(it)) }
    val resume: (com.betteranime.app.data.WatchEntry) -> Unit = { nav.push(Route.CatalogPlayer(it.ref, it.episode, it.language)) }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = route !is Route.OnlineDetail,
        drawerContent = {
            DrawerContent(
                onNavigate = {
                    scope.launch { drawerState.close() }
                    nav.goTopLevel(it)
                },
                onLogout = { AppState.logout() }
            )
        }
    ) {
        Box(Modifier.fillMaxSize().background(BAColors.Background)) {
            when (route) {
                Route.Favorites -> LibraryScreen("Favoritos", AppState.favorites.toList(), openMenu, openSearch, openAnime)
                Route.Completed -> LibraryScreen("Completos", AppState.completed.toList(), openMenu, openSearch, openAnime)
                Route.Home -> HomeScreen(openMenu, openSearch, openAnime, resume, onPlay = { ref, episode, language -> nav.push(Route.CatalogPlayer(ref, episode, language)) })
                Route.Season -> SeasonScreen(openMenu, openSearch, openAnime)
                Route.AnimeList -> AnimeListScreen(openMenu, openSearch, openAnime)
                Route.Films -> AnimeListScreen(openMenu, openSearch, openAnime, films = true)
                Route.Calendar -> CalendarScreen(openMenu, openSearch, onOpenRemote = { nav.push(Route.OnlineDetail(CatalogRef(it.title, it.path))) })
                Route.History -> HistoryScreen(openMenu, openSearch, resume)
                Route.Search -> SearchScreen(onBack = { nav.back() }, onOpenAnime = openAnime)
                Route.Account -> AccountScreen(openMenu, openSearch)
                Route.Settings -> SettingsScreen(openMenu, openSearch)
                is Route.OnlineDetail -> OnlineDetailScreen(route.hero, onPlayer = { ep, language -> nav.push(Route.CatalogPlayer(route.hero, ep, language)) })
                is Route.CatalogPlayer -> Unit // Tratado na raiz exclusiva acima.
            }
        }
    }
}
