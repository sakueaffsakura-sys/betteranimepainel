package com.betteranime.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.BannerImages
import com.betteranime.app.data.Cloud
import com.betteranime.app.ui.theme.BAColors

private val Picked = Color(0xFF2A4CF0)

/** Imagem de um banner (3:1). Sem link: a imagem de fundo do app, como na capa padrão. */
@Composable
internal fun BannerArt(url: String, modifier: Modifier = Modifier) {
    var bitmap by remember(url) { mutableStateOf(BannerImages.peek(url)) }
    var anim by remember(url) { mutableStateOf<android.graphics.drawable.Drawable?>(null) }
    LaunchedEffect(url) {
        if (!url.startsWith("https://")) return@LaunchedEffect
        // GIF/WebP animado: anima (Android 9+); senão, a imagem parada.
        BannerImages.animated(url)?.let { anim = it; return@LaunchedEffect }
        if (bitmap == null) bitmap = BannerImages.load(url)
    }
    DisposableEffect(anim) {
        onDispose { if (android.os.Build.VERSION.SDK_INT >= 28) (anim as? android.graphics.drawable.AnimatedImageDrawable)?.stop() }
    }
    val b = bitmap
    val a = anim
    val fallback = com.betteranime.app.data.Appearance.background
    Box(modifier.background(Color(0xFF1C1D27))) {
        when {
            a != null -> androidx.compose.ui.viewinterop.AndroidView(
                factory = { ctx -> android.widget.ImageView(ctx).apply { scaleType = android.widget.ImageView.ScaleType.CENTER_CROP } },
                update = { view ->
                    if (view.drawable !== a) view.setImageDrawable(a)
                    if (android.os.Build.VERSION.SDK_INT >= 28) (a as? android.graphics.drawable.AnimatedImageDrawable)?.start()
                },
                modifier = Modifier.matchParentSize()
            )
            b != null -> Image(remember(b) { b.asImageBitmap() }, "Banner", Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            url.isBlank() && fallback != null -> Image(remember(fallback) { fallback.asImageBitmap() }, "Capa padrão", Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            url.isBlank() -> Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0xFF1B2450), Color(0xFF12121A)))))
            else -> CircularProgressIndicator(Modifier.align(Alignment.Center).size(22.dp), color = BAColors.AccentLight, strokeWidth = 2.dp)
        }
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
                BannerArt(chosen, Modifier.fillMaxWidth().aspectRatio(3f).clip(RoundedCornerShape(12.dp)))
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
        BannerArt(url, Modifier.matchParentSize())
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
