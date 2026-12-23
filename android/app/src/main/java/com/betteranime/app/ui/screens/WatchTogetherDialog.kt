package com.betteranime.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.CatalogEpisode
import com.betteranime.app.data.CatalogRef
import com.betteranime.app.data.Cloud
import com.betteranime.app.ui.SiteNav
import kotlinx.coroutines.launch

private val TogetherBlue = Color(0xFF2F6BFF)

/** Linha abaixo do vídeo (retrato): abre a sala para assistir com os amigos. */
@Composable
internal fun WatchTogetherRow(onClick: () -> Unit) {
    Row(
        Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .border(BorderStroke(1.dp, Color(0x332F6BFF)), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Groups, null, tint = Color(0xFF8FB0FF), modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Assistir junto", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("Crie uma sala com chat e voz e chame seus amigos", color = Color(0xFF9A9CA8), fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Cria a sala com o episódio atual, a partir do ponto em que o vídeo está, e abre a sala. */
@Composable
internal fun WatchTogetherDialog(ref: CatalogRef, episode: CatalogEpisode, language: String, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var public by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val animeId = ref.path.removePrefix("/anime/").takeIf { it.matches(Regex("[A-Za-z0-9_-]{1,80}")) }
    val episodeId = episode.episodeId
    val label = "T${episode.season} • Episódio %02d".format(episode.number)

    fun create() {
        if (animeId == null || episodeId == null) { error = "Este episódio ainda não pode virar sala."; return }
        busy = true; error = null
        scope.launch {
            val dur = PlayerSession.lastDur
            val at = PlayerSession.lastPos.takeIf { dur <= 0 || it < dur - 30_000 } ?: 0L
            runCatching {
                Cloud.createRoom(animeId, ref.title, ref.imageUrl, episodeId, label, movie = false,
                    language = language, positionSec = at / 1000, public = public)
            }.onSuccess { id ->
                busy = false
                onDismiss()
                SiteNav.replace("/sala/$id")
            }.onFailure {
                busy = false
                error = it.message?.takeIf { m -> m.length < 120 } ?: "Não foi possível criar a sala."
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = Color(0xFF1A1A22),
        title = { Column {
            Text("Assistir junto", color = Color.White, fontWeight = FontWeight.Bold)
            Text("${ref.title} · $label", color = Color(0xFF9A9CA8), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } },
        text = {
            Column {
                Text("Vocês assistem sincronizados, com chat escrito e de voz. Você controla o vídeo; quem entrar acompanha.",
                    color = Color(0xFFDADAE0), fontSize = 14.sp, lineHeight = 19.sp)
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { public = !public }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Sala pública", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(if (public) "Aparece na lista de salas para todos" else "Só entra quem tiver o link",
                            color = Color(0xFF9A9CA8), fontSize = 12.sp)
                    }
                    Switch(checked = public, onCheckedChange = { public = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = TogetherBlue, checkedThumbColor = Color.White))
                }
                error?.let { Text(it, color = Color(0xFFFF7B8A), fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp)) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = ::create) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                else Text("Criar sala", color = Color(0xFF8FB0FF), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancelar", color = Color(0xFFB9BBC6)) } }
    )
}
