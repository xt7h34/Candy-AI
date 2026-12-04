package com.candyai

import android.os.Build
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

/**
 * What the glass looks through: the picture behind a screen, recorded once by the Kyant "backdrop" library.
 * Every glass panel that asks for the real effect draws its own piece of it, blurred (and bent at the edges for "Liquid").
 */
class GlassBackdrop(val backdrop: LayerBackdrop)

/** The backdrop of the screen being drawn; null where there is none (the glass then falls back to the flat see-through look). */
val LocalGlassBackdrop = compositionLocalOf<GlassBackdrop?> { null }

@Composable
fun rememberGlassBackdrop(): GlassBackdrop {
    val b = rememberLayerBackdrop()
    return remember(b) { GlassBackdrop(b) }
}

/**
 * Marks what is drawn below this modifier as the picture the glass looks through. Nothing is recorded while the look is Solid.
 * [withBg] puts the soft screen background under it, so the places where this layer is see-through (the fade under her) are not empty glass.
 */
@Composable
fun Modifier.glassSource(backdrop: GlassBackdrop, withBg: Boolean = true): Modifier {
    if (CandyGlass.current == GlassStyle.Solid || Build.VERSION.SDK_INT < 31) return this
    val m = this.layerBackdrop(backdrop.backdrop)
    return if (withBg) m.screenBg() else m
}

/**
 * The real glass: the picture behind the panel, blurred, with the look's tint over it and its edge light.
 * With [GlassLook.lens] (the Liquid look, Android 13 and later) the edge also bends what is behind it, like a thick lip of glass.
 * Needs Android 12 (blur); the callers check that and fall back to the flat look otherwise.
 */
@Composable
internal fun Modifier.backdropGlass(backdrop: GlassBackdrop, shape: Shape, look: GlassLook): Modifier {
    val blurDp = look.blurDp
    val useLens = look.lens
    val colourful = look.sat > 1.05f
    return this
        .clip(shape)
        .drawBackdrop(
            backdrop = backdrop.backdrop,
            shape = { shape },
            effects = {
                if (colourful) vibrancy()
                blur(blurDp.dp.toPx())
                if (useLens) lens(16.dp.toPx(), 32.dp.toPx())
            },
            onDrawSurface = { drawRect(brush = look.fill) },
        )
        .border(look.rimWidth, look.rim, shape)
}

/** Records everything drawn under this modifier as the picture the dialogs look through (only while one is open). */
fun Modifier.recordBackdrop(backdrop: GlassBackdrop): Modifier = this.layerBackdrop(backdrop.backdrop)
