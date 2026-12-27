package com.betteranime.app.ui.screens

import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Campaign
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.AppState
import com.betteranime.app.data.Cloud
import com.betteranime.app.data.NoticeStore
import com.betteranime.app.ui.SiteNav
import com.betteranime.app.ui.theme.BAColors

/** Avisos da conta: VIP, convites dos amigos para salas e avisos gerais do Better Anime. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun NoticesScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var list by remember { mutableStateOf<List<Cloud.Notice>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    // O que já tinha sido visto ao abrir a tela: os mais novos ficam com o pontinho até sair daqui.
    val seenBefore = remember { NoticeStore.lastSeen(context) }
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        failed = false
        runCatching { Cloud.recentNotices() }.onSuccess { l ->
            list = l.filter { it.kind != "vip" || AppState.isVip || System.currentTimeMillis() - it.createdAt < 30L * 86_400_000 }
            l.maxOfOrNull { it.id }?.let { NoticeStore.markSeen(context, it) }
        }.onFailure { if (list == null) failed = true }
        refreshing = false
    }
    Box(Modifier.fillMaxSize().background(BAColors.Background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Color.White) }
                Text("Avisos", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            val l = list
            // Puxar para baixo busca avisos novos.
            androidx.compose.material3.pulltorefresh.PullToRefreshBox(isRefreshing = refreshing,
                onRefresh = { refreshing = true; attempt++ }, modifier = Modifier.fillMaxSize()) {
            when {
                l == null && !failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = BAColors.AccentLight) }
                l == null -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("Não foi possível carregar os avisos.", color = BAColors.TextDim)
                    TextButton(onClick = { attempt++ }) { Text("Tentar de novo", color = BAColors.AccentLight) }
                }
                l.isEmpty() -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(Icons.Outlined.NotificationsNone, null, tint = BAColors.TextDim, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("Nenhum aviso por enquanto.", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("Convites dos amigos para assistir junto e novidades aparecem aqui.", color = BAColors.TextDim,
                        fontSize = 13.sp, textAlign = TextAlign.Center)
                }
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(l, key = { it.id }) { n -> NoticeCard(n, isNew = n.id > seenBefore) }
                }
            }
            }
        }
    }
}

@Composable
private fun NoticeCard(n: Cloud.Notice, isNew: Boolean) {
    val room = n.roomLink?.takeIf { !n.stale }
    val (icon, ring) = when (n.kind) {
        "vip" -> Icons.Filled.WorkspacePremium to Color(0xFFF5C542)
        "sala" -> Icons.Outlined.LiveTv to Color(0xFF5B8CFF)
        "social" -> Icons.Outlined.Group to Color(0xFF34D399)
        else -> Icons.Outlined.Campaign to Color(0xFF6E95F5)
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (isNew) Color(0xFF171B2E) else Color(0xFF15161F))
            .border(1.dp, if (isNew) Color(0x552A4CF0) else Color(0x14FFFFFF), RoundedCornerShape(14.dp))
            .then(when {
                room != null -> Modifier.clickable { SiteNav.open(room) }
                n.profileLink != null -> Modifier.clickable { SiteNav.open(n.profileLink!!) }
                else -> Modifier
            }).padding(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(ring.copy(alpha = 0.16f)).border(1.5.dp, ring.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center) { Icon(icon, null, tint = ring, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(n.about, color = if (n.kind == "vip") Color(0xFFF5C542) else Color.White, fontSize = 15.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                if (isNew) { Spacer(Modifier.width(6.dp)); Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF2A8CF0))) }
            }
            if (n.message.isNotBlank()) Text(n.message, color = Color(0xFFC9CBD6), fontSize = 14.sp, lineHeight = 19.sp)
            Spacer(Modifier.height(4.dp))
            Text(ago(n.createdAt), color = BAColors.TextDim, fontSize = 12.sp)
            if (room != null) {
                Spacer(Modifier.height(8.dp))
                Box(Modifier.clip(RoundedCornerShape(18.dp)).background(BAColors.Accent).clickable { SiteNav.open(room) }
                    .padding(horizontal = 18.dp, vertical = 8.dp)) {
                    Text("Entrar na sala", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            } else if (n.kind == "sala") Text("Convite expirado", color = BAColors.TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

private fun ago(ms: Long): String {
    if (ms <= 0) return ""
    val s = (System.currentTimeMillis() - ms) / 1000
    return when {
        s < 60 -> "agora"
        s < 3600 -> "há ${s / 60} min"
        s < 86_400 -> "há ${s / 3600} h"
        s < 2 * 86_400 -> "ontem"
        s < 30 * 86_400 -> "há ${s / 86_400} dias"
        else -> java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale("pt", "BR")).format(java.util.Date(ms))
    }
}
