package com.betteranime.app.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.betteranime.app.data.AppState
import com.betteranime.app.data.AvatarImages
import com.betteranime.app.data.Cloud
import com.betteranime.app.ui.SiteNav
import com.betteranime.app.ui.theme.BAColors
import kotlinx.coroutines.delay

private val LiveRed = Color(0xFFFF3B5C)

/** Últimas salas lidas (a tela inicial volta já com elas, sem piscar vazio). */
private var lastRooms: List<Cloud.LiveRoom>? = null

/**
 * "Salas ao vivo" na tela inicial: salas públicas acontecendo agora, com quantas pessoas estão vendo.
 * Atualiza a cada 30 s só com o app na tela (e quando a pessoa puxa a tela para baixo).
 */
@Composable
internal fun LiveRoomsSection(cardWidth: Dp, refreshKey: Int) {
    if (!AppState.signedIn) return
    var rooms by remember { mutableStateOf(lastRooms) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(refreshKey) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                Cloud.liveRooms()?.let { if (it != rooms) { rooms = it; lastRooms = it } }
                delay(if (com.betteranime.app.data.DataSaver.active) 90_000 else 30_000)
            }
        }
    }
    val list = rooms ?: return // Ainda carregando pela primeira vez: não ocupa espaço.
    // TV: sem salas, não ocupa o topo da tela inicial com o aviso (no celular o aviso convida a criar uma).
    if (list.isEmpty() && com.betteranime.app.data.Perf.tv) return
    Spacer(Modifier.height(24.dp))
    Row(Modifier.fillMaxWidth().padding(end = 15.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.padding(start = 15.dp).weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("SALAS AO VIVO", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Normal)
                if (list.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    LiveDot()
                    Spacer(Modifier.width(5.dp))
                    Text("${list.size}", color = LiveRed, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
            Box(Modifier.padding(top = 3.dp).width(47.dp).height(2.dp).background(BAColors.Underline))
        }
        Text("Ver todas", color = BAColors.AccentLight, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { SiteNav.open("/salas") }.padding(horizontal = 6.dp, vertical = 4.dp))
    }
    Spacer(Modifier.height(14.dp))
    if (list.isEmpty()) {
        Row(
            Modifier.padding(horizontal = 15.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF15161F))
                .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(14.dp)).clickable { SiteNav.open("/salas") }.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0x262A4CF0)), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Groups, null, tint = BAColors.AccentLight, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Nenhuma sala ao vivo agora", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("Abra um episódio e toque em Juntos para assistir com amigos.", color = Color(0xFF9A9EB0), fontSize = 12.5.sp, lineHeight = 16.sp)
            }
        }
        return
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 15.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list, key = { it.id }, contentType = { "sala" }) { room -> LiveRoomCard(room, cardWidth) }
    }
}

@Composable
private fun LiveRoomCard(room: Cloud.LiveRoom, width: Dp) {
    Box(
        Modifier.width(width).aspectRatio(16f / 10f).clip(RoundedCornerShape(12.dp)).background(BAColors.Surface)
            .clickable { SiteNav.open("/sala/${room.id}") }
    ) {
        var art by remember(room.art) { mutableStateOf(AvatarImages.peek(room.art)) }
        LaunchedEffect(room.art) { if (art == null && room.art.isNotBlank()) art = AvatarImages.load(room.art) }
        art?.let { Image(remember(it) { it.asImageBitmap() }, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
            ?: Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(Color(0xFF1B2450), Color(0xFF12121A)))), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.LiveTv, null, tint = Color(0x66FFFFFF), modifier = Modifier.size(40.dp))
            }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0x66000000), 0.35f to Color.Transparent, 1f to Color(0xE60A0B12))))
        // Topo: AO VIVO e quantas pessoas estão vendo.
        Row(Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(6.dp)).background(LiveRed)
            .padding(horizontal = 7.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White))
            Spacer(Modifier.width(5.dp))
            Text("AO VIVO", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
        }
        Row(Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(6.dp)).background(Color(0x99000000))
            .padding(horizontal = 7.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Visibility, null, tint = Color.White, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text("${room.people}", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
        // Embaixo: nome da sala, anime/episódio e quem criou.
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(room.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOf(room.animeTitle, if (room.movie) "Filme" else room.episodeLabel).filter { it.isNotBlank() }.distinct().joinToString(" · ")
            if (sub.isNotBlank() && sub != room.title) Text(sub, color = Color(0xFFC9CBD6), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(20.dp).clip(CircleShape).background(Color(0xFF1C1B22)), contentAlignment = Alignment.Center) { Avatar(room.ownerAvatar) }
                Spacer(Modifier.width(6.dp))
                Text(room.ownerName, color = Color(0xFFE1E3EC), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false))
                if (room.ownerVerified) { Spacer(Modifier.width(4.dp)); VerifiedBadge(13.dp) }
            }
        }
    }
}

/** Bolinha vermelha piscando (ao vivo). */
@Composable
private fun LiveDot() {
    // TV/modo leve: bolinha fixa (piscando, a tela inicial inteira era redesenhada o tempo todo).
    if (com.betteranime.app.data.Perf.lite) { Box(Modifier.size(8.dp).clip(CircleShape).background(LiveRed)); return }
    val pulse = rememberInfiniteTransition(label = "ao vivo")
    val a = pulse.animateFloat(1f, 0.25f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "pisca")
    // Lê a animação só no desenho: pisca sem recompor a tela inicial a cada quadro.
    Box(Modifier.size(8.dp).graphicsLayer { alpha = a.value }.clip(CircleShape).background(LiveRed))
}
