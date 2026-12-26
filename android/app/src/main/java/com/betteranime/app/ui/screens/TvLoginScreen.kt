package com.betteranime.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.R
import com.betteranime.app.data.AppState
import com.betteranime.app.data.Cloud
import com.betteranime.app.ui.components.focusRing
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TV_SITE = "https://betteranime.org/tv?c="

/** QR Code em preto no branco, com borda de respiro (zxing, sem câmera). */
private fun qrBitmap(text: String, size: Int = 600): Bitmap {
    val hints = mapOf(com.google.zxing.EncodeHintType.MARGIN to 1, com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M)
    val m = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, size, size, hints)
    val px = IntArray(m.width * m.height) { i -> if (m.get(i % m.width, i / m.width)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    return Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.ARGB_8888)
}

/**
 * Entrar na TV sem digitar: a TV mostra um QR Code e um código. A pessoa abre no celular
 * (já logado), confirma, e a TV entra sozinha na mesma conta.
 */
@Composable
internal fun TvLoginScreen(onEmail: () -> Unit, onPlans: () -> Unit) {
    var code by remember { mutableStateOf<Cloud.TvCode?>(null) }
    var qr by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var round by remember { mutableIntStateOf(0) }
    var left by remember { mutableIntStateOf(600) }
    LaunchedEffect(round) {
        error = null; code = null; qr = null
        val c = runCatching { Cloud.tvLoginStart() }.getOrElse { error = "Sem conexão. Confira a internet da TV."; return@LaunchedEffect }
        code = c
        qr = withContext(Dispatchers.Default) { runCatching { qrBitmap(TV_SITE + c.code) }.getOrNull() }
        left = 600
        // Pergunta a cada 3 s se o celular já aprovou. Vencido: gera outro sozinho.
        while (left > 0) {
            delay(3000); left -= 3
            when (runCatching { AppState.tvLoginPoll(c) }.getOrDefault("waiting")) {
                "ok" -> return@LaunchedEffect
                "expired", "invalid" -> { round++; return@LaunchedEffect }
            }
        }
        round++
    }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF14172A), Color(0xFF0B0C14), Color(0xFF1A1440))))) {
        Row(Modifier.fillMaxSize().padding(horizontal = 64.dp, vertical = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 40.dp)) {
                Image(painterResource(R.drawable.logo_ba_light), "Better Anime", Modifier.height(52.dp), contentScale = ContentScale.Fit)
                Spacer(Modifier.height(28.dp))
                Text("Entre com o celular", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(18.dp))
                listOf(
                    "Aponte a câmera do celular para o QR Code",
                    "Ou abra betteranime.org/tv e digite o código",
                    "Confirme com a sua conta e pronto: a TV entra sozinha"
                ).forEachIndexed { i, t ->
                    Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(30.dp).clip(CircleShape).background(Color(0xFF2F3FF7)), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(t, color = Color(0xFFD6D8E4), fontSize = 18.sp)
                    }
                }
                Spacer(Modifier.height(22.dp))
                Text("Também dá no app do celular: Configurações → Entrar na TV.", color = Color(0xFF8E93A6), fontSize = 14.sp)
                Spacer(Modifier.height(28.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    TvButton("Entrar com email e senha", Modifier.focusRequester(first), onEmail)
                    TvButton("👑 Conheça o VIP", Modifier, onPlans)
                    TvButton("Novo código", Modifier) { round++ }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(300.dp).clip(RoundedCornerShape(20.dp)).background(Color.White).padding(14.dp), contentAlignment = Alignment.Center) {
                    val b = qr
                    when {
                        b != null -> Image(remember(b) { b.asImageBitmap() }, "QR Code", Modifier.fillMaxSize(), filterQuality = FilterQuality.None)
                        error != null -> Text("Sem internet", color = Color.Black, fontSize = 18.sp)
                        else -> CircularProgressIndicator(Modifier.size(36.dp), color = Color(0xFF2F3FF7))
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text(code?.code?.chunked(3)?.joinToString(" ") ?: "— — —", color = Color.White, fontSize = 44.sp,
                    fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, letterSpacing = 6.sp)
                Text(error ?: if (code != null) "Vale por ${(left + 59) / 60} min · esperando o celular…" else "Gerando código…",
                    color = if (error != null) Color(0xFFFF8A8A) else Color(0xFF8E93A6), fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun TvButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.focusRing(RoundedCornerShape(26.dp), 1.06f).clip(RoundedCornerShape(26.dp)).background(Color(0xFF242842))
        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(26.dp)).clickable(onClick = onClick).padding(horizontal = 22.dp, vertical = 13.dp)) {
        Text(text, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}
