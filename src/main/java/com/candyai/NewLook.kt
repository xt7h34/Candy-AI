package com.candyai

import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val SunsetLight = CandyColors(Color(0xFFFBE3D3), Color(0xFFFFF0E6), Color(0xFF2A1A24), Color(0xFF4F3B44), Color(0xFFE8622F), Color(0xFF2A1A24), Color(0xFFB84A22), Color(0xFFFFFFFF), Color(0xFFF1C3A8), Color(0xFFB84A22), Color(0xFFFFFFFF), card = Color(0xFFFFF6F0))
val SunsetDark = CandyColors(Color(0xFF2F3050), Color(0xFF463755), Color(0xFFF8EFF5), Color(0xFFDCCDD9), Color(0xFFFFA657), Color(0xFF2A1A24), Color(0xFFFFA657), Color(0xFF2A1A24), Color(0xFF715677), Color(0xFFFFA657), Color(0xFF2A1A24), card = Color(0xFF4C3A58))
val PearlLight = CandyColors(Color(0xFFFDFBFC), Color(0xFFF4F1F8), Color(0xFF2A1A24), Color(0xFF655862), Color(0xFFE8622F), Color(0xFF2A1A24), Color(0xFF5B62B8), Color(0xFFFFFFFF), Color(0xFFE6DEEA), Color(0xFF5B62B8), Color(0xFFFFFFFF), card = Color(0xFFFFFFFF))
val PearlDark = CandyColors(Color(0xFF15111B), Color(0xFF231D2C), Color(0xFFF6EEF4), Color(0xFFC9BDC9), Color(0xFFFF9A55), Color(0xFF2A1A24), Color(0xFF8FB4F0), Color(0xFF15111B), Color(0xFF3D3348), Color(0xFF8FB4F0), Color(0xFF15111B), card = Color(0xFF2A2334))

object NewLook {
    val on: Boolean get() = ThemeMode.palette == "sunset" || ThemeMode.palette == "pearl"
    private fun colors() = when (ThemeMode.palette) {
        "matcha" -> listOf(Color(0xFF26A69A), Color(0xFF8BC34A), Color(0xFFD4C93F))
        "sky" -> listOf(Color(0xFF4FD0F5), Color(0xFF5C8DF6), Color(0xFF9B7BF0))
        "sunset", "pearl" -> listOf(Color(0xFF4FD0F5), Color(0xFFFFB04D), Color(0xFFF4501E))
        else -> listOf(Color(0xFFBC96E6), Color(0xFFE0568A), Color(0xFFFFB84D))
    }

    fun border() = BorderStroke(1.5.dp, Brush.horizontalGradient(colors()))

    /** The "Concise" pill of the reference: a soft wash of the palette inside, a faint glow and a gradient outline. */
    fun Modifier.concise(shape: Shape): Modifier = this
        .background(Brush.horizontalGradient(colors().map { it.copy(alpha = 0.22f) }), shape)
        .border(BorderStroke(5.dp, Brush.horizontalGradient(colors().map { it.copy(alpha = 0.22f) })), shape)
        .border(border(), shape)
}

/** The screen behind the chat in the two new palettes. */
@Composable
fun NewLookBg(plain: Color) {
    val dark = rememberDark()
    val m = when (ThemeMode.palette) {
        "sunset" -> Modifier.background(Brush.verticalGradient(
            if (dark) listOf(Color(0xFF9C3F2C), Color(0xFF8A4A3C), Color(0xFF5A3F66), Color(0xFF2F4468), Color(0xFF2A2F45))
            else listOf(Color(0xFFFF8A55), Color(0xFFFFA657), Color(0xFFC98DA6), Color(0xFF93B4D2), Color(0xFFD3D6DE))))
        "pearl" -> Modifier.background(plain).drawBehind {
            fun glow(c: Long, x: Float, y: Float, r: Float) {
                val at = Offset(size.width * x, size.height * y)
                drawCircle(Brush.radialGradient(listOf(Color(c), Color.Transparent), at, size.width * r), size.width * r, at)
            }
            glow(if (dark) 0xFF4A2A1C else 0xFFFFC78F, 0f, 0f, 0.9f)
            glow(if (dark) 0xFF4A1F22 else 0xFFFF9A8C, 1f, 0f, 0.8f)
            glow(if (dark) 0xFF1D2C4D else 0xFFB7D0FF, 0f, 1f, 1f)
            glow(if (dark) 0x6663C7F2 else 0x9963C7F2, 0.3f, 0.3f, 0.5f)
            glow(if (dark) 0x66FF9A45 else 0x99FFB257, 0.72f, 0.38f, 0.5f)
        }
        else -> Modifier.background(plain)
    }
    Box(Modifier.fillMaxSize().then(m))
}
