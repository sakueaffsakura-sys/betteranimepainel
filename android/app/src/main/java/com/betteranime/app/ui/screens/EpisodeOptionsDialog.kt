package com.betteranime.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.betteranime.app.R
import com.betteranime.app.ui.components.verticalScrollbar
import com.betteranime.app.ui.theme.BAColors

/** Interpreta somente idiomas informados pelo episódio, inclusive os rótulos abreviados. */
internal fun episodeLanguageOptions(raw: String): List<String> {
    val words = raw.lowercase().split(Regex("[^a-záéíóúãõç]+")).toSet()
    return buildList {
        if (words.any { it in setOf("legendado", "leg", "sub", "subbed") }) add("Legendado")
        if (words.any { it in setOf("dublado", "dub", "dubbed") }) add("Dublado")
        if ("original" in words) add("Original")
    }
}

/** Diálogo original: idioma, tipo e aplicativo. */
@Composable
fun EpisodeOptionsDialog(
    onDismiss: () -> Unit,
    onConfirm: (language: String, type: String, app: String) -> Unit,
    languages: List<String>,
    authorizedLanguages: List<String> = emptyList(),
    availabilityKnown: Boolean = false,
    /** Com anime e episódio, "Baixar" e os apps externos funcionam aqui mesmo. */
    ref: com.betteranime.app.data.CatalogRef? = null,
    episode: com.betteranime.app.data.CatalogEpisode? = null,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
        .filterIsInstance<android.app.Activity>().firstOrNull()
    // A fonte de mídia confirmada tem prioridade sobre o rótulo de catálogo.
    val valid = setOf("Legendado", "Dublado", "Original")
    val confirmed = authorizedLanguages.filter { it in valid }.distinct()
    val offered = if (availabilityKnown) confirmed else confirmed.ifEmpty { languages.filter { it in valid }.distinct() }
    // Lembra o último idioma escolhido (Dublado ou Legendado) e já deixa marcado da próxima vez.
    val langPrefs = remember { context.getSharedPreferences("player_prefs", android.content.Context.MODE_PRIVATE) }
    var requestedLanguage by remember { mutableStateOf(langPrefs.getString("language", "").orEmpty()) }
    val language = requestedLanguage.takeIf { it in offered } ?: offered.firstOrNull().orEmpty()
    var type by remember { mutableStateOf("Assistir") }
    var app by remember { mutableStateOf("Interno") }
    val actionsAvailable = ref != null && episode != null
    // Baixar não usa aplicativo; o app volta para Interno.
    val confirm: () -> Unit = {
        if (language.isNotBlank()) langPrefs.edit().putString("language", language).apply()
        when {
            !actionsAvailable || (type == "Assistir" && app == "Interno") -> onConfirm(language, type, app)
            type == "Baixar" -> { EpisodeActions.download(context, ref!!, episode!!, language); onDismiss() }
            else -> { EpisodeActions.openExternal(activity, context, ref!!, episode!!, language, app); onDismiss() }
        }
    }
    val scroll = rememberScrollState()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(BAColors.Background)
                .systemBarsPadding().padding(horizontal = 36.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .clip(RoundedCornerShape(8.dp))
                    .background(BAColors.DialogBg)
                    .padding(start = 20.dp, end = 20.dp, bottom = 20.dp)
            ) {
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScrollbar(scroll)
                        .verticalScroll(scroll)
                        .padding(end = 2.dp)
                ) {
                    Spacer(Modifier.height(26.dp))
                    Image(
                        painterResource(R.drawable.logo_ba_light), "Better Anime",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(116.dp)
                            .height(82.dp)
                    )
                    Spacer(Modifier.height(30.dp))
                    Text(
                        "Selecione as seguintes opções:", color = Color.White, fontSize = 20.sp,
                        fontWeight = FontWeight.Bold, lineHeight = 24.sp
                    )
                    Spacer(Modifier.height(24.dp))

                    if (offered.isEmpty()) Text("Idioma indisponível", color = BAColors.TextDim)
                    else OptionGroup("Idioma :", offered, language) { requestedLanguage = it }
                    Spacer(Modifier.height(10.dp))
                    val canDownload = ref != null && com.betteranime.app.data.Downloads.ENABLED &&
                        remember(ref.path, com.betteranime.app.data.Downloads.animeEnabled, com.betteranime.app.data.Downloads.filmsEnabled) {
                            com.betteranime.app.data.Downloads.allowedFor(context, ref) }
                    val types = if (canDownload) listOf("Assistir", "Baixar") else listOf("Assistir")
                    OptionGroup("Tipo :", types, type,
                        enabledOptions = if (actionsAvailable) types.toSet() else setOf("Assistir")) {
                        type = it; if (it == "Baixar") app = "Interno"
                    }
                    Spacer(Modifier.height(10.dp))
                    OptionGroup(
                        "Aplicativo :",
                        listOf("Interno", "MXPlayer", "VLC", "LocalCast", "Web Video Caster", "AllCast"),
                        app, enabledOptions = if (actionsAvailable && type == "Assistir") setOf("Interno") + EpisodeActions.externalApps.keys else setOf("Interno")
                    ) { app = it }
                    if (actionsAvailable && type == "Assistir" && app != "Interno") {
                        Spacer(Modifier.height(6.dp))
                        Text("O vídeo abre no $app. Se ele não estiver instalado, abrimos a Play Store.",
                            color = Color(0xFFBBBCCB), fontSize = 12.sp, lineHeight = 15.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                }

                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(BAColors.Accent)
                            .clickable(enabled = language.isNotBlank(), onClick = confirm)
                            .padding(horizontal = 17.dp, vertical = 14.dp)
                    ) {
                        Text(
                            when { type == "Baixar" -> "Baixar agora"; app != "Interno" -> "Abrir no $app"; else -> "Assistir agora" },
                            color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionGroup(
    label: String,
    options: List<String>,
    selected: String,
    enabledOptions: Set<String> = options.toSet(),
    onSelect: (String) -> Unit,
) {
    Text(label, color = Color(0xFFE6E6EE), fontSize = 15.sp, fontWeight = FontWeight.Normal)
    Spacer(Modifier.height(10.dp))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.chunked(3).forEach { rowItems ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                rowItems.forEach { opt ->
                    val sel = opt == selected
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (sel) BAColors.Accent else Color.Transparent)
                            .clickable(enabled = opt in enabledOptions) { onSelect(opt) }
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            opt,
                            color = if (sel) Color.White else if (opt in enabledOptions) Color(0xFFBBBCCB) else Color(0xFF85858F),
                            fontSize = 14.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }
    }
}
