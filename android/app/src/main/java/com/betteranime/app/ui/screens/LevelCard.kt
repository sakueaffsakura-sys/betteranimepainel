package com.betteranime.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.MilitaryTech
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.AppState
import kotlin.math.floor
import kotlin.math.sqrt

/** Nível pelo número de episódios assistidos: 5, 20, 45, 80, 125… episódios para subir (fica mais difícil). */
internal object Levels {
    fun level(episodes: Int) = floor(sqrt(episodes / 5.0)).toInt() + 1
    fun startOf(level: Int) = 5 * (level - 1) * (level - 1)
    fun title(level: Int) = when {
        level >= 20 -> "Lenda"
        level >= 15 -> "Sensei"
        level >= 10 -> "Otaku raiz"
        level >= 6 -> "Maratonista"
        level >= 3 -> "Fã de anime"
        else -> "Iniciante"
    }
}

private data class Medal(val icon: ImageVector, val color: Color, val name: String, val how: String, val done: Boolean)

/** Nível e conquistas da conta (calculados no celular com a lista do perfil em uso). */
@Composable
internal fun LevelCard(verified: Boolean) {
    val context = LocalContext.current
    val episodes = AppState.watched.values.sumOf { it.size }
    val animes = AppState.watched.count { it.value.isNotEmpty() }
    val favs = AppState.favorites.size
    val done = AppState.completed.size
    val lvl = Levels.level(episodes)
    val start = Levels.startOf(lvl)
    val next = Levels.startOf(lvl + 1)
    val progress by animateFloatAsState(((episodes - start).toFloat() / (next - start).coerceAtLeast(1)).coerceIn(0f, 1f), label = "nível")
    val medals = listOf(
        Medal(Icons.Outlined.PlayCircle, Color(0xFF5B8CFF), "Primeiro episódio", "Assista 1 episódio", episodes >= 1),
        Medal(Icons.Outlined.Bolt, Color(0xFFFFB547), "Dez de uma vez", "Assista 10 episódios", episodes >= 10),
        Medal(Icons.Outlined.LiveTv, Color(0xFFFF6B8B), "Maratona", "Assista 50 episódios", episodes >= 50),
        Medal(Icons.Outlined.MilitaryTech, Color(0xFF9D7BFF), "Centenário", "Assista 100 episódios", episodes >= 100),
        Medal(Icons.Outlined.EmojiEvents, Color(0xFFF5C542), "Quinhentos", "Assista 500 episódios", episodes >= 500),
        Medal(Icons.Outlined.Explore, Color(0xFF34D399), "Explorador", "Assista 10 animes diferentes", animes >= 10),
        Medal(Icons.Filled.Favorite, Color(0xFFFF5C7A), "Colecionador", "Tenha 10 favoritos", favs >= 10),
        Medal(Icons.Outlined.TaskAlt, Color(0xFF4FD1C5), "Até o fim", "Complete 5 animes", done >= 5),
        Medal(Icons.Filled.WorkspacePremium, Color(0xFFF5C542), "VIP", "Seja VIP", AppState.isVip),
        Medal(Icons.Filled.Verified, Color(0xFF3D9BFF), "Verificado", "Tenha a conta verificada", verified),
    )
    val got = medals.count { it.done }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xCC14151F))
        .border(1.dp, Color(0x262A4CF0), RoundedCornerShape(16.dp)).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF2A4CF0), Color(0xFF7C5CFF)))),
                contentAlignment = Alignment.Center) {
                Text("$lvl", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Nível $lvl · ${Levels.title(lvl)}", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("$episodes episódio(s) · faltam ${next - episodes} para o nível ${lvl + 1}", color = Color(0xFFB4B8C8), fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0x332A4CF0))) {
            Box(Modifier.fillMaxWidth(progress).fillMaxHeight().clip(RoundedCornerShape(4.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFF2A4CF0), Color(0xFF9D7BFF)))))
        }
        Spacer(Modifier.height(14.dp))
        Text("Conquistas · $got de ${medals.size}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(medals, key = { it.name }) { m ->
                Column(Modifier.width(78.dp).clip(RoundedCornerShape(12.dp)).background(if (m.done) Color(0x332A4CF0) else Color(0x14FFFFFF))
                    .clickable { android.widget.Toast.makeText(context, (if (m.done) "Conquistada: " else "Para ganhar: ") + m.how, android.widget.Toast.LENGTH_SHORT).show() }
                    .padding(vertical = 10.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(if (m.done) m.color.copy(alpha = 0.18f) else Color(0x0FFFFFFF)),
                        contentAlignment = Alignment.Center) {
                        Icon(m.icon, null, tint = if (m.done) m.color else Color(0xFF5C6072), modifier = Modifier.size(23.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(m.name, color = if (m.done) Color.White else Color(0xFF7D8193), fontSize = 11.sp, textAlign = TextAlign.Center,
                        lineHeight = 13.sp, maxLines = 2)
                }
            }
        }
    }
}
