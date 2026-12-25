package app.wraith.client.ui

import android.animation.ValueAnimator
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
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
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wraith.client.Flags
import app.wraith.client.L
import app.wraith.client.Tunnel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** Floating control over the wallpaper. Cards of the content layer are [Card]s. */
@Composable
fun Glass(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(28.dp), press: GlassPress = GlassPress.None, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.clip(shape).liquidGlass(shape, press = press), content = content)
}

@Composable
fun Card(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(26.dp), content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.clip(shape).solidSurface(W.surface), content = content)
}

/** Status chip of the home screen: optional icon or live dot, then one line of text that never wraps. */
@Composable
fun Chip(text: String, icon: ImageVector? = null, dot: Color? = null, pulse: Boolean = false, tint: Color = W.text, modifier: Modifier = Modifier, compact: Boolean = false) {
    val shape = RoundedCornerShape(14.dp)
    Row(modifier.clip(shape).liquidGlass(shape, GlassStyle.Control)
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
    Text(text, modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp), color = W.muted, style = androidx.compose.material3.MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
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

/** A group of rows on one opaque card with hairline separators. */
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier.fillMaxWidth().padding(horizontal = 16.dp), content = content)
}

@Composable
fun Divider() { Box(Modifier.fillMaxWidth().padding(start = 68.dp).height(0.5.dp).background(W.stroke)) }

/** Round button: glass in a toolbar, [solid] inside the content or a dialog. [active] fills it with the accent. */
@Composable
fun IconBtn(icon: ImageVector, description: String, active: Boolean = false, solid: Boolean = false, size: Dp = 44.dp, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val press = rememberGlassPress(src)
    Box(Modifier.size(size).scale(1f + 0.045f * press.amount).clip(CircleShape)
        .then(if (solid) Modifier.solidSurface(if (active) W.accent else W.surfaceHigh, press)
            else Modifier.liquidGlass(CircleShape, GlassStyle.Control, if (active) W.accent else W.glassTint, if (active) 0.86f else GlassStyle.Control.tintAlpha, press))
        .clickable(src, null, onClickLabel = description, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, description, Modifier.size(size * 0.48f), tint = if (active) W.onAccent else W.text)
    }
}

/** Pill button of the content layer: filled with the accent, or a quiet raised fill. */
@Composable
fun Pill(text: String, icon: ImageVector? = null, filled: Boolean = false, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val press = rememberGlassPress(src)
    androidx.compose.foundation.layout.Row(
        modifier.scale(1f + 0.035f * press.amount).heightIn(min = 52.dp).clip(CircleShape)
            .solidSurface(if (filled) W.accent.copy(alpha = if (enabled) 1f else 0.4f).compositeOver(W.surface) else W.surfaceHigh, press)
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
    Box(Modifier.size(size).clip(shape).background(W.surfaceHigh), contentAlignment = Alignment.Center) {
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
    val fill by animateColorAsState(when { on -> W.accent; busy -> W.accent; else -> W.glassTint }, tween(450), label = "fill")
    val fillAlpha by animateFloatAsState(when { on -> 0.84f; busy -> 0.62f; else -> 0.40f }, tween(450), label = "fillAlpha")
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
            .liquidGlass(CircleShape, GlassStyle.Regular, fill, fillAlpha, press)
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
private val NavShadow = 10.dp
private const val NavRestAlpha = 0.13f

// Behaviour and timings mirror bilalgursen/liquid-glass GlassLens (MIT).
private const val NavTravelW = 0.12f
private const val NavTravelH = 0.35f
private const val NavHoldMs = 100L
private const val NavTravelThreshold = 0.06f

private class NavSpring(initial: Float) {
    var x by mutableFloatStateOf(initial)
    var velocity: Float = 0f
}

private data class NavSpringSpec(val omega: Float, val zeta: Float)

private val NavPressSpring = NavSpringSpec(omega = 16f, zeta = 0.6f)
private val NavSlideSpring = NavSpringSpec(omega = 14f, zeta = 0.75f)
private val NavDragSpring = NavSpringSpec(omega = 40f, zeta = 0.999f)
private val NavStretchSpring = NavSpringSpec(omega = 24f, zeta = 0.5f)

// The faster the lens moves, the longer and flatter it gets, up to these limits.
private const val NavStretchW = 0.45f
private const val NavStretchH = 0.26f
private val NavStretchSpeed = 700.dp
private val NavEdgeGive = 12.dp

/** Stretch of a lens moving at [velocity]: 0 at rest, about 3/4 at the speed [fast], never above 1. */
internal fun navStretch(velocity: Float, fast: Float): Float = tanh(abs(velocity) / fast)

/** Keeps [x] between [min] and [max], giving way by less than [give] when it is pulled past them. */
internal fun navRubber(x: Float, min: Float, max: Float, give: Float): Float = when {
    x < min -> min - give * tanh((min - x) / (give * 8f))
    x > max -> max + give * tanh((x - max) / (give * 8f))
    else -> x
}

/** Damped spring in the reference engine's omega/zeta form. Returns true while it is still moving. */
private fun stepNavSpring(spring: NavSpring, target: Float, spec: NavSpringSpec, dt: Float): Boolean {
    val d = spring.x - target
    if (spec.zeta > 0.9995f) {
        val b = spring.velocity + spec.omega * d
        val e = exp(-spec.omega * dt)
        spring.x = target + (d + b * dt) * e
        spring.velocity = (spring.velocity - spec.omega * b * dt) * e
    } else {
        val wd = spec.omega * sqrt(1f - spec.zeta * spec.zeta)
        val b = (spring.velocity + spec.zeta * spec.omega * d) / wd
        val e = exp(-spec.zeta * spec.omega * dt)
        val c = cos(wd * dt)
        val s = sin(wd * dt)
        val x = (d * c + b * s) * e
        spring.x = target + x
        spring.velocity = e * wd * (b * c - d * s) - spec.zeta * spec.omega * x
    }
    val scale = max(1f, abs(target))
    val settled = abs(spring.x - target) < 5e-4f * scale && abs(spring.velocity) < 0.005f * scale
    if (settled) {
        spring.x = target
        spring.velocity = 0f
    }
    return !settled
}

@Composable
fun FloatingNav(items: List<NavItem>, selected: Int, settingsSelected: Boolean, onSelect: (Int) -> Unit, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    val settingsSource = remember { MutableInteractionSource() }
    val settingsPress = rememberGlassPress(settingsSource)
    androidx.compose.foundation.layout.Row(modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        LiquidNavBar(items, selected, settingsSelected, onSelect, Modifier.weight(1f).height(NavBarHeight))
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(NavBarHeight).scale(1f + 0.04f * settingsPress.amount).shadow(NavShadow, CircleShape, clip = false).clip(CircleShape)
            .liquidGlass(CircleShape, press = settingsPress)
            .clickable(settingsSource, null, onClickLabel = L.t("Настройки", "Settings"), role = Role.Button, onClick = onSettings),
            contentAlignment = Alignment.Center) {
            val rest by animateFloatAsState(if (settingsSelected) 1f else 0f, tween(160), label = "settingsRest")
            Box(Modifier.size(NavBarHeight - NavBubbleGap * 2).clip(CircleShape).background(Color.White.copy(alpha = NavRestAlpha * rest)))
            Icon(Ic.Settings, L.t("Настройки", "Settings"), Modifier.size(24.dp), tint = if (settingsSelected) W.accent else W.text)
        }
    }
}

/**
 * The tab capsule. Every tab shows an icon and a label; the selected one rests on a flat
 * light pill. Selecting another tab, holding the selected one, or holding/dragging another tab all use
 * the same clear lens: it swells by GlassLens' +12% width / +35% height, follows the finger while
 * dragged, and settles back into the resting pill when it lands. The bar with its icons is recorded
 * as a picture, so the lens lies above it and bends the icons and labels as well as the page.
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
    val page = LocalLiquidGlassBackdrop.current
    val barPicture = rememberLiquidGlassBackdrop()
    val latestOnSelect by rememberUpdatedState(onSelect)
    var barSize by remember { mutableStateOf(IntSize.Zero) }
    var prepared by remember { mutableStateOf(false) }
    var lensHeld by remember { mutableStateOf(false) }
    var lensDragging by remember { mutableStateOf(false) }
    // Wakes the spring loop. Conflated, so a wake that arrives while the loop is just settling is
    // kept for the next round; a Boolean state would lose it and freeze the lens.
    val wake = remember { Channel<Unit>(Channel.CONFLATED) }
    val center = remember { NavSpring(0f) }
    val press = remember { NavSpring(0f) }
    val bud = remember { NavSpring(1f) }
    val stretch = remember { NavSpring(0f) }
    var centerGoal by remember { mutableFloatStateOf(0f) }
    var echoCenter by remember { mutableFloatStateOf(0f) }
    var echoToken by remember { mutableStateOf(0) }
    val echoAlpha = remember { Animatable(0f) }

    val tabCount = items.size.coerceAtLeast(1)
    val barWidth = barSize.width.toFloat()
    val barHeightPx = with(density) { NavBarHeight.toPx() }
    val gapPx = with(density) { NavBubbleGap.toPx() }
    val slotWidth = if (barWidth > 0f) barWidth / tabCount else 0f
    val pillWidth = (slotWidth - gapPx * 2f).coerceAtLeast(0f)
    val pillHeight = (barHeightPx - gapPx * 2f).coerceAtLeast(0f)
    val selectedIndex = selected.coerceIn(0, tabCount - 1)
    val selectedCenter = selectedIndex * slotWidth + slotWidth / 2f

    fun centerOf(index: Int): Float = index * slotWidth + slotWidth / 2f
    fun indexAt(x: Float): Int = if (slotWidth > 0f) {
        (x / slotWidth).toInt().coerceIn(0, tabCount - 1)
    } else {
        selectedIndex
    }

    // Glass appearing under a press on another tab leaves the old flat highlight behind,
    // fading out over 140 ms while the clear glass grows from the press.
    LaunchedEffect(echoToken) {
        if (echoToken != 0) {
            echoAlpha.snapTo(1f)
            echoAlpha.animateTo(0f, tween(140, easing = FastOutSlowInEasing))
        }
    }

    // A value change starts the clear lens at the old highlight and sends it to the new tab.
    LaunchedEffect(selectedIndex, barSize.width) {
        if (barSize.width <= 0) return@LaunchedEffect
        if (!prepared) {
            center.x = selectedCenter
            center.velocity = 0f
            centerGoal = selectedCenter
            press.x = 0f
            press.velocity = 0f
            bud.x = 1f
            bud.velocity = 0f
            prepared = true
        }
        // Respect the system "Remove animations / Reduce Motion" setting: the highlight jumps.
        if (!ValueAnimator.areAnimatorsEnabled()) {
            center.x = selectedCenter
            center.velocity = 0f
            centerGoal = selectedCenter
            press.x = 0f
            press.velocity = 0f
            bud.x = 1f
            bud.velocity = 0f
            return@LaunchedEffect
        }
        if (!lensHeld) {
            centerGoal = selectedCenter
            wake.trySend(Unit)
        }
    }

    // The reference engine's springs (press 16/0.6, slide 14/0.75, drag 40/0.999) and the stretch.
    // Frames run only while something moves; at rest the loop waits for the next wake.
    LaunchedEffect(barSize.width) {
        if (barSize.width <= 0) return@LaunchedEffect
        val fast = with(density) { NavStretchSpeed.toPx() }
        for (signal in wake) {
            var previous = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val dt = ((now - previous) / 1_000_000_000f).coerceIn(0f, 0.05f)
                previous = now
                if (!ValueAnimator.areAnimatorsEnabled()) {
                    center.x = centerGoal
                    press.x = 0f
                    bud.x = 1f
                    stretch.x = 0f
                    for (spring in listOf(center, press, bud, stretch)) spring.velocity = 0f
                    break
                }
                val centerMoving = stepNavSpring(center, centerGoal, if (lensDragging) NavDragSpring else NavSlideSpring, dt)
                val traveling = !lensDragging && abs(center.x - centerGoal) > slotWidth * NavTravelThreshold
                val pressMoving = stepNavSpring(press, if (lensHeld || traveling) 1f else 0f, NavPressSpring, dt)
                val budMoving = stepNavSpring(bud, 1f, NavPressSpring, dt)
                val stretchMoving = stepNavSpring(stretch, navStretch(center.velocity, fast), NavStretchSpring, dt)
                if (!centerMoving && !pressMoving && !budMoving && !stretchMoving) break
            }
        }
    }

    val pressClear = press.x.coerceIn(0f, 1f)
    val pressSwell = press.x.coerceIn(0f, 1.15f)
    val budScale = bud.x.coerceIn(0f, 1.15f)
    val pull = stretch.x.coerceIn(-0.3f, 1.1f) * pressClear
    val traveling = !lensDragging && slotWidth > 0f && abs(center.x - centerGoal) > slotWidth * NavTravelThreshold
    val lensIndex = indexAt(center.x)
    val lensShown = lensHeld || traveling || press.x > 0.5f
    val activeIndex = if (lensShown) lensIndex else if (settingsSelected) -1 else selectedIndex
    val restAlpha by animateFloatAsState(
        targetValue = if (settingsSelected && !lensHeld && press.x < 0.01f) 0f else 1f,
        animationSpec = tween(160),
        label = "navRestAlpha",
    )

    Box(
        modifier = Modifier
            .then(modifier)
            .onSizeChanged { barSize = it }
            .pointerInput(barSize, items.size, selectedIndex, settingsSelected) {
                if (barSize.width <= 0 || items.isEmpty()) return@pointerInput
                val bw = barSize.width.toFloat()
                val tabs = items.size
                val slot = bw / tabs
                val dragSlop = 4.dp.toPx()
                fun localCenter(index: Int) = index * slot + slot / 2f
                fun localIndex(x: Float) = (x / slot).toInt().coerceIn(0, tabs - 1)
                val give = NavEdgeGive.toPx()
                fun localClamp(x: Float) = navRubber(x, localCenter(0), localCenter(tabs - 1), give)

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!ValueAnimator.areAnimatorsEnabled()) return@awaitEachGesture
                    val pointerId = down.id
                    val downX = down.position.x
                    val downIndex = localIndex(downX)
                    val openedOnSelected = downIndex == selectedIndex
                    var moved = false
                    var opened = openedOnSelected
                    var lastX = downX
                    var lastHover = downIndex
                    var holdDeadline = if (openedOnSelected) null else SystemClock.uptimeMillis() + NavHoldMs
                    var completed = false

                    try {
                        if (openedOnSelected) {
                            lensHeld = true
                            lensDragging = false
                            centerGoal = localCenter(downIndex)
                            wake.trySend(Unit)
                        }

                        while (true) {
                            val deadline = holdDeadline
                            val event = if (deadline == null) {
                                awaitPointerEvent()
                            } else {
                                val remaining = deadline - SystemClock.uptimeMillis()
                                if (remaining <= 0L) null else withTimeoutOrNull(remaining) { awaitPointerEvent() }
                            }
                            if (event == null) {
                                // HOLD elapsed on another option: glass grows out of the press.
                                val ax = localClamp(lastX)
                                center.x = ax
                                center.velocity = 0f
                                centerGoal = ax
                                press.x = 1f
                                press.velocity = 0f
                                bud.x = 0f
                                bud.velocity = 0f
                                lensHeld = true
                                lensDragging = false
                                wake.trySend(Unit)
                                opened = true
                                lastHover = localIndex(ax)
                                if (!settingsSelected) {
                                    echoCenter = centerOf(selectedIndex)
                                    echoToken++
                                }
                                holdDeadline = null
                                continue
                            }
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            val x = change.position.x
                            if (!change.pressed) {
                                lastX = x
                                // Clean taps and holds are left to the tab's clickable; only a drag
                                // selects from here, so keep its closing click out of the way.
                                if (opened && moved) change.consume()
                                break
                            }
                            if (!moved && abs(x - downX) > dragSlop) {
                                moved = true
                                if (!opened) {
                                    val ax = localClamp(x)
                                    center.x = ax
                                    center.velocity = 0f
                                    centerGoal = ax
                                    press.x = 1f
                                    press.velocity = 0f
                                    bud.x = 0f
                                    bud.velocity = 0f
                                    lensHeld = true
                                    opened = true
                                    wake.trySend(Unit)
                                    lastHover = localIndex(ax)
                                    if (!settingsSelected) {
                                        echoCenter = centerOf(selectedIndex)
                                        echoToken++
                                    }
                                }
                                lensDragging = true
                                holdDeadline = null
                            }
                            if (opened) {
                                if (moved) {
                                    centerGoal = localClamp(x)
                                    wake.trySend(Unit)
                                    val hover = localIndex(x)
                                    if (hover != lastHover) {
                                        lastHover = hover
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    }
                                    change.consume()
                                }
                            }
                            lastX = x
                        }
                        completed = true
                    } finally {
                        if (opened) {
                            val hover = localIndex(lastX)
                            lensHeld = false
                            lensDragging = false
                            centerGoal = if (completed) localCenter(hover) else localCenter(selectedIndex)
                            wake.trySend(Unit)
                            if (completed && (hover != selectedIndex || settingsSelected)) latestOnSelect(hover)
                        }
                    }
                }
            },
    ) {
        Box(Modifier.matchParentSize().liquidGlassSource(barPicture)) {
            Box(Modifier.matchParentSize().shadow(NavShadow, CircleShape, clip = false).clip(CircleShape).liquidGlass(CircleShape))
            if (pillWidth > 0f && pillHeight > 0f && prepared) {
                val pill = with(density) { DpSize(pillWidth.toDp(), pillHeight.toDp()) }
                if (echoAlpha.value > 0.001f) Box(
                    Modifier.offset { IntOffset((echoCenter - pillWidth / 2f).roundToInt(), gapPx.roundToInt()) }
                        .size(pill).clip(CircleShape).background(Color.White.copy(alpha = NavRestAlpha * echoAlpha.value)))
                Box(
                    Modifier.offset { IntOffset((center.x - pillWidth / 2f).roundToInt(), gapPx.roundToInt()) }
                        .size(pill).clip(CircleShape).background(Color.White.copy(alpha = NavRestAlpha * restAlpha * (1f - pressClear))))
            }
            Row(Modifier.matchParentSize()) {
                items.forEachIndexed { i, item ->
                    val active = i == activeIndex
                    val iconTint by animateColorAsState(if (active) W.accent else W.text, tween(150), label = "navIcon")
                    val labelColor by animateColorAsState(if (active) W.accent else W.text, tween(150), label = "navLabel")
                    val source = remember { MutableInteractionSource() }
                    Column(
                        Modifier.weight(1f).fillMaxHeight()
                            .semantics { this.selected = i == selectedIndex && !settingsSelected }
                            .clickable(
                                interactionSource = source,
                                indication = null,
                                enabled = !lensDragging,
                                onClickLabel = item.label,
                                role = Role.Tab,
                            ) { latestOnSelect(i) },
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
        if (pillWidth > 0f && pillHeight > 0f && prepared && pressClear > 0.01f) {
            // Laid out at its real size: a scaled layer would magnify the rim together with the picture.
            val lensWidth = pillWidth * (1f + NavTravelW * pressSwell + NavStretchW * pull) * budScale
            val lensHeight = pillHeight * (1f + NavTravelH * pressSwell - NavStretchH * pull) * budScale
            Box(
                // The lens is larger than the bar, so it is placed by hand instead of being fitted into it.
                Modifier.layout { measurable, _ ->
                    val lens = measurable.measure(Constraints.fixed(lensWidth.roundToInt().coerceAtLeast(1), lensHeight.roundToInt().coerceAtLeast(1)))
                    layout(0, 0) { lens.place((center.x - lens.width / 2f).roundToInt(), ((barHeightPx - lens.height) / 2f).roundToInt()) }
                }
                    .graphicsLayer { alpha = (pressClear * 3f).coerceAtMost(1f) }
                    .clip(CircleShape)
                    // Without glass the lens is a plain light veil: an opaque one would hide the labels.
                    .then(if (page != null) Modifier.liquidGlass(CircleShape, GlassStyle.Clear, sources = listOf(page, barPicture))
                        else Modifier.background(Color.White.copy(alpha = NavRestAlpha)).border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)),
            )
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
