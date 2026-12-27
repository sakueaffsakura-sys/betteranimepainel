package com.betteranime.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.betteranime.app.R
import com.betteranime.app.data.Appearance
import kotlin.math.sin
import kotlin.random.Random

/**
 * Neve caindo (tema natalino ligado no painel). Leve: um único Canvas, sem recompor a tela —
 * só o desenho é refeito a cada quadro. Não captura toques (tudo por baixo continua clicável)
 * e para sozinha com o app em segundo plano.
 */
@Composable
fun SnowOverlay(modifier: Modifier = Modifier) {
    if (Appearance.seasonal != "natal") return
    // Na TV a neve redesenhava a tela inteira sem parar e deixava o controle lento: lá fica desligada.
    if (com.betteranime.app.data.Perf.tv) return
    val flake: ImageBitmap = ImageBitmap.imageResource(R.drawable.snowflake)
    val context = androidx.compose.ui.platform.LocalContext.current
    val lowEnd = remember {
        val am = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val info = android.app.ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
        am?.isLowRamDevice == true || info.totalMem in 1 until 4L * 1024 * 1024 * 1024
    }
    val count = Appearance.snowAmount.coerceIn(10, 100).let { if (lowEnd) (it / 2).coerceAtLeast(8) else it }
    // Cada floco: posição x (0..1), fase inicial, velocidade, tamanho, balanço, giro, opacidade.
    val flakes = remember(count) {
        val r = Random(7)
        List(count) {
            floatArrayOf(r.nextFloat(), r.nextFloat(), 0.04f + r.nextFloat() * 0.07f,
                0.5f + r.nextFloat(), 6f + r.nextFloat() * 18f, r.nextFloat() * 6.28f,
                (r.nextFloat() - 0.5f) * 90f, 0.45f + r.nextFloat() * 0.5f)
        }
    }
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        var last = 0L
        // Atualiza o desenho a ~30 quadros por segundo (antes: 60–120, a tela inteira, o tempo todo).
        val step = if (lowEnd) 50_000_000L else 33_000_000L
        while (true) withFrameNanos { now -> if (now - last >= step) { last = now; time = (now - start) / 1_000_000_000f } }
    }
    Canvas(modifier.graphicsLayer()) {
        val w = size.width; val h = size.height
        val unit = density
        for (f in flakes) {
            val sizePx = (f[3] * 14f * unit).coerceAtLeast(6f * unit)
            val travel = h + sizePx * 2
            val y = ((f[1] + time * f[2]) % 1f) * travel - sizePx
            val x = f[0] * w + sin(time * 0.9f + f[5]) * f[4] * unit
            translate(x, y) {
                rotate(time * f[6], pivot = Offset(sizePx / 2, sizePx / 2)) {
                    drawImage(flake, srcOffset = IntOffset.Zero, srcSize = IntSize(flake.width, flake.height),
                        dstSize = IntSize(sizePx.toInt(), sizePx.toInt()), alpha = f[7])
                }
            }
        }
    }
}
