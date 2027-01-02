package com.betteranime.app.ui.screens

import com.betteranime.app.ui.components.focusRing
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
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.CalendarViewMonth
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SwitchAccount
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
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

// Menu lateral nas cores padrão do site (azul do Better Anime): fundo azul-escuro, ícones azuis, item atual em azul.
private val SheetBg = Color(0xFF1B1C26)
private val SiteBlue = Color(0xFF2A4CF0) // azul --ba-hover do site (ícones)
private val SelectedIcon = Color.White   // ícone do item atual, sobre o azul
private val SelectedBg = Color(0xFF0D2FA7) // azul --ba do site (item atual)
private val ItemText = Color(0xFFE4E4EC)
private val NameColor = Color.White
private val HandleColor = Color(0xFF8C8C9C)
private val ChipBorder = Color(0xFF2E3550)
private val ChipText = Color(0xFFDADAE2)
private val CheckGreen = Color(0xFF22C55E)
private val SplitLine = Color(0xFF2A2D3D)
private val SocialGrey = Color(0xFF9A98AA)

@Composable
fun DrawerContent(current: Route, onNavigate: (Route) -> Unit, onLogout: () -> Unit) {
    val context = LocalContext.current
    // Trocar perfil pelo menu: a mesma janela "Mudar de perfil" do perfil (sem sair da tela).
    var switchSheet by remember { mutableStateOf(false) }
    if (switchSheet) ProfileSwitchSheet(onDismiss = { switchSheet = false })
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
        Box(Modifier.fillMaxHeight()) {
            // Fundo: a imagem de fundo do painel (Aparência), bem escurecida; sem imagem, um brilho roxo suave.
            val art = com.betteranime.app.data.Appearance.background
            if (art != null) {
                val image = remember(art) { art.asImageBitmap() }
                Image(image, null, contentScale = ContentScale.Crop, alpha = 0.32f, modifier = Modifier.matchParentSize())
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(SheetBg.copy(alpha = 0.92f), SheetBg.copy(alpha = 0.55f), SheetBg.copy(alpha = 0.9f)))))
            } else {
                Box(Modifier.matchParentSize().background(Brush.radialGradient(listOf(Color(0x400D2FA7), Color.Transparent), radius = 900f)))
            }
            BoxWithConstraints(Modifier.fillMaxHeight().statusBarsPadding().navigationBarsPadding()) {
                val viewport = maxHeight
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = viewport),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        // ---------- Perfil ----------
                        Row(
                            Modifier.fillMaxWidth().clickable { switchSheet = true }
                                .padding(start = 16.dp, top = 20.dp, end = 14.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(56.dp).clip(CircleShape).background(Color(0xFF1E2030)).border(2.dp, Color(0xFF2A4CF0), CircleShape), contentAlignment = Alignment.Center) {
                                Avatar(AppState.profileAvatar)
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(AppState.profileName, color = NameColor, fontSize = 19.sp, fontWeight = FontWeight.Bold,
                                    lineHeight = 22.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(4.dp))
                                Text(com.betteranime.app.data.Privacy.handle(AppState.displayName),
                                    color = HandleColor, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        // ---------- Favoritos / Completos ----------
                        Row(
                            Modifier.fillMaxWidth().padding(start = 16.dp, top = 18.dp, end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CountChip(Icons.Filled.Star, SiteBlue, "${AppState.favorites.size} Favoritos") { onNavigate(Route.Favorites) }
                            Spacer(Modifier.width(8.dp))
                            CountChip(Icons.Outlined.CheckCircle, CheckGreen, "${AppState.completed.size} Completos") { onNavigate(Route.Completed) }
                        }
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 16.dp).fillMaxWidth().height(1.dp).background(SplitLine))

                        // ---------- Menu principal ----------
                        DrawerItem(Icons.Outlined.Home, "Página Inicial", current == Route.Home) { onNavigate(Route.Home) }
                        DrawerItem(Icons.Outlined.CalendarViewMonth, "Temporada", current == Route.Season) { onNavigate(Route.Season) }
                        DrawerItem(Icons.AutoMirrored.Outlined.FormatListBulleted, "Lista de Animes", current == Route.AnimeList) { onNavigate(Route.AnimeList) }
                        DrawerItem(Icons.Outlined.Movie, "Filmes", current == Route.Films) { onNavigate(Route.Films) }
                        DrawerItem(Icons.AutoMirrored.Outlined.MenuBook, "Mangás", current == Route.Mangas || current is Route.MangaDetail) { onNavigate(Route.Mangas) }
                        DrawerItem(Icons.Outlined.Event, "Calendário", current == Route.Calendar) { onNavigate(Route.Calendar) }
                        DrawerItem(Icons.Outlined.History, "Histórico", current == Route.History) { onNavigate(Route.History) }
                        DrawerItem(Icons.Outlined.Groups, "Assistir junto", false) { onNavigate(Route.Site("/salas")) }
                        DrawerItem(Icons.Outlined.People, "Amigos", false) { onNavigate(Route.Site("/amigos")) }
                        DrawerItem(Icons.Outlined.EmojiEvents, "Ranking", false) { onNavigate(Route.Site("/ranking")) }
                        DrawerItem(Icons.Outlined.Notifications, "Avisos", current == Route.Notices) { onNavigate(Route.Notices) }
                        DrawerItem(Icons.Outlined.WorkspacePremium, if (AppState.isVip) "Meu VIP" else "VIP", current == Route.Vip) { onNavigate(Route.Vip) }
                        if (com.betteranime.app.data.Downloads.ENABLED || com.betteranime.app.data.Downloads.items.isNotEmpty())
                            DrawerItem(Icons.Outlined.DownloadForOffline, "Downloads", current == Route.Downloads) { onNavigate(Route.Downloads) }
                        Spacer(Modifier.height(20.dp))
                    }

                    Column(Modifier.fillMaxWidth()) {
                        // ---------- Redes sociais (só as que têm link no painel) ----------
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
                        }
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().height(1.dp).background(SplitLine))

                        // ---------- Ajudar mais ----------
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 54.dp).clickable { AppState.updateHelpMore(!AppState.helpMore) }
                                .padding(start = 22.dp, end = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Handshake, null, tint = SiteBlue, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(28.dp))
                            Text("Ajudar mais 😊", color = ItemText, fontSize = 16.sp, modifier = Modifier.weight(1f))
                            Switch(
                                checked = AppState.helpMore, onCheckedChange = { AppState.updateHelpMore(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF0D2FA7),
                                    uncheckedThumbColor = Color(0xFF8A8C9C), uncheckedTrackColor = Color(0xFF2B2E3D),
                                    checkedBorderColor = Color.Transparent, uncheckedBorderColor = Color.Transparent
                                ),
                                thumbContent = null
                            )
                        }
                        DrawerItem(Icons.Outlined.SwitchAccount, "Trocar perfil", false) { switchSheet = true }
                        DrawerItem(Icons.Outlined.Person, "Conta", current == Route.Account) { onNavigate(Route.Account) }
                        DrawerItem(Icons.Outlined.Settings, "Definições", current == Route.Settings) { onNavigate(Route.Settings) }
                        DrawerItem(Icons.AutoMirrored.Outlined.Login, "Deslogar", false) { onLogout() }
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp).heightIn(min = 50.dp)
            .focusRing(RoundedCornerShape(10.dp), grow = 1.02f)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) SelectedBg else Color.Transparent)
            .clickable(onClick = onClick).padding(start = 16.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, label, tint = if (selected) SelectedIcon else SiteBlue, modifier = Modifier.size(25.dp))
        Spacer(Modifier.width(28.dp))
        Text(label, color = if (selected) Color.White else ItemText, fontSize = 16.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun SocialIcon(painter: Painter, label: String, onClick: () -> Unit) {
    Box(Modifier.size(42.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(painter, label, tint = SocialGrey, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun CountChip(icon: ImageVector, tint: Color, label: String, onClick: () -> Unit) {
    Row(
        Modifier.height(34.dp).clip(RoundedCornerShape(17.dp)).clickable(onClick = onClick)
            .border(1.dp, ChipBorder, RoundedCornerShape(17.dp)).padding(start = 10.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = ChipText, fontSize = 14.sp, maxLines = 1)
    }
}
