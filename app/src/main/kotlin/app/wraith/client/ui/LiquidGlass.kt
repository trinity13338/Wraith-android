package app.wraith.client.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.ceil
import kotlin.math.roundToInt

/*
 * Every surface of Wraith is Liquid Glass. Surfaces inside a screen sample the wallpaper, the
 * navigation and messages sample the whole page, and dialogs sample a still picture of it.
 */

/** A recorded picture that glass can sample. Fill it with [liquidGlassSource]. */
@Stable
class LiquidGlassBackdrop internal constructor(internal val layer: GraphicsLayer?, internal val image: ImageBitmap? = null) {
    internal var position by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberLiquidGlassBackdrop(): LiquidGlassBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LiquidGlassBackdrop(layer) }
}

/** What glass at this point of the tree floats above; null where nothing can be sampled. */
val LocalLiquidGlassBackdrop = staticCompositionLocalOf<LiquidGlassBackdrop?> { null }

/**
 * A still picture of the current backdrop for a dialog or sheet: those are separate windows and
 * cannot sample the live page. Null until the picture is ready, or where there is no glass.
 */
@Composable
fun rememberFrozenBackdrop(): LiquidGlassBackdrop? {
    val source = LocalLiquidGlassBackdrop.current ?: return null
    var frozen by remember(source) { mutableStateOf<LiquidGlassBackdrop?>(null) }
    LaunchedEffect(source) {
        val picture = runCatching { source.layer?.toImageBitmap() }.getOrNull() ?: return@LaunchedEffect
        frozen = LiquidGlassBackdrop(null, picture).also { it.position = source.position }
    }
    return frozen
}

/** Use inside a dialog/sheet window that draws no glass. */
@Composable
fun WithoutLiquidGlassBackdrop(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLiquidGlassBackdrop provides null, content = content)
}

/** Records this content into [backdrop] and draws it. Glass that samples it must be outside. */
fun Modifier.liquidGlassSource(backdrop: LiquidGlassBackdrop): Modifier = this
    .onGloballyPositioned { if (it.isAttached) backdrop.position = it.positionOnScreen() }
    .drawWithContent {
        val layer = backdrop.layer
        if (layer == null || size.minDimension < 1f) {
            drawContent()
            return@drawWithContent
        }
        val content = this
        layer.record(size = size.toIntSize()) { content.drawContent() }
        drawLayer(layer)
    }

/**
 * False when the user asked for less: battery saver, or high-contrast text. Glass then becomes a
 * nearly opaque surface with the same shape and rim.
 */
@Composable
fun rememberGlassAllowed(): Boolean {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(glassAllowed(context)) }
    LifecycleResumeEffect(Unit) {
        allowed = glassAllowed(context)
        onPauseOrDispose { }
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) { allowed = glassAllowed(context) }
        }
        // A protected system broadcast, so the receiver needs no export flag.
        context.registerReceiver(receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        onDispose { context.unregisterReceiver(receiver) }
    }
    return allowed
}

private fun glassAllowed(context: Context): Boolean {
    if (context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true) return false
    // Not a public constant; a device that refuses the read simply keeps the glass.
    val highContrast = runCatching { Settings.Secure.getInt(context.contentResolver, "high_text_contrast_enabled", 0) == 1 }
    return highContrast.getOrDefault(false) != true
}

/**
 * The press of a glass or solid control. [amount] follows a spring and may overshoot for the
 * swell; [clear] is the same clamped to 0..1.
 */
@Immutable
data class GlassPress(val amount: Float = 0f, val touch: Offset? = null) {
    val clear: Float get() = amount.coerceIn(0f, 1f)

    companion object { val None = GlassPress() }
}

@Composable
fun rememberGlassPress(source: InteractionSource): GlassPress {
    var pressed by remember { mutableStateOf(false) }
    var touch by remember { mutableStateOf<Offset?>(null) }
    LaunchedEffect(source) {
        source.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> { pressed = true; touch = interaction.pressPosition }
                is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
            }
        }
    }
    val amount by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "glassPress",
    )
    return GlassPress(amount, touch)
}

/**
 * Optics of one kind of glass. Apple publishes no numbers; these are tuned by eye.
 *
 * @param bezel width of the curved rim band. Only this band bends the picture.
 * @param shift how far inward the picture is taken from at the very edge. Above half of the bezel the
 * picture would fold back on itself and show mirrored pieces, so it is capped there. Sharp glass
 * needs less, or letters at the rim smear.
 * @param maxLuma how bright a white backdrop may stay, so that light labels keep their contrast.
 * @param zoom magnification of the flat middle.
 */
@Immutable
data class GlassStyle(
    val blur: Dp,
    val bezel: Dp,
    val shift: Dp,
    val dispersion: Float,
    val saturation: Float,
    val maxLuma: Float,
    val tintAlpha: Float,
    val rim: Float = 1f,
    val zoom: Float = 1f,
) {
    companion object {
        /** Bars and large controls. */
        val Regular = GlassStyle(blur = 5.dp, bezel = 26.dp, shift = 13.dp, dispersion = 0.04f, saturation = 1.4f, maxLuma = 0.50f, tintAlpha = 0.46f)

        /** Cards, rows and fields: a little more tint, because they carry the text. */
        val Card = GlassStyle(blur = 6.dp, bezel = 22.dp, shift = 11.dp, dispersion = 0.04f, saturation = 1.4f, maxLuma = 0.46f, tintAlpha = 0.50f, rim = 0.8f)

        /** Dialogs and sheets above a dimmed page. */
        val Sheet = GlassStyle(blur = 16.dp, bezel = 26.dp, shift = 13.dp, dispersion = 0.04f, saturation = 1.4f, maxLuma = 0.42f, tintAlpha = 0.66f, rim = 0.9f)

        /** Round buttons and chips: the same material with a rim that fits the smaller shape. */
        val Control = GlassStyle(blur = 4.dp, bezel = 16.dp, shift = 8.dp, dispersion = 0.04f, saturation = 1.4f, maxLuma = 0.50f, tintAlpha = 0.42f)

        /** The moving navigation lens: almost no blur, so what is under it visibly bends. */
        val Clear = GlassStyle(blur = 0.dp, bezel = 24.dp, shift = 7.dp, dispersion = 0.03f, saturation = 1.1f, maxLuma = 0.92f, tintAlpha = 0.04f, rim = 1.15f, zoom = 1.04f)
    }
}

/**
 * Liquid Glass. API 33+ bends the backdrop along the outline with an AGSL lens, API 31-32 only
 * blurs it, and anything else gets [glassOverlay]. The caller clips to [shape].
 *
 * @param sources pictures to sample, bottom first; the local backdrop by default.
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape,
    style: GlassStyle = GlassStyle.Regular,
    tint: Color = W.glassTint,
    tintAlpha: Float = style.tintAlpha,
    press: GlassPress = GlassPress.None,
    sources: List<LiquidGlassBackdrop>? = null,
): Modifier {
    val local = LocalLiquidGlassBackdrop.current
    val backdrops = sources ?: listOfNotNull(local)
    if (backdrops.isEmpty() || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return glassOverlay(shape, tint, press)
    }
    val layer = rememberGraphicsLayer()
    val effects = remember { GlassEffects() }
    var position by remember { mutableStateOf<Offset?>(null) }
    return this
        .onGloballyPositioned { position = if (it.isAttached) it.positionOnScreen() else null }
        .drawWithContent {
            val origin = position
            // A surface longer than a texture (the log) cannot be an effect layer.
            if (origin == null || size.minDimension < 1f || size.maxDimension > MAX_LAYER) {
                drawRect(tint.copy(alpha = 0.92f))
                drawContent()
                return@drawWithContent
            }
            val blur = style.blur.toPx()
            val pad = ceil(blur * 2f).toInt() + 2
            layer.record(size = IntSize(size.width.roundToInt() + pad * 2, size.height.roundToInt() + pad * 2)) {
                for (backdrop in backdrops) {
                    val from = backdrop.position - origin
                    translate(pad + from.x, pad + from.y) {
                        backdrop.layer?.let { drawLayer(it) }
                        backdrop.image?.let { drawImage(it) }
                    }
                }
            }
            layer.topLeft = IntOffset(-pad, -pad)
            val touch = press.touch ?: Offset(size.width / 2f, size.height / 2f)
            val alpha = (tintAlpha * (1f - 0.35f * press.clear)).coerceIn(0f, 1f)
            // The two rims must never meet, or the middle would have no calm area.
            val bezel = style.bezel.toPx().coerceAtMost(size.minDimension * 0.42f)
            val lens = effects.update(
                GlassUniforms(
                    size = size,
                    pad = pad.toFloat(),
                    blur = blur,
                    radii = cornerRadii(shape, size, layoutDirection, this),
                    bezel = bezel,
                    shift = style.shift.toPx().coerceAtMost(bezel * 0.5f),
                    style = style,
                    tint = tint.copy(alpha = alpha),
                    press = press.clear,
                    touch = touch,
                    line = 1.dp.toPx(),
                ),
            )
            layer.renderEffect = effects.effect
            drawLayer(layer)
            if (!lens) {
                // Blur only (API 31-32): the shader's tint and rim, drawn with plain brushes.
                drawRect(tint.copy(alpha = (alpha + 0.2f).coerceAtMost(1f)))
                if (press.clear > 0f) drawRect(Color.White.copy(alpha = 0.10f * press.clear))
            }
            drawContent()
            if (!lens) drawRim(shape, style.rim)
        }
}

/** Glass where nothing can be blurred: close to opaque, so sharp content never shows through. */
@Composable
fun Modifier.glassOverlay(shape: Shape, color: Color = W.surface, press: GlassPress = GlassPress.None): Modifier =
    drawWithContent {
        drawRect(color.copy(alpha = 0.92f))
        if (press.clear > 0f) drawRect(Color.White.copy(alpha = 0.10f * press.clear))
        drawContent()
        drawRim(shape, 0.7f)
    }

private const val MAX_LAYER = 4096f

/** Brightest at the upper left, faint along the sides, brighter again at the lower right. */
private fun ContentDrawScope.drawRim(shape: Shape, strength: Float) {
    val brush = Brush.linearGradient(
        0f to Color.White.copy(alpha = (0.55f * strength).coerceAtMost(1f)),
        0.45f to Color.White.copy(alpha = 0.10f * strength),
        1f to Color.White.copy(alpha = 0.30f * strength),
        start = Offset.Zero,
        end = Offset(size.width, size.height),
    )
    drawOutline(shape.createOutline(size, layoutDirection, this), brush, style = Stroke(1.5.dp.toPx()))
}

/** Corner radii in pixels: top left, top right, bottom right, bottom left. */
private fun cornerRadii(shape: Shape, size: Size, direction: LayoutDirection, density: Density): List<Float> {
    val max = size.minDimension / 2f
    val corners = shape as? CornerBasedShape ?: return List(4) { max }
    val ltr = direction == LayoutDirection.Ltr
    return listOf(
        if (ltr) corners.topStart else corners.topEnd,
        if (ltr) corners.topEnd else corners.topStart,
        if (ltr) corners.bottomEnd else corners.bottomStart,
        if (ltr) corners.bottomStart else corners.bottomEnd,
    ).map { it.toPx(size, density).coerceAtMost(max) }
}

private data class GlassUniforms(
    val size: Size,
    val pad: Float,
    val blur: Float,
    val radii: List<Float>,
    val bezel: Float,
    val shift: Float,
    val style: GlassStyle,
    val tint: Color,
    val press: Float,
    val touch: Offset,
    val line: Float,
)

/**
 * Keeps the render effect of one surface. A RenderEffect copies the shader's uniforms when it is
 * created, so changing them later does nothing: every change needs a new effect. The compiled
 * shader is reused, which keeps that cheap enough to do on each frame of a press.
 */
private class GlassEffects {
    private var current: GlassUniforms? = null
    private var shader: Any? = null
    private var failed = false
    private var lens = false
    var effect: androidx.compose.ui.graphics.RenderEffect? = null
        private set

    /** Returns true when the AGSL lens is in use. */
    fun update(next: GlassUniforms): Boolean {
        if (next == current) return lens
        current = next
        lens = false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val blur = if (next.blur > 0f) RenderEffect.createBlurEffect(next.blur, next.blur, Shader.TileMode.CLAMP) else null
        val bend = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !failed) {
            runCatching { lensEffect(next) }
                .onFailure { failed = true; Log.w("WraithGlass", "AGSL lens unavailable, using blur only", it) }
                .getOrNull()
        } else null
        lens = bend != null
        effect = when {
            bend != null && blur != null -> RenderEffect.createChainEffect(bend, blur)
            else -> bend ?: blur
        }?.asComposeRenderEffect()
        return lens
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun lensEffect(u: GlassUniforms): RenderEffect {
        val s = shader as? RuntimeShader ?: RuntimeShader(LENS_AGSL).also { shader = it }
        s.setFloatUniform("size", u.size.width, u.size.height)
        s.setFloatUniform("pad", u.pad)
        s.setFloatUniform("radii", u.radii.toFloatArray())
        s.setFloatUniform("bezel", u.bezel)
        s.setFloatUniform("shift", u.shift)
        s.setFloatUniform("dispersion", u.style.dispersion)
        s.setFloatUniform("saturation", u.style.saturation)
        s.setFloatUniform("maxLuma", u.style.maxLuma)
        s.setFloatUniform("zoom", u.style.zoom)
        s.setFloatUniform("rim", u.style.rim)
        s.setFloatUniform("tint", u.tint.red, u.tint.green, u.tint.blue, u.tint.alpha)
        s.setFloatUniform("press", u.press)
        s.setFloatUniform("touch", u.touch.x, u.touch.y)
        s.setFloatUniform("line", u.line)
        return RenderEffect.createRuntimeShaderEffect(s, "content")
    }
}

/*
 * Inside the bezel the picture is taken from further inward, along the normal of the real outline.
 * The offset grows with the square of the depth into the band. With the shift capped at half of the
 * bezel the picture is stretched towards the outline but never runs backwards.
 *
 * In a corner all normals point at one centre. The normal therefore uses a radius of at least the
 * bezel, which keeps it continuous in tight or square corners, and the shift stays below half of
 * that radius, so that the picture never collapses into the centre.
 */
private const val LENS_AGSL = """
uniform shader content;
uniform float2 size;
uniform float pad;
uniform float4 radii;
uniform float bezel;
uniform float shift;
uniform float dispersion;
uniform float saturation;
uniform float maxLuma;
uniform float zoom;
uniform float rim;
uniform float4 tint;
uniform float press;
uniform float2 touch;
uniform float line;

float cornerRadius(float2 p) {
    if (p.x < 0.0) return p.y < 0.0 ? radii.x : radii.w;
    return p.y < 0.0 ? radii.y : radii.z;
}

half4 main(float2 coord) {
    float2 local = coord - float2(pad);
    float2 halfSize = size * 0.5;
    float2 p = local - halfSize;
    float r = cornerRadius(p);
    float2 q = abs(p) - (halfSize - float2(r));
    float sd = length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
    float cover = clamp(0.5 - sd, 0.0, 1.0);
    if (cover <= 0.0) return half4(0.0);

    // Outward normal, continuous over the whole bezel.
    float soft = min(max(r, bezel), min(halfSize.x, halfSize.y));
    q = abs(p) - (halfSize - float2(soft));
    float2 side = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    float2 corner = max(q, float2(0.0));
    float cornerLength = length(corner);
    float2 normal = cornerLength > 0.001 ? side * corner / cornerLength
                                         : (q.x > q.y ? float2(side.x, 0.0) : float2(0.0, side.y));

    float inside = max(-sd, 0.0);
    float t = clamp(1.0 - inside / max(bezel, 1.0), 0.0, 1.0);
    float bend = min(shift, soft * 0.5) * t * t;
    float2 base = float2(pad) + halfSize + p / zoom;

    float3 c;
    if (bend < 0.25) {
        c = float3(content.eval(base).rgb);
    } else {
        c.r = content.eval(base - normal * bend * (1.0 - dispersion)).r;
        c.g = content.eval(base - normal * bend).g;
        c.b = content.eval(base - normal * bend * (1.0 + dispersion)).b;
    }

    // Keep the hue of the backdrop, but hold bright ones down so that light labels stay readable.
    float luma = dot(c, float3(0.2126, 0.7152, 0.0722));
    c = max(mix(float3(luma), c, saturation), float3(0.0));
    c *= mix(1.0, maxLuma, clamp(luma, 0.0, 1.0));
    c = mix(c, tint.rgb, tint.a);

    // Light from the upper left: a thin line on the outline, a fainter answer opposite to it,
    // and a soft glow inside the bezel.
    float facing = dot(normal, normalize(float2(-0.55, -0.83)));
    float lit = 0.05 + 0.50 * pow(max(facing, 0.0), 2.0) + 0.24 * pow(max(-facing, 0.0), 2.6);
    float edge = 1.0 - smoothstep(line * 0.4, line * 1.4, inside);
    float strength = rim * (1.0 + 0.45 * press);
    c += float3(lit * edge * strength);
    c += float3(0.09 * t * t * t * (0.35 + max(facing, 0.0)) * strength);

    float reach = clamp(min(size.x, size.y) * 1.1, line * 48.0, line * 150.0);
    float glow = 1.0 - smoothstep(0.0, reach, distance(local, touch));
    c += float3(press * (0.05 + 0.15 * glow));

    return half4(half3(clamp(c, 0.0, 1.0) * cover), half(cover));
}
"""
