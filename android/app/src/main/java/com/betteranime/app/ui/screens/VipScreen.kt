package com.betteranime.app.ui.screens

import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.Redeem
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.CardGiftcard
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.R
import com.betteranime.app.data.AppState
import com.betteranime.app.data.Cloud
import com.betteranime.app.ui.components.focusRing
import com.betteranime.app.ui.theme.BAColors
import kotlinx.coroutines.launch

/*
 * VIP no app da Google Play: o app não vende nada (sem preços, planos ou links de pagamento).
 * Mostra o que o VIP dá, a situação da conta, o teste grátis, o código de sorteio e o histórico.
 */

private val Gold = Color(0xFFF5C542)
private val PanelBg = Color(0xFF17171C)
private val Line = Color(0x1FFFFFFF)

private fun dateBR(ms: Long) = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale("pt", "BR")).format(java.util.Date(ms))

/** Último visual lido: a tela abre na hora e atualiza por trás. */
private var cachedLook: Cloud.VipLook? = null

@Composable
private fun rememberLook(reload: Int): Cloud.VipLook? {
    var look by remember { mutableStateOf(cachedLook) }
    LaunchedEffect(reload) { runCatching { Cloud.vipLook() }.getOrNull()?.let { look = it; cachedLook = it } }
    return look
}

/** Fundo de anime escolhido no painel, escurecendo até o preto embaixo. */
@Composable
private fun VipBackdrop(url: String, modifier: Modifier) {
    Box(modifier) {
        if (url.isNotBlank()) BannerArt(url, Modifier.matchParentSize(), sound = false)
        else Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0xFF1B2450), Color.Black))))
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.35f), 0.55f to Color.Black.copy(alpha = 0.55f), 1f to Color.Black)))
    }
}

@Composable
private fun Perks(look: Cloud.VipLook?, accent: Color) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(PanelBg).padding(18.dp)) {
        Text("O que o VIP dá", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        (look?.perks?.ifEmpty { null } ?: listOf("Sem anúncios", "Catálogo completo")).forEach { t ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Filled.Check, null, tint = accent, modifier = Modifier.padding(top = 1.dp).size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(t, color = Color.White, fontSize = 16.sp, lineHeight = 21.sp)
            }
        }
    }
}

// =====================================================================================
// Tela de quem já entrou: situação do VIP, teste grátis, código de sorteio e histórico.
// =====================================================================================
@Composable
fun VipScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun toast(m: String) = Toast.makeText(context, m, Toast.LENGTH_SHORT).show()
    var reload by remember { mutableIntStateOf(0) }
    val look = rememberLook(reload)
    var history by remember { mutableStateOf<Cloud.VipHistory?>(null) }
    LaunchedEffect(reload) {
        history = runCatching { Cloud.vipHistory() }.getOrNull() ?: history
        AppState.refreshProfile()
    }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val vip = AppState.isVip
    val until = AppState.vipUntil
    val daysLeft = until?.let { ((it - System.currentTimeMillis()) / 86_400_000L).toInt() + 1 }?.takeIf { vip }
    val accent = Color(look?.accent ?: 0xFF3D7BFF)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        VipBackdrop(look?.bg.orEmpty(), Modifier.fillMaxWidth().height(420.dp))
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Box(Modifier.fillMaxWidth().height(64.dp)) {
                IconButton(onClick = onBack, Modifier.align(Alignment.CenterStart).padding(start = 6.dp)) {
                    Icon(Icons.Filled.Close, "Fechar", tint = Color.White, modifier = Modifier.size(30.dp))
                }
                Text(if (vip) "Meu VIP" else "Better Anime VIP", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.align(Alignment.Center))
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(120.dp))
                Text(look?.title?.ifBlank { null } ?: "Deixe-se levar pelo anime", color = accent, fontSize = 30.sp, lineHeight = 36.sp,
                    fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(18.dp))
                // Situação do VIP.
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (vip) Color(0xCC1A1608) else PanelBg)
                    .border(1.dp, if (vip) Gold.copy(alpha = 0.5f) else Line, RoundedCornerShape(14.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.WorkspacePremium, null, tint = if (vip) Gold else BAColors.TextDim, modifier = Modifier.size(30.dp)); Spacer(Modifier.width(12.dp))
                    Column {
                        if (vip && until != null) {
                            Text("VIP ativo até ${dateBR(until)}", color = Gold, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text("Faltam ${daysLeft ?: 0} dia(s).", color = Color(0xFFE7DDBE), fontSize = 13.sp)
                        } else {
                            Text("Sua conta ainda não é VIP", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text("Ative com um código de sorteio ou com o teste grátis.", color = BAColors.TextDim, fontSize = 13.sp)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Perks(look, accent)
                Spacer(Modifier.height(20.dp))
                val h = history
                val trialDays = look?.trialDays ?: 0
                if (trialDays > 0 && h != null && !h.trialUsed && !h.wasVip && !vip) {
                    Box(Modifier.fillMaxWidth().height(52.dp).focusRing(RoundedCornerShape(26.dp), 1.02f).clip(RoundedCornerShape(26.dp))
                        .background(accent).clickable(enabled = !busy) {
                            busy = true
                            scope.launch {
                                val r = runCatching { Cloud.startVipTrial() }.getOrElse { "Sem conexão. Tente de novo." }
                                busy = false
                                if (r.isBlank()) { toast("Teste grátis ativado! Aproveite $trialDays dia(s)."); reload++ } else toast(r)
                            }
                        }, contentAlignment = Alignment.Center) {
                        if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                        else Text("Testar $trialDays dias grátis", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(22.dp))
                }
                Text("Tenho um código VIP", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("Códigos de sorteios e brindes do Better Anime.", color = BAColors.TextDim, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(14.dp)).background(PanelBg)
                        .border(1.5.dp, Color(0xFF2C3354), RoundedCornerShape(14.dp)).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                        if (code.isEmpty()) Text("Ex.: VIP-1A2B3C4D", color = Color(0xFF8E93A6), fontSize = 16.sp)
                        BasicTextField(code, { code = it.uppercase().filter { c -> c.isLetterOrDigit() || c == '-' }.take(32) }, singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 17.sp), cursorBrush = SolidColor(Color.White), modifier = Modifier.fillMaxWidth())
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.height(52.dp).clip(RoundedCornerShape(14.dp)).background(if (code.length >= 4 && !busy) accent else accent.copy(alpha = 0.25f))
                        .clickable(enabled = code.length >= 4 && !busy) {
                            busy = true
                            scope.launch {
                                val r = runCatching { Cloud.redeemVipCode(code) }.getOrElse { "Sem conexão. Tente de novo." }
                                busy = false
                                if (r.isBlank()) { toast("Código ativado! VIP liberado."); code = ""; reload++ } else toast(r)
                            }
                        }.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                        Text("Ativar", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                // Histórico.
                val items = history?.items.orEmpty()
                if (items.isNotEmpty()) {
                    Spacer(Modifier.height(22.dp))
                    Text("Histórico do VIP", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    items.forEach {
                        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(when (it.kind) { "codigo" -> Icons.Outlined.Redeem; "teste" -> Icons.Outlined.HourglassTop; else -> Icons.Outlined.CardGiftcard },
                                null, tint = Gold, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(when (it.kind) { "codigo" -> "Código ${it.plan}"; "teste" -> "Teste grátis"; else -> "VIP" } + " · ${it.days} dia(s)",
                                    color = Color.White, fontSize = 15.sp)
                                if (it.at > 0) Text(dateBR(it.at), color = BAColors.TextDim, fontSize = 12.sp)
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}

// =====================================================================================
// Tela de quem ainda não entrou: o que o VIP dá e os botões Entrar / Criar conta.
// =====================================================================================
@Composable
fun VipLanding(onBack: () -> Unit, onLogin: () -> Unit, onRegister: () -> Unit) {
    BackHandler(onBack = onBack)
    val look = rememberLook(0)
    val accent = Color(look?.accent ?: 0xFF3D7BFF)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Box(Modifier.fillMaxWidth().height(420.dp)) {
                VipBackdrop(look?.bg.orEmpty(), Modifier.matchParentSize())
                Row(Modifier.statusBarsPadding().fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.logo_ba_light), "Better Anime", Modifier.height(36.dp).weight(1f, fill = false),
                        contentScale = ContentScale.Fit, alignment = Alignment.CenterStart)
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.focusRing(RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp)).background(Color.White).clickable(onClick = onLogin)
                        .padding(horizontal = 22.dp, vertical = 14.dp)) {
                        Text("Entrar", color = Color.Black, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Column(Modifier.offset(y = (-24).dp).padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(PanelBg)
                .padding(horizontal = 18.dp, vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(look?.title?.ifBlank { null } ?: "Deixe-se levar pelo anime", color = accent, fontSize = 32.sp, lineHeight = 38.sp,
                    fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(14.dp))
                Text("Crie sua conta grátis para assistir, salvar sua lista e ativar o VIP com códigos de sorteio.",
                    color = Color(0xFFE6E6EA), fontSize = 16.sp, lineHeight = 22.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(18.dp))
                Perks(look, accent)
                Spacer(Modifier.height(20.dp))
                Box(Modifier.fillMaxWidth().height(56.dp).focusRing(RoundedCornerShape(28.dp), 1.02f).clip(RoundedCornerShape(28.dp)).background(accent)
                    .clickable(onClick = onRegister), contentAlignment = Alignment.Center) {
                    Text("Criar conta grátis", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Text("Já tem conta? Entrar", color = accent, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable(onClick = onLogin).padding(10.dp))
            }
        }
    }
}
