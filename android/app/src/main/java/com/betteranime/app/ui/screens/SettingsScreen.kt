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
                SettingsCard("INTERNET") {
                    // Economia de dados: toca em até 480p, não baixa capas antes da hora e deixa banners animados parados.
                    val modes = listOf("Desligada", "Só nos dados móveis", "Sempre")
                    val saver = com.betteranime.app.data.DataSaver.mode
                    SettingsItem(Icons.Filled.DataSaverOn, "Economia de dados",
                        "${modes[saver]}. Vídeo em até 480p, menos imagens baixadas antes da hora e banners animados parados. Toque para mudar.") {
                        com.betteranime.app.data.DataSaver.set((saver + 1) % 3)
                        toast("Economia de dados: " + modes[com.betteranime.app.data.DataSaver.mode])
                    }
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

