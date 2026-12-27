package com.betteranime.app.ui.components

import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.R
import com.betteranime.app.data.CatalogRef
import com.betteranime.app.ui.theme.BAColors
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap

/**
 * Fundo das telas principais, cobrindo a tela inteira e fixo atrás do conteúdo (não "acaba" ao rolar).
 * Padrão: listras diagonais desenhadas em código, nítidas em qualquer resolução.
 * Se o painel definir uma imagem de fundo, ela é usada com o escurecimento escolhido.
 */
@Composable
fun StripedScreen(content: @Composable () -> Unit) {
    // As listras já pintam a tela toda (fundo opaco): sem cor por baixo, uma pintura a menos por quadro.
    val custom = com.betteranime.app.data.Appearance.background != null
    Box(Modifier.fillMaxSize().then(if (custom) Modifier.background(BAColors.Background) else Modifier)) {
        AppBackground(Modifier.matchParentSize())
        content()
    }
}

@Composable
fun AppBackground(modifier: Modifier = Modifier) {
    val custom = com.betteranime.app.data.Appearance.background
    if (custom != null) {
        Box(modifier) {
            Image(remember(custom) { custom.asImageBitmap() }, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = com.betteranime.app.data.Appearance.dim)))
        }
    } else StripesBackground(modifier)
}

/** Listras diagonais finas sobre azul-marinho, com leve vinheta. Desenho vetorial: zero imagem, zero memória extra. */
@Composable
fun StripesBackground(modifier: Modifier = Modifier) {
    val stripe = com.betteranime.app.data.Appearance.stripeColor
    // Camada própria guardada como imagem pronta: as ~300 listras são desenhadas uma vez só, e não a cada
    // quadro em que algo se mexe por cima (rolar, foco do controle, banner). Na TV isso era o mais pesado.
    Box(modifier.graphicsLayer(compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen).drawWithCache {
        val w = size.width; val h = size.height
        val top = Brush.verticalGradient(listOf(Color(0xFF0E1A33), Color(0xFF0B1328), BAColors.Background), endY = h)
        val gap = 4.5.dp.toPx(); val line = 1.2.dp.toPx()
        val c = stripe.copy(alpha = 0.38f)
        val path = androidx.compose.ui.graphics.Path().apply {
            var x = -h
            while (x < w) { moveTo(x, h); lineTo(x + h, 0f); x += gap }
        }
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = line)
        val vignette = Brush.verticalGradient(listOf(Color.Transparent, Color(0x55000000)), startY = h * 0.55f, endY = h)
        onDrawBehind {
            drawRect(top)
            drawPath(path, c, style = stroke)
            drawRect(vignette)
        }
    })
}

/** Barra superior: menu, logo "BETTER ANIME", busca. */
@Composable
fun BATopBar(onMenu: () -> Unit, onSearch: () -> Unit, transparent: Boolean = false) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(if (transparent) androidx.compose.ui.graphics.Color.Transparent else BAColors.TopBar)
            .statusBarsPadding()
            .height(74.dp)
    ) {
        // TV: menu e busca já ficam na coluna da esquerda; aqui seriam paradas a mais para o controle.
        val tv = com.betteranime.app.data.Perf.tv
        if (!tv) IconButton(
            onClick = onMenu,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 12.dp)
        ) {
            Icon(Icons.Filled.Menu, "Menu", tint = BAColors.IconGrey, modifier = Modifier.size(30.dp))
        }
        val logoModifier = Modifier.align(Alignment.Center).fillMaxWidth(0.30f).height(46.dp)
        val customLogo = com.betteranime.app.data.Appearance.logo
        if (customLogo != null) Image(remember(customLogo) { customLogo.asImageBitmap() }, "Better Anime", logoModifier, contentScale = ContentScale.Fit)
        else Image(painterResource(R.drawable.logo_text), "Better Anime", logoModifier, contentScale = ContentScale.Fit)
        if (!tv) IconButton(
            onClick = onSearch,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp)
        ) {
            Icon(Icons.Filled.Search, "Buscar", tint = BAColors.IconGrey, modifier = Modifier.size(30.dp))
        }
    }
}

/** Título de seção da Home (ex.: CONTINUE ASSISTINDO) com sublinhado azul curto. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(start = 15.dp)) {
        Text(text, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Normal)
        Box(
            Modifier
                .padding(top = 3.dp)
                .width(47.dp)
                .height(2.dp)
                .background(BAColors.Underline)
        )
    }
}

/** Título de página (Temporada / Calendário / Histórico). */
@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier, startPadding: Int = 25) {
    Column(modifier.padding(start = startPadding.dp)) {
        Text(text, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Normal)
        Box(
            Modifier
                .padding(top = 3.dp)
                .width(93.dp)
                .height(2.dp)
                .background(BAColors.Underline)
        )
    }
}

/** Etiqueta escura translúcida sobre o pôster. */
@Composable
fun PosterLabel(text: String, modifier: Modifier = Modifier, fontSize: TextUnit = 14.sp) {
    Box(
        modifier
            .background(BAColors.LabelBg, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        Text(
            text, color = Color(0xFFE8E8EC), fontSize = fontSize, fontWeight = FontWeight.Medium,
            maxLines = 2, lineHeight = fontSize * 1.2f, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun CompactCoverLabel(title: String, modifier: Modifier = Modifier, episode: Int? = null) {
    BoxWithConstraints(modifier) {
        val measurer = rememberTextMeasurer()
        val availablePx = with(LocalDensity.current) { (maxWidth - 8.dp).coerceAtLeast(0.dp).roundToPx() }
        // Medir antes de desenhar: evita que o título quebre em duas linhas
        // e deixe uma grande área vazia no fundo da etiqueta.
        val titleSize = (listOf(11f, 10.5f, 10f, 9.5f, 9f).firstOrNull { size ->
            measurer.measure(
                text = title,
                style = TextStyle(fontSize = size.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
                softWrap = false
            ).size.width <= availablePx
        } ?: 9f).sp

        Column(
            Modifier
                .background(Color(0xB324242C), RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                title, color = Color(0xFFF5F5F7), fontSize = titleSize,
                fontWeight = FontWeight.Bold, lineHeight = 12.sp,
                textAlign = TextAlign.End, maxLines = 1, softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (episode != null) {
                Text(
                    "Episódio %02d".format(episode), color = Color(0xFFF0F0F2),
                    fontSize = 10.sp, fontWeight = FontWeight.SemiBold, lineHeight = 12.sp,
                    textAlign = TextAlign.End, maxLines = 1, softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Card de obra (modelo enviado): capa em pé, título embaixo, linha "Dub | Leg" e menu ⋮.
 * [subtitle] troca a linha de áudio (ex.: "Episódio 5"); [progress] desenha a barra de quanto já foi visto.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun CatalogPoster(
    ref: CatalogRef, onClick: () -> Unit, modifier: Modifier = Modifier, cardWidth: Dp = 103.dp,
    expand: Boolean = false, skeleton: Boolean = false, subtitle: String? = null, progress: Float? = null,
    progressDone: Boolean = false, extraActions: List<Pair<String, () -> Unit>> = emptyList(),
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var audio by androidx.compose.runtime.remember(ref.path) { androidx.compose.runtime.mutableStateOf(com.betteranime.app.data.AudioLabels.peek(ref.path)) }
    androidx.compose.runtime.LaunchedEffect(ref.path) {
        if (audio == null) audio = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            com.betteranime.app.data.AudioLabels.resolve(context.applicationContext, ref)
        }
    }
    var menu by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val wide = if (expand) Modifier.fillMaxWidth() else Modifier.width(cardWidth)
    Column(modifier.then(wide)) {
        val tv = com.betteranime.app.data.Perf.tv
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f / 3f).focusRing(RoundedCornerShape(4.dp)).clip(RoundedCornerShape(4.dp))
                // TV: segurar OK na capa abre o menu (o botão ⋮ não para o controle: antes cada capa pedia dois cliques para passar).
                .then(if (tv) Modifier.combinedClickable(onClick = onClick, onLongClick = { menu = true }) else Modifier.clickable(onClick = onClick))
        ) {
            CatalogCover(ref, Modifier.matchParentSize())
            if (progress != null) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x99000000))) {
                Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxSize().background(if (progressDone) BAColors.Green else BAColors.AccentLight))
            }
        }
        Text(
            ref.title, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, lineHeight = 17.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 7.dp).focusProperties { canFocus = false }.clickable(onClick = onClick)
        )
        Row(Modifier.fillMaxWidth().height(24.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(subtitle ?: audio.orEmpty(), color = Color(0xFFA3A3AE), fontSize = 12.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Box {
                Box(Modifier.size(width = 26.dp, height = 24.dp).focusProperties { canFocus = !tv }.clip(RoundedCornerShape(12.dp)).clickable { menu = true },
                    contentAlignment = Alignment.CenterEnd) {
                    Icon(androidx.compose.material.icons.Icons.Filled.MoreVert, "Mais opções de ${ref.title}",
                        tint = Color(0xFFD8D8E0), modifier = Modifier.size(20.dp))
                }
                androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false },
                    containerColor = Color(0xFF22222C)) {
                    @Composable fun item(label: String, action: () -> Unit) = androidx.compose.material3.DropdownMenuItem(
                        text = { Text(label, color = Color.White, fontSize = 14.sp) }, onClick = { menu = false; action() })
                    item("Ver detalhes", onClick)
                    val fav = com.betteranime.app.data.AppState.isFavorite(ref)
                    item(if (fav) "Remover dos favoritos" else "Adicionar aos favoritos") { com.betteranime.app.data.AppState.toggleFavorite(ref) }
                    val done = com.betteranime.app.data.AppState.isCompleted(ref)
                    item(if (done) "Desmarcar completo" else "Marcar como completo") { com.betteranime.app.data.AppState.toggleCompleted(ref) }
                    extraActions.forEach { (label, action) -> item(label, action) }
                }
            }
        }
    }
}

/** Barra de rolagem fina à direita (usada no diálogo de opções). */
fun Modifier.verticalScrollbar(state: ScrollState): Modifier = drawWithContent {
    drawContent()
    if (state.maxValue <= 0 || state.maxValue == Int.MAX_VALUE || size.height <= 0f) return@drawWithContent
    val h = size.height
    val total = h + state.maxValue
    val barH = h * h / total
    val y = if (state.maxValue > 0) state.value.toFloat() / state.maxValue * (h - barH) else 0f
    drawRoundRect(
        color = Color(0xFF8A8A99),
        topLeft = Offset(size.width - 3.dp.toPx(), y),
        size = Size(3.dp.toPx(), barH),
        cornerRadius = CornerRadius(2.dp.toPx())
    )
}
