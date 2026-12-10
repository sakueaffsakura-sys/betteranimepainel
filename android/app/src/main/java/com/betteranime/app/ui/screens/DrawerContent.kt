package com.betteranime.app.ui.screens

import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.AppState
import com.betteranime.app.ui.Route
import com.betteranime.app.ui.theme.BAColors

@Composable
fun DrawerContent(onNavigate: (Route) -> Unit, onLogout: () -> Unit) {
    val context = LocalContext.current

    ModalDrawerSheet(
        modifier = Modifier.fillMaxWidth(0.73f),
        drawerShape = RectangleShape,
        drawerContainerColor = BAColors.Background,
    ) {
        BoxWithConstraints(
            Modifier.fillMaxHeight().statusBarsPadding().navigationBarsPadding()
        ) {
            val viewportHeight = maxHeight
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .heightIn(min = viewportHeight),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
            Column(Modifier.fillMaxWidth()) {
            // ---------- Perfil ----------
            Row(
                Modifier.padding(start = 14.dp, top = 14.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Person, "Perfil", tint = BAColors.MenuText, modifier = Modifier.size(48.dp))
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        AppState.displayName, color = Color(0xFFB6BAC6), fontSize = 16.sp,
                        fontWeight = FontWeight.Bold, lineHeight = 19.sp
                    )
                    Spacer(Modifier.height(5.dp))
                    Text("Perfil local", color = BAColors.TextDim, fontSize = 14.sp)
                }
            }

            // ---------- Favoritos / Completos ----------
            Row(
                Modifier.fillMaxWidth().padding(start = 14.dp, top = 20.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CountChip(AppState.favorites.size, "Favoritos", Color(0xFF8E1B1B), Modifier.weight(1f)) { onNavigate(Route.Favorites) }
                Spacer(Modifier.width(5.dp))
                CountChip(AppState.completed.size, "Completos", Color(0xFF1F6B1F), Modifier.weight(1.08f)) { onNavigate(Route.Completed) }
                Spacer(Modifier.width(9.dp))
                Icon(Icons.Filled.Refresh, "Atualizar", tint = BAColors.MenuText, modifier = Modifier.size(24.dp).clickable { onNavigate(Route.Home) })
            }

            Spacer(Modifier.height(24.dp))

            // ---------- Menu ----------
            Column(Modifier.fillMaxWidth()) {
            DrawerItem(Icons.Filled.Home, "Página Inicial") { onNavigate(Route.Home) }
            DrawerItem(Icons.Filled.ViewAgenda, "Temporada") { onNavigate(Route.Season) }
            DrawerItem(Icons.AutoMirrored.Filled.FormatListBulleted, "Lista de Animes") { onNavigate(Route.AnimeList) }
            DrawerItem(Icons.Filled.ViewAgenda, "Filmes") { onNavigate(Route.Films) }
            DrawerItem(Icons.Filled.Event, "Calendário") { onNavigate(Route.Calendar) }
            DrawerItem(Icons.Filled.History, "Histórico") { onNavigate(Route.History) }

            }

            Spacer(Modifier.height(22.dp))
            }
            Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF1E3A5F)))
            DrawerItem(Icons.Filled.Person, "Conta") { onNavigate(Route.Account) }
            DrawerItem(Icons.Filled.Settings, "Definições") { onNavigate(Route.Settings) }
            DrawerItem(Icons.AutoMirrored.Filled.ExitToApp, "Deslogar") { onLogout() }
            Spacer(Modifier.height(6.dp))
            }
            }
        }
    }
}

@Composable
private fun DrawerItem(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clickable(onClick = onClick)
            .padding(start = 18.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, label, tint = BAColors.MenuText, modifier = Modifier.size(23.dp))
        Spacer(Modifier.width(24.dp))
        Text(label, color = BAColors.MenuText, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun CountChip(count: Int, label: String, border: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .clickable(onClick = onClick)
            .border(1.dp, border, RoundedCornerShape(9.dp))
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$count", color = Color(0xFFD3D3DC), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(3.dp))
        Text(label, color = BAColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

