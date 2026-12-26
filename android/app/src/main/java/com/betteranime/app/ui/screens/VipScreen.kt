package com.betteranime.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.AppState
import com.betteranime.app.data.Cloud
import com.betteranime.app.ui.components.focusRing
import com.betteranime.app.ui.theme.BAColors
import kotlinx.coroutines.launch

private val Gold = Color(0xFFF5C542)
private val GoldDark = Color(0xFFE2A21B)
private val CardBg = Color(0xFF171822)
private val Line = Color(0x1FFFFFFF)

private fun money(v: Double) = "R$ " + "%.2f".format(java.util.Locale("pt", "BR"), v).removeSuffix(",00")
private fun dateBR(ms: Long) = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale("pt", "BR")).format(java.util.Date(ms))

/** Tela do VIP: situação da conta, o que o VIP dá, planos, teste grátis, código de sorteio e histórico. */
@Composable
fun VipScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun toast(m: String) = Toast.makeText(context, m, Toast.LENGTH_SHORT).show()
    var offer by remember { mutableStateOf<Cloud.VipOffer?>(null) }
    var history by remember { mutableStateOf<Cloud.VipHistory?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        offer = runCatching { Cloud.vipOffer() }.getOrNull() ?: offer
        history = runCatching { Cloud.vipHistory() }.getOrNull() ?: history
        AppState.refreshProfile()
    }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val vip = AppState.isVip
    val until = AppState.vipUntil
    val daysLeft = until?.let { ((it - System.currentTimeMillis()) / 86_400_000L).toInt() + 1 }?.takeIf { vip }

    Box(Modifier.fillMaxSize().background(BAColors.Background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Color.White) }
                Text(if (vip) "Meu VIP" else "Seja VIP", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp)) {
                // ---------- Situação ----------
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF3A2A06), Color(0xFF1C1508), Color(0xFF12121A))))
                    .border(1.dp, Gold.copy(alpha = 0.45f), RoundedCornerShape(18.dp)).padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xFFFFD45C), GoldDark))),
                            contentAlignment = Alignment.Center) { Text("👑", fontSize = 24.sp) }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Better Anime VIP", color = Gold, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                            Text(when {
                                vip && until != null -> "Ativo até ${dateBR(until)}" + (daysLeft?.let { " · $it dia(s)" } ?: "")
                                history?.wasVip == true -> "Seu VIP acabou. Renove quando quiser."
                                else -> "Você ainda não é VIP."
                            }, color = Color(0xFFE7DDBE), fontSize = 14.sp)
                        }
                    }
                    // Aviso de vencimento (3 dias ou menos).
                    if (daysLeft != null && daysLeft <= 3) {
                        Spacer(Modifier.height(12.dp))
                        Text("⚠ Seu VIP vence em $daysLeft dia(s). Renove para continuar sem anúncios.", color = Color(0xFFFFB86B),
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x33FF8A00)).padding(10.dp))
                    }
                }

                // ---------- O que tem no VIP ----------
                Spacer(Modifier.height(18.dp))
                Text("O que tem no VIP", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                listOf(
                    "Sem anúncios em todo o app",
                    "Sem anúncio antes dos episódios",
                    "Selo 👑 VIP no seu perfil",
                    "Ajuda a manter o Better Anime no ar"
                ).forEach { b ->
                    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(Gold.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Check, null, tint = Gold, modifier = Modifier.size(15.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(b, color = Color(0xFFE4E5EC), fontSize = 15.sp)
                    }
                }

                // ---------- Planos ----------
                val o = offer
                Spacer(Modifier.height(18.dp))
                Text("Planos", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                if (o == null) Box(Modifier.fillMaxWidth().height(90.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = Gold, strokeWidth = 2.dp)
                } else {
                    val save = if (o.month > 0) (100 - (o.year / (o.month * 12) * 100)).toInt() else 0
                    fun buy(plan: String) {
                        if (o.buyLink.isBlank()) { toast("Assinatura pelo app chega em breve."); return }
                        val sep = if (o.buyLink.contains('?')) "&" else "?"
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("${o.buyLink}${sep}plano=$plan"))) }
                            .onFailure { toast("Não foi possível abrir o link.") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PlanCard(Modifier.weight(1f), "Mensal", money(o.month), "por mês", null, highlight = false) { buy("mensal") }
                        PlanCard(Modifier.weight(1f), "Anual", money(o.year), "por ano", if (save > 0) "Economize $save%" else null, highlight = true) { buy("anual") }
                    }
                    // ---------- Teste grátis ----------
                    val h = history
                    if (o.trialDays > 0 && h != null && !h.trialUsed && !h.wasVip && !vip) {
                        Spacer(Modifier.height(12.dp))
                        Box(Modifier.fillMaxWidth().height(50.dp).focusRing(RoundedCornerShape(25.dp), 1.02f).clip(RoundedCornerShape(25.dp))
                            .border(2.dp, Gold, RoundedCornerShape(25.dp)).clickable(enabled = !busy) {
                                busy = true
                                scope.launch {
                                    val r = runCatching { Cloud.startVipTrial() }.getOrElse { "Sem conexão. Tente de novo." }
                                    busy = false
                                    if (r.isBlank()) { toast("Teste grátis ativado! Aproveite ${o.trialDays} dia(s) sem anúncios."); reload++ } else toast(r)
                                }
                            }, contentAlignment = Alignment.Center) {
                            Text("Testar ${o.trialDays} dias grátis", color = Gold, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // ---------- Código VIP ----------
                Spacer(Modifier.height(20.dp))
                Text("Tenho um código VIP", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("Códigos de sorteios e brindes.", color = BAColors.TextDim, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(14.dp)).background(CardBg)
                        .border(1.5.dp, Color(0xFF2C3354), RoundedCornerShape(14.dp)).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                        if (code.isEmpty()) Text("Ex.: VIP-1A2B3C4D", color = Color(0xFF8E93A6), fontSize = 16.sp)
                        BasicTextField(code, { code = it.uppercase().filter { c -> c.isLetterOrDigit() || c == '-' }.take(32) }, singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 17.sp), cursorBrush = SolidColor(Color.White), modifier = Modifier.fillMaxWidth())
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.height(52.dp).clip(RoundedCornerShape(14.dp)).background(if (code.length >= 4 && !busy) Gold else Color(0x33F5C542))
                        .clickable(enabled = code.length >= 4 && !busy) {
                            busy = true
                            scope.launch {
                                val r = runCatching { Cloud.redeemVipCode(code) }.getOrElse { "Sem conexão. Tente de novo." }
                                busy = false
                                if (r.isBlank()) { toast("Código ativado! VIP liberado."); code = ""; reload++ } else toast(r)
                            }
                        }.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                        if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.Black, strokeWidth = 2.dp)
                        else Text("Ativar", color = Color(0xFF231A00), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // ---------- Histórico ----------
                val items = history?.items.orEmpty()
                if (items.isNotEmpty()) {
                    Spacer(Modifier.height(20.dp))
                    Text("Histórico do VIP", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    items.forEach { it ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(when (it.kind) { "assinatura" -> "💳"; "codigo" -> "🎁"; else -> "⏳" }, fontSize = 18.sp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(when (it.kind) {
                                    "assinatura" -> "Plano ${it.plan}"
                                    "codigo" -> "Código ${it.plan} · ${it.days} dia(s)"
                                    else -> "Teste grátis"
                                }, color = Color.White, fontSize = 15.sp)
                                if (it.at > 0) Text(dateBR(it.at), color = BAColors.TextDim, fontSize = 12.sp)
                            }
                            if (it.kind == "assinatura" && it.amount > 0) Text(money(it.amount), color = Gold, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun PlanCard(modifier: Modifier, name: String, price: String, per: String, tag: String?, highlight: Boolean, onClick: () -> Unit) {
    Column(modifier.focusRing(RoundedCornerShape(16.dp), 1.03f).clip(RoundedCornerShape(16.dp))
        .background(if (highlight) Color(0xFF241C08) else CardBg)
        .border(if (highlight) 2.dp else 1.dp, if (highlight) Gold else Line, RoundedCornerShape(16.dp))
        .clickable(onClick = onClick).padding(14.dp)) {
        Box(Modifier.height(22.dp)) {
            if (tag != null) Text(tag, color = Color(0xFF231A00), fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Gold).padding(horizontal = 8.dp, vertical = 3.dp))
        }
        Text(name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(price, color = if (highlight) Gold else Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Text(per, color = BAColors.TextDim, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(19.dp)).background(if (highlight) Gold else Color(0xFF2A4CF0)),
            contentAlignment = Alignment.Center) {
            Text("Assinar", color = if (highlight) Color(0xFF231A00) else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}
