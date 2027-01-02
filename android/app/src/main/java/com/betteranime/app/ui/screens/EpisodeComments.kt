package com.betteranime.app.ui.screens

import com.betteranime.app.ui.components.tvFieldEscape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.border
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

/** Estado dos comentários de um episódio (os mesmos do site, guardados no servidor do Better Anime). */
class CommentsState(val episodeKey: String) {
    var comments by mutableStateOf<List<Cloud.Comment>>(emptyList())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var draft by mutableStateOf("")
    var posting by mutableStateOf(false)
    /** Respondendo a este comentário (null = comentário novo). */
    var replyTo by mutableStateOf<Cloud.Comment?>(null)
    var spoiler by mutableStateOf(false)
    /** Spoilers que a pessoa já abriu. */
    val revealed = mutableStateListOf<Long>()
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
        runCatching { Cloud.postComment(episodeKey, text, replyTo?.let { it.parentId ?: it.id }, spoiler) }
            .onSuccess { draft = ""; replyTo = null; spoiler = false; reload() }
            .onFailure { error = it.message?.takeIf { m -> m.contains("Aguarde") } ?: "Não foi possível enviar." }
        posting = false
    }

    suspend fun delete(c: Cloud.Comment) {
        runCatching { Cloud.deleteComment(c.id) }.onSuccess { comments = comments.filterNot { it.id == c.id || it.parentId == c.id } }
    }

    suspend fun like(c: Cloud.Comment) {
        // Muda na hora e confirma com o servidor.
        fun set(liked: Boolean, n: Int) { comments = comments.map { if (it.id == c.id) it.copy(liked = liked, likes = n) else it } }
        set(!c.liked, (c.likes + if (c.liked) -1 else 1).coerceAtLeast(0))
        runCatching { Cloud.toggleLike(c.id) }.onSuccess { (l, n) -> set(l, n) }.onFailure { set(c.liked, c.likes) }
    }
}

/** Itens da lista: campo para escrever + comentários (mais novos primeiro), respostas embaixo de cada um. */
fun LazyListScope.commentItems(state: CommentsState, onSend: () -> Unit, onDelete: (Cloud.Comment) -> Unit,
                               onLike: (Cloud.Comment) -> Unit = {}) {
    item(key = "comment-input") {
        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            state.replyTo?.let { r ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)).background(Color(0xFF20222E))
                    .padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Respondendo a ${r.author}", color = Color(0xFF9DB2FF), fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text("✕", color = BAColors.TextDim, fontSize = 14.sp, modifier = Modifier.clickable { state.replyTo = null }.padding(4.dp))
                }
            }
            // TV: passar pelo campo com o controle não abre o teclado (abre ao apertar OK).
            val tv = com.betteranime.app.data.Perf.tv
            var draftFocused by remember { mutableStateOf(false) }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(BAColors.Surface)
                    .then(if (tv && draftFocused) Modifier.border(3.dp, Color.White, RoundedCornerShape(6.dp)) else Modifier)
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
                    if (state.draft.isEmpty()) Text((if (state.replyTo != null) "Escreva sua resposta…" else "Escreva um comentário…") +
                        if (tv && draftFocused) " (aperte OK)" else "", color = BAColors.TextDim, fontSize = 14.sp)
                    BasicTextField(
                        value = state.draft, onValueChange = { state.draft = it.take(500) },
                        textStyle = TextStyle(color = Color(0xFFE2E2E8), fontSize = 14.sp),
                        cursorBrush = SolidColor(Color.White), maxLines = 4,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, showKeyboardOnFocus = !tv),
                        keyboardActions = KeyboardActions(onSend = { onSend() }),
                        modifier = Modifier.fillMaxWidth().onFocusChanged { draftFocused = it.isFocused }.tvFieldEscape()
                    )
                }
                Box(Modifier.size(44.dp).clip(CircleShape).clickable(enabled = !state.posting && state.draft.isNotBlank(), onClick = onSend),
                    contentAlignment = Alignment.Center) {
                    if (state.posting) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                    else Icon(Icons.AutoMirrored.Filled.Send, "Enviar",
                        tint = if (state.draft.isNotBlank()) Color(0xFF6C93C8) else BAColors.TextDim, modifier = Modifier.size(22.dp))
                }
            }
            // Spoiler: o texto fica escondido até a pessoa tocar.
            Row(Modifier.padding(top = 6.dp).clip(RoundedCornerShape(6.dp)).clickable { state.spoiler = !state.spoiler }.padding(4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(18.dp).clip(RoundedCornerShape(4.dp)).background(if (state.spoiler) Color(0xFFE5484D) else Color(0x22FFFFFF)),
                    contentAlignment = Alignment.Center) { if (state.spoiler) Text("✓", color = Color.White, fontSize = 12.sp) }
                Spacer(Modifier.width(8.dp))
                Text("Tem spoiler", color = Color(0xFFB9BDC8), fontSize = 13.sp)
            }
        }
    }
    state.error?.let { msg ->
        item(key = "comment-error") { Text(msg, color = Color(0xFFFF7B8A), fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp, start = 4.dp)) }
    }
    val top = state.comments.filter { it.parentId == null }
    val replies = state.comments.filter { it.parentId != null }.groupBy { it.parentId }
    if (state.loading && state.comments.isEmpty()) {
        item(key = "comment-loading") {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
            }
        }
    } else if (top.isEmpty() && state.error == null) {
        item(key = "comment-empty") {
            Text("Nenhum comentário ainda. Seja o primeiro!", color = BAColors.TextDim, fontSize = 13.sp,
                modifier = Modifier.padding(start = 4.dp, bottom = 16.dp))
        }
    }
    top.forEach { c ->
        item(key = "c" + c.id) { CommentRow(c, state, onDelete, onLike, reply = false) }
        replies[c.id].orEmpty().sortedBy { it.createdAt }.forEach { r ->
            item(key = "c" + r.id) { CommentRow(r, state, onDelete, onLike, reply = true) }
        }
    }
}

@Composable
private fun CommentRow(c: Cloud.Comment, state: CommentsState, onDelete: (Cloud.Comment) -> Unit, onLike: (Cloud.Comment) -> Unit, reply: Boolean) {
    // Tocar na foto ou no nome abre o perfil público (seguir, amigos, selo).
    val openProfile = { if (c.userId.isNotBlank()) com.betteranime.app.ui.SiteNav.open("/u/${c.userId}") }
    Row(Modifier.fillMaxWidth().padding(start = if (reply) 44.dp else 0.dp, bottom = 12.dp)) {
        Box(Modifier.size(if (reply) 28.dp else 34.dp).clip(CircleShape).background(Color(0xFF1C1B22)).clickable { openProfile() },
            contentAlignment = Alignment.Center) { Avatar(c.avatar) }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.author, color = Color(0xFFB9BDC8), fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { openProfile() })
                if (c.verified) { Spacer(Modifier.width(4.dp)); VerifiedBadge(14.dp) }
                Spacer(Modifier.width(8.dp))
                Text(timeAgo(c.createdAt), color = BAColors.TextDim, fontSize = 11.sp)
            }
            Spacer(Modifier.height(2.dp))
            if (c.spoiler && c.id !in state.revealed && c.userId != Cloud.userId) {
                Text("Spoiler — toque para ver", color = Color(0xFFFFB3B8), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0x33E5484D)).clickable { state.revealed.add(c.id) }
                        .padding(horizontal = 10.dp, vertical = 6.dp))
            } else Text(c.body, color = Color(0xFFDADAE0), fontSize = 14.sp, lineHeight = 19.sp)
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable { onLike(c) }.padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (c.liked) "♥" else "♡", color = if (c.liked) Color(0xFFFF5C7A) else BAColors.TextDim, fontSize = 15.sp)
                    if (c.likes > 0) { Spacer(Modifier.width(4.dp)); Text("${c.likes}", color = BAColors.TextDim, fontSize = 12.sp) }
                }
                Spacer(Modifier.width(14.dp))
                Text("Responder", color = BAColors.TextDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { state.replyTo = c }.padding(horizontal = 4.dp, vertical = 2.dp))
            }
        }
        if (c.userId == Cloud.userId) {
            Icon(Icons.Outlined.DeleteOutline, "Apagar", tint = BAColors.TextDim, modifier = Modifier.size(20.dp).clickable { onDelete(c) })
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
