package com.betteranime.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.CalendarViewMonth
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.R
import com.betteranime.app.data.AppState
import com.betteranime.app.ui.Route

// Cores e medidas do print do menu (720 px = 360 dp; menu ocupa 73% da largura).
private val SheetBg = Color(0xFF14131A)
private val MenuBlue = Color(0xFF6C93C8)
private val NameColor = Color(0xFFB9BDC8)
private val HandleColor = Color(0xFF5E616C)
private val ChipText = Color(0xFF8E919C)
private val ChipCount = Color(0xFFC9CBD3)
private val FavBorder = Color(0xFF8E1B22)
private val DoneBorder = Color(0xFF1E6A24)
private val SplitLine = Color(0xFF2A4A72)
private val SocialGrey = Color(0xFF8D96A8)
private val ThumbGreen = Color(0xFF2FD27A)

@Composable
fun DrawerContent(onNavigate: (Route) -> Unit, onLogout: () -> Unit) {
    val context = LocalContext.current
    fun openLink(key: String) {
        val url = AppState.socialLinks[key].orEmpty()
        if (url.isBlank()) { Toast.makeText(context, "Link ainda não configurado.", Toast.LENGTH_SHORT).show(); return }
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    ModalDrawerSheet(
        modifier = Modifier.fillMaxWidth(0.73f),
        drawerShape = RectangleShape,
        drawerContainerColor = SheetBg,
    ) {
        BoxWithConstraints(Modifier.fillMaxHeight().statusBarsPadding().navigationBarsPadding()) {
            val viewport = maxHeight
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = viewport),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.fillMaxWidth()) {
                    // ---------- Perfil: foto redonda, nome em 2 linhas, @usuário ----------
                    Row(
                        Modifier.fillMaxWidth().clickable { onNavigate(Route.Account) }
                            .padding(start = 14.dp, top = 14.dp, end = 14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0xFF1C1B22)), contentAlignment = Alignment.Center) {
                            Avatar(AppState.avatarUrl)
                        }
                        Spacer(Modifier.width(13.dp))
                        Column(Modifier.weight(1f).padding(top = 6.dp)) {
                            Text(AppState.displayName, color = NameColor, fontSize = 15.5.sp, fontWeight = FontWeight.Bold,
                                lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(6.dp))
                            Text("@" + AppState.email.substringBefore('@').ifBlank { AppState.displayName },
                                color = HandleColor, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    // ---------- Favoritos / Completos / atualizar ----------
                    Row(
                        Modifier.fillMaxWidth().padding(start = 14.dp, top = 20.dp, end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CountChip(AppState.favorites.size, "Favoritos", FavBorder) { onNavigate(Route.Favorites) }
                        Spacer(Modifier.width(5.dp))
                        CountChip(AppState.completed.size, "Completos", DoneBorder) { onNavigate(Route.Completed) }
                        Spacer(Modifier.weight(1f))
                        Icon(Icons.Filled.Refresh, "Atualizar", tint = Color(0xFF9DA3B0),
                            modifier = Modifier.size(24.dp).clickable { onNavigate(Route.Home) })
                    }

                    Spacer(Modifier.height(22.dp))

                    // ---------- Menu principal ----------
                    DrawerItem(Icons.Outlined.Home, "Página Inicial") { onNavigate(Route.Home) }
                    DrawerItem(Icons.Outlined.CalendarViewMonth, "Temporada") { onNavigate(Route.Season) }
                    DrawerItem(Icons.AutoMirrored.Outlined.FormatListBulleted, "Lista de Animes") { onNavigate(Route.AnimeList) }
                    DrawerItem(Icons.Outlined.Movie, "Filmes") { onNavigate(Route.Films) }
                    DrawerItem(Icons.Outlined.Event, "Calendário") { onNavigate(Route.Calendar) }
                    DrawerItem(Icons.Outlined.History, "Histórico") { onNavigate(Route.History) }
                    if (com.betteranime.app.data.Downloads.ENABLED || com.betteranime.app.data.Downloads.items.isNotEmpty())
                        DrawerItem(Icons.Outlined.DownloadForOffline, "Downloads") { onNavigate(Route.Downloads) }
                    Spacer(Modifier.height(24.dp))
                }

                Column(Modifier.fillMaxWidth()) {
                    // ---------- Redes sociais (links definidos no painel) ----------
                    // Só aparece o ícone que tem link no painel (sem link, não vira botão que não faz nada).
                    val links = AppState.socialLinks
                    val socials = listOf(
                        Triple("discord", "Discord", painterResource(R.drawable.ic_discord)),
                        Triple("facebook", "Facebook", painterResource(R.drawable.ic_social_facebook)),
                        Triple("instagram", "Instagram", painterResource(R.drawable.ic_social_instagram)),
                        Triple("twitter", "Twitter", painterResource(R.drawable.ic_social_twitter)),
                        Triple("site", "Site", rememberVectorPainter(Icons.Outlined.Language))
                    ).filter { links[it.first].orEmpty().isNotBlank() }
                    if (socials.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = if (socials.size > 2) Arrangement.SpaceBetween else Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            socials.forEach { (key, label, painter) -> SocialIcon(painter, label) { openLink(key) } }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(SplitLine))

                    // ---------- Ajudar mais ----------
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { AppState.updateHelpMore(!AppState.helpMore) }
                            .padding(start = 16.dp, end = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Handshake, null, tint = MenuBlue, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(24.dp))
                        Text("Ajudar mais 😊", color = MenuBlue, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Switch(
                            checked = AppState.helpMore, onCheckedChange = { AppState.updateHelpMore(it) },
                            colors = SwitchDefaults.colors(
                                // Ligado: bolinha verde sobre trilho verde-escuro; desligado: bolinha cinza.
                                checkedThumbColor = ThumbGreen, checkedTrackColor = Color(0xFF1F4D2E),
                                uncheckedThumbColor = Color(0xFF8A8F98), uncheckedTrackColor = Color(0xFF3A3F48),
                                checkedBorderColor = Color.Transparent, uncheckedBorderColor = Color.Transparent
                            ),
                            thumbContent = null,
                            modifier = Modifier.height(24.dp)
                        )
                    }
                    DrawerItem(Icons.Outlined.Person, "Conta") { onNavigate(Route.Account) }
                    DrawerItem(Icons.Outlined.Settings, "Definições") { onNavigate(Route.Settings) }
                    DrawerItem(Icons.AutoMirrored.Outlined.Login, "Deslogar") { onLogout() }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun DrawerItem(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp).clickable(onClick = onClick).padding(start = 18.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, label, tint = MenuBlue, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(27.dp))
        Text(label, color = MenuBlue, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SocialIcon(painter: Painter, label: String, onClick: () -> Unit) {
    Box(Modifier.size(42.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(painter, label, tint = SocialGrey, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun CountChip(count: Int, label: String, border: Color, onClick: () -> Unit) {
    Row(
        Modifier.height(31.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick)
            .border(1.5.dp, border, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$count", color = ChipCount, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(4.dp))
        Text(label, color = ChipText, fontSize = 13.5.sp, maxLines = 1)
    }
}
