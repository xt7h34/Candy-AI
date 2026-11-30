package com.candyai

import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt
import android.graphics.RenderEffect as AndroidRenderEffect

/**
 * What the glass looks through: the picture behind a screen (the soft background, and Candy in the chat), recorded once into a layer.
 * Every glass panel that asks for the real effect draws its own piece of this layer, blurred (and bent at the edges for "Liquid").
 */
class GlassBackdrop(val layer: GraphicsLayer) {
    /** Where the source sits in the window, so a panel knows which part of the picture is behind it. */
    var origin by mutableStateOf(Offset.Zero)

    /** The layer has been recorded at least once (a panel drawn before that falls back to the flat look). */
    @Volatile
    var ready: Boolean = false
}

/** The backdrop of the screen being drawn; null where there is none (the glass then falls back to the flat see-through look). */
val LocalGlassBackdrop = compositionLocalOf<GlassBackdrop?> { null }

@Composable
fun rememberGlassBackdrop(): GlassBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBackdrop(layer) }
}

/** Marks what is drawn below this modifier as the picture the glass looks through. Nothing is recorded while the look is Solid. */
fun Modifier.glassSource(backdrop: GlassBackdrop): Modifier =
    this
        .onGloballyPositioned { backdrop.origin = it.positionInWindow() }
        .drawWithContent {
            if (CandyGlass.current == GlassStyle.Solid || Build.VERSION.SDK_INT < 31) {
                drawContent()
            } else {
                val w = size.width.roundToInt()
                val h = size.height.roundToInt()
                if (w > 0 && h > 0) {
                    backdrop.layer.record(this, layoutDirection, IntSize(w, h)) {
                        this@drawWithContent.drawContent()
                    }
                    backdrop.ready = true
                    drawLayer(backdrop.layer)
                } else {
                    drawContent()
                }
            }
        }

private const val LENS_AGSL = """
uniform shader content;
uniform float2 size;
uniform float2 offset;
uniform float radius;
uniform float band;
uniform float amount;
uniform float sat;
uniform float2 lightDir;
uniform float zoom;
uniform float disp;

float sdBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - (b - r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 fragCoord) {
    float2 hb = size * 0.5;
    float2 p = fragCoord - offset - hb;
    float d = sdBox(p, hb, radius);
    float inside = -d;
    float t = clamp(1.0 - inside / band, 0.0, 1.0);

    float2 ex = float2(1.0, 0.0);
    float2 ey = float2(0.0, 1.0);
    float2 n = float2(
        sdBox(p + ex, hb, radius) - sdBox(p - ex, hb, radius),
        sdBox(p + ey, hb, radius) - sdBox(p - ey, hb, radius));
    float nl = length(n);
    if (nl > 0.0001) {
        n = n / nl;
    } else {
        n = float2(0.0, 0.0);
    }

    // the thick lip: strong bend on the edge that fades smoothly inwards, plus a slight magnifying of the middle
    float bend = pow(t, 1.7) * amount;
    float2 base = fragCoord - p * zoom;
    float2 off = n * bend;

    // the three colours bend a little differently at the edge (a thin rainbow fringe, like real glass)
    half4 c0 = content.eval(base + off);
    half cr = content.eval(base + off * (1.0 + disp)).r;
    half cb = content.eval(base + off * (1.0 - disp)).b;
    half4 c = half4(cr, c0.g, cb, c0.a);

    // richer colours and a little lift, like light going through glass
    half g = dot(c.rgb, half3(0.299, 0.587, 0.114));
    c.rgb = mix(half3(g), c.rgb, half(sat));
    c.rgb = c.rgb * half(1.05) + half3(0.035) * c.a;

    // light on the lip: sharp where the light hits, a weak bounce on the opposite side, a soft glow under it
    float rim = pow(t, 3.0);
    float thin = pow(t, 9.0);
    float facing = dot(n, lightDir);
    float hi = max(facing, 0.0);
    float lo = max(-facing, 0.0);
    float spec = hi * hi * thin * 0.95 + hi * rim * 0.32 + lo * lo * thin * 0.32 + rim * 0.05;
    c.rgb = c.rgb + half3(spec) * c.a;
    // a soft shade just inside the bevel gives the feeling of thickness
    float shade = smoothstep(0.35, 0.8, t) * (1.0 - thin) * 0.06;
    c.rgb = c.rgb - half3(shade) * c.a;

    c.rgb = clamp(c.rgb, half3(0.0), half3(c.a));
    return c;
}
"""

@RequiresApi(33)
private fun makeLensShader(): RuntimeShader = RuntimeShader(LENS_AGSL)

/** Test build: the bending effect built by hand, for the test panels (null when it cannot be made). */
internal fun diagLens(w: Int, h: Int, pad: Int, radius: Float, band: Float, amount: Float, blur: Float): RenderEffect? {
    if (Build.VERSION.SDK_INT < 33) return null
    return try {
        lensEffect(makeLensShader(), w, h, pad, radius, band, amount, blur, 1.8f)
    } catch (t: Throwable) {
        null
    }
}

/** Test build: does the bending shader compile on this phone? */
internal fun lensShaderStatus(): String {
    if (Build.VERSION.SDK_INT < 33) return "n/a (below 33)"
    return try {
        makeLensShader()
        "compiled OK"
    } catch (t: Throwable) {
        "FAILED: " + t.javaClass.simpleName + " " + (t.message ?: "").take(200)
    }
}

@RequiresApi(33)
private fun lensEffect(
    shader: RuntimeShader,
    w: Int,
    h: Int,
    pad: Int,
    radius: Float,
    band: Float,
    amount: Float,
    blur: Float,
    sat: Float,
): RenderEffect {
    shader.setFloatUniform("size", w.toFloat(), h.toFloat())
    shader.setFloatUniform("offset", pad.toFloat(), pad.toFloat())
    shader.setFloatUniform("radius", radius)
    shader.setFloatUniform("band", band)
    shader.setFloatUniform("amount", amount)
    shader.setFloatUniform("sat", sat)
    shader.setFloatUniform("lightDir", -0.7071f, -0.7071f)
    shader.setFloatUniform("zoom", 0.035f)
    shader.setFloatUniform("disp", 0.22f)
    val bend = AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
    val all = if (blur > 0.5f) {
        AndroidRenderEffect.createChainEffect(bend, AndroidRenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP))
    } else {
        bend
    }
    return all.asComposeRenderEffect()
}

/**
 * The real glass: the picture behind the panel, blurred, with the look's tint over it and its edge light.
 * With [GlassLook.lens] (the Liquid look, Android 13 and later) the edge also bends what is behind it, like a thick lip of glass.
 * Needs Android 12 (blur); the callers check that and fall back to the flat look otherwise.
 */
@Composable
internal fun Modifier.backdropGlass(backdrop: GlassBackdrop, shape: Shape, look: GlassLook): Modifier {
    val layer = rememberGraphicsLayer()
    var pos by remember { mutableStateOf(Offset.Zero) }
    val shader: RuntimeShader? = remember(look.lens) {
        if (look.lens && Build.VERSION.SDK_INT >= 33) makeLensShader() else null
    }
    return this
        .clip(shape)
        .onGloballyPositioned { pos = it.positionInWindow() }
        .drawWithContent {
            val w = size.width.roundToInt()
            val h = size.height.roundToInt()
            if (w > 0 && h > 0 && backdrop.ready) {
                val blurPx = look.blurDp.dp.toPx()
                val bandPx = min(26.dp.toPx(), min(w, h) / 2f)
                val amountPx = bandPx * 1.5f
                val pad = if (shader != null) ceil(amountPx * 1.3f + blurPx * 2f).toInt() + 2 else ceil(blurPx * 2f).toInt() + 2
                val rel = pos - backdrop.origin
                layer.record(this, layoutDirection, IntSize(w + 2 * pad, h + 2 * pad)) {
                    translate(pad - rel.x, pad - rel.y) { drawLayer(backdrop.layer) }
                }
                val outline = shape.createOutline(Size(w.toFloat(), h.toFloat()), layoutDirection, this)
                val radiusPx = when (outline) {
                    is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x
                    is Outline.Rectangle -> 0f
                    else -> min(w, h) / 2f
                }.coerceIn(0f, min(w, h) / 2f)
                layer.renderEffect = if (shader != null && Build.VERSION.SDK_INT >= 33) {
                    lensEffect(shader, w, h, pad, radiusPx, bandPx, amountPx, blurPx, look.sat)
                } else {
                    BlurEffect(blurPx, blurPx, TileMode.Clamp)
                }
                translate(-pad.toFloat(), -pad.toFloat()) { drawLayer(layer) }
            }
            drawRect(brush = look.fill)
            drawContent()
        }
        .border(look.rimWidth, look.rim, shape)
}
