package app.wraith.client.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize
import androidx.compose.ui.util.fastCoerceAtMost
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * A background layer that glass surfaces can sample. Apply [liquidGlassSource] to the content
 * that should be visible through the glass, then put the same backdrop in
 * [LocalLiquidGlassBackdrop] for the surfaces drawn above it.
 */
@Stable
class LiquidGlassBackdrop internal constructor(val graphicsLayer: GraphicsLayer) {
    internal var coordinates: LayoutCoordinates? by mutableStateOf(null)
}

@Composable
fun rememberLiquidGlassBackdrop(): LiquidGlassBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LiquidGlassBackdrop(layer) }
}

val LocalLiquidGlassBackdrop = staticCompositionLocalOf<LiquidGlassBackdrop?> { null }

/** Use inside a dialog/sheet window where the main-window backdrop cannot be sampled. */
@Composable
fun WithoutLiquidGlassBackdrop(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLiquidGlassBackdrop provides null, content = content)
}

/**
 * Records this content into [backdrop]'s graphics layer and draws it normally. Only the background
 * should use this modifier: content drawn above the glass must stay outside the source layer.
 */
@Composable
fun Modifier.liquidGlassSource(backdrop: LiquidGlassBackdrop): Modifier {
    val layer = backdrop.graphicsLayer
    return this
        .onGloballyPositioned { coordinates ->
            backdrop.coordinates = coordinates.takeIf { it.isAttached }
        }
        .drawWithContent {
            if (size.minDimension < 1f) {
                drawContent()
                return@drawWithContent
            }
            val content = this
            layer.record(size = size.toIntSize()) {
                content.drawContent()
            }
            drawLayer(layer)
        }
}

/**
 * Liquid Glass surface: samples the real backdrop, blurs it and bends it through a Snell lens at
 * the rounded edge. API 33+ uses AGSL; API 31-32 falls back to RenderEffect blur; older Android
 * keeps the original translucent surface.
 *
 * The caller must clip [shape] (the existing components already do) so the padded source layer and
 * the refraction stay inside the surface.
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape,
    color: Color,
    blurRadius: Dp = 4.dp,
    bevelWidth: Dp = 14.dp,
    glassThickness: Dp = 8.dp,
    dispersion: Float = 0.6f,
    tintAlpha: Float = 0.55f,
    highlight: Float = 1f,
): Modifier {
    val backdrop = LocalLiquidGlassBackdrop.current
    if (backdrop == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return this.glassOverlay(shape, color, highlight = highlight)
    }
    val layer = rememberGraphicsLayer()
    val cache = remember { LiquidGlassEffectCache() }
    var surfaceCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    return this
        .onGloballyPositioned { coordinates ->
            surfaceCoordinates = coordinates.takeIf { it.isAttached }
        }
        .drawWithContent {
            val source = backdrop.coordinates
            val surface = surfaceCoordinates
            val blurPx = blurRadius.toPx()
            val pad = ceil(blurPx).toInt() + 2
            val fallback = source == null || surface == null || size.minDimension < 1f
            if (!fallback) {
                val offset = try {
                    source.localPositionOf(surface)
                } catch (_: Exception) {
                    surface.positionInWindow() - source.positionInWindow()
                }
                val radiusPx = cornerRadii(shape, size, layoutDirection, this)
                val effect = cache.effect(
                    width = size.width,
                    height = size.height,
                    pad = pad,
                    blurPx = blurPx,
                    radii = radiusPx,
                    bevelPx = bevelWidth.toPx(),
                    thicknessPx = glassThickness.toPx(),
                    dispersion = dispersion,
                    highlight = highlight,
                )
                val layerWidth = (size.width + pad * 2f).roundToInt().coerceAtLeast(1)
                val layerHeight = (size.height + pad * 2f).roundToInt().coerceAtLeast(1)
                layer.record(size = IntSize(layerWidth, layerHeight)) {
                    withTransform({
                        translate(pad.toFloat(), pad.toFloat())
                        translate(-offset.x, -offset.y)
                    }) {
                        drawLayer(backdrop.graphicsLayer)
                    }
                }
                layer.topLeft = IntOffset(-pad, -pad)
                val composeEffect = effect?.asComposeRenderEffect()
                if (layer.renderEffect != composeEffect) layer.renderEffect = composeEffect
                drawLayer(layer)
            } else {
                drawRect(color)
            }

            // Tint the refracted backdrop. The alpha is deliberately lower than the old opaque
            // surface: the glass + the shader's dark face keep text readable on the animated aurora.
            drawRect(color.copy(alpha = (color.alpha * tintAlpha).coerceIn(0f, 1f)))
            drawContent()
            if (highlight > 0f) {
                drawSpecularRim(shape, highlight)
            }
        }
}

/**
 * Glass surface without backdrop sampling: a translucent tint, a soft top sheen and the same
 * specular rim. Used for new-window overlays (dialogs and bottom sheets) and as the legacy
 * fallback. The caller must clip [shape].
 */
@Composable
fun Modifier.glassOverlay(
    shape: Shape,
    color: Color = W.glassHigh,
    tintAlpha: Float = 1f,
    highlight: Float = 1f,
): Modifier {
    return this.drawWithContent {
        drawRect(color.copy(alpha = (color.alpha * tintAlpha).coerceIn(0f, 1f)))
        drawRect(
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.07f * tintAlpha),
                    Color.Transparent,
                    Color.Transparent,
                    Color.Black.copy(alpha = 0.07f),
                ),
            ),
        )
        drawContent()
        if (highlight > 0f) drawSpecularRim(shape, highlight)
    }
}

private fun ContentDrawScope.drawSpecularRim(shape: Shape, strength: Float) {
    val outline = shape.createOutline(size, layoutDirection, this)
    val rim = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.42f * strength),
            Color.White.copy(alpha = 0.08f * strength),
            Color.White.copy(alpha = 0.22f * strength),
        ),
        start = Offset.Zero,
        end = Offset(size.width, size.height),
    )
    drawOutline(outline, rim, style = Stroke(width = 1.dp.toPx()))
}

private fun cornerRadii(shape: Shape, size: Size, layoutDirection: LayoutDirection, density: Density): FloatArray {
    val maxRadius = size.minDimension / 2f
    val corner = shape as? CornerBasedShape ?: return FloatArray(4) { maxRadius }
    val isLtr = layoutDirection == LayoutDirection.Ltr
    val topLeft = (if (isLtr) corner.topStart else corner.topEnd).toPx(size, density)
    val topRight = (if (isLtr) corner.topEnd else corner.topStart).toPx(size, density)
    val bottomRight = (if (isLtr) corner.bottomEnd else corner.bottomStart).toPx(size, density)
    val bottomLeft = (if (isLtr) corner.bottomStart else corner.bottomEnd).toPx(size, density)
    return floatArrayOf(
        topLeft.fastCoerceAtMost(maxRadius),
        topRight.fastCoerceAtMost(maxRadius),
        bottomRight.fastCoerceAtMost(maxRadius),
        bottomLeft.fastCoerceAtMost(maxRadius),
    )
}

private class LiquidGlassEffectCache {
    private var key: EffectKey? = null
    private var effect: RenderEffect? = null

    fun effect(
        width: Float,
        height: Float,
        pad: Int,
        blurPx: Float,
        radii: FloatArray,
        bevelPx: Float,
        thicknessPx: Float,
        dispersion: Float,
        highlight: Float,
    ): RenderEffect? {
        val next = EffectKey(width, height, pad, blurPx, radii, bevelPx, thicknessPx, dispersion, highlight)
        if (next == key) return effect
        key = next
        effect = buildEffect(next)
        return effect
    }

    private fun buildEffect(key: EffectKey): RenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        val blur = if (key.blurPx > 0f) {
            RenderEffect.createBlurEffect(key.blurPx, key.blurPx, Shader.TileMode.CLAMP)
        } else {
            null
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val lens = runCatching { createLensEffect(key) }
                .onFailure { Log.w("WraithGlass", "AGSL liquid glass unavailable, using blur", it) }
                .getOrNull()
            if (lens != null) {
                return if (blur != null) RenderEffect.createChainEffect(lens, blur) else lens
            }
        }
        return blur
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun createLensEffect(key: EffectKey): RenderEffect {
        val shader = RuntimeShader(LIQUID_GLASS_AGSL)
        shader.setFloatUniform("size", key.width, key.height)
        shader.setFloatUniform("offset", -key.pad.toFloat(), -key.pad.toFloat())
        shader.setFloatUniform("cornerRadii", key.radii[0], key.radii[1], key.radii[2], key.radii[3])
        shader.setFloatUniform("bevel", key.bevelPx)
        shader.setFloatUniform("thickness", key.thicknessPx)
        shader.setFloatUniform("dispersion", key.dispersion)
        shader.setFloatUniform("highlight", key.highlight)
        return RenderEffect.createRuntimeShaderEffect(shader, "content")
    }

    private data class EffectKey(
        val width: Float,
        val height: Float,
        val pad: Int,
        val blurPx: Float,
        val radii: FloatArray,
        val bevelPx: Float,
        val thicknessPx: Float,
        val dispersion: Float,
        val highlight: Float,
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is EffectKey) return false
            return width == other.width && height == other.height && pad == other.pad &&
                blurPx == other.blurPx && radii.contentEquals(other.radii) &&
                bevelPx == other.bevelPx && thicknessPx == other.thicknessPx &&
                dispersion == other.dispersion && highlight == other.highlight
        }

        override fun hashCode(): Int {
            var result = width.hashCode()
            result = 31 * result + height.hashCode()
            result = 31 * result + pad
            result = 31 * result + blurPx.hashCode()
            result = 31 * result + radii.contentHashCode()
            result = 31 * result + bevelPx.hashCode()
            result = 31 * result + thicknessPx.hashCode()
            result = 31 * result + dispersion.hashCode()
            result = 31 * result + highlight.hashCode()
            return result
        }
    }
}

// Derived from the squircle + Snell model of sohumsuthar/liquid-glass (PHYSICS.md) and the
// rounded-rect SDF/AGSL plumbing of Kyant0/AndroidLiquidGlass (Apache-2.0). The dark face tone
// curve follows the CoreAnimation values measured by liquid_glass_widgets.
private const val LIQUID_GLASS_AGSL = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float bevel;
uniform float thickness;
uniform float dispersion;
uniform float highlight;

float radiusAt(float2 coord, float4 radii) {
    if (coord.x >= 0.0) {
        if (coord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (coord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centered = (coord + offset) - halfSize;
    float radius = radiusAt(coord, cornerRadii);
    float sd = sdRoundedRect(centered, halfSize, radius);
    if (sd >= 0.0) return half4(0.0);

    float dist = -sd;
    float n = 1.5168;
    float slope = 0.0;
    float spec = 0.0;
    float fresnel = 0.0;
    float2 grad = float2(0.0);
    half4 glass;

    if (dist >= bevel || bevel <= 0.0) {
        glass = content.eval(coord);
    } else {
        float x = clamp(dist / bevel, 0.0, 1.0);
        float q = 1.0 - x;
        float q4 = q * q * q * q;
        float inner = max(1.0 - q4, 0.0001);
        float f = pow(inner, 0.25);
        slope = (q * q * q) / max(pow(inner, 0.75), 0.0001);
        float thetaS = atan(slope);
        float sinR = sin(thetaS) / n;
        float thetaR = asin(clamp(sinR, 0.0, 0.999));
        float t = thickness + bevel * f;
        float shift = t * tan(thetaS - thetaR);
        float cosI = cos(thetaS);
        float reflectance = 0.04 + 0.96 * pow(1.0 - cosI, 5.0);
        shift *= (1.0 - reflectance);

        grad = gradSdRoundedRect(centered, halfSize, radius);
        grad /= max(length(grad), 0.0001);
        float2 direction = -grad;
        float2 refracted = coord + direction * shift;
        float2 split = direction * shift * dispersion;

        half4 red = content.eval(refracted + split);
        half4 green = content.eval(refracted);
        half4 blue = content.eval(refracted - split);
        glass = half4(red.r, green.g, blue.b, green.a);

        float3 normal = normalize(float3(grad * slope, 1.0));
        float3 light = normalize(float3(-0.35, -0.55, 0.75));
        spec = pow(max(dot(normal, light), 0.0), 32.0);
        fresnel = pow(1.0 - normal.z, 5.0);
    }

    // Dark glass face from the measured iOS 27 CoreAnimation constants. Dark backdrops are
    // lifted, bright ones compressed and chroma is preserved. This is the main reason the glass
    // remains readable over the aurora, photos and the Matrix stream.
    float3 rgb = float3(glass.rgb);
    float l = dot(rgb, float3(0.2126, 0.7152, 0.0722));
    float black = 0.125;
    float white = 1.125;
    float chroma = 1.30;
    float maxLuma = 0.60;
    float mapped = black + (white - black) * l;
    float3 lifted = float3(mapped) + (rgb - float3(l)) * chroma;
    float target = black + (white - black) * l * mix(1.0, maxLuma, l);
    float3 face = clamp(lifted * (target / max(mapped, 0.001)), 0.0, 1.0);

    face += float3(0.90, 0.95, 1.0) * ((spec * 0.55 + fresnel * 0.12) * highlight);
    return half4(half3(face), glass.a);
}
"""
