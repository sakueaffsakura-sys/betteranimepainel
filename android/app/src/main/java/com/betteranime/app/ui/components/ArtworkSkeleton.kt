package com.betteranime.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Placeholder cinza, com pulsação discreta. Sem ícones ou texto de progresso fictício. */
@Composable
fun ArtworkSkeleton(modifier: Modifier = Modifier) {
    if (com.betteranime.app.data.Perf.lite) {
        Box(modifier.drawBehind { drawRoundRect(Color(0xFF2A2A30), cornerRadius = CornerRadius(4.dp.toPx())) }
            .semantics { contentDescription = "Carregando imagem" })
        return
    }
    val transition = rememberInfiniteTransition(label = "Carregamento de imagem")
    val blend by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "Pulsação suave"
    )
    Box(modifier
        .drawBehind {
            drawRoundRect(
                color = lerp(Color(0xFF232328), Color(0xFF303037), blend),
                cornerRadius = CornerRadius(4.dp.toPx())
            )
        }
        .semantics { contentDescription = "Carregando imagem" }
    )
}
