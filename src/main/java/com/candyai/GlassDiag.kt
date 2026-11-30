package com.candyai

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay

/**
 * TEST BUILD ONLY: three panels over her face and a few lines of text, to see whether the real blur works on this phone.
 *  A: red, blur 50, no bend. If the picture behind it is NOT blurred, the blur itself is broken.
 *  B: the Liquid look (blur + bend). C: what the app draws for the current style.
 */
@Composable
fun GlassDiag() {
    val backdrop = LocalGlassBackdrop.current
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            tick++
        }
    }
    val shaderStatus = remember { lensShaderStatus() }
    val shape = RoundedCornerShape(24.dp)
    Box(Modifier.fillMaxSize().zIndex(9f)) {
        Column(
            Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 150.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row {
                if (backdrop != null) {
                    Box(
                        Modifier.width(150.dp).height(90.dp).backdropGlass(
                            backdrop, shape,
                            GlassLook(Brush.linearGradient(listOf(Color.Red.copy(alpha = 0.25f), Color.Red.copy(alpha = 0.25f))), Brush.linearGradient(listOf(Color.White, Color.White)), 1.dp, 50f, false, 1f),
                        ),
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier.width(150.dp).height(90.dp).backdropGlass(
                            backdrop, shape,
                            GlassLook(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.04f))), Brush.linearGradient(listOf(Color.White, Color.White)), 1.2.dp, 11f, true, 1.8f),
                        ),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.width(310.dp).height(90.dp).glassFill(shape))
            Spacer(Modifier.height(10.dp))
            Text(
                "tick=$tick sdk=${Build.VERSION.SDK_INT} style=${CandyGlass.current.key}\n" +
                    "backdrop=${if (backdrop == null) "NULL" else "ok"} ready=${backdrop?.ready} layer=${backdrop?.layer?.size}\n" +
                    "origin=${backdrop?.origin}\n" +
                    "lens shader: $shaderStatus",
                color = Color.White,
                fontSize = 11.sp,
                modifier = Modifier.background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(8.dp)).padding(8.dp),
            )
        }
    }
}
