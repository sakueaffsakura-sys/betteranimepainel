package com.betteranime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.Cloud
import com.betteranime.app.ui.theme.BAColors

/** Estado dos comentários de um episódio (do próprio app, guardados no Supabase). */
class CommentsState(val episodeKey: String) {
    var comments by mutableStateOf<List<Cloud.Comment>>(emptyList())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var draft by mutableStateOf("")
    var posting by mutableStateOf(false)
    private var loaded = false

    suspend fun loadIfNeeded() { if (!loaded) reload() }

    suspend fun reload() {
        loading = true; error = null
        runCatching { Cloud.loadComments(episodeKey) }
            .onSuccess { comments = it; loaded = true }
            .onFailure { error = if (it is java.io.IOException) "Sem conexão." else "Não foi possível carregar os comentários." }
        loading = false
    }

    suspend fun post() {
        val text = draft.trim()
        if (text.isEmpty() || posting) return
        posting = true; error = null
        runCatching { Cloud.postComment(episodeKey, text) }
            .onSuccess { draft = ""; reload() }
            .onFailure { error = it.message?.takeIf { m -> m.contains("Aguarde") } ?: "Não foi possível enviar." }
        posting = false
    }

    suspend fun delete(c: Cloud.Comment) {
        runCatching { Cloud.deleteComment(c.id) }.onSuccess { comments = comments.filterNot { it.id == c.id } }
    }
}

/** Itens da lista: campo para escrever + comentários (mais novos primeiro). */
fun LazyListScope.commentItems(state: CommentsState, onSend: () -> Unit, onDelete: (Cloud.Comment) -> Unit) {
    item(key = "comment-input") {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(6.dp))
                .background(BAColors.Surface).padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
                if (state.draft.isEmpty()) Text("Escreva um comentário…", color = BAColors.TextDim, fontSize = 14.sp)
                BasicTextField(
                    value = state.draft, onValueChange = { state.draft = it.take(500) },
                    textStyle = TextStyle(color = Color(0xFFE2E2E8), fontSize = 14.sp),
                    cursorBrush = SolidColor(Color.White), maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSend() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Box(Modifier.size(44.dp).clip(CircleShape).clickable(enabled = !state.posting && state.draft.isNotBlank(), onClick = onSend),
                contentAlignment = Alignment.Center) {
                if (state.posting) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                else Icon(Icons.AutoMirrored.Filled.Send, "Enviar",
                    tint = if (state.draft.isNotBlank()) Color(0xFF6C93C8) else BAColors.TextDim, modifier = Modifier.size(22.dp))
            }
        }
    }
    state.error?.let { msg ->
        item(key = "comment-error") { Text(msg, color = Color(0xFFFF7B8A), fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp, start = 4.dp)) }
    }
    if (state.loading && state.comments.isEmpty()) {
        item(key = "comment-loading") {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
            }
        }
    } else if (state.comments.isEmpty() && state.error == null) {
        item(key = "comment-empty") {
            Text("Nenhum comentário ainda. Seja o primeiro!", color = BAColors.TextDim, fontSize = 13.sp,
                modifier = Modifier.padding(start = 4.dp, bottom = 16.dp))
        }
    }
    items(state.comments, key = { "c" + it.id }) { c ->
        // Tocar na foto ou no nome abre o perfil público (seguir, amigos, selo).
        val openProfile = { if (c.userId.isNotBlank()) com.betteranime.app.ui.SiteNav.open("/u/${c.userId}") }
        Row(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(Color(0xFF1C1B22)).clickable { openProfile() }, contentAlignment = Alignment.Center) {
                Avatar(c.avatar)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(c.author, color = Color(0xFFB9BDC8), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { openProfile() })
                    if (c.verified) {
                        Spacer(Modifier.width(4.dp))
                        VerifiedBadge(14.dp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(timeAgo(c.createdAt), color = BAColors.TextDim, fontSize = 11.sp)
                }
                Spacer(Modifier.height(2.dp))
                Text(c.body, color = Color(0xFFDADAE0), fontSize = 14.sp, lineHeight = 19.sp)
            }
            if (c.userId == Cloud.userId) {
                Icon(Icons.Outlined.DeleteOutline, "Apagar", tint = BAColors.TextDim,
                    modifier = Modifier.size(20.dp).clickable { onDelete(c) })
            }
        }
    }
}

private fun timeAgo(ms: Long): String {
    if (ms <= 0) return ""
    val s = (System.currentTimeMillis() - ms) / 1000
    return when {
        s < 60 -> "agora"
        s < 3600 -> "${s / 60} min"
        s < 86_400 -> "${s / 3600} h"
        s < 30 * 86_400 -> "${s / 86_400} d"
        else -> java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale("pt", "BR")).format(java.util.Date(ms))
    }
}

/** Selo azul de conta verificada (o mesmo do site). */
@Composable
internal fun VerifiedBadge(size: androidx.compose.ui.unit.Dp) {
    Icon(androidx.compose.material.icons.Icons.Filled.Verified, "Conta verificada", tint = Color(0xFF3B8CFF), modifier = Modifier.size(size))
}
