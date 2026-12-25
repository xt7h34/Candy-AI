package com.candyai

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.noties.jlatexmath.JLatexMathDrawable

/** An equation on its own line, drawn as in a book. One the renderer cannot read is shown as it was written. */
@Composable
internal fun MdMath(latex: String) {
    val density = LocalDensity.current
    val color = MaterialTheme.colorScheme.onSurface.toArgb()
    val px = with(density) { 19.sp.toPx() }
    val drawable = remember(latex, color, px) {
        try { JLatexMathDrawable.builder(latex).textSize(px).color(color).build() } catch (_: Throwable) { null }
    }
    if (drawable == null) {
        Text(latex, style = MaterialTheme.typography.bodyMedium)
        return
    }
    val w = with(density) { drawable.intrinsicWidth.toDp() }
    val h = with(density) { drawable.intrinsicHeight.toDp() }
    // a long equation scrolls sideways instead of being squeezed
    Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(w, h)) {
            drawable.setBounds(0, 0, drawable.intrinsicWidth, drawable.intrinsicHeight)
            drawIntoCanvas { drawable.draw(it.nativeCanvas) }
        }
    }
}
