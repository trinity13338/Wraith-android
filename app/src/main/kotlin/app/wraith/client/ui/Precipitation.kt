package app.wraith.client.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

private data class Particle(val x: Float, val y: Float, val depth: Float, val phase: Float)

@Composable
internal fun Precipitation(snow: Boolean) {
    var visible by remember { mutableStateOf(false) }
    LifecycleStartEffect(Unit) {
        visible = true
        onStopOrDispose { visible = false }
    }
    if (!visible) return

    val particles = remember(snow) {
        List(420) {
            Particle(Random.nextFloat(), Random.nextFloat(), Random.nextFloat(), Random.nextFloat() * (2 * PI).toFloat())
        }
    }
    val wind = remember(snow) { Random.nextFloat() * 2f - 1f }
    val rate = remember(snow) { 0.75f + Random.nextFloat() * 0.5f }
    var elapsed by remember(snow) { mutableFloatStateOf(0f) }
    LaunchedEffect(snow) {
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                // Update on every vsync: rain and snow follow the display's refresh rate.
                elapsed += ((now - last) * 1e-9f).coerceIn(0f, 0.1f)
                last = now
            }
        }
    }

    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        val t = elapsed
        val fade = (t / 0.7f).coerceAtMost(1f)
        val area = size.width * size.height / (density * density)
        val count = (area / if (snow) 3800f else 1900f).toInt().coerceIn(45, particles.size)
        val margin = 24.dp.toPx()
        fun wrap(at: Float, span: Float) = (at + margin).mod(span + 2 * margin) - margin
        for (i in 0 until count) {
            val p = particles[i]
            val z = p.depth
            val fall = ((if (snow) 13f + 34f * z else 190f + 440f * z) * rate).dp.toPx()
            val drift = if (snow) {
                (14f * wind * t + 17f * sin(t * (0.45f + z) + p.phase)).dp.toPx()
            } else {
                wind * fall * 0.28f * t
            }
            val pos = Offset(wrap(p.x * size.width + drift, size.width),
                wrap(p.y * size.height + fall * t, size.height))
            if (snow) {
                val radius = (0.7f + 3.2f * z.pow(3)).dp.toPx()
                val alpha = fade * (80f + 155f * z) / 255f
                if (z > 0.7f) drawCircle(Color.White, radius * 1.65f, pos, alpha * 0.16f)
                drawCircle(Color.White, radius, pos, alpha)
            } else {
                val length = (4f + 18f * z).dp.toPx()
                drawLine(
                    color = Color(0xFFA9CDF4),
                    start = pos - Offset(wind * length * 0.28f, length),
                    end = pos,
                    strokeWidth = (0.55f + 1.05f * z).dp.toPx(),
                    alpha = fade * (50f + 145f * z) / 255f,
                )
            }
        }
    }
}
