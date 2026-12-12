package com.betteranime.app.ui.components

import android.app.Activity
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.betteranime.app.data.Ads
import com.betteranime.app.data.AppState
import com.betteranime.app.data.CatalogEpisode
import com.betteranime.app.data.CatalogRef
import com.unity3d.services.banners.BannerErrorInfo
import com.unity3d.services.banners.BannerView
import com.unity3d.services.banners.UnityBannerSize
import kotlinx.coroutines.delay

private val Blue = Color(0xFF2F6BFF)

/**
 * Intervalo de anúncio: o episódio fica num card pequeno (com tempo restante e botão de expandir)
 * ao lado de um banner grande da Unity. O botão de expandir libera ao fim da contagem.
 * Se o banner não carregar, cai no anúncio de tela cheia ([onFallback]).
 */
@Composable
fun AdBreakScreen(
    ref: CatalogRef, episode: CatalogEpisode, language: String,
    onDone: () -> Unit, onLeave: () -> Unit, onFallback: () -> Unit
) {
    val activity = LocalContext.current as? Activity
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val total = Ads.breakSeconds
    var loaded by remember { mutableStateOf(false) }
    var left by remember { mutableIntStateOf(total) }
    var finished by remember { mutableStateOf(false) }
    var gaveUp by remember { mutableStateOf(false) }
    // A Unity entrega banners nos tamanhos padrão; pedir maior que 320×50 estica a arte.
    // (big = false sempre; mantido para uma segunda tentativa no mesmo tamanho.)
    var big by remember { mutableStateOf(false) }
    val latestFallback by rememberUpdatedState(onFallback)

    fun giveUp() { if (!gaveUp && !loaded) { gaveUp = true; latestFallback() } }

    val banner = remember(big) {
        activity?.let { act ->
            BannerView(act, Ads.bannerUnit, if (big) UnityBannerSize(468, 60) else UnityBannerSize(320, 50)).apply {
                listener = object : BannerView.Listener() {
                    override fun onBannerLoaded(bannerAdView: BannerView?) {
                        if (!loaded && !gaveUp) { loaded = true; Ads.track("load_ok", "BANNER BREAK"); Ads.breakStarted() }
                    }
                    override fun onBannerFailedToLoad(bannerAdView: BannerView?, errorInfo: BannerErrorInfo?) {
                        Ads.track("load_failed", "BANNER ${errorInfo?.errorCode?.name ?: ""} ${errorInfo?.errorMessage.orEmpty()}")
                        giveUp()
                    }
                }
                load()
            }
        }
    }
    DisposableEffect(banner) { onDispose { banner?.destroy() } }
    LaunchedEffect(Unit) { if (activity == null) giveUp() else { delay(9_000); giveUp() } }
    LaunchedEffect(loaded) {
        if (!loaded) return@LaunchedEffect
        while (left > 0) { delay(1_000); left-- }
        finished = true
        Ads.breakCompleted()
    }
    BackHandler { if (!finished) Ads.breakLeft(); onLeave() }

    val resume = AppState.history.firstOrNull {
        it.ref.path == ref.path && it.episode.number == episode.number && it.episode.season == episode.season &&
            it.language.equals(language, true) && it.positionMs < it.durationMs
    }
    val remaining = resume?.let { ((it.durationMs - it.positionMs) / 60_000).coerceAtLeast(1) }
    val progress = resume?.let { it.positionMs.toFloat() / it.durationMs.coerceAtLeast(1) } ?: 0f
    val ring by animateFloatAsState(if (loaded) 1f - left / total.toFloat() else 0f, tween(950, easing = LinearEasing), label = "ring")

    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF0B1240), Color(0xFF16247A), Color(0xFF0E0E1A))))) {
        val card: @Composable (Modifier) -> Unit = { m ->
            Column(m.clip(RoundedCornerShape(14.dp)).background(Color(0xFF15151C))) {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                    RemoteArt(ref.imageUrl, ref.title, Modifier.matchParentSize())
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0x33000000), Color(0xCC000000)))))
                    // Expandir: libera ao fim da contagem (anel azul mostra o tempo).
                    Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(44.dp).clip(CircleShape)
                        .background(Color(0x99000000)).clickable(enabled = finished) { onDone() },
                        contentAlignment = Alignment.Center) {
                        Canvas(Modifier.matchParentSize().padding(3.dp)) {
                            drawArc(Color(0x55FFFFFF), 0f, 360f, false, style = Stroke(3.dp.toPx()))
                            drawArc(if (finished) Color.White else Blue, -90f, 360f * ring, false,
                                style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                        }
                        if (finished) Icon(Icons.Filled.OpenInFull, "Continuar o episódio", tint = Color.White, modifier = Modifier.size(20.dp))
                        else Text(if (loaded) "$left" else "", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(if (finished) Color.White else Color(0xFF3A3A44))
                        .clickable(enabled = finished) { onDone() }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.PlayArrow, "Assistir", tint = if (finished) Color(0xFF111118) else Color(0xFF9A9AA6), modifier = Modifier.size(26.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(ref.title + "  \"Episódio %02d\"".format(episode.number), color = Color.White, fontSize = 15.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(remaining?.let { "Tempo restante: ${it}min" } ?: "T${episode.season}:E${episode.number} • $language",
                            color = Color(0xFFB4B6C2), fontSize = 13.sp)
                    }
                }
                Box(Modifier.fillMaxWidth().height(4.dp).background(Color(0xFF2C2C36))) {
                    Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(Blue))
                }
            }
        }
        val ad: @Composable (Modifier) -> Unit = { m ->
            Box(m, contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(if (big) 468.dp else 320.dp, if (big) 60.dp else 50.dp)
                        .clip(RoundedCornerShape(6.dp)).background(Color(0x22FFFFFF)), contentAlignment = Alignment.Center) {
                        if (banner != null) AndroidView(factory = { banner })
                        if (!loaded) CircularProgressIndicator(Modifier.size(26.dp), color = Color.White, strokeWidth = 2.dp)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(when {
                        !loaded -> "Carregando anúncio…"
                        finished -> "Pronto! Toque no episódio para continuar."
                        else -> "O episódio libera em ${left}s"
                    }, color = Color(0xFFD7DAEA), fontSize = 13.sp)
                }
                Text("Anúncio", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).clip(RoundedCornerShape(6.dp))
                        .background(Color(0x66000000)).border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp))
            }
        }
        if (landscape) {
            Row(Modifier.fillMaxSize().displayCutoutPadding().padding(start = 24.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                card(Modifier.weight(0.42f))
                Spacer(Modifier.width(18.dp))
                ad(Modifier.weight(0.58f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp)) {
                Spacer(Modifier.height(44.dp))
                card(Modifier.fillMaxWidth())
                ad(Modifier.fillMaxWidth().weight(1f))
            }
        }
        Box(Modifier.statusBarsPadding().padding(8.dp).size(40.dp).clip(CircleShape)
            .clickable { if (!finished) Ads.breakLeft(); onLeave() }, contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Color.White)
        }
    }
}
