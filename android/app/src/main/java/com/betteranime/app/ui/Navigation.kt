package com.betteranime.app.ui

import androidx.compose.runtime.mutableStateListOf
import com.betteranime.app.data.CatalogRef
import com.betteranime.app.data.CatalogEpisode

sealed interface Route {
    data object Favorites : Route
    data object Completed : Route
    data object Home : Route
    data object Season : Route
    data object AnimeList : Route
    data object Films : Route
    data object Calendar : Route
    data object History : Route
    data object Search : Route
    data object Account : Route
    data object Settings : Route
    data class OnlineDetail(val hero: CatalogRef) : Route
    data class CatalogPlayer(val ref: CatalogRef, val episode: CatalogEpisode, val language: String) : Route
}

class AppNavigator {
    val stack = mutableStateListOf<Route>(Route.Home)
    val current: Route get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    fun push(route: Route) { stack.add(route) }

    /** Itens do menu lateral: reinicia a pilha. */
    fun goTopLevel(route: Route) {
        stack.clear()
        stack.add(Route.Home)
        if (route != Route.Home) stack.add(route)
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }
}
