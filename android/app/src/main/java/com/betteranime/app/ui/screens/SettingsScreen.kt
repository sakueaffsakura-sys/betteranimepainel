package com.betteranime.app.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.AppState
import com.betteranime.app.ui.components.BATopBar
import com.betteranime.app.ui.components.StripedScreen
import com.betteranime.app.ui.theme.BAColors
import kotlinx.coroutines.launch

// Medidas do print (720 px = 360 dp): cartões escuros com título sublinhado e itens cinza-claros.
private val CardBg = Color(0xC00B0E16)
private val ItemBg = Color(0xFF9C9C9E)
private val ItemTitle = Color(0xFF26262A)
private val ItemText = Color(0xFF55555B)

@Composable
fun SettingsScreen(onMenu: () -> Unit, onSearch: () -> Unit, onDownloads: () -> Unit = {}) {
    var suggesting by remember { mutableStateOf(false) }
    if (suggesting) SuggestionDialog { suggesting = false }
    var tvDialog by remember { mutableStateOf(false) }
    if (tvDialog) TvApproveDialog { tvDialog = false }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    var syncing by remember { mutableStateOf(false) }
    var notifyFav by remember { mutableStateOf(prefs.getBoolean("notify_fav_releases", true)) }
    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

    LaunchedEffect(Unit) { com.betteranime.app.data.Downloads.manager(context.applicationContext) }

    StripedScreen {
        Column(Modifier.fillMaxSize()) {
            BATopBar(onMenu, onSearch)
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .navigationBarsPadding().padding(horizontal = 15.dp)
            ) {
                Spacer(Modifier.height(14.dp))
                if (com.betteranime.app.data.Downloads.ENABLED || com.betteranime.app.data.Downloads.items.isNotEmpty()) SettingsCard("DOWNLOADS") {
                    // Os episódios ficam no armazenamento privado do app (protegidos), por isso não há pasta para escolher.
                    SettingsItem(Icons.Filled.Folder, "Episódios baixados",
                        "${com.betteranime.app.data.Downloads.items.count { it.done }} episódio(s) • ${formatBytes(com.betteranime.app.data.Downloads.usedBytes())}. Toque para ver e apagar.") {
                        onDownloads()
                    }
                }
                Spacer(Modifier.height(19.dp))
                SettingsCard("FAVORITOS") {
                    SettingsItem(
                        Icons.Filled.Favorite, "Sincronizar Favoritos",
                        "Sincronizar os seus favoritos para receber as notificações. Só será necessário da primeira vez, ou quando favoritar no site.",
                        busy = syncing
                    ) {
                        if (syncing) return@SettingsItem
                        syncing = true
                        scope.launch {
                            val ok = runCatching { AppState.syncLibrary() }.getOrDefault(false)
                            syncing = false
                            toast(if (ok) "Favoritos sincronizados com a conta" else "Sem conexão. Tente de novo.")
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    SettingsItem(Icons.Filled.NotificationsActive, "Avisar episódios novos",
                        "Notifica quando sair episódio novo de um anime favorito, mesmo com o app fechado.",
                        trailing = {
                            androidx.compose.material3.Switch(notifyFav, { v -> notifyFav = v; prefs.edit().putBoolean("notify_fav_releases", v).apply() },
                                colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = BAColors.Underline))
                        }) { notifyFav = !notifyFav; prefs.edit().putBoolean("notify_fav_releases", notifyFav).apply() }
                }
                Spacer(Modifier.height(19.dp))
                SettingsCard("NOTIFICAÇÕES") {
                    var notifyAll by remember { mutableStateOf(prefs.getBoolean("notify_all", true)) }
                    var quiet by remember { mutableStateOf(prefs.getBoolean("quiet_hours", false)) }
                    SettingsItem(Icons.Filled.NotificationsActive, "Notificações do app",
                        if (notifyAll) "Ligadas: convites, respostas, novos seguidores, VIP e episódios novos." else "Desligadas. Os avisos continuam na tela Avisos.",
                        trailing = {
                            androidx.compose.material3.Switch(notifyAll, { v -> notifyAll = v; prefs.edit().putBoolean("notify_all", v).apply() },
                                colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = BAColors.Underline))
                        }) { notifyAll = !notifyAll; prefs.edit().putBoolean("notify_all", notifyAll).apply() }
                    Spacer(Modifier.height(10.dp))
                    SettingsItem(Icons.Filled.Bedtime, "Horário de silêncio",
                        "Sem notificações das 22h às 8h.",
                        trailing = {
                            androidx.compose.material3.Switch(quiet, { v -> quiet = v; prefs.edit().putBoolean("quiet_hours", v).apply() },
                                colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = BAColors.Underline))
                        }) { quiet = !quiet; prefs.edit().putBoolean("quiet_hours", quiet).apply() }
                }
                Spacer(Modifier.height(19.dp))
                SettingsCard("INTERNET") {
                    // Economia de dados: toca em até 480p, não baixa capas antes da hora e deixa banners animados parados.
                    val modes = listOf("Desligada", "Só nos dados móveis", "Sempre")
                    val saver = com.betteranime.app.data.DataSaver.mode
                    SettingsItem(Icons.Filled.DataSaverOn, "Economia de dados",
                        "${modes[saver]}. Vídeo em até 480p, menos imagens baixadas antes da hora e banners animados parados. Toque para mudar.") {
                        com.betteranime.app.data.DataSaver.set((saver + 1) % 3)
                        toast("Economia de dados: " + modes[com.betteranime.app.data.DataSaver.mode])
                    }
                    Spacer(Modifier.height(10.dp))
                    // Limpar cache: fotos, capas, banners e vídeos de banner guardados (os downloads ficam).
                    var cacheSize by remember { mutableStateOf(-1L) }
                    LaunchedEffect(Unit) { cacheSize = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { cacheBytes(context) } }
                    SettingsItem(Icons.Filled.CleaningServices, "Limpar cache",
                        (if (cacheSize >= 0) formatBytes(cacheSize) + " em fotos, capas e banners guardados. " else "") + "Os episódios baixados não são apagados.") {
                        scope.launch {
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { clearImageCache(context) }
                            cacheSize = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { cacheBytes(context) }
                            toast("Cache limpo")
                        }
                    }
                }
                Spacer(Modifier.height(19.dp))
                if (!com.betteranime.app.ui.components.Tv.isTv(LocalContext.current)) {
                    SettingsCard("TV") {
                        SettingsItem(Icons.Filled.Tv, "Entrar na TV",
                            "Abra o Better Anime na TV e digite aqui o código que aparece nela. A TV entra na sua conta sem senha.") { tvDialog = true }
                    }
                    Spacer(Modifier.height(19.dp))
                }
                SettingsCard("SUGESTÕES") {
                    SettingsItem(Icons.Filled.Lightbulb, "O que você quer no app?",
                        "Mande uma ideia, peça um anime ou conte um problema. A equipe lê tudo.") { suggesting = true }
                }
                Spacer(Modifier.height(19.dp))
                SettingsCard("SOBRE") {
                    SettingsItem(Icons.Filled.Info, "Política de privacidade",
                        "O que o app coleta, para que usa e como excluir seus dados.") { Legal.open(context, Legal.PRIVACY) }
                    Spacer(Modifier.height(10.dp))
                    SettingsItem(Icons.Filled.Info, "Versão",
                        "Better Anime ${com.betteranime.app.BuildConfig.VERSION_NAME} (${com.betteranime.app.BuildConfig.VERSION_CODE})") {}
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(CardBg)
            .padding(start = 9.5.dp, end = 9.5.dp, top = 8.dp, bottom = 19.dp)
    ) {
        Column(Modifier.padding(start = 0.5.dp)) {
            Text(title, color = Color.White, fontSize = 16.5.sp)
            Box(Modifier.padding(top = 2.dp).width(75.dp).height(2.5.dp).background(BAColors.Underline))
        }
        Spacer(Modifier.height(27.dp))
        content()
    }
}

@Composable
private fun SettingsItem(
    icon: ImageVector, title: String, subtitle: String?, busy: Boolean = false,
    trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 69.dp).clip(RoundedCornerShape(4.dp)).background(ItemBg)
            .clickable(onClick = onClick).padding(start = 15.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(26.dp), contentAlignment = Alignment.Center) {
            if (busy) CircularProgressIndicator(Modifier.size(14.dp), color = Color.White, strokeWidth = 2.dp)
            else Icon(icon, null, tint = Color.White, modifier = Modifier.size(13.dp))
        }
        Spacer(Modifier.width(15.dp))
        Column(Modifier.weight(1f).align(Alignment.Top).padding(top = 6.dp)) {
            Text(title, color = ItemTitle, fontSize = 15.sp)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = ItemText, fontSize = 13.sp, lineHeight = 16.sp)
            }
        }
        trailing?.invoke()
    }
}

/** Libera a TV que mostra o código (login da TV pelo celular). */
@Composable
private fun TvApproveDialog(onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose, containerColor = Color(0xFF1E2030),
        title = { Text("Entrar na TV", color = Color.White) },
        text = {
            Column {
                Text("Digite o código de 6 letras que aparece na TV.", color = Color(0xFFB4B8C8), fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF14151F)).padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center) {
                    if (code.isEmpty()) Text("ABC 123", color = Color(0xFF5E6276), fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
                    androidx.compose.foundation.text.BasicTextField(code, { v -> code = v.uppercase().filter { it.isLetterOrDigit() }.take(6); error = null },
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Characters),
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                            letterSpacing = 4.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White), modifier = Modifier.fillMaxWidth())
                }
                error?.let { Spacer(Modifier.height(8.dp)); Text(it, color = Color(0xFFFF8A8A), fontSize = 13.sp) }
                Spacer(Modifier.height(8.dp))
                Text("Só confirme códigos da sua própria TV.", color = Color(0xFF8E93A6), fontSize = 12.sp)
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(enabled = code.length == 6 && !busy, onClick = {
                busy = true
                scope.launch {
                    val r = runCatching { com.betteranime.app.data.Cloud.tvLoginApprove(code) }.getOrElse { "Sem conexão. Tente de novo." }
                    busy = false
                    if (r.isBlank()) { android.widget.Toast.makeText(context, "Pronto! A TV vai entrar em instantes.", android.widget.Toast.LENGTH_LONG).show(); onClose() }
                    else error = r
                }
            }) { Text(if (busy) "Liberando…" else "Liberar TV", color = BAColors.AccentLight) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onClose) { Text("Cancelar", color = Color(0xFFB4B8C8)) } }
    )
}

/** Caixa "O que você quer no app?". */
@Composable
private fun SuggestionDialog(onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf("ideia") }
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose, containerColor = Color(0xFF1E2030),
        title = { Text("O que você quer no app?", color = Color.White) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ideia" to "💡 Ideia", "anime" to "🎬 Anime", "problema" to "🐞 Problema").forEach { (k, l) ->
                        Box(Modifier.clip(RoundedCornerShape(14.dp)).background(if (kind == k) BAColors.Underline else Color(0x22FFFFFF))
                            .clickable { kind = k }.padding(horizontal = 10.dp, vertical = 6.dp)) { Text(l, color = Color.White, fontSize = 13.sp) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().heightIn(min = 110.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF14151F)).padding(12.dp)) {
                    if (text.isEmpty()) Text(when (kind) { "anime" -> "Qual anime você quer ver aqui?"; "problema" -> "O que aconteceu?"; else -> "Conte sua ideia" },
                        color = Color(0xFF8E93A6), fontSize = 14.sp)
                    androidx.compose.foundation.text.BasicTextField(text, { text = it.take(600) },
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 15.sp),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White), modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(enabled = text.trim().length >= 3 && !busy, onClick = {
                busy = true
                scope.launch {
                    val r = runCatching { com.betteranime.app.data.Cloud.sendSuggestion(kind, text) }
                    busy = false
                    val msg = r.exceptionOrNull()?.message?.takeIf { it.contains("5 sugestões") } ?: if (r.isSuccess) "Obrigado! A equipe vai ler." else "Não foi possível enviar agora."
                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                    if (r.isSuccess) onClose()
                }
            }) { Text(if (busy) "Enviando…" else "Enviar", color = BAColors.AccentLight) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onClose) { Text("Cancelar", color = Color(0xFFB4B8C8)) } }
    )
}

// Pastas de cache de imagens do app (o cache de vídeo do player e os downloads ficam de fora).
private val IMAGE_CACHE_DIRS = listOf("perfil_img", "perfil_video", "catalog_art")
private fun cacheBytes(context: android.content.Context): Long =
    context.cacheDir.listFiles().orEmpty().filter { it.isDirectory && it.name in IMAGE_CACHE_DIRS }.sumOf { d -> d.walkTopDown().filter { it.isFile }.sumOf { it.length() } }
private fun clearImageCache(context: android.content.Context) {
    context.cacheDir.listFiles().orEmpty().filter { it.isDirectory && it.name in IMAGE_CACHE_DIRS }.forEach { d ->
        d.listFiles().orEmpty().forEach { it.deleteRecursively() }
    }
}
