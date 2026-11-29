package com.candyai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
        current = s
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
    return base.paint(painterResource(wall), sizeToIntrinsics = false, contentScale = ContentScale.Crop, alpha = 0.78f)
}

/** The see-through look of [style] (the current one by default) on [shape]: a fill, and a light edge. */
@Composable
fun Modifier.glassFill(shape: Shape, style: GlassStyle = CandyGlass.current, dark: Boolean = glassDark()): Modifier {
    val white = Color.White
    val look: Triple<Brush, Brush, Float> = when (style) {
        GlassStyle.Solid -> {
            val f = if (dark) Color(0xFF3A1F4D) else Color(0xFFFFF3C7)
            val r = if (dark) Color(0xFF5A3573) else Color(0xFFEFE6C8)
            Triple(Brush.linearGradient(listOf(f, f)), Brush.linearGradient(listOf(r, r)), 1f)
        }
        GlassStyle.Frosted -> Triple(
            Brush.linearGradient(
                if (dark) listOf(white.copy(alpha = 0.20f), white.copy(alpha = 0.07f)) else listOf(white.copy(alpha = 0.78f), white.copy(alpha = 0.55f)),
            ),
            Brush.linearGradient(
                if (dark) listOf(white.copy(alpha = 0.40f), white.copy(alpha = 0.14f)) else listOf(white.copy(alpha = 0.95f), Color.Black.copy(alpha = 0.07f)),
            ),
            1f,
        )
        // very clear, with a bright edge on the light side and a faint one on the other
        GlassStyle.Liquid -> Triple(
            Brush.linearGradient(
                if (dark) listOf(white.copy(alpha = 0.10f), white.copy(alpha = 0.03f)) else listOf(white.copy(alpha = 0.50f), white.copy(alpha = 0.22f)),
            ),
            Brush.linearGradient(
                if (dark) listOf(white.copy(alpha = 0.95f), white.copy(alpha = 0.08f), white.copy(alpha = 0.08f), white.copy(alpha = 0.75f))
                else listOf(white, Color.Black.copy(alpha = 0.06f), Color.Black.copy(alpha = 0.06f), white),
            ),
            1.6f,
        )
        GlassStyle.Tinted -> Triple(
            Brush.linearGradient(
                if (dark) listOf(Color(0xFFFFD166).copy(alpha = 0.26f), Color(0xFFF7567C).copy(alpha = 0.22f))
                else listOf(Color(0xFFFFD166).copy(alpha = 0.45f), Color(0xFFF7567C).copy(alpha = 0.30f)),
            ),
            Brush.linearGradient(
                if (dark) listOf(Color(0xFFFFE1A0).copy(alpha = 0.55f), Color(0xFFFFE1A0).copy(alpha = 0.30f))
                else listOf(Color(0xFFF7567C).copy(alpha = 0.40f), Color(0xFFFFD166).copy(alpha = 0.50f)),
            ),
            1f,
        )
        GlassStyle.Smoked -> Triple(
            Brush.linearGradient(
                if (dark) listOf(Color(0xFF140820).copy(alpha = 0.58f), Color(0xFF140820).copy(alpha = 0.58f))
                else listOf(Color(0xFF2B1B20).copy(alpha = 0.10f), Color(0xFF2B1B20).copy(alpha = 0.10f)),
            ),
            Brush.linearGradient(
                if (dark) listOf(white.copy(alpha = 0.14f), white.copy(alpha = 0.06f))
                else listOf(Color.Black.copy(alpha = 0.10f), Color.Black.copy(alpha = 0.04f)),
            ),
            1f,
        )
        GlassStyle.Aurora -> Triple(
            Brush.linearGradient(
                if (dark) listOf(white.copy(alpha = 0.08f), white.copy(alpha = 0.05f)) else listOf(white.copy(alpha = 0.62f), white.copy(alpha = 0.45f)),
            ),
            Brush.linearGradient(listOf(Color(0xFF7AA2FF), Color(0xFFB07CFF), Color(0xFFFF7AC8), Color(0xFF5EF0D0))),
            1.6f,
        )
    }
    val fill = look.first
    val rim = look.second
    val rimWidth = look.third
    return this.clip(shape).background(fill, shape).border(rimWidth.dp, rim, shape)
}

/**
 * A background for a panel: the usual flat colour (with its border) in Solid, or the glass look.
 * Use it where a `.background(colour)` panel was.
 */
@Composable
fun Modifier.glassBg(shape: Shape, solid: Color, solidBorder: Color? = null): Modifier {
    if (CandyGlass.current == GlassStyle.Solid) {
        val m = this.background(solid, shape)
        return if (solidBorder != null) m.border(1.dp, solidBorder, shape) else m
    }
    return this.glassFill(shape)
}

/**
 * Stands in for a `Surface(shape, color, border, modifier)` that is a panel, card or chip.
 * Solid: exactly that Surface. Glass: the same Surface, see-through, with the glass fill and edge.
 * [glass] = false keeps a coloured one (a picked chip, an active button) flat in every style.
 */
@Composable
fun GlassSurface(
    shape: Shape,
    color: Color,
    modifier: Modifier = Modifier,
    border: BorderStroke? = null,
    glass: Boolean = true,
    content: @Composable () -> Unit,
) {
    if (!glass || CandyGlass.current == GlassStyle.Solid) {
        Surface(shape = shape, color = color, border = border, modifier = modifier, content = content)
    } else {
        Surface(shape = shape, color = Color.Transparent, modifier = modifier.glassFill(shape), content = content)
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
            Box(Modifier.fillMaxWidth(0.76f).height(26.dp).glassFill(RoundedCornerShape(13.dp), style, true))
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
