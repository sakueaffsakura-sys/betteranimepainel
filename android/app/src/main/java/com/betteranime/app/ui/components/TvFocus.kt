package com.betteranime.app.ui.components

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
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
import androidx.compose.ui.composed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.unit.Constraints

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
 * Feito como nó de Modifier (sem estado na composição de cada cartão): rolar listas na TV não cria
 * animações e bordas para cada capa, só o item focado mexe a camada dele.
 */
fun Modifier.focusRing(shape: Shape = RoundedCornerShape(6.dp), grow: Float = 1.05f): Modifier =
    this then FocusRingElement(shape, grow)

private data class FocusRingElement(val shape: Shape, val grow: Float) : ModifierNodeElement<FocusRingNode>() {
    override fun create() = FocusRingNode(shape, grow)
    override fun update(node: FocusRingNode) {
        node.shape = shape; node.grow = grow
        node.invalidateDraw()
    }
}

private class FocusRingNode(var shape: Shape, var grow: Float) : Modifier.Node(),
    FocusEventModifierNode, LayoutModifierNode, DrawModifierNode {
    private var focused = false
    private val scale = Animatable(1f)
    private val layer: GraphicsLayerScope.() -> Unit = { val v = scale.value; scaleX = v; scaleY = v }

    override fun onFocusEvent(focusState: FocusState) {
        if (focusState.isFocused == focused) return
        focused = focusState.isFocused
        invalidateDraw()
        val target = if (focused) grow else 1f
        coroutineScope.launch { scale.animateTo(target, tween(if (com.betteranime.app.data.Perf.lite) 90 else 140)) }
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val p = measurable.measure(constraints)
        return layout(p.width, p.height) { p.placeWithLayer(0, 0, layerBlock = layer) }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (!focused) return
        val w = 3.dp.toPx()
        val inner = androidx.compose.ui.geometry.Size((size.width - w).coerceAtLeast(0f), (size.height - w).coerceAtLeast(0f))
        val outline = shape.createOutline(inner, layoutDirection, this)
        translate(w / 2, w / 2) { drawOutline(outline, Color.White, style = Stroke(w)) }
    }
}

/**
 * TV: as setas ▲ ▼ sempre saem do campo de texto. Com alguns controles o campo "engolia" a seta e o foco
 * ficava preso nele. No celular não muda nada.
 */
fun Modifier.tvFieldEscape(): Modifier = if (!com.betteranime.app.data.Perf.tv) this else this.composed {
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    onPreviewKeyEvent { e ->
        if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (e.key) {
            androidx.compose.ui.input.key.Key.DirectionDown -> focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Down)
            androidx.compose.ui.input.key.Key.DirectionUp -> focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Up)
            else -> false
        }
    }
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
