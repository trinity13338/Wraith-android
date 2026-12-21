package app.wraith.client.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.random.Random

private const val GLYPHS = "ｱｲｳｴｵｶｷｸｹｺｻｼｽｾｿﾀﾁﾂﾃﾄﾅﾆﾇﾈﾉﾊﾋﾌﾍﾎﾏﾐﾑﾒﾓﾔﾕﾖﾗﾘﾙﾚﾛﾜﾝ0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"
private val GLYPH_CHARS = GLYPHS.toCharArray()

// One glyph of the falling stream. It only depends on the cell and on the tick, so a column
// keeps changing characters while its trail moves down without storing a grid.
internal fun matrixGlyph(column: Int, row: Int, tick: Int): Int {
    var hash = column * 0x1f123bb5 + row * 0x5f356495 + tick * 0x6c8e9cf5
    hash = hash xor (hash ushr 15)
    hash *= 0x2c1b3c6d
    hash = hash xor (hash ushr 12)
    hash *= 0x297a2d39
    hash = hash xor (hash ushr 15)
    return (hash and Int.MAX_VALUE) % GLYPHS.length
}

// Like StarField, the motion is integrated in screen units. A column restarts above the screen,
// falls through it and waits for the next cycle. Nothing is visible until a connection starts.
internal class MatrixField(private val random: Random = Random.Default) {
    class Column(val speed: Float, val trail: Int, val lead: Float, val brightness: Float)

    val columns = Array(256) { newColumn() }
    var elapsed = 0f
        private set
    var visibility = 0f
        private set
    private var wasConnected = false

    private fun newColumn() = Column(
        speed = 0.07f + random.nextFloat() * 0.18f,
        trail = 8 + random.nextInt(19),
        lead = 0.35f + random.nextFloat() * 0.6f,
        brightness = 0.55f + random.nextFloat() * 0.45f,
    )

    fun step(connected: Boolean, dt: Float) {
        if (connected && !wasConnected) {
            // A new connection starts from an empty screen: all heads are just above the top.
            elapsed = 0f
            visibility = 0f
            for (i in columns.indices) columns[i] = newColumn()
        }
        wasConnected = connected
        if (connected) {
            elapsed += dt
            visibility = (visibility + dt * 3f).coerceAtMost(1f)
        } else {
            visibility = (visibility - dt * 3.5f).coerceAtLeast(0f)
        }
    }

    // Head row in glyph cells. A cycle spans the screen plus the trail on both sides: the head
    // enters from above, then the whole trail leaves through the bottom before the column wraps.
    // The lead offset puts every head somewhere in the empty trail above the screen at elapsed 0.
    fun head(column: Column, rows: Int, time: Float = elapsed): Float {
        val span = rows + 2 * column.trail
        val phase = (time * column.speed + column.lead * column.trail / span) % 1f
        return -column.trail + phase * span
    }
}

@Composable
internal fun MatrixRain(accent: Color, connected: Boolean) {
    val field = remember { MatrixField() }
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
            // Nothing to draw while disconnected: do not schedule frames until a connection starts.
            if (!connected && field.visibility <= 0f) {
                kotlinx.coroutines.delay(50)
                continue
            }
            withFrameNanos { now ->
                // Step on every vsync: the background runs at the display's refresh rate.
                field.step(connected, ((now - last) * 1e-9f).coerceIn(0f, 0.1f))
                last = now
                frame = now
            }
        }
    }

    val paint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.MONOSPACE
            isSubpixelText = true
        }
    }
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        drawRect(Color.Black)
        if (frame == 0L || field.visibility <= 0f || size.minDimension <= 0f) return@Canvas
        val cellWidth = 14.dp.toPx()
        val cellHeight = 18.dp.toPx()
        val rows = (size.height / cellHeight).toInt().coerceAtLeast(1)
        val count = (size.width / cellWidth).toInt().coerceAtLeast(1).coerceAtMost(field.columns.size)
        val tick = (field.elapsed * 8f).toInt()
        val headColor = lerp(accent, Color.White, 0.7f).toArgb()
        val tailColor = lerp(accent, Color.White, 0.15f).toArgb()
        val baseline = cellHeight * 0.82f
        paint.textSize = cellHeight * 0.84f
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            for (columnIndex in 0 until count) {
                val column = field.columns[columnIndex]
                val headRow = floor(field.head(column, rows)).toInt()
                for (i in 0 until column.trail) {
                    val row = headRow - i
                    if (row < 0 || row >= rows) continue
                    val fade = 1f - i / column.trail.toFloat()
                    val alpha = field.visibility * column.brightness *
                        if (i == 0) 1f else (0.10f + 0.72f * fade * fade)
                    paint.color = if (i == 0) headColor else tailColor
                    paint.alpha = (alpha * 255f).roundToInt().coerceIn(0, 255)
                    native.drawText(
                        GLYPH_CHARS,
                        matrixGlyph(columnIndex, row, tick),
                        1,
                        columnIndex * cellWidth,
                        row * cellHeight + baseline,
                        paint,
                    )
                }
            }
        }
    }
}
