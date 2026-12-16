package app.wraith.client.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlin.math.*
import kotlin.random.Random

// Travel is integrated in dp. Changing speed or direction never teleports the stars.
internal class StarField(private val random: Random = Random.Default) {
    class Star(val x: Float, val y: Float, val depth: Float, val brightness: Float)
    val stars = Array(800) {
        val z = random.nextFloat()
        Star(random.nextFloat(), random.nextFloat(), z * z, 0.26f + 0.74f * random.nextFloat())
    }
    private var flying = false
    private var angle = random.nextFloat() * 2f * PI.toFloat()
    var dx = cos(angle); private set
    var dy = sin(angle); private set
    var x = 0.0; private set
    var y = 0.0; private set
    var speed = 0f; private set

    fun step(connected: Boolean, dt: Float) {
        if (connected && !flying) {
            angle = random.nextFloat() * 2f * PI.toFloat()
            dx = cos(angle)
            dy = sin(angle)
        }
        flying = connected
        speed += ((if (connected) 1f else 0f) - speed) * (1f - exp(-dt * 3f))
        val distance = (1.3f + 218f * speed) * dt
        x += dx * distance
        y += dy * distance
    }
}

@Composable
internal fun Space(connected: Boolean) {
    val sky = remember { StarField() }
    var running by remember { mutableStateOf(false) }
    LifecycleStartEffect(Unit) {
        running = true
        onStopOrDispose { running = false }
    }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(connected, running) {
        if (!running) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            if (!connected && sky.speed <= 0.01f) kotlinx.coroutines.delay(50)
            withFrameNanos { now ->
                if (now - last >= (if (connected || sky.speed > 0.01f) 15_000_000L else 45_000_000L)) {
                    sky.step(connected, ((now - last) * 1e-9f).coerceIn(0f, 0.1f))
                    last = now
                    frame = now
                }
            }
        }
    }
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        drawRect(Color.Black)
        if (frame == 0L || size.minDimension <= 0f) return@Canvas
        val count = (size.width * size.height / (density * density * 1350f)).toInt().coerceIn(100, sky.stars.size)
        val direction = Offset(sky.dx, sky.dy)
        for (i in 0 until count) {
            val star = sky.stars[i]
            val z = star.depth
            val scale = density * (0.25f + z)
            val point = Offset(
                (star.x * size.width + sky.x * scale).mod(size.width.toDouble()).toFloat(),
                (star.y * size.height + sky.y * scale).mod(size.height.toDouble()).toFloat()
            )
            val r = density * (0.42f + z * 0.74f)
            val light = Color(0xFFF2F6FF).copy(alpha = star.brightness)
            if (sky.speed > 0.02f) {
                val tail = direction * (density * (1f + 8f * z) * sky.speed)
                drawLine(light, point, point - tail, r * 1.15f, alpha = 0.5f * sky.speed)
            }
            if (z > 0.8f) drawCircle(light, r * 2.4f, point, alpha = 0.12f)
            drawCircle(light, r, point)
        }
    }
}
