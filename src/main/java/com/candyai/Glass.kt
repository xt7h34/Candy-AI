package com.candyai

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * How the surfaces of the app look. "Solid" is the usual look (the default); the others are glass:
 * see-through panels with a light edge, over a soft blurred picture of her café that sits behind every screen.
 */
enum class GlassStyle(val key: String, val nameRes: Int) {
    Solid("solid", R.string.glass_solid),
    Frosted("frosted", R.string.glass_frosted),
    Liquid("liquid", R.string.glass_liquid),
    Tinted("tinted", R.string.glass_tinted),
    Smoked("smoked", R.string.glass_smoked),
    Aurora("aurora", R.string.glass_aurora);

    companion object {
        fun of(key: String?): GlassStyle = values().firstOrNull { it.key == key } ?: Solid
    }
}

/** The style in use, shared by every window. Loaded by ThemeMode.load(), like the outfit. */
object CandyGlass {
    var current by mutableStateOf(GlassStyle.Solid)
        private set

    fun load() {
        current = GlassStyle.of(Store.glassStyle)
    }

    fun choose(s: GlassStyle) {
        Store.glassStyle = s.key
        val t0 = System.nanoTime()
        current = s
        measureSwitch(t0, s)
    }

    /**
     * A measuring aid for the lag when the style changes: watches the next frames and tells, in a short message, how long the
     * slowest one took and how many were slow. Temporary: it goes away once the switch is smooth.
     */
    private fun measureSwitch(t0: Long, s: GlassStyle) {
        try {
            val choreographer = android.view.Choreographer.getInstance()
            var last = t0
            var worst = 0L
            var slow = 0
            var n = 0
            val gaps = ArrayList<Long>()
            choreographer.postFrameCallback(object : android.view.Choreographer.FrameCallback {
                override fun doFrame(frameTimeNanos: Long) {
                    val gap = (frameTimeNanos - last) / 1_000_000L
                    last = frameTimeNanos
                    if (gap > worst) worst = gap
                    if (gap > 32) slow++
                    if (gaps.size < 8) gaps.add(gap)
                    n++
                    if (n < 20) {
                        choreographer.postFrameCallback(this)
                    } else {
                        android.widget.Toast.makeText(
                            Store.context(),
                            "\u0627\u0644\u0633\u062a\u0627\u064a\u0644 ${s.key}: \u0623\u0628\u0637\u0623 \u0641\u0631\u064a\u0645 ${worst}ms\u060c ${slow} \u0645\u0646 20 \u0628\u0637\u064a\u0621 ${gaps}",
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            })
        } catch (_: Throwable) { }
    }
}

@Composable
private fun glassDark(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

/**
 * The background of a whole screen. Solid: the usual colour. Glass: the colour with a soft blurred picture of the café on top of it
 * (so the glass panels have something coloured to sit on), tinted by the colour palette.
 */
@Composable
fun Modifier.screenBg(): Modifier {
    val base = this.background(LocalCandy.current.bg)
    if (CandyGlass.current == GlassStyle.Solid) return base
    val wall = if (glassDark()) R.drawable.candy_wall_dark else R.drawable.candy_wall_light
    return base.paint(painterResource(wall), sizeToIntrinsics = false, contentScale = ContentScale.Crop, alpha = 0.96f)
}

/** What a style is made of: a tint over the picture behind, a light edge, how much the picture behind is blurred, and whether the edge bends it (Liquid). */
internal class GlassLook(
    val fill: Brush,
    val rim: Brush,
    val rimWidth: Dp,
    val blurDp: Float,
    val lens: Boolean,
    val sat: Float,
)

private fun baseGlassLook(style: GlassStyle, dark: Boolean): GlassLook {
    val white = Color.White
    return when (style) {
        GlassStyle.Solid -> {
            val f = if (dark) Color(0xFF3A1F4D) else Color(0xFFFFF3C7)
            val r = if (dark) Color(0xFF5A3573) else Color(0xFFEFE6C8)
            GlassLook(Brush.linearGradient(listOf(f, f)), Brush.linearGradient(listOf(r, r)), 1.dp, 0f, false, 1f)
        }
        GlassStyle.Frosted -> GlassLook(
            Brush.linearGradient(
                if (dark) listOf(white.copy(alpha = 0.16f), white.copy(alpha = 0.07f)) else listOf(white.copy(alpha = 0.62f), white.copy(alpha = 0.42f)),
            ),
            Brush.linearGradient(
                if (dark) listOf(white.copy(alpha = 0.34f), white.copy(alpha = 0.08f)) else listOf(white.copy(alpha = 0.95f), Color.Black.copy(alpha = 0.05f)),
            ),
            1.dp, 26f, false, 1.5f,
        )
        // clear and bright: little tint, a light edge that is strong where the light hits and faint on the other side
        GlassStyle.Liquid -> GlassLook(
            Brush.linearGradient(
                if (dark) listOf(white.copy(alpha = 0.13f), white.copy(alpha = 0.04f)) else listOf(white.copy(alpha = 0.34f), white.copy(alpha = 0.14f)),
            ),
            Brush.linearGradient(
                if (dark) listOf(white.copy(alpha = 0.85f), white.copy(alpha = 0.05f), white.copy(alpha = 0.05f), white.copy(alpha = 0.55f))
                else listOf(white, Color.Black.copy(alpha = 0.05f), Color.Black.copy(alpha = 0.05f), white),
            ),
            1.2.dp, 11f, true, 1.8f,
        )
        GlassStyle.Tinted -> GlassLook(
            Brush.linearGradient(
                if (dark) listOf(Color(0xFFFFD166).copy(alpha = 0.24f), Color(0xFFF7567C).copy(alpha = 0.20f))
                else listOf(Color(0xFFFFD166).copy(alpha = 0.42f), Color(0xFFF7567C).copy(alpha = 0.26f)),
            ),
            Brush.linearGradient(
                if (dark) listOf(Color(0xFFFFE1A0).copy(alpha = 0.50f), Color(0xFFFFE1A0).copy(alpha = 0.22f))
                else listOf(Color(0xFFF7567C).copy(alpha = 0.34f), Color(0xFFFFD166).copy(alpha = 0.46f)),
            ),
            1.dp, 22f, false, 1.6f,
        )
        GlassStyle.Smoked -> GlassLook(
            Brush.linearGradient(
                if (dark) listOf(Color(0xFF140820).copy(alpha = 0.50f), Color(0xFF140820).copy(alpha = 0.50f))
                else listOf(Color(0xFF2B1B20).copy(alpha = 0.10f), Color(0xFF2B1B20).copy(alpha = 0.10f)),
            ),
            Brush.linearGradient(
                if (dark) listOf(white.copy(alpha = 0.14f), white.copy(alpha = 0.05f))
                else listOf(Color.Black.copy(alpha = 0.10f), Color.Black.copy(alpha = 0.04f)),
            ),
            1.dp, 30f, false, 1.2f,
        )
        GlassStyle.Aurora -> GlassLook(
            Brush.linearGradient(
                if (dark) listOf(white.copy(alpha = 0.08f), white.copy(alpha = 0.04f)) else listOf(white.copy(alpha = 0.55f), white.copy(alpha = 0.38f)),
            ),
            Brush.linearGradient(
                listOf(Color(0xFF7AA2FF).copy(alpha = 0.9f), Color(0xFFB07CFF).copy(alpha = 0.9f), Color(0xFFFF7AC8).copy(alpha = 0.9f), Color(0xFF5EF0D0).copy(alpha = 0.9f)),
            ),
            1.2.dp, 18f, false, 1.5f,
        )
    }
}

/** The look with a colour in it (a main button, the user's bubble, a picked chip): the same glass, but tinted strongly by [accent]. */
private fun glassLook(style: GlassStyle, dark: Boolean, accent: Color?): GlassLook {
    val base = baseGlassLook(style, dark)
    if (accent == null || style == GlassStyle.Solid) return base
    val bright = accent.luminance() > 0.45f
    val lift = if (dark) 0f else 0.06f
    val pair: Pair<Float, Float> = if (bright) {
        0.86f to 0.70f
    } else when (style) {
        GlassStyle.Frosted -> 0.62f to 0.42f
        GlassStyle.Liquid -> 0.52f to 0.30f
        GlassStyle.Tinted -> 0.74f to 0.54f
        GlassStyle.Smoked -> 0.64f to 0.48f
        else -> 0.58f to 0.40f
    }
    val fill = Brush.linearGradient(
        listOf(accent.copy(alpha = (pair.first + lift).coerceAtMost(0.92f)), accent.copy(alpha = (pair.second + lift).coerceAtMost(0.92f))),
    )
    val rim = if (style == GlassStyle.Liquid || style == GlassStyle.Aurora) {
        base.rim
    } else {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.60f), Color.White.copy(alpha = 0.14f)))
    }
    return GlassLook(fill, rim, base.rimWidth, base.blurDp, base.lens, base.sat)
}

/**
 * The see-through look of [style] (the current one by default) on [shape].
 * With [heavy] and a backdrop behind the screen (Android 12+), it is the real thing: the picture behind is blurred (and bent at the edge for Liquid).
 * Otherwise it is the flat version: a tint and a light edge over whatever is behind. [heavy] is for the few things worth the work: the chat bar, buttons, chips.
 */
@Composable
fun Modifier.glassFill(shape: Shape, style: GlassStyle = CandyGlass.current, dark: Boolean = glassDark(), heavy: Boolean = true, accent: Color? = null): Modifier {
    val look = glassLook(style, dark, accent)
    val backdrop = LocalGlassBackdrop.current
    if (heavy && backdrop != null && style != GlassStyle.Solid && Build.VERSION.SDK_INT >= 31) {
        return this.backdropGlass(backdrop, shape, look)
    }
    return this.clip(shape).background(look.fill, shape).border(look.rimWidth, look.rim, shape)
}

/** A coloured panel (a picked tab, the user's bubble): the flat colour in Solid, the glass look tinted by [color] otherwise. */
@Composable
fun Modifier.glassAccent(shape: Shape, color: Color): Modifier {
    if (CandyGlass.current == GlassStyle.Solid) return this.background(color, shape)
    return this.glassFill(shape, accent = color)
}

/**
 * A background for a panel: the usual flat colour (with its border) in Solid, or the glass look.
 * Use it where a `.background(colour)` panel was.
 */
@Composable
fun Modifier.glassBg(shape: Shape, solid: Color, solidBorder: Color? = null, heavy: Boolean = true): Modifier {
    if (CandyGlass.current == GlassStyle.Solid) {
        val m = this.background(solid, shape)
        return if (solidBorder != null) m.border(1.dp, solidBorder, shape) else m
    }
    return this.glassFill(shape, heavy = heavy)
}

/**
 * Stands in for a `Surface(shape, color, border, modifier)` that is a panel, card or chip.
 * Solid: exactly that Surface. Glass: the same Surface, see-through, with the glass fill and edge.
 * [accent] = true is a coloured one (a picked chip, an active button): glass tinted by [color]. [glass] = false keeps it flat in every style; [heavy] = false gives the flat see-through version instead of the real blur.
 */
@Composable
fun GlassSurface(
    shape: Shape,
    color: Color,
    modifier: Modifier = Modifier,
    border: BorderStroke? = null,
    glass: Boolean = true,
    heavy: Boolean = true,
    shadowElevation: Dp = 0.dp,
    accent: Boolean = false,
    content: @Composable () -> Unit,
) {
    if (!glass || CandyGlass.current == GlassStyle.Solid) {
        Surface(shape = shape, color = color, border = border, shadowElevation = shadowElevation, modifier = modifier, content = content)
    } else {
        Surface(shape = shape, color = Color.Transparent, modifier = modifier.glassFill(shape, heavy = heavy, accent = if (accent) color else null), content = content)
    }
}

/** `Button` that follows the look: in glass the main buttons are glass tinted with the button colour (disabled ones are plain glass). */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    content: @Composable RowScope.() -> Unit,
) {
    if (CandyGlass.current == GlassStyle.Solid) {
        Button(onClick = onClick, modifier = modifier, enabled = enabled, shape = shape, colors = colors, content = content)
    } else {
        val c = LocalCandy.current
        Button(
            onClick = onClick,
            modifier = modifier.glassFill(shape, accent = if (enabled) c.cta else null),
            enabled = enabled,
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = c.onCta,
                disabledContainerColor = Color.Transparent,
                disabledContentColor = c.subtext,
            ),
            content = content,
        )
    }
}

/** The colours for glass: the text on a coloured glass panel is white unless the colour is a light one (gold), where it stays dark. */
fun CandyColors.forGlass(): CandyColors = CandyColors(
    bg = bg,
    surface = surface,
    text = text,
    subtext = subtext,
    accent = accent,
    onAccent = onAccent,
    userBubble = userBubble,
    onUserBubble = Color.White,
    border = border,
    cta = cta,
    onCta = if (cta.luminance() > 0.45f) onCta else Color.White,
    card = card,
    track = track,
    soft = soft,
)

/** A container colour that steps aside in glass (the panel is then drawn by [glassDialog]); the colour itself in Solid. */
fun glassContainer(solid: Color): Color = if (CandyGlass.current == GlassStyle.Solid) solid else Color.Transparent

/** The glass panel for a dialog or a menu (they bring their own shape); nothing in Solid. */
@Composable
fun Modifier.glassDialog(shape: Shape): Modifier =
    if (CandyGlass.current == GlassStyle.Solid) {
        this
    } else {
        // dialogs and menus open in their own window, which the screen's backdrop cannot follow: the flat see-through look over a calm tint, so the text stays readable
        this.clip(shape).background(MaterialTheme.colorScheme.background.copy(alpha = 0.9f), shape).glassFill(shape, heavy = false)
    }

/** Menus are the small square corners in Solid and softly rounded in glass. */
fun glassMenuShape(): Shape = if (CandyGlass.current == GlassStyle.Solid) RoundedCornerShape(4.dp) else RoundedCornerShape(18.dp)

/**
 * The fade at the bottom of the picture of her: Solid melts it into the screen colour (as before);
 * glass fades it away, so the soft background shows through and there is no hard edge.
 */
@Composable
fun Modifier.stageFade(): Modifier {
    if (CandyGlass.current == GlassStyle.Solid) return this
    return this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(
                brush = Brush.verticalGradient(0f to Color.Black, 0.60f to Color.Black, 1f to Color.Transparent),
                blendMode = BlendMode.DstIn,
            )
        }
}

/** The choices in the settings: each one shows a small panel in that style over the café, and the picked one has a frame. */
@Composable
internal fun GlassStylePicker() {
    val picked = CandyGlass.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (row in GlassStyle.values().toList().chunked(3)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (s in row) {
                    GlassSwatch(s, s == picked, Modifier.weight(1f)) { CandyGlass.choose(s) }
                }
            }
        }
    }
}

@Composable
private fun GlassSwatch(style: GlassStyle, picked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalCandy.current
    val frame = RoundedCornerShape(14.dp)
    Column(modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1.3f)
                .clip(frame)
                .paint(painterResource(R.drawable.candy_wall_dark), sizeToIntrinsics = false, contentScale = ContentScale.Crop)
                .border(if (picked) 2.5.dp else 1.dp, if (picked) c.cta else c.border, frame),
            contentAlignment = Alignment.Center,
        ) {
            // always shown the dark way, so the choices look the same in either theme
            Box(Modifier.fillMaxWidth(0.76f).height(26.dp).glassFill(RoundedCornerShape(13.dp), style, true, false))
        }
        Text(
            stringResource(style.nameRes),
            color = if (picked) c.text else c.subtext,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            modifier = Modifier.padding(top = 5.dp),
        )
    }
}
