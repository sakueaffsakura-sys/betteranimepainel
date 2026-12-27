package com.betteranime.app.ui.screens

import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Redeem
import androidx.compose.material.icons.outlined.HourglassTop
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.betteranime.app.R
import com.betteranime.app.data.AppState
import com.betteranime.app.data.BannerImages
import com.betteranime.app.data.Cloud
import com.betteranime.app.ui.components.focusRing
import com.betteranime.app.ui.theme.BAColors
import kotlinx.coroutines.launch

private val Gold = Color(0xFFF5C542)
private val CardBg = Color(0xFF0B0B0F)
private val PanelBg = Color(0xFF17171C)
private val Line = Color(0x1FFFFFFF)
private val Fine = Color(0xFF9A9AA3)
private val Chip = Color(0xFFF1E6CF)

private fun money(v: Double) = "R$ " + "%.2f".format(java.util.Locale("pt", "BR"), v).removeSuffix(",00")
private fun dateBR(ms: Long) = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale("pt", "BR")).format(java.util.Date(ms))
private fun noteOf(p: Cloud.VipPlan) = p.note.ifBlank { if (p.period == "ano") "/ano" else "/mês" }

/** Última oferta lida: a tela abre na hora e atualiza por trás. */
private var cachedOffer: Cloud.VipOffer? = null

@Composable
private fun rememberOffer(reload: Int): Cloud.VipOffer? {
    var offer by remember { mutableStateOf(cachedOffer) }
    LaunchedEffect(reload) { runCatching { Cloud.vipOffer() }.getOrNull()?.let { offer = it; cachedOffer = it } }
    return offer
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

/** Personagem do plano (imagem do painel) ou a coroa. */
@Composable
private fun PlanArt(url: String, modifier: Modifier) {
    var bmp by remember(url) { mutableStateOf(BannerImages.peek(url)) }
    LaunchedEffect(url) { if (url.isNotBlank() && bmp == null) bmp = BannerImages.load(url) }
    Box(modifier, contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(remember(b) { b.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        else if (url.isBlank()) Icon(Icons.Filled.WorkspacePremium, null, tint = Color(0xFFF5C542), modifier = Modifier.size(96.dp))
    }
}

@Composable
private fun PriceLine(p: Cloud.VipPlan, size: Int, center: Boolean) {
    Text(buildAnnotatedString {
        p.oldPrice?.let { withStyle(SpanStyle(color = Color(0xFF8A8A92), textDecoration = TextDecoration.LineThrough)) { append(money(it)) }; append(" ") }
        withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.ExtraBold)) { append(money(p.price)) }
        withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) { append(" " + noteOf(p).trim()) }
    }, fontSize = size.sp, lineHeight = (size + 6).sp, textAlign = if (center) TextAlign.Center else TextAlign.Start,
        modifier = if (center) Modifier.fillMaxWidth() else Modifier)
}

@Composable
private fun BenefitRow(b: Cloud.VipBenefit, accent: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        Icon(if (b.ok) Icons.Filled.Check else Icons.Filled.Close, null, tint = if (b.ok) accent else Color(0xFF8A8A92),
            modifier = Modifier.padding(top = 1.dp).size(20.dp))
        Spacer(Modifier.width(14.dp))
        Text(b.text, color = if (b.ok) Color.White else Color(0xFFB5B5BC), fontSize = 16.sp, lineHeight = 21.sp)
    }
}

/** Abre o pagamento conforme o modo do painel: Mercado Pago, link externo ou desligado. */
private fun buyPlan(context: android.content.Context, o: Cloud.VipOffer, p: Cloud.VipPlan, scope: kotlinx.coroutines.CoroutineScope,
                    setBusy: (Boolean) -> Unit) {
    fun toast(m: String) = Toast.makeText(context, m, Toast.LENGTH_LONG).show()
    fun open(u: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }.onFailure { toast("Não foi possível abrir o pagamento.") }
    when (o.payMode) {
        "mp" -> { setBusy(true); scope.launch {
            runCatching { Cloud.vipCheckout(p.id) }.onSuccess { open(it) }.onFailure { toast(it.message ?: "Sem conexão. Tente de novo.") }
            setBusy(false)
        } }
        "link" -> if (o.buyLink.isBlank()) toast("Assinatura chega em breve.") else
            open(o.buyLink + (if (o.buyLink.contains('?')) "&" else "?") + "plano=" + Uri.encode(p.id))
        else -> toast("Assinaturas pausadas no momento. Volte mais tarde.")
    }
}

// =====================================================================================
// Tela de quem já entrou: abas Mensal/Anual, cartões que deslizam, botão fixo embaixo.
// =====================================================================================
@Composable
fun VipScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun toast(m: String) = Toast.makeText(context, m, Toast.LENGTH_SHORT).show()
    var reload by remember { mutableIntStateOf(0) }
    val offer = rememberOffer(reload)
    var history by remember { mutableStateOf<Cloud.VipHistory?>(null) }
    LaunchedEffect(reload) {
        history = runCatching { Cloud.vipHistory() }.getOrNull() ?: history
        AppState.refreshProfile()
    }
    // Voltou do pagamento: confere se o VIP já entrou.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) reload++ }
        lifecycle.addObserver(obs); onDispose { lifecycle.removeObserver(obs) }
    }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val vip = AppState.isVip
    val until = AppState.vipUntil
    val daysLeft = until?.let { ((it - System.currentTimeMillis()) / 86_400_000L).toInt() + 1 }?.takeIf { vip }
    val accent = Color(offer?.accent ?: 0xFF3D7BFF)
    val plans = offer?.plans.orEmpty()
    val periods = listOf("mes", "ano").filter { per -> plans.any { it.period == per } }.ifEmpty { listOf("mes") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val period = periods.getOrElse(tab) { periods.first() }
    val shown = plans.filter { it.period == period }
    val pager = rememberPagerState(pageCount = { shown.size.coerceAtLeast(1) })
    LaunchedEffect(period) { pager.scrollToPage(0) }
    val current = shown.getOrNull(pager.currentPage)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        VipBackdrop(offer?.bg.orEmpty(), Modifier.fillMaxWidth().height(520.dp))
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Box(Modifier.fillMaxWidth().height(64.dp)) {
                IconButton(onClick = onBack, Modifier.align(Alignment.CenterStart).padding(start = 6.dp)) {
                    Icon(Icons.Filled.Close, "Fechar", tint = Color.White, modifier = Modifier.size(30.dp))
                }
                Text(if (vip) "Meu VIP" else "Better Anime VIP", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.align(Alignment.Center))
            }
            // Abas Mensal / Anual com a linha embaixo da escolhida.
            if (periods.size > 1) Row(Modifier.fillMaxWidth()) {
                periods.forEachIndexed { i, per ->
                    Column(Modifier.weight(1f).focusRing(RoundedCornerShape(4.dp)).clickable { tab = i }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (per == "ano") "Anual" else "Mensal", color = if (i == tab) Color.White else Color(0xFFBDBDC4),
                            fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 14.dp))
                        Box(Modifier.fillMaxWidth().height(3.dp).background(if (i == tab) accent else Color.Transparent))
                    }
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                if (offer == null) Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(28.dp), color = accent, strokeWidth = 2.dp)
                } else {
                    // Situação do VIP de quem já é.
                    if (vip && until != null) {
                        Spacer(Modifier.height(14.dp))
                        Row(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xCC1A1608))
                            .border(1.dp, Gold.copy(alpha = 0.5f), RoundedCornerShape(14.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.WorkspacePremium, null, tint = Gold, modifier = Modifier.size(30.dp)); Spacer(Modifier.width(12.dp))
                            Column {
                                Text("VIP ativo até ${dateBR(until)}", color = Gold, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text(if (daysLeft != null && daysLeft <= 3) "Vence em $daysLeft dia(s). Renove para não perder."
                                    else "Faltam ${daysLeft ?: 0} dia(s). Renovar soma mais dias.", color = Color(0xFFE7DDBE), fontSize = 13.sp)
                            }
                        }
                    }
                    // Bolinhas do carrossel.
                    Spacer(Modifier.height(18.dp))
                    if (shown.size > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        shown.indices.forEach { i ->
                            Box(Modifier.padding(horizontal = 22.dp).size(11.dp).clip(CircleShape)
                                .background(if (i == pager.currentPage) Color.White else Color(0xFF8A8A92)))
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    if (shown.isEmpty()) Text("Nenhum plano disponível agora.", color = Fine, fontSize = 15.sp,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(40.dp))
                    else HorizontalPager(pager, Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) { i ->
                        CarouselCard(shown[i], accent)
                    }
                    // Letras miúdas.
                    offer.terms.takeIf { it.isNotBlank() }?.let {
                        Text(it, color = Fine, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 22.dp))
                    }
                    // Teste grátis e código VIP.
                    Column(Modifier.padding(horizontal = 20.dp)) {
                        val h = history
                        if (offer.trialDays > 0 && h != null && !h.trialUsed && !h.wasVip && !vip) {
                            Box(Modifier.fillMaxWidth().height(50.dp).focusRing(RoundedCornerShape(25.dp), 1.02f).clip(RoundedCornerShape(25.dp))
                                .border(2.dp, accent, RoundedCornerShape(25.dp)).clickable(enabled = !busy) {
                                    busy = true
                                    scope.launch {
                                        val r = runCatching { Cloud.startVipTrial() }.getOrElse { "Sem conexão. Tente de novo." }
                                        busy = false
                                        if (r.isBlank()) { toast("Teste grátis ativado! Aproveite ${offer.trialDays} dia(s)."); reload++ } else toast(r)
                                    }
                                }, contentAlignment = Alignment.Center) {
                                Text("Testar ${offer.trialDays} dias grátis", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(20.dp))
                        }
                        Text("Tenho um código VIP", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("Códigos de sorteios e brindes.", color = BAColors.TextDim, fontSize = 13.sp)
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
                                    Icon(when (it.kind) { "assinatura" -> Icons.Outlined.CreditCard; "codigo" -> Icons.Outlined.Redeem; else -> Icons.Outlined.HourglassTop },
                                        null, tint = Gold, modifier = Modifier.size(22.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(when (it.kind) { "assinatura" -> "Plano ${it.plan}"; "codigo" -> "Código ${it.plan} · ${it.days} dia(s)"; else -> "Teste grátis" },
                                            color = Color.White, fontSize = 15.sp)
                                        if (it.at > 0) Text(dateBR(it.at), color = BAColors.TextDim, fontSize = 12.sp)
                                    }
                                    if (it.kind == "assinatura" && it.amount > 0) Text(money(it.amount), color = Gold, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
            // Botão fixo embaixo, do plano que está na tela.
            Box(Modifier.fillMaxWidth().background(Color.Black).navigationBarsPadding().padding(horizontal = 22.dp, vertical = 12.dp)) {
                val o = offer
                Box(Modifier.fillMaxWidth().height(58.dp).focusRing(RoundedCornerShape(29.dp), 1.02f).clip(RoundedCornerShape(29.dp))
                    .background(if (current != null && !busy) accent else accent.copy(alpha = 0.35f))
                    .clickable(enabled = current != null && o != null && !busy) { if (o != null && current != null) buyPlan(context, o, current, scope) { busy = it } },
                    contentAlignment = Alignment.Center) {
                    if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                    else Text(if (vip) "Renovar · ${current?.name.orEmpty()}" else current?.button ?: "Assinar", color = Color.White,
                        fontSize = 19.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Cartão do carrossel: borda na cor do VIP, selo em cima, personagem, nome, preço e benefícios. */
@Composable
private fun CarouselCard(p: Cloud.VipPlan, accent: Color) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        Column(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardBg)
            .border(2.dp, accent, RoundedCornerShape(20.dp)).padding(horizontal = 18.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(6.dp))
            PlanArt(p.image, Modifier.fillMaxWidth().height(if (p.image.isBlank()) 150.dp else 300.dp))
            Spacer(Modifier.height(14.dp))
            Text(p.name, color = accent, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            PriceLine(p, 28, center = true)
            Spacer(Modifier.height(12.dp))
            p.benefits.forEach { BenefitRow(it, accent) }
        }
        if (p.badge.isNotBlank()) Text(p.badge.uppercase(), color = accent, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopCenter).clip(RoundedCornerShape(6.dp)).background(CardBg)
                .border(2.dp, accent, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

// =====================================================================================
// Tela de quem ainda não entrou: capa do anime, título, Mensal/Anual e um cartão por plano.
// =====================================================================================
@Composable
fun VipLanding(onBack: () -> Unit, onLogin: () -> Unit, onRegister: () -> Unit) {
    BackHandler(onBack = onBack)
    val offer = rememberOffer(0)
    val accent = Color(offer?.accent ?: 0xFF3D7BFF)
    val plans = offer?.plans.orEmpty()
    var annual by rememberSaveable { mutableStateOf(false) }
    val shown = plans.filter { it.period == if (annual) "ano" else "mes" }.ifEmpty { plans }
    val cheapestMonth = plans.minOfOrNull { if (it.period == "ano") it.price / 12 else it.price }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Box(Modifier.fillMaxWidth().height(480.dp)) {
                VipBackdrop(offer?.bg.orEmpty(), Modifier.matchParentSize())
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
                Text(offer?.title?.ifBlank { null } ?: "Deixe-se levar pelo anime", color = accent, fontSize = 34.sp, lineHeight = 40.sp,
                    fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                cheapestMonth?.let {
                    Text("A partir de ${money(it)}/mês", color = Color.White, fontSize = 30.sp, lineHeight = 36.sp,
                        fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(10.dp))
                offer?.subtitle?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = Color(0xFFE6E6EA), fontSize = 17.sp, lineHeight = 24.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(22.dp))
                // Mensal / Anual em pílula.
                if (plans.any { it.period == "ano" } && plans.any { it.period == "mes" }) {
                    Row(Modifier.fillMaxWidth(0.9f).clip(RoundedCornerShape(30.dp)).background(Color(0xFF2A2A30)).padding(4.dp)) {
                        listOf(false, true).forEach { yr ->
                            val on = annual == yr
                            val promo = plans.any { it.period == (if (yr) "ano" else "mes") && it.oldPrice != null }
                            Column(Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(27.dp)).background(if (on) Color.White else Color.Transparent)
                                .clickable { annual = yr }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text(if (yr) "Anual" else "Mensal", color = if (on) Color.Black else Color(0xFFB5B5BC), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                if (promo) Text("Oferta disponível", color = if (on) Color.Black else Color(0xFFB5B5BC), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
                if (offer == null) CircularProgressIndicator(Modifier.size(28.dp), color = accent, strokeWidth = 2.dp)
                shown.forEach { p ->
                    LandingCard(p, accent, offer?.terms.orEmpty(), onRegister)
                    Spacer(Modifier.height(18.dp))
                }
                Text("Já tem conta? Entrar", color = accent, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable(onClick = onLogin).padding(10.dp))
            }
        }
    }
}

@Composable
private fun LandingCard(p: Cloud.VipPlan, accent: Color, terms: String, onJoin: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardBg).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(p.name, color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            if (p.badge.isNotBlank()) Text(p.badge.uppercase() + "  ✦", color = Color(0xFF2B2418), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(24.dp)).background(Chip).padding(horizontal = 12.dp, vertical = 9.dp))
        }
        Spacer(Modifier.height(14.dp))
        PriceLine(p, 20, center = false)
        Spacer(Modifier.height(12.dp))
        p.benefits.filter { it.ok }.forEach { BenefitRow(it, accent) }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().height(56.dp).focusRing(RoundedCornerShape(28.dp), 1.02f).clip(RoundedCornerShape(28.dp)).background(accent)
            .clickable(onClick = onJoin), contentAlignment = Alignment.Center) {
            Text("Aproveite esta oferta", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        if (terms.isNotBlank()) {
            Spacer(Modifier.height(14.dp))
            Text(terms, color = Fine, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}
