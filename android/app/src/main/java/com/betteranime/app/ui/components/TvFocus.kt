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
