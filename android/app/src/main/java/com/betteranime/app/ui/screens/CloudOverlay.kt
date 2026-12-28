package com.betteranime.app.ui.screens

import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.betteranime.app.BuildConfig
import com.betteranime.app.R
import com.betteranime.app.data.Ads
import com.betteranime.app.data.AppState
import com.betteranime.app.data.Cloud
import com.betteranime.app.data.PlayUpdate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.lifecycle.repeatOnLifecycle

/** Lê a configuração do painel, aplica atualização obrigatória e mostra as notificações. */
@Composable
fun CloudGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    var config by remember { mutableStateOf<Cloud.Config?>(null) }
    var dismissedOptional by rememberSaveable { mutableStateOf(false) }

    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        // Lê ao abrir, ao voltar para o app (se passou 1 min) e a cada 10 min com o app aberto.
        // Em segundo plano não consulta o servidor: economiza dados, bateria e requisições.
        var lastFetch = 0L
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                if (System.currentTimeMillis() - lastFetch >= 60_000L) {
                    runCatching { Cloud.config() }.onSuccess {
                        lastFetch = System.currentTimeMillis()
                        if (it != config) config = it; Ads.configure(context, it)
                        com.betteranime.app.data.Appearance.apply(context, it)
                        com.betteranime.app.data.Downloads.applySwitches(context, it.downloadsAnime, it.downloadsFilms)
                        com.betteranime.app.data.Watermark.seconds = it.watermarkSeconds
                        if (AppState.socialLinks != it.links) AppState.socialLinks = it.links
                    }
                }
                delay(10 * 60_000L)
            }
        }
    }

    // Situação da atualização no Google Play, relida toda vez que o app volta para a frente.
    var playInfo by remember { mutableStateOf<com.google.android.play.core.appupdate.AppUpdateInfo?>(null) }
    var playChecked by remember { mutableStateOf(false) }
    val updateLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()) { }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            playInfo = PlayUpdate.info(context); playChecked = true
            PlayUpdate.onResume(playInfo)
        }
    }

    val cfg = config
    val outdated = cfg != null && cfg.latestVersion > BuildConfig.VERSION_CODE
    val playAvailable = PlayUpdate.available(playInfo)
    val resuming = playInfo?.updateAvailability() ==
        com.google.android.play.core.install.model.UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
    val required = (outdated && cfg!!.updateRequired) || (playAvailable && PlayUpdate.highPriority(playInfo)) || resuming
    if (required) {
        // Abre a tela do Play sozinho uma vez a cada volta ao app; se a pessoa cancelar, fica a tela de bloqueio.
        LaunchedEffect(playInfo) { PlayUpdate.startImmediate(context, playInfo, updateLauncher) }
        UpdateScreen(
            notice = cfg?.updateNotice.orEmpty(),
            newVersion = maxOf(cfg?.latestVersion ?: 0, playInfo?.availableVersionCode() ?: 0),
            checking = !playChecked,
            onUpdate = { if (!PlayUpdate.startImmediate(context, playInfo, updateLauncher)) PlayUpdate.openStore(context) }
        )
        return
    }

    // Modo manutenção ligado no painel: tela de aviso (administrador continua usando para testar).
    val maintenanceScope = rememberCoroutineScope()
    if (cfg?.maintenance == true && !AppState.isAdmin) {
        MaintenanceScreen(cfg.maintenanceMessage) {
            maintenanceScope.launch { runCatching { Cloud.config() }.onSuccess { config = it } }
        }
        return
    }

    content()

    // Novidades: depois de atualizar o app, mostra uma vez o que mudou nesta versão.
    val versionPrefs = remember { context.getSharedPreferences("versao", Context.MODE_PRIVATE) }
    var showNews by remember {
        val seen = versionPrefs.getInt("vista", 0)
        if (seen == 0) versionPrefs.edit().putInt("vista", BuildConfig.VERSION_CODE).apply()
        mutableStateOf(seen in 1 until BuildConfig.VERSION_CODE)
    }
    if (showNews && !required) {
        AlertDialog(
            onDismissRequest = { showNews = false; versionPrefs.edit().putInt("vista", BuildConfig.VERSION_CODE).apply() },
            containerColor = Color(0xFF1E2030),
            title = { Text("Novidades da versão ${BuildConfig.VERSION_NAME.substringBefore('-')}", color = Color.White) },
            text = {
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                    WHATS_NEW.forEach { Text("• $it", color = Color(0xFFD5D8E4), fontSize = 14.sp, modifier = Modifier.padding(vertical = 3.dp)) }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNews = false; versionPrefs.edit().putInt("vista", BuildConfig.VERSION_CODE).apply() }) {
                    Text("Legal!", color = com.betteranime.app.ui.theme.BAColors.AccentLight)
                }
            }
        )
    }

    if ((outdated || playAvailable) && !dismissedOptional && !PlayUpdate.downloaded && PlayUpdate.progress == null) {
        AlertDialog(
            onDismissRequest = { dismissedOptional = true },
            title = { Text("Nova versão disponível") },
            text = { Text(cfg?.updateNotice?.ifBlank { null } ?: "Há uma atualização do Better Anime na Play Store.") },
            confirmButton = {
                TextButton(onClick = {
                    dismissedOptional = true
                    if (!PlayUpdate.startFlexible(context, playInfo, updateLauncher)) PlayUpdate.openStore(context)
                }) { Text("Atualizar") }
            },
            dismissButton = { TextButton(onClick = { dismissedOptional = true }) { Text("Depois") } }
        )
    }
    if (PlayUpdate.downloaded) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Atualização baixada") },
            text = { Text("Reinicie o Better Anime para terminar de instalar a nova versão.") },
            confirmButton = { TextButton(onClick = { PlayUpdate.completeFlexible(context) }) { Text("Reiniciar agora") } },
            properties = DialogProperties(dismissOnClickOutside = false)
        )
    }
    if (AppState.signedIn) {
        val notifPermission = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
        LaunchedEffect(Cloud.userId) {
            Ads.appOpened(); AppState.syncLibrary(); AppState.refreshProfiles()
            com.betteranime.app.data.NotifyWorker.schedule(context)
            // Android 13+: pede uma vez a permissão de notificação.
            val p = context.getSharedPreferences("cloud_notices", android.content.Context.MODE_PRIVATE)
            if (android.os.Build.VERSION.SDK_INT >= 33 && !p.getBoolean("asked_notif", false)) {
                p.edit().putBoolean("asked_notif", true).apply()
                notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        NotificationsDialog(context)
    }
}

@Composable
private fun NotificationsDialog(context: Context) {
    val prefs = remember { context.getSharedPreferences("cloud_notices", Context.MODE_PRIVATE) }
    val uid = Cloud.userId
    val key = "last_" + (uid ?: "")
    // A fila é de cada conta: trocar de conta no mesmo celular não mostra os avisos da conta anterior.
    val queue = remember(uid) { mutableStateListOf<Cloud.Notice>() }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Cloud.userId) {
        var lastProfile = 0L
        while (true) {
            if (!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) { delay(5_000L); continue }
            // Perfil (nome/VIP/foto) a cada 5 min; notificações a cada 1 min.
            if (System.currentTimeMillis() - lastProfile > 5 * 60_000L) { AppState.refreshProfile(); lastProfile = System.currentTimeMillis() }
            val last = prefs.getLong(key, 0L)
            runCatching { Cloud.notificationsAfter(last) }.onSuccess { list ->
                if (Cloud.userId != uid) return@onSuccess
                val firstTime = !prefs.contains(key)
                val weekAgo = System.currentTimeMillis() - 7 * 24 * 3_600_000L
                // Aviso de VIP só para quem ainda é VIP; numa conta recém-entrada, só os avisos da última semana.
                val (show, skip) = list.partition { n ->
                    // Avisos sociais (resposta, novo seguidor) vão só para Avisos e notificação, sem janela.
                    n.kind != "social" && (n.kind != "vip" || AppState.isVip) && !n.stale && (n.kind != "sala" || n.roomLink != null) &&
                        (!firstTime || n.createdAt == 0L || n.createdAt >= weekAgo)
                }
                if (skip.isNotEmpty() && show.isEmpty()) prefs.edit().putLong(key, maxOf(last, skip.maxOf { it.id })).apply()
                else if (firstTime && show.isEmpty()) prefs.edit().putLong(key, last).apply()
                show.filter { n -> queue.none { it.id == n.id } }.forEach { queue.add(it) }
            }
            delay(60_000L)
        }
    }
    val n = queue.firstOrNull() ?: return
    fun done() { prefs.edit().putLong(key, maxOf(prefs.getLong(key, 0L), n.id)).apply(); queue.removeAt(0) }
    // Convite de amigo: Entrar abre a sala dentro do app.
    n.roomLink?.let { link ->
        AlertDialog(
            onDismissRequest = {},
            icon = { Icon(Icons.Outlined.LiveTv, null, tint = Color(0xFF5B8CFF), modifier = Modifier.size(36.dp)) },
            title = { Text(n.about, fontWeight = FontWeight.Bold) },
            text = { Text(n.message) },
            confirmButton = { TextButton(onClick = { done(); com.betteranime.app.ui.SiteNav.open(link) }) { Text("Entrar", fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { done() }) { Text("Agora não") } },
            properties = DialogProperties(dismissOnClickOutside = false)
        )
        return
    }
    val vip = n.kind == "vip"
    val crown: (@Composable () -> Unit)? = if (vip) { { Icon(Icons.Filled.WorkspacePremium, null, tint = Color(0xFFF5C542), modifier = Modifier.size(36.dp)) } } else null
    AlertDialog(
        onDismissRequest = {},
        icon = crown,
        title = { Text(n.about, fontWeight = FontWeight.Bold, color = if (vip) Color(0xFFF5C542) else Color.Unspecified) },
        text = { Text(n.message) },
        confirmButton = {
            TextButton(onClick = { done() }) { Text("OK") }
        },
        properties = DialogProperties(dismissOnClickOutside = false)
    )
}

@Composable
private fun UpdateScreen(notice: String, newVersion: Int, checking: Boolean, onUpdate: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0xFF302C47)).systemBarsPadding().padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.logo_ba_light), "Better Anime", Modifier.fillMaxWidth(0.6f))
            Spacer(Modifier.height(32.dp))
            Text("Atualização obrigatória", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text(notice.ifBlank { "Instale a nova versão para continuar usando o app." },
                color = Color(0xFFD0D0DA), fontSize = 14.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(28.dp))
            Box(
                Modifier.fillMaxWidth().height(48.dp).background(
                    Brush.verticalGradient(listOf(Color(0xFF2F3FF7), Color(0xFF4A6AD9))), RoundedCornerShape(10.dp)
                ),
                contentAlignment = Alignment.Center
            ) {
                TextButton(onClick = onUpdate, enabled = !checking, modifier = Modifier.fillMaxSize()) {
                    Text(if (checking) "Verificando…" else "Atualizar pela Play Store", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Versão instalada: ${BuildConfig.VERSION_CODE}" + (if (newVersion > 0) " • nova: $newVersion" else ""),
                color = Color(0xFF8A8AA0), fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            Text("Se a Play Store ainda não mostrar a atualização, aguarde alguns minutos e tente de novo.",
                color = Color(0xFF8A8AA0), fontSize = 11.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun MaintenanceScreen(message: String, onRetry: () -> Unit) {
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(com.betteranime.app.ui.theme.BAColors.Background),
        contentAlignment = androidx.compose.ui.Alignment.Center) {
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(32.dp),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            Text("🛠", fontSize = 56.sp)
            androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.height(12.dp))
            Text("Em manutenção", color = androidx.compose.ui.graphics.Color.White, fontSize = 22.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.height(8.dp))
            Text(message.ifBlank { "Estamos fazendo uma manutenção rápida. Volte em alguns minutos." },
                color = androidx.compose.ui.graphics.Color(0xFFB4B8C8), fontSize = 15.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.height(20.dp))
            TextButton(onClick = onRetry) { Text("Tentar de novo", color = com.betteranime.app.ui.theme.BAColors.AccentLight, fontSize = 16.sp) }
        }
    }
}

/** O que mudou nesta versão (aparece uma vez depois de atualizar). */
private val WHATS_NEW = listOf(
    "TV: página do anime em duas colunas — informações à esquerda, episódios à direita",
    "TV: o episódio que você está vendo aparece em \"Continuar assistindo\" na tela inicial da TV",
    "TV: no player, ▼ abre a lista de episódios; Canal +/− passa de episódio; OK pula a abertura",
    "TV: capas da tela inicial menores, no tamanho de app de TV",
    "TV: capas da Lista de animes e dos Filmes no tamanho certo (umas 6 por linha)",
    "TV: a pesquisa de episódios virou um botão; desça direto para os episódios ou aperte OK para pesquisar",
    "TV: as setas ▲ ▼ sempre saem dos campos de texto (o controle não fica mais preso)",
    "TV: o botão Temporada abre a lista e volta para o lugar certo",
    "TV: ao abrir uma obra o controle já vai para os episódios",
    "TV: um clique por capa; segure OK numa capa para ver mais opções",
    "TV mais leve e fluida: menos travadas no menu, nas capas e no player",
    "Instala também em TV Box com Android 7",
    "Salas ao vivo na tela inicial e troca de perfil igual ao TikTok",
)
