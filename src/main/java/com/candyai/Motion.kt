package com.candyai

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.unit.dp

/** A light that runs along the frame, for "she is writing". */
@Composable
fun Modifier.shimmerFrame(shape: Shape): Modifier {
    val x by rememberInfiniteTransition(label = "shimmer").animateFloat(
        0f, 1200f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart), label = "x",
    )
    val colors = NewLook.colors()
    val run = colors + Color.White + colors.first()
    return this.border(2.dp, Brush.linearGradient(run, Offset(x, 0f), Offset(x + 600f, 200f), TileMode.Mirror), shape)
}
