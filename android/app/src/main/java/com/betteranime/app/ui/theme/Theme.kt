package com.betteranime.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color

/** Todas as cores usadas nas telas (extraídas dos prints). */
object BAColors {
    val Background = Color(0xFF12121A)
    val TopBar = Color(0xFF101018)
    val Surface = Color(0xFF242429)          // linhas de episódio
    val SurfaceDark = Color(0xFF222228)      // painel da lista no detalhe
    val Divider = Color(0xFF3B3B43)
    val SearchField = Color(0xFF38383D)
    val Accent = Color(0xFF1A3190)           // chips / botões azuis
    val AccentLight = Color(0xFF6E95F5)      // azul do app em textos/bordas sobre fundo escuro (pesquisa, downloads)
    val AccentDark = Color(0xFF11156F)       // botão "Mostrar comentários"
    val Underline = Color(0xFF0E0EE6)        // sublinhado dos títulos
    val DayTitle = Color(0xFF4DA3FF)
    val DialogBg = Color(0xFF454453)
    val MenuText = Color(0xFF5B87B5)
    val IconGrey = Color(0xFFB8B8BC)
    val TextPrimary = Color.White
    val TextSecondary = Color(0xFFD0D0D6)
    val TextDim = Color(0xFF8E8E98)
    val Red = Color(0xFFA40D1C)
    val RedBar = Color(0xFFE01B24)
    val Green = Color(0xFF0A8A0A)
    val CheckGrey = Color(0xFF8A8A8E)
    val LabelBg = Color(0xB8303036)
    val VideoTop = Color(0xFF1B1F3A)
    val VideoBottom = Color(0xFF25365F)
    val VideoBlue = Color(0xFF7BA7F0)
}

@Composable
fun BetterAnimeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = BAColors.Accent,
            background = BAColors.Background,
            surface = BAColors.Background,
            onBackground = Color.White,
            onSurface = Color.White,
        ),
    ) {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val tv = com.betteranime.app.ui.components.Tv.isTv(ctx)
        // Mesmo visual em qualquer celular: as telas foram desenhadas para 360 dp de largura. Celular com tela "larga"
        // em dp (DPI baixo) cresce um pouco; celular pequeno encolhe um pouco, sem cortar nada. Tablet e TV ficam como estão.
        // A fonte do sistema é respeitada até 1,2x (acima disso os textos quebram e invadem os botões).
        val conf = androidx.compose.ui.platform.LocalConfiguration.current
        val dens = androidx.compose.ui.platform.LocalDensity.current
        val shortest = minOf(conf.screenWidthDp, conf.screenHeightDp)
        val factor = if (tv || shortest <= 0 || shortest >= 600) 1f else (shortest / 360f).coerceIn(0.9f, 1.1f)
        val font = dens.fontScale.coerceIn(0.85f, 1.2f)
        val density = remember(dens.density, factor, font) { androidx.compose.ui.unit.Density(dens.density * factor, font) }
        val config = remember(conf, factor) {
            if (factor == 1f) conf else android.content.res.Configuration(conf).apply {
                screenWidthDp = (conf.screenWidthDp / factor).toInt(); screenHeightDp = (conf.screenHeightDp / factor).toInt()
                smallestScreenWidthDp = (conf.smallestScreenWidthDp / factor).toInt()
            }
        }
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides density,
            androidx.compose.ui.platform.LocalConfiguration provides config,
            // TV: destaque forte no item selecionado pelo controle (o padrão do Material quase não aparece).
            androidx.compose.foundation.LocalIndication provides (if (tv) com.betteranime.app.ui.components.TvIndication
                else androidx.compose.foundation.LocalIndication.current),
            content = content)
    }
}
