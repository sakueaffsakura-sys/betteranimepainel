package com.betteranime.app.ui.components

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.launch

/** TV Android (controle remoto, sem toque). */
object Tv {
    @Volatile private var cached: Boolean? = null
    fun isTv(context: Context): Boolean = cached ?: run {
        val ui = context.getSystemService(UiModeManager::class.java)
        val tv = ui?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            context.packageManager.hasSystemFeature("android.software.leanback") ||
            !context.packageManager.hasSystemFeature("android.hardware.touchscreen")
        tv.also { cached = it }
    }
}

/**
 * Destaque de foco para o controle remoto (TV) e teclado: o item selecionado cresce um pouco e ganha
 * borda branca. No toque do celular nada muda (o toque não dá foco). Use antes do clickable.
 */
fun Modifier.focusRing(shape: Shape = RoundedCornerShape(6.dp), grow: Float = 1.05f): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) grow else 1f, label = "foco")
    this.graphicsLayer { scaleX = scale; scaleY = scale }
        .border(if (focused) 3.dp else 0.dp, if (focused) Color.White else Color.Transparent, shape)
        .onFocusChanged { focused = it.isFocused }
}

/**
 * Na TV, todo item clicável do app mostra onde o controle está: fundo claro + borda branca.
 * Vale também para os itens que não têm focusRing (listas, configurações, perfis, diálogos).
 */
object TvIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = TvIndicationNode(interactionSource)
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 0x7f1
}

private class TvIndicationNode(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
    private var focused = 0
    private var pressed = 0
    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { i ->
                when (i) {
                    is FocusInteraction.Focus -> focused++
                    is FocusInteraction.Unfocus -> focused = (focused - 1).coerceAtLeast(0)
                    is PressInteraction.Press -> pressed++
                    is PressInteraction.Release, is PressInteraction.Cancel -> pressed = (pressed - 1).coerceAtLeast(0)
                }
                invalidateDraw()
            }
        }
    }
    override fun ContentDrawScope.draw() {
        drawContent()
        val r = CornerRadius(10.dp.toPx())
        if (focused > 0) {
            drawRoundRect(Color.White.copy(alpha = 0.12f), cornerRadius = r)
            val w = 3.dp.toPx()
            drawRoundRect(Color.White, topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2),
                size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w), cornerRadius = r, style = Stroke(w))
        }
        if (pressed > 0) drawRoundRect(Color.White.copy(alpha = 0.18f), cornerRadius = r)
    }
}
