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

/**
 * True while things move behind the glass: Matrix glyphs, rain, snow, stars. Only they are split
 * into colours at the rim; a gradient or a photo is bent without a rainbow.
 */
val LocalGlassPrism = staticCompositionLocalOf { false }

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
 * Optics of one kind of glass, a clear slab with a curved rim. Apple publishes no numbers; the
 * curve is physical (see [LENS_AGSL]) and its strength is tuned by eye.
 *
 * @param bezel width of the curved rim band. Only this band bends the picture.
 * @param bend largest displacement of the picture, as a share of the bezel.
 * @param prism over a moving background ([LocalGlassPrism]), how far the colours of the spectrum are spread apart in the rim, as a share of the
 * displacement. Real glass spreads them by about 1 %, which nobody would see on a phone.
 * @param light share of the backdrop's light that passes, so that light labels stay readable.
 * @param zoom magnification of the flat middle.
 */
@Immutable
data class GlassStyle(
    val blur: Dp,
    val bezel: Dp,
    val bend: Float,
    val prism: Float,
    val light: Float,
    val tintAlpha: Float,
    val rim: Float = 1f,
    val zoom: Float = 1f,
) {
    companion object {
        /** Bars and large controls. */
        val Regular = GlassStyle(blur = 0.dp, bezel = 26.dp, bend = 0.44f, prism = 0.42f, light = 0.60f, tintAlpha = 0.12f)

        /** The navigation: other text scrolls under its labels, so it lets less light through. */
        val Bar = GlassStyle(blur = 0.dp, bezel = 26.dp, bend = 0.44f, prism = 0.42f, light = 0.40f, tintAlpha = 0.12f)

        /** Cards, rows and fields. */
        val Card = GlassStyle(blur = 0.dp, bezel = 24.dp, bend = 0.44f, prism = 0.42f, light = 0.62f, tintAlpha = 0.10f)

        /** Round buttons and chips: the same material with a rim that fits the smaller shape. */
        val Control = GlassStyle(blur = 0.dp, bezel = 17.dp, bend = 0.42f, prism = 0.42f, light = 0.62f, tintAlpha = 0.10f)

        /** Dialogs, sheets and messages lie on top of other text, so they keep a light frost. */
        val Sheet = GlassStyle(blur = 5.dp, bezel = 28.dp, bend = 0.44f, prism = 0.42f, light = 0.50f, tintAlpha = 0.34f)

        /** The moving navigation lens. */
        val Clear = GlassStyle(blur = 0.dp, bezel = 24.dp, bend = 0.32f, prism = 0.36f, light = 0.96f, tintAlpha = 0.03f, rim = 1.15f, zoom = 1.04f)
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
    // The navigation lens always passes over icons and labels.
    val prism = if (LocalGlassPrism.current || style === GlassStyle.Clear) style.prism else 0f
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
            // Without the lens there is no bend to tell the glass from its backdrop: frost it instead.
            val blur = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) style.blur.toPx() else maxOf(style.blur, 8.dp).toPx()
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
                    shift = style.bend * bezel,
                    style = style,
                    prism = prism,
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
                drawRect(tint.copy(alpha = (alpha + 0.4f).coerceAtMost(1f)))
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
    val prism: Float,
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
        s.setFloatUniform("prism", u.prism)
        s.setFloatUniform("light", u.style.light)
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
 * A clear slab with a convex squircle rim lies on the picture. A ray that comes straight down is
 * bent by the rim according to Snell's law and meets the picture further inward; Fresnel's
 * equations take light away where the surface turns steep, so the shift fades to nothing at the
 * very outline and the glass joins its surroundings without a seam. The derivation is PHYSICS.md of
 * sohumsuthar/liquid-glass (MIT).
 *
 * Each colour has its own refractive index, so the rim works as a prism. The picture is read once
 * for each of seven colours of the spectrum, with the weights of Kyant0/AndroidLiquidGlass
 * (Apache-2.0). The spread is largest in the corners.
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
uniform float prism;
uniform float light;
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

// Sideways shift of a ray through the rim at x (0 outline, 1 end of the bezel), 1 at its largest.
float snell(float x) {
    const float n = 1.5168;
    float q = 1.0 - x;
    float inner = max(1.0 - q * q * q * q, 0.0001);
    float height = pow(inner, 0.25);
    float tilt = atan(q * q * q / pow(inner, 0.75));
    float inside = asin(sin(tilt) / n);
    float ci = cos(tilt);
    float ct = cos(inside);
    float rs = (ci - n * ct) / (ci + n * ct);
    float rp = (n * ci - ct) / (n * ci + ct);
    float passed = 1.0 - 0.5 * (rs * rs + rp * rp);
    return (1.0 + height) * tan(tilt - inside) * passed / 0.863;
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
    float x = clamp(inside / max(bezel, 1.0), 0.0, 1.0);
    float turn = 2.0 * abs(normal.x * normal.y); // 0 on a straight side, 1 in the middle of a corner
    float bend = min(shift, soft * 0.5) * snell(x);
    float2 base = float2(pad) + halfSize + p / zoom;

    float3 c;
    if (bend < 0.2 || prism < 0.001) {
        c = float3(content.eval(base - normal * bend).rgb);
    } else {
        float2 at = base - normal * bend;
        float2 apart = normal * bend * prism * (0.45 + 0.55 * turn);
        float3 red = float3(content.eval(at + apart).rgb);
        float3 orange = float3(content.eval(at + apart * 0.667).rgb);
        float3 yellow = float3(content.eval(at + apart * 0.333).rgb);
        float3 green = float3(content.eval(at).rgb);
        float3 cyan = float3(content.eval(at - apart * 0.333).rgb);
        float3 blue = float3(content.eval(at - apart * 0.667).rgb);
        float3 violet = float3(content.eval(at - apart).rgb);
        c.r = (red.r + orange.r + yellow.r) / 3.5 + violet.r / 7.0;
        c.g = orange.g / 7.0 + (yellow.g + green.g + cyan.g) / 3.5;
        c.b = (cyan.b + blue.b + violet.b) / 3.0;
    }

    // Clear glass: the picture passes a little darker, richer in colour, over a faint body.
    float luma = dot(c, float3(0.2126, 0.7152, 0.0722));
    // Things that move on a dark ground stay brighter, most of all where the rim gathers their light.
    float moving = step(0.001, prism) * step(light, 0.9);
    float pass = mix(light, mix(0.5 + 0.5 * light, 1.7, (1.0 - x) * (1.0 - x)), moving);
    c = max(mix(float3(luma), c, 1.2), float3(0.0)) * pass;
    c = mix(c, tint.rgb, tint.a);

    // Light from the upper left: a line on the outline, a fainter answer opposite to it, and a soft
    // glow in the bezel.
    float facing = dot(normal, normalize(float2(-0.55, -0.83)));
    float lit = 0.07 + 0.58 * pow(max(facing, 0.0), 2.0) + 0.30 * pow(max(-facing, 0.0), 2.6);
    float edge = 1.0 - smoothstep(line * 0.4, line * 1.4, inside);
    float strength = rim * (1.0 + 0.45 * press);
    float t = 1.0 - x;
    c += float3(lit * edge * strength);
    c += float3(0.07 * t * t * t * (0.35 + max(facing, 0.0)) * strength);

    float reach = clamp(min(size.x, size.y) * 1.1, line * 48.0, line * 150.0);
    float glow = 1.0 - smoothstep(0.0, reach, distance(local, touch));
    c += float3(press * (0.05 + 0.15 * glow));

    return half4(half3(clamp(c, 0.0, 1.0) * cover), half(cover));
}
"""
