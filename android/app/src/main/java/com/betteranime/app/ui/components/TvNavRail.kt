package com.betteranime.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.CalendarViewMonth
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.AppState
import com.betteranime.app.ui.Route
import kotlinx.coroutines.launch

/** Largura do menu fechado (só ícones): as telas da TV começam depois dela. */
val TvRailWidth = 76.dp

private data class RailItem(val icon: ImageVector, val label: String, val route: Route)

private val SelBlue = Color(0xFF2A4CF0)

/**
 * Menu da TV (no lugar do menu de arrastar do celular): uma coluna de ícones sempre à esquerda.
 * Com o controle em cima dele, abre por cima da tela mostrando os nomes. Ao entrar no menu, o foco vai
 * para a tela em que a pessoa está (não para o primeiro item).
 */
@Composable
fun TvNavRail(current: Route, entry: FocusRequester, onNavigate: (Route) -> Unit, onSearch: () -> Unit, modifier: Modifier = Modifier) {
    val items = remember(AppState.isVip) {
        listOf(
            RailItem(Icons.Outlined.Home, "Início", Route.Home),
            RailItem(Icons.Outlined.CalendarViewMonth, "Temporada", Route.Season),
            RailItem(Icons.AutoMirrored.Outlined.FormatListBulleted, "Lista de animes", Route.AnimeList),
            RailItem(Icons.Outlined.Movie, "Filmes", Route.Films),
            RailItem(Icons.AutoMirrored.Outlined.MenuBook, "Mangás", Route.Mangas),
            RailItem(Icons.Outlined.Event, "Calendário", Route.Calendar),
            RailItem(Icons.Outlined.Star, "Favoritos", Route.Favorites),
            RailItem(Icons.Outlined.History, "Histórico", Route.History),
            RailItem(Icons.Outlined.Groups, "Assistir junto", Route.Site("/salas")),
            RailItem(Icons.Outlined.Notifications, "Avisos", Route.Notices),
            RailItem(Icons.Outlined.WorkspacePremium, if (AppState.isVip) "Meu VIP" else "VIP", Route.Vip),
            RailItem(Icons.Outlined.Person, "Conta", Route.Account),
            RailItem(Icons.Outlined.Settings, "Definições", Route.Settings),
        )
    }
    val requesters = remember(items) { items.map { FocusRequester() } }
    val searchFocus = remember { FocusRequester() }
    val selected = items.indexOfFirst { it.route == current }
    var open by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val width by animateDpAsState(if (open) 250.dp else TvRailWidth, tween(170), label = "menu tv")

    Box(
        modifier.fillMaxHeight().width(width)
            .background(if (open) Brush.horizontalGradient(listOf(Color(0xF20B0C12), Color(0xE60B0C12), Color(0x000B0C12)))
                else Brush.horizontalGradient(listOf(Color(0xFF0B0C12), Color(0xFF0B0C12))))
            .focusRequester(entry)
            .onFocusChanged { f ->
                val now = f.hasFocus
                // Entrou no menu pelo controle: começa na tela atual.
                if (now && !open && !f.isFocused) scope.launch { runCatching { (requesters.getOrNull(selected) ?: searchFocus).requestFocus() } }
                if (now && f.isFocused) scope.launch { runCatching { (requesters.getOrNull(selected) ?: searchFocus).requestFocus() } }
                open = now
            }
            .focusable()
    ) {
        Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 18.dp, horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            RailButton(Icons.Outlined.Search, "Pesquisar", selected = false, open = open, modifier = Modifier.focusRequester(searchFocus), onClick = onSearch)
            Spacer(Modifier.height(8.dp))
            items.forEachIndexed { i, it ->
                RailButton(it.icon, it.label, selected = i == selected, open = open, modifier = Modifier.focusRequester(requesters[i])) { onNavigate(it.route) }
            }
        }
    }
}

@Composable
private fun RailButton(icon: ImageVector, label: String, selected: Boolean, open: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp))
            .background(when { focused -> Color.White; selected -> SelBlue.copy(alpha = 0.28f); else -> Color.Transparent })
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val tint = when { focused -> Color(0xFF0B0C12); selected -> Color.White; else -> Color(0xFFB4B8C7) }
        Icon(icon, label, tint = tint, modifier = Modifier.size(24.dp))
        AnimatedVisibility(open, enter = fadeIn(tween(150)), exit = fadeOut(tween(90))) {
            Text(label, color = tint, fontSize = 16.sp, fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 16.dp))
        }
    }
}
