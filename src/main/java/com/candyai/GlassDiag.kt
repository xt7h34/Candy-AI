package com.candyai

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

/**
 * TEST BUILD ONLY. The same colourful picture with big text, twice, each with a glass pill in the middle:
 *  A: the Kyant "backdrop" library (blur + vibrancy + lens)
 *  B: the app's own glass (Liquid look)
 * Both sit on a plain scene made here, not on the app's own background, so the result says whether the glass works on this phone at all.
 */
@Composable
fun GlassDiag() {
    val kyant = rememberLayerBackdrop()
    val mine = rememberGlassBackdrop()
    val white = Brush.linearGradient(listOf(Color.White, Color.White))
    val liquid = GlassLook(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.04f))), white, 1.2.dp, 11f, true, 1.8f)
    Box(Modifier.fillMaxSize().zIndex(9f)) {
        Column(
            Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 110.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("A: Kyant library", color = Color.White, fontSize = 12.sp, modifier = Modifier.background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 6.dp))
            Box(Modifier.size(308.dp, 120.dp).clip(RoundedCornerShape(12.dp))) {
                Box(Modifier.fillMaxSize().layerBackdrop(kyant)) { DiagScene() }
                Box(
                    Modifier.align(Alignment.Center).size(220.dp, 56.dp).drawBackdrop(
                        backdrop = kyant,
                        shape = { RoundedCornerShape(28.dp) },
                        effects = {
                            vibrancy()
                            blur(4.dp.toPx())
                            lens(16.dp.toPx(), 32.dp.toPx())
                        },
                        onDrawSurface = { drawRect(Color.White.copy(alpha = 0.10f)) },
                    ),
                )
            }
            Text("B: the app's own glass", color = Color.White, fontSize = 12.sp, modifier = Modifier.background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 6.dp))
            Box(Modifier.size(308.dp, 120.dp).clip(RoundedCornerShape(12.dp))) {
                Box(Modifier.fillMaxSize().glassSource(mine)) { DiagScene() }
                Box(Modifier.align(Alignment.Center).size(220.dp, 56.dp).backdropGlass(mine, RoundedCornerShape(28.dp), liquid))
            }
            Text(
                "sdk=${Build.VERSION.SDK_INT} style=${CandyGlass.current.key} (B needs a glass style, not solid)",
                color = Color.White,
                fontSize = 10.sp,
                modifier = Modifier.width(308.dp).background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(8.dp)).padding(6.dp),
            )
        }
    }
}

@Composable
private fun DiagScene() {
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize()) {
            listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color(0xFF3060FF), Color.Magenta).forEach {
                Box(Modifier.weight(1f).fillMaxHeight().background(it))
            }
        }
        Text("Candy 123 ABC xyz", color = Color.Black, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
    }
}
