package app.wraith.client.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wraith.client.Flags
import app.wraith.client.L
import app.wraith.client.Tunnel
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Translucent dark surface with a hairline edge: readable over any photo. */
@Composable
fun Glass(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(28.dp), color: Color = W.glass, press: GlassPress = GlassPress.None, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.clip(shape).liquidGlass(shape, color, press = press.clear, pressTouch = press.touch), content = content)
}

@Composable
fun GlassColumn(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(28.dp), padding: Dp = 0.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.clip(shape).liquidGlass(shape, W.glass).padding(padding), content = content)
}

/** Status chip of the home screen: optional icon or live dot, then one line of text that never wraps. */
@Composable
fun Chip(text: String, icon: ImageVector? = null, dot: Color? = null, pulse: Boolean = false, tint: Color = W.text, modifier: Modifier = Modifier, compact: Boolean = false) {
    val shape = RoundedCornerShape(14.dp)
    Row(modifier.clip(shape).liquidGlass(shape, W.glass, blurRadius = 3.dp, bevelWidth = 9.dp, glassThickness = 5.dp, tintAlpha = 0.5f)
        .padding(horizontal = if (compact) 6.dp else 12.dp, vertical = if (compact) 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (dot != null) {
            val t = rememberInfiniteTransition(label = "dot")
            val a by t.animateFloat(1f, if (pulse) 0.25f else 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "a")
            Box(Modifier.size(9.dp).clip(CircleShape).background(dot.copy(alpha = a)))
            Spacer(Modifier.width(8.dp))
        }
        if (icon != null) { Icon(icon, null, Modifier.size(16.dp), tint = W.muted); Spacer(Modifier.width(if (compact) 4.dp else 7.dp)) }
        val style = androidx.compose.material3.MaterialTheme.typography.labelLarge
        Text(text, color = tint, style = style.copy(fontFeatureSettings = "tnum", fontSize = if (compact) 13.sp else style.fontSize, lineHeight = if (compact) 18.sp else style.lineHeight), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp), color = W.accent, style = androidx.compose.material3.MaterialTheme.typography.labelMedium)
}

/** One line of a settings group. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingRow(title: String, subtitle: String? = null, icon: ImageVector? = null, danger: Boolean = false, trailing: (@Composable () -> Unit)? = null, onLongClick: (() -> Unit)? = null, onClick: (() -> Unit)? = null) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp)
            .then(if (onClick != null || onLongClick != null) Modifier.combinedClickable(onClick = { onClick?.invoke() }, onLongClick = onLongClick) else Modifier)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(if (danger) W.bad.copy(alpha = 0.14f) else W.accentSoft), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(20.dp), tint = if (danger) W.bad else W.accent)
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = if (danger) W.bad else W.text, style = androidx.compose.material3.MaterialTheme.typography.bodyLarge)
            if (!subtitle.isNullOrEmpty()) Text(subtitle, color = W.muted, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) { Spacer(Modifier.width(12.dp)); trailing() }
        else if (onClick != null && icon != null) Icon(Ic.Chevron, null, Modifier.size(18.dp), tint = W.faint)
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String? = null, icon: ImageVector? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    SettingRow(title, subtitle, icon, trailing = {
        Switch(checked, null, colors = SwitchDefaults.colors(checkedThumbColor = W.onAccent, checkedTrackColor = W.accent, uncheckedTrackColor = Color(0xFF2A2633), uncheckedBorderColor = Color(0xFF4A4655)))
    }) { onChange(!checked) }
}

/** A group of rows on one glass card with hairline separators. */
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    GlassColumn(modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(26.dp), content = content)
}

@Composable
fun Divider() { Box(Modifier.fillMaxWidth().padding(start = 68.dp).height(1.dp).background(W.stroke)) }

@Composable
fun IconBtn(icon: ImageVector, description: String, tint: Color = W.text, background: Color = W.glass, size: Dp = 44.dp, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val press = rememberGlassPress(src)
    Box(Modifier.size(size).scale(1f + 0.045f * press.amount).clip(CircleShape)
        .liquidGlass(CircleShape, background, blurRadius = 3.dp, bevelWidth = 10.dp, glassThickness = 5.dp, tintAlpha = 0.5f,
            press = press.clear, pressTouch = press.touch)
        .clickable(src, null, onClickLabel = description, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, description, Modifier.size(size * 0.48f), tint = tint)
    }
}

/** Pill button: filled with the accent, or glass. */
@Composable
fun Pill(text: String, icon: ImageVector? = null, filled: Boolean = false, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val press = rememberGlassPress(src)
    androidx.compose.foundation.layout.Row(
        modifier.scale(1f + 0.035f * press.amount).heightIn(min = 52.dp).clip(CircleShape)
            .liquidGlass(CircleShape, if (filled) W.accent else W.glass, blurRadius = 4.dp, bevelWidth = 12.dp, glassThickness = 6.dp, tintAlpha = if (filled) 0.8f else 0.55f,
                press = press.clear, pressTouch = press.touch)
            .clickable(src, null, enabled = enabled, onClick = onClick).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        val c = if (filled) W.onAccent else W.text
        if (icon != null) { Icon(icon, null, Modifier.size(19.dp), tint = c); Spacer(Modifier.width(9.dp)) }
        Text(text, color = c.copy(alpha = if (enabled) 1f else 0.5f), style = androidx.compose.material3.MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/** Round country flag, or the first emoji / letter of the name on an accent tile. */
@Composable
fun FlagBadge(code: String, fallback: String, size: Dp = 44.dp, selected: Boolean = false) {
    val ctx = LocalContext.current
    val bitmap: ImageBitmap? = remember(code) { Flags.bitmap(ctx, code)?.asImageBitmap() }
    val ring = if (selected) W.accent else W.stroke
    val shape = RoundedCornerShape(size * 0.32f)
    Box(Modifier.size(size).clip(shape).background(W.glassHigh), contentAlignment = Alignment.Center) {
        // флаг — на весь квадрат; рамка рисуется поверх, чтобы её не перекрыть
        if (bitmap != null) Image(bitmap, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop,
            filterQuality = androidx.compose.ui.graphics.FilterQuality.High)
        else Text(fallback, color = W.accent, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Medium)
        Box(Modifier.matchParentSize().border(if (selected) 2.dp else 1.dp, ring, shape))
    }
}

@Composable
fun latencyColor(ms: Int): Color = when { ms < 0 -> W.bad; ms < 150 -> W.good; ms < 400 -> W.warn; else -> W.bad }

@Composable
internal fun PhotoBackdrop(photo: ImageBitmap, blur: Float, dim: Float) {
    val c = W
    Box(Modifier.fillMaxSize().background(c.bg)) {
        Image(photo, null, Modifier.fillMaxSize().then(if (blur > 0.01f && Build.VERSION.SDK_INT >= 31) Modifier.blur((blur * 28).dp) else Modifier), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.15f + dim * 0.35f), 0.42f to Color.Black.copy(alpha = 0.1f + dim * 0.45f), 1f to c.bg.copy(alpha = 0.82f + dim * 0.16f))))
    }
}

/** Full-screen backdrop: the user's photo (blurred and dimmed) or a slow animated aurora. */
@Composable
fun Backdrop(photo: ImageBitmap?, blur: Float, dim: Float, state: Int) {
    val c = W
    Box(Modifier.fillMaxSize().background(c.bg)) {
        if (photo != null) {
            PhotoBackdrop(photo, blur, dim)
        } else {
            // The aurora drifts over 26 s and follows the display's frame clock. It sits on its own
            // graphics layer, so only the backdrop is redrawn with each frame.
            var phase by remember { mutableFloatStateOf(0f) }
            LaunchedEffect(Unit) {
                var last = withFrameNanos { it }
                while (true) {
                    withFrameNanos { now ->
                        val dt = ((now - last) * 1e-9f).coerceIn(0f, 0.1f)
                        last = now
                        phase = (phase + dt * (2f * PI.toFloat()) / 26f) % (2f * PI.toFloat())
                    }
                }
            }
            val energy by animateFloatAsState(when (state) { Tunnel.CONNECTED -> 1.25f; Tunnel.CONNECTING -> 1f; else -> 0.8f }, tween(1200), label = "e")
            val second = androidx.compose.ui.graphics.lerp(c.accent, Color(0xFF6C7BFF), 0.55f)
            val third = androidx.compose.ui.graphics.lerp(c.accent, Color(0xFF3FE0C5), 0.5f)
            Canvas(Modifier.fillMaxSize().graphicsLayer()) {
                val w = size.width; val h = size.height
                fun blob(color: Color, cx: Float, cy: Float, r: Float, a: Float) =
                    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = a), Color.Transparent), Offset(cx, cy), r), r, Offset(cx, cy))
                blob(c.accent, w * (0.25f + 0.18f * cos(phase)), h * (0.18f + 0.08f * sin(phase * 2)), w * 0.95f, 0.30f * energy)
                blob(second, w * (0.85f + 0.12f * sin(phase)), h * (0.42f + 0.1f * cos(phase)), w * 0.9f, 0.22f * energy)
                blob(third, w * (0.35f + 0.2f * sin(phase + 1.3f)), h * (0.78f + 0.06f * cos(phase * 2)), w * 0.8f, 0.14f * energy)
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.55f to c.bg.copy(alpha = 0.35f), 1f to c.bg.copy(alpha = 0.92f))))
        }
    }
}

/**
 * The connect control: a wide pill with one line across it. Off, it is a straight, still line. Tapped,
 * it rises into a soft wave that runs, fast while connecting (like a Material 3 wavy progress
 * indicator), then as fast and as high as the traffic.
 */
@Composable
fun ConnectButton(state: Int, enabled: Boolean, rxRate: Long, txRate: Long, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val view = LocalView.current
    val src = remember { MutableInteractionSource() }
    val press = rememberGlassPress(src)
    val on = state == Tunnel.CONNECTED; val busy = state == Tunnel.CONNECTING || state == Tunnel.STOPPING
    val fill by animateColorAsState(when { on -> W.accent; busy -> W.accent.copy(alpha = 0.55f); else -> W.glassHigh }, tween(450), label = "fill")
    val ink by animateColorAsState(if (on || busy) W.onAccent else W.accent, tween(450), label = "ink")
    fun level(rate: Long) = (kotlin.math.log10(1f + rate / 1024f) / 4f).coerceIn(0f, 1f) // 0 quiet … 1 at ~10 MB/s
    // Phase speeds in radians per second and heights in dp: resting, running while connecting, by traffic when on.
    val traffic = level(rxRate + txRate)
    val speed by animateFloatAsState(when { busy -> 11f; on -> 2.2f + 9f * traffic; else -> 0f }, tween(700), label = "speed")
    val amp by animateFloatAsState(when { busy -> 4.5f; on -> 3.5f + 3.5f * traffic; else -> 3f }, tween(600), label = "amp")
    val smooth by animateFloatAsState(if (on || busy) 1f else 0f, tween(650, easing = FastOutSlowInEasing), label = "smooth")
    var phase by remember { mutableFloatStateOf(0f) }
    if (on || busy || speed > 0.01f) LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameNanos { now ->
            if (last != 0L) phase += speed * (now - last) / 1e9f
            last = now
        }
    }
    val label = when { on -> L.t("Отключиться", "Disconnect"); busy -> L.t("Подключение…", "Connecting…"); else -> L.t("Подключиться", "Connect") }
    Box(
        modifier.fillMaxWidth().height(80.dp).scale(1f + 0.025f * press.amount).clip(CircleShape)
            .liquidGlass(CircleShape, fill, blurRadius = 7.dp, bevelWidth = 18.dp, glassThickness = 10.dp, tintAlpha = if (on) 0.78f else 0.55f,
                press = press.clear, pressTouch = press.touch)
            .semantics { contentDescription = label; role = Role.Button }
            .clickable(src, null, enabled = enabled) {
                if (Build.VERSION.SDK_INT >= 30) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM) else view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 26.dp).graphicsLayer()) {
            val w = size.width; val fade = 30.dp.toPx()
            fun wave(cy: Float, amp: Float, length: Float, phase: Float, stroke: Float) {
                val path = androidx.compose.ui.graphics.Path()
                val k = 2f * Math.PI.toFloat() / length
                var x = 0f
                while (true) {
                    // Off: flat. On: a sine whose crests travel to the right; smooth raises it.
                    val y = cy + amp * smooth * kotlin.math.sin(x * k - phase)
                    if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                    if (x >= w) break
                    x = minOf(w, x + 1.5f)
                }
                val c = ink; val clear = ink.copy(alpha = 0f)
                val brush = Brush.horizontalGradient(0f to clear, fade / w to c, 1f - fade / w to c, 1f to clear, startX = 0f, endX = w)
                drawPath(path, brush, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
            wave(size.height / 2, amp.dp.toPx(), 28.dp.toPx(), phase, 5.dp.toPx())
        }
    }
}

data class NavItem(val icon: ImageVector, val label: String)

/** Floating navigation: a glass capsule for the main sections and a separate round settings button. */
private val NavBarHeight = 72.dp
private val NavBubbleGap = 6.dp
private val NavLensGrow = 8.dp
private val NavLensHeightExtra = 2.dp

@Composable
fun FloatingNav(items: List<NavItem>, selected: Int, settingsSelected: Boolean, onSelect: (Int) -> Unit, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    val settingsSource = remember { MutableInteractionSource() }
    val settingsPress = rememberGlassPress(settingsSource)
    androidx.compose.foundation.layout.Row(modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        LiquidNavBar(items, selected, settingsSelected, onSelect, Modifier.weight(1f).height(NavBarHeight))
        Spacer(Modifier.width(12.dp))
        val settingsColor = if (settingsSelected) W.accent else W.glassHigh
        Box(Modifier.size(NavBarHeight).scale(1f + 0.04f * settingsPress.amount).clip(CircleShape)
            .liquidGlass(CircleShape, settingsColor, blurRadius = 6.dp, bevelWidth = 16.dp, glassThickness = 8.dp, tintAlpha = if (settingsSelected) 0.8f else 0.5f,
                press = settingsPress.clear, pressTouch = settingsPress.touch)
            .clickable(settingsSource, null, onClickLabel = L.t("Настройки", "Settings"), role = Role.Button, onClick = onSettings),
            contentAlignment = Alignment.Center) {
            Icon(Ic.Settings, L.t("Настройки", "Settings"), Modifier.size(24.dp), tint = if (settingsSelected) W.onAccent else W.muted)
        }
    }
}

/**
 * The tab capsule. Every tab shows an icon and a label; the selected one rests in a dark pill.
 * Holding a tab lifts that pill into a clear glass lens that can be dragged across the bar.
 * Icons and labels stay above the lens, and release selects the tab under the lens.
 */
@Composable
private fun LiquidNavBar(
    items: List<NavItem>,
    selected: Int,
    settingsSelected: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val latestOnSelect by rememberUpdatedState(onSelect)
    var barSize by remember { mutableStateOf(IntSize.Zero) }
    var lifted by remember { mutableStateOf(false) }
    var settling by remember { mutableStateOf(false) }
    var hoverIndex by remember { mutableIntStateOf(selected.coerceIn(0, maxOf(items.lastIndex, 0))) }
    var bubbleTargetX by remember { mutableFloatStateOf(0f) }
    var stretchTarget by remember { mutableFloatStateOf(0f) }
    var dragTick by remember { mutableIntStateOf(0) }

    val tabCount = items.size.coerceAtLeast(1)
    val barWidth = barSize.width.toFloat()
    val barHeightPx = with(density) { NavBarHeight.toPx() }
    val gapPx = with(density) { NavBubbleGap.toPx() }
    val slotWidth = if (barWidth > 0f) barWidth / tabCount else 0f
    val pillWidth = (slotWidth - gapPx * 2f).coerceAtLeast(0f)
    val pillHeight = (barHeightPx - gapPx * 2f).coerceAtLeast(0f)
    val growPx = with(density) { NavLensGrow.toPx() }
    val lensWidth = (pillWidth + growPx)
        .coerceAtMost((slotWidth * 1.08f).coerceAtLeast(0f))
        .coerceAtLeast(0f)
    val lensHeight = barHeightPx + with(density) { NavLensHeightExtra.toPx() }
    val selectedIndex = selected.coerceIn(0, tabCount - 1)
    val selectedCenter = selectedIndex * slotWidth + slotWidth / 2f
    val restScaleX = if (lensWidth > 0f) pillWidth / lensWidth else 1f
    val restScaleY = if (lensHeight > 0f) pillHeight / lensHeight else 1f

    val lift by animateFloatAsState(
        targetValue = if (lifted) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 750f),
        label = "navLift",
    )
    val liftClear = lift.coerceIn(0f, 1f)
    val liftShape = lift.coerceIn(0f, 1.04f)
    val bubbleCenterX by animateFloatAsState(
        targetValue = bubbleTargetX,
        animationSpec = if (lifted) {
            spring(dampingRatio = 0.80f, stiffness = 1400f)
        } else {
            spring(dampingRatio = 0.78f, stiffness = 600f)
        },
        label = "navBubbleX",
    )
    val velocityStretch by animateFloatAsState(
        targetValue = stretchTarget,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "navVelocityStretch",
    )
    val bubbleAlpha by animateFloatAsState(
        targetValue = if (settingsSelected && !lifted && !settling) 0f else 1f,
        animationSpec = tween(160),
        label = "navBubbleAlpha",
    )
    LaunchedEffect(selectedCenter, lifted, settling) {
        if (!lifted && !settling) bubbleTargetX = selectedCenter
    }
    LaunchedEffect(settling) {
        if (settling) {
            delay(500)
            settling = false
        }
    }
    LaunchedEffect(lifted, dragTick) {
        if (lifted) {
            delay(160)
            stretchTarget = 0f
        } else {
            stretchTarget = 0f
        }
    }
    val travel = if (slotWidth > 0f) {
        (abs(bubbleTargetX - bubbleCenterX) / slotWidth).coerceIn(0f, 1f)
    } else {
        0f
    }
    val elongation = (0.05f * travel + 0.025f * velocityStretch).coerceIn(0f, 0.08f)

    Box(
        modifier = Modifier
            .then(modifier)
            .onSizeChanged { barSize = it }
            .pointerInput(barSize, items.size, lensWidth) {
                if (barSize.width <= 0 || items.isEmpty()) return@pointerInput
                val bw = barSize.width.toFloat()
                val tabs = items.size
                val slot = bw / tabs
                val lensHalf = lensWidth / 2f
                val maxLensCenter = (bw - lensHalf).coerceAtLeast(lensHalf)
                var lastX = 0f
                var lastTime = 0L
                fun centerOf(index: Int) = index.toFloat() * slot + slot / 2f
                fun indexAt(x: Float) = (x / slot).toInt().coerceIn(0, tabs - 1)
                fun clampLensCenter(x: Float) = x.coerceIn(lensHalf, maxLensCenter)
                detectDragGesturesAfterLongPress(
                    onDragStart = { start ->
                        val index = indexAt(start.x)
                        settling = false
                        lifted = true
                        hoverIndex = index
                        bubbleTargetX = clampLensCenter(centerOf(index))
                        stretchTarget = 0f
                        lastX = start.x
                        lastTime = 0L
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val x = change.position.x.coerceIn(0f, bw)
                        bubbleTargetX = clampLensCenter(x)
                        val index = indexAt(x)
                        if (index != hoverIndex) {
                            hoverIndex = index
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                        val time = change.uptimeMillis
                        if (lastTime != 0L && time > lastTime) {
                            val velocity = abs(x - lastX) / ((time - lastTime) / 1000f)
                            stretchTarget = (velocity / 2600f).coerceIn(0f, 1f)
                        }
                        lastX = x
                        lastTime = time
                        dragTick++
                    },
                    onDragEnd = {
                        val index = hoverIndex
                        bubbleTargetX = clampLensCenter(centerOf(index))
                        stretchTarget = 0f
                        lifted = false
                        settling = true
                        latestOnSelect(index)
                    },
                    onDragCancel = {
                        val index = hoverIndex
                        bubbleTargetX = clampLensCenter(centerOf(index))
                        stretchTarget = 0f
                        lifted = false
                        settling = true
                        latestOnSelect(index)
                    },
                )
            },
    ) {
        Box(
            Modifier.matchParentSize().clip(CircleShape)
                .liquidGlass(CircleShape, W.glassHigh, blurRadius = 6.dp, bevelWidth = 16.dp, glassThickness = 8.dp, tintAlpha = 0.5f),
        )
        if (barWidth > 0f && lensWidth > 0f && lensHeight > 0f) {
            // One bubble for both the resting pill and the lifted lens. It grows out of the pill
            // instead of cross-fading, and the glass itself stays the same surface throughout.
            Box(
                Modifier.offset { IntOffset((bubbleCenterX - lensWidth / 2f).roundToInt(), ((barHeightPx - lensHeight) / 2f).roundToInt()) }
                    .size(with(density) { lensWidth.toDp() }, with(density) { lensHeight.toDp() })
                    .graphicsLayer {
                        val widthScale = restScaleX + (1f - restScaleX) * liftShape
                        val heightScale = restScaleY + (1f - restScaleY) * liftShape
                        scaleX = widthScale * (1f + elongation)
                        scaleY = heightScale * (1f - 0.25f * elongation)
                        alpha = bubbleAlpha
                    }
                    .clip(CircleShape)
                    .liquidGlass(
                        CircleShape, lerp(W.bg, W.glassHigh, liftClear), blurRadius = 5.dp, bevelWidth = 16.dp, glassThickness = 8.dp,
                        dispersion = 0.9f,
                        tintAlpha = 0.90f - 0.72f * liftClear,
                        highlight = 0.35f + 0.80f * liftClear,
                        press = liftClear,
                        pressGlow = 0.35f,
                        chromaticRim = liftClear,
                    ),
            )
        }
        Row(Modifier.matchParentSize()) {
            items.forEachIndexed { i, item ->
                val active = i == (if (lifted || settling) hoverIndex else if (settingsSelected) -1 else selectedIndex)
                val iconTint by animateColorAsState(if (active) W.accent else W.muted, tween(150), label = "navIcon")
                val labelColor by animateColorAsState(if (active) W.text else W.muted, tween(150), label = "navLabel")
                val source = remember { MutableInteractionSource() }
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .semantics { this.selected = i == selectedIndex && !settingsSelected }
                        .clickable(
                            interactionSource = source,
                            indication = null,
                            enabled = !lifted,
                            onClickLabel = item.label,
                            role = Role.Tab,
                        ) {
                            settling = false
                            latestOnSelect(i)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(item.icon, null, Modifier.size(21.dp), tint = iconTint)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        item.label,
                        color = labelColor,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, lineHeight = 13.sp, letterSpacing = 0.sp),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Live speed: download as a filled area, upload as a line. */
@Composable
fun SpeedChart(samples: List<Pair<Long, Long>>, modifier: Modifier = Modifier) {
    val accent = W.accent; val up = W.text.copy(alpha = 0.7f); val grid = W.stroke
    Canvas(modifier.drawBehind { }) {
        val n = 60
        val max = (samples.maxOfOrNull { maxOf(it.first, it.second) } ?: 0L).coerceAtLeast(16 * 1024L).toFloat() * 1.15f
        for (i in 1..3) drawLine(grid, Offset(0f, size.height * i / 4), Offset(size.width, size.height * i / 4), 1f)
        if (samples.size < 2) return@Canvas
        val step = size.width / (n - 1)
        val offset = (n - samples.size) * step
        fun y(v: Long) = size.height - (v / max) * size.height
        val down = Path(); val area = Path(); val upPath = Path()
        samples.forEachIndexed { i, (d, u) ->
            val x = offset + i * step
            if (i == 0) { down.moveTo(x, y(d)); area.moveTo(x, size.height); area.lineTo(x, y(d)); upPath.moveTo(x, y(u)) }
            else { down.lineTo(x, y(d)); area.lineTo(x, y(d)); upPath.lineTo(x, y(u)) }
        }
        area.lineTo(offset + (samples.size - 1) * step, size.height); area.close()
        drawPath(area, Brush.verticalGradient(listOf(accent.copy(alpha = 0.35f), accent.copy(alpha = 0f))))
        drawPath(down, accent, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        drawPath(upPath, up, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
    }
}
