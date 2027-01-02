package com.betteranime.app.ui

import android.os.SystemClock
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
    /** Avisos da conta (VIP, convites para sala, avisos gerais). */
    data object Notices : Route
    data object Vip : Route
    data object Search : Route
    data object Account : Route
    data object Settings : Route
    data object Downloads : Route
    /** Mangás: lista, obra e leitor. */
    data object Mangas : Route
    data class MangaDetail(val slug: String) : Route
    data class MangaReader(val slug: String, val n: String, val page: Int = 0) : Route
    data class OnlineDetail(val hero: CatalogRef) : Route
    data class CatalogPlayer(val ref: CatalogRef, val episode: CatalogEpisode, val language: String) : Route
    /** Página do site aberta dentro do app (salas para assistir junto, amigos, perfil público). */
    data class Site(val path: String) : Route
}

/** Abre páginas do site dentro do app de qualquer tela (comentários, player). */
object SiteNav {
    var open: (String) -> Unit = {}
    /** Troca a tela atual (ex.: o player vira a sala recém-criada). */
    var replace: (String) -> Unit = {}
    /** Abre a tela Avisos. */
    var notices: () -> Unit = {}
    var vip: () -> Unit = {}
    /** Abre o Histórico. */
    var history: () -> Unit = {}
    /** Episódio a continuar (veio do "Continuar assistindo" da tela inicial da TV). */
    private val resumeState = androidx.compose.runtime.mutableStateOf<String?>(null)
    var pendingResume: String?
        get() = resumeState.value
        set(v) { resumeState.value = v }
    /** Página a abrir quando o app ficar pronto (ex.: tocou na notificação de convite). */
    private val pendingState = androidx.compose.runtime.mutableStateOf<String?>(null)
    var pending: String?
        get() = pendingState.value
        set(v) { pendingState.value = v }
}

/**
 * Pilha de telas protegida contra toques repetidos e callbacks atrasados.
 *
 * - `push` ignora a mesma tela já aberta e cliques duplos dentro de [GUARD_MS].
 * - `back(from)` só volta se `from` ainda for a tela atual: um botão "voltar" de uma tela que já saiu
 *   (animação, recomposição tardia, resposta de rede) não derruba a tela nova.
 * - Trocar de episódio dentro do player substitui a rota em vez de empilhar.
 */
class AppNavigator {
    val stack = mutableStateListOf<Route>(Route.Home)
    val current: Route get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1
    private var lastChange = 0L

    private fun guarded(): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now - lastChange < GUARD_MS) return true
        lastChange = now
        return false
    }

    fun push(route: Route) {
        if (route == current || guarded()) return
        // Abrir um episódio a partir do player troca a rota do player, sem acumular players na pilha.
        if (route is Route.CatalogPlayer && current is Route.CatalogPlayer) stack[stack.lastIndex] = route
        else {
            // Evita duplicar a mesma obra (ex.: abrir detalhe → player → mesmo detalhe).
            val existing = stack.indexOfLast { it == route }
            if (existing >= 0) while (stack.lastIndex > existing) stack.removeAt(stack.lastIndex)
            else stack.add(route)
        }
    }

    /** Troca a tela atual por outra (sem empilhar). */
    fun replaceTop(route: Route) {
        lastChange = SystemClock.uptimeMillis()
        if (stack.size <= 1) stack.add(route) else stack[stack.lastIndex] = route
    }

    /** Itens do menu lateral: reinicia a pilha. */
    fun goTopLevel(route: Route) {
        if (stack.size == 1 && route == Route.Home && current == Route.Home) return
        if (stack.size == 2 && current == route) return
        lastChange = SystemClock.uptimeMillis()
        stack.clear()
        stack.add(Route.Home)
        if (route != Route.Home) stack.add(route)
    }

    /** Volta uma tela, apenas se [from] (quando informado) ainda for a tela visível. */
    fun back(from: Route? = null) {
        if (stack.size <= 1) return
        if (from != null && stack.last() !== from && stack.last() != from) return
        if (guarded()) return
        stack.removeAt(stack.lastIndex)
    }

    private companion object { const val GUARD_MS = 400L }
}
