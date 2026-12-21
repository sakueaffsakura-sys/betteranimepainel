package com.betteranime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.CatalogEpisode
import com.betteranime.app.data.CatalogRef
import com.betteranime.app.data.Downloads
import com.betteranime.app.ui.components.BATopBar
import com.betteranime.app.ui.components.RemoteArt
import com.betteranime.app.ui.components.SectionTitle
import com.betteranime.app.ui.components.StripedScreen
import com.betteranime.app.ui.theme.BAColors

/** Episódios baixados: assistir sem internet, ver progresso e apagar. */
@Composable
fun DownloadsScreen(onMenu: () -> Unit, onSearch: () -> Unit, onPlay: (CatalogRef, CatalogEpisode, String) -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { Downloads.manager(context.applicationContext) }
    var confirmAll by remember { mutableStateOf(false) }
    val list = Downloads.items
    StripedScreen {
        Column(Modifier.fillMaxSize()) {
            BATopBar(onMenu, onSearch)
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle("DOWNLOADS")
                        Spacer(Modifier.weight(1f))
                        val first = list.firstOrNull { it.done }
                        if (first != null) Row(
                            Modifier.clip(RoundedCornerShape(18.dp)).background(BAColors.AccentLight)
                                .clickable { onPlay(first.ref(), first.ep(), first.language) }.padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Assistir", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (list.isNotEmpty()) Text("Apagar todos", color = Color(0xFFFF8A9A), fontSize = 13.sp,
                            modifier = Modifier.clickable { confirmAll = true }.padding(start = 10.dp, top = 6.dp, bottom = 6.dp, end = 4.dp))
                    }
                    Text("${list.count { it.done }} episódio(s) • ${formatBytes(Downloads.usedBytes())} usados. Ficam guardados dentro do app e tocam sem internet.",
                        color = BAColors.TextDim, fontSize = 12.5.sp, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp))
                }
                if (list.isEmpty()) item {
                    Text("Nenhum episódio baixado. No player, toque em \"BAIXAR EPISÓDIO\".", color = BAColors.TextDim, fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 30.dp))
                }
                items(list, key = { it.id }) { d ->
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xCC14141B))
                            .clickable(enabled = d.done) { onPlay(d.ref(), d.ep(), d.language) }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.width(64.dp).height(90.dp).clip(RoundedCornerShape(6.dp))) {
                            RemoteArt(d.image, d.title, Modifier.matchParentSize())
                            // Selo de play em cima da capa quando já dá para assistir.
                            if (d.done) Box(
                                Modifier.align(Alignment.Center).size(30.dp).clip(CircleShape).background(Color(0x99000000)),
                                contentAlignment = Alignment.Center
                            ) { Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(d.title, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("Episódio %02d".format(d.episode) + (if (d.season > 1) " • T${d.season}" else "") + " • ${d.language}",
                                color = BAColors.TextDim, fontSize = 12.5.sp)
                            Spacer(Modifier.height(6.dp))
                            when {
                                d.done -> Text("Pronto para assistir offline • ${formatBytes(d.bytes)}", color = Color(0xFF5FD795), fontSize = 12.sp)
                                d.failed -> Text("Falhou. Abra o episódio e toque em baixar de novo.", color = Color(0xFFFF8A9A), fontSize = 12.sp)
                                else -> {
                                    LinearProgressIndicator(progress = { d.percent / 100f }, modifier = Modifier.fillMaxWidth().height(4.dp),
                                        color = BAColors.AccentLight, trackColor = Color(0xFF2A2A35))
                                    Text("Baixando ${d.percent.toInt()}% • ${formatBytes(d.bytes)}", color = BAColors.TextDim, fontSize = 12.sp,
                                        modifier = Modifier.padding(top = 4.dp))
                                }
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        // Botão novo: assistir o episódio baixado.
                        if (d.done) Box(
                            Modifier.size(46.dp).clip(CircleShape).background(BAColors.AccentLight)
                                .clickable { onPlay(d.ref(), d.ep(), d.language) },
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Filled.PlayArrow, "Assistir", tint = Color.White, modifier = Modifier.size(28.dp)) }
                        Box(
                            Modifier.padding(start = 6.dp).size(40.dp).clip(CircleShape).clickable { Downloads.remove(context, d.id) },
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Outlined.DeleteOutline, "Apagar", tint = BAColors.TextDim, modifier = Modifier.size(24.dp)) }
                    }
                }
            }
        }
    }
    if (confirmAll) AlertDialog(
        onDismissRequest = { confirmAll = false },
        title = { Text("Apagar todos os downloads?") },
        text = { Text("Os episódios baixados serão removidos do aparelho.") },
        confirmButton = { TextButton(onClick = { Downloads.removeAll(context); confirmAll = false }) { Text("Apagar") } },
        dismissButton = { TextButton(onClick = { confirmAll = false }) { Text("Cancelar") } }
    )
}

internal fun formatBytes(b: Long): String = when {
    b >= 1L shl 30 -> "%.1f GB".format(b / (1L shl 30).toDouble())
    b >= 1L shl 20 -> "%.0f MB".format(b / (1L shl 20).toDouble())
    else -> "%.0f KB".format(b / 1024.0)
}
