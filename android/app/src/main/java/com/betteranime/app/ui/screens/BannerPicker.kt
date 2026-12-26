package com.betteranime.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.BannerImages
import com.betteranime.app.data.Cloud
import com.betteranime.app.ui.theme.BAColors

private val Picked = Color(0xFF2A4CF0)

/** Proporção já conhecida do banner (da memória), para a capa abrir no tamanho certo sem pular. */
internal fun knownBannerRatio(url: String): Float? =
    if (isVideoBanner(url)) BannerImages.peekVideo(url)?.ratio
    else BannerImages.peek(url)?.takeIf { it.height > 0 }?.let { it.width.toFloat() / it.height }

/** Banner em vídeo? (MP4/WebM pelo link) */
internal fun isVideoBanner(url: String) = Regex("\\.(mp4|webm|mov|m4v)(\\?|#|$)", RegexOption.IGNORE_CASE).containsMatchIn(url)

/**
 * Um banner: imagem, GIF/WebP animado (anima no Android 9+) ou vídeo MP4 (com som quando [sound]).
 * Sem link: a imagem de fundo do app, como na capa padrão. [onRatio] avisa a proporção (largura/altura)
 * para a capa se ajustar ao tamanho do banner. [play] = false mostra só um quadro do vídeo (miniaturas);
 * [active] = false pausa o vídeo (capa fora da tela).
 */
@Composable
internal fun BannerArt(url: String, modifier: Modifier = Modifier, sound: Boolean = false, play: Boolean = true,
                       active: Boolean = true, onRatio: (Float) -> Unit = {}) {
    if (isVideoBanner(url)) { BannerVideo(url, modifier, sound, play, active, onRatio); return }
    var bitmap by remember(url) { mutableStateOf(BannerImages.peek(url)) }
    var anim by remember(url) { mutableStateOf<android.graphics.drawable.Drawable?>(null) }
    val latestRatio by rememberUpdatedState(onRatio)
    LaunchedEffect(url) {
        if (!url.startsWith("https://")) return@LaunchedEffect
        // GIF/WebP animado: anima (Android 9+); senão, a imagem parada. Economia de dados: fica parado.
        if (!com.betteranime.app.data.DataSaver.active) BannerImages.animated(url)?.let { d ->
            anim = d
            if (d.intrinsicHeight > 0) latestRatio(d.intrinsicWidth.toFloat() / d.intrinsicHeight)
            return@LaunchedEffect
        }
        if (bitmap == null) bitmap = BannerImages.load(url)
        bitmap?.let { if (it.height > 0) latestRatio(it.width.toFloat() / it.height) }
    }
    val b = bitmap
    val a = anim
    val fallback = com.betteranime.app.data.Appearance.background
    Box(modifier.background(Color(0xFF1C1D27))) {
        when {
            a != null -> AnimatedArt(a, Modifier.matchParentSize())
            b != null -> Image(remember(b) { b.asImageBitmap() }, "Banner", Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            url.isBlank() && fallback != null -> Image(remember(fallback) { fallback.asImageBitmap() }, "Capa padrão", Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            url.isBlank() -> Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0xFF1B2450), Color(0xFF12121A)))))
            else -> CircularProgressIndicator(Modifier.align(Alignment.Center).size(22.dp), color = BAColors.AccentLight, strokeWidth = 2.dp)
        }
    }
}

/** Desenha o GIF animado no Canvas a cada quadro (preenche e corta as sobras, como a foto). */
@Composable
private fun AnimatedArt(d: android.graphics.drawable.Drawable, modifier: Modifier) {
    var frame by remember { mutableLongStateOf(0L) }
    DisposableEffect(d) {
        if (android.os.Build.VERSION.SDK_INT >= 28) (d as? android.graphics.drawable.AnimatedImageDrawable)?.apply { repeatCount = android.graphics.drawable.AnimatedImageDrawable.REPEAT_INFINITE; start() }
        onDispose { if (android.os.Build.VERSION.SDK_INT >= 28) (d as? android.graphics.drawable.AnimatedImageDrawable)?.stop() }
    }
    LaunchedEffect(d) { while (true) androidx.compose.runtime.withFrameMillis { frame = it } }
    androidx.compose.foundation.Canvas(modifier) {
        frame // lê o quadro: redesenha a cada quadro
        val iw = d.intrinsicWidth.coerceAtLeast(1); val ih = d.intrinsicHeight.coerceAtLeast(1)
        val scale = maxOf(size.width / iw, size.height / ih)
        val dw = iw * scale; val dh = ih * scale
        val left = (size.width - dw) / 2; val top = (size.height - dh) / 2
        clipRect {
            drawIntoCanvas { c ->
                d.setBounds(left.toInt(), top.toInt(), (left + dw).toInt(), (top + dh).toInt())
                d.draw(c.nativeCanvas)
            }
        }
    }
}

/**
 * Banner em vídeo: mostra um quadro do vídeo na hora (e a proporção certa), baixa o vídeo, toca em loop
 * e preenche a capa. O quadro fica por cima até o vídeo mostrar a primeira imagem — se o vídeo não tocar
 * neste celular, fica o quadro. Pausa com o app em segundo plano ou quando [active] = false.
 */
@Composable
private fun BannerVideo(url: String, modifier: Modifier, sound: Boolean, play: Boolean, active: Boolean, onRatio: (Float) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var info by remember(url) { mutableStateOf(BannerImages.peekVideo(url)) }
    var file by remember(url) { mutableStateOf<java.io.File?>(null) }
    var loading by remember(url) { mutableStateOf(true) }
    var shown by remember(url) { mutableStateOf(false) } // o vídeo já mostrou a primeira imagem
    val latestRatio by rememberUpdatedState(onRatio)
    LaunchedEffect(url) {
        info = BannerImages.videoInfo(context, url) ?: info
        info?.ratio?.let { latestRatio(it) }
        if (!play) { loading = false; return@LaunchedEffect }
        file = BannerImages.videoFile(context, url)
        if (file == null) loading = false
    }
    Box(modifier.background(Color(0xFF1C1D27))) {
        val f = file
        if (play && f != null) {
            val player = remember(f) {
                androidx.media3.exoplayer.ExoPlayer.Builder(context).build().apply {
                    setAudioAttributes(androidx.media3.common.AudioAttributes.Builder().setUsage(androidx.media3.common.C.USAGE_MEDIA)
                        .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE).build(), false)
                    setMediaItem(androidx.media3.common.MediaItem.fromUri(android.net.Uri.fromFile(f)))
                    repeatMode = androidx.media3.common.Player.REPEAT_MODE_ALL
                    addListener(object : androidx.media3.common.Player.Listener {
                        override fun onVideoSizeChanged(v: androidx.media3.common.VideoSize) {
                            if (v.width > 0 && v.height > 0) latestRatio(v.width * v.pixelWidthHeightRatio / v.height)
                        }
                        override fun onRenderedFirstFrame() { shown = true; loading = false }
                        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                            android.util.Log.w("BannerVideo", "vídeo do banner não tocou: $url", error); loading = false
                        }
                    })
                    prepare()
                }
            }
            val isActive by rememberUpdatedState(active)
            LaunchedEffect(player, sound) { player.volume = if (sound) 1f else 0f }
            LaunchedEffect(player, active) { if (active) player.play() else player.pause() }
            val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
            DisposableEffect(player, lifecycle) {
                val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
                    when (e) {
                        androidx.lifecycle.Lifecycle.Event.ON_STOP -> player.pause()
                        androidx.lifecycle.Lifecycle.Event.ON_START -> if (isActive) player.play()
                        else -> Unit
                    }
                }
                lifecycle.addObserver(obs)
                onDispose { lifecycle.removeObserver(obs); player.release() }
            }
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { ctx ->
                    (android.view.LayoutInflater.from(ctx).inflate(com.betteranime.app.R.layout.ba_banner_video, null, false) as androidx.media3.ui.PlayerView)
                        .apply { this.player = player }
                },
                update = { it.player = player },
                modifier = Modifier.matchParentSize()
            )
        }
        // Quadro do vídeo por cima até o vídeo aparecer (ou para sempre, nas miniaturas / se não tocar).
        val poster = info?.poster
        if (!shown && poster != null)
            Image(remember(poster) { poster.asImageBitmap() }, "Banner", Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        if (loading && poster == null)
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(22.dp), color = BAColors.AccentLight, strokeWidth = 2.dp)
    }
}

/** "Escolha seu banner": prévia no topo com Cancelar/Salvar e a lista dos banners do painel. */
@Composable
fun BannerPickerScreen(selected: String, onPick: (String) -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var list by remember { mutableStateOf<List<String>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var chosen by remember { mutableStateOf(selected) }
    val changed = chosen != selected
    LaunchedEffect(attempt) {
        failed = false
        runCatching { Cloud.bannerGallery() }.onSuccess { list = it }.onFailure { failed = true }
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF24252C)).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            // ---------- Prévia e botões ----------
            Column(Modifier.fillMaxWidth().background(Color(0xFF2C2D35)).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Escolha seu banner", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Text("Ele aparece na capa do seu perfil para todos.", color = Color(0x99FFFFFF), fontSize = 13.sp)
                    }
                    Box(Modifier.size(38.dp).clip(CircleShape).border(2.dp, Color(0xCCFFFFFF), CircleShape).clickable(onClick = onBack),
                        contentAlignment = Alignment.Center) { Icon(Icons.Filled.Close, "Fechar", tint = Color.White, modifier = Modifier.size(20.dp)) }
                }
                Spacer(Modifier.height(12.dp))
                // A prévia segue o formato do banner (na capa do perfil ele aparece do tamanho dele).
                var previewRatio by remember(chosen) { mutableStateOf<Float?>(null) }
                BannerArt(chosen, Modifier.fillMaxWidth().aspectRatio((previewRatio ?: 3f).coerceIn(1.5f, 3f))
                    .animateContentSize().clip(RoundedCornerShape(12.dp)), sound = true, onRatio = { previewRatio = it })
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(22.dp)).border(2.dp, Picked, RoundedCornerShape(22.dp))
                        .clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                        Text("Cancelar", color = Color(0xFF9DB2FF), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(22.dp)).background(if (changed) BAColors.Accent else Color(0x1AFFFFFF))
                        .clickable(enabled = changed) { onPick(chosen) }, contentAlignment = Alignment.Center) {
                        Text("Salvar", color = if (changed) Color.White else Color(0x73FFFFFF), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x1AFFFFFF)))
            val l = list
            when {
                l == null && !failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = BAColors.AccentLight) }
                l == null -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("Não foi possível carregar os banners.", color = BAColors.TextDim)
                    TextButton(onClick = { attempt++ }) { Text("Tentar de novo", color = BAColors.AccentLight) }
                }
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Primeiro: sem banner (volta para a capa padrão do app).
                    item(key = "padrao") { BannerTile("", chosen.isBlank(), "Capa padrão do app") { chosen = "" } }
                    items(l, key = { it }) { url -> BannerTile(url, url == chosen, null) { chosen = url } }
                    if (l.isEmpty()) item(key = "vazio") {
                        Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Outlined.Image, null, tint = BAColors.TextDim, modifier = Modifier.size(36.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("Ainda não há banners disponíveis.", color = BAColors.TextDim, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BannerTile(url: String, on: Boolean, label: String?, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().aspectRatio(3f).clip(RoundedCornerShape(12.dp))
        .border(if (on) 3.dp else 1.dp, if (on) Picked else Color(0x26FFFFFF), RoundedCornerShape(12.dp)).clickable(onClick = onClick)) {
        // Na lista os vídeos ficam parados (um quadro): só a prévia de cima toca.
        BannerArt(url, Modifier.matchParentSize(), play = false)
        val kind = when {
            isVideoBanner(url) -> "▶ VÍDEO"
            Regex("\\.gif(\\?|#|$)", RegexOption.IGNORE_CASE).containsMatchIn(url) -> "GIF"
            else -> null
        }
        if (kind != null) Box(Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(6.dp))
            .background(Color(0xB3000000)).padding(horizontal = 8.dp, vertical = 3.dp)) {
            Text(kind, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        if (label != null) Box(Modifier.align(Alignment.BottomStart).padding(10.dp).clip(RoundedCornerShape(8.dp))
            .background(Color(0xB3000000)).padding(horizontal = 10.dp, vertical = 5.dp)) {
            Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        if (on) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(30.dp).clip(CircleShape).background(Picked)
            .border(2.dp, Color(0xFF24252C), CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Check, "Selecionado", tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}
