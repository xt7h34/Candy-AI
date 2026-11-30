package com.candyai

import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Volatile
private var diag5Err: String = "not drawn yet"

/**
 * TEST BUILD ONLY. Five ways to get "the picture behind, blurred" into a small panel over her face.
 * 1: the copy of the picture, shifted 40px, NO effect (does the copy get drawn at all?)
 * 2: the way the app does it now (GraphicsLayer.renderEffect), red, blur 50
 * 3: Modifier.blur on the copy
 * 4: the bending shader through graphicsLayer { renderEffect }
 * 5: a raw android RenderNode with a blur effect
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
    val shape = RoundedCornerShape(20.dp)
    Box(Modifier.fillMaxSize().zIndex(9f)) {
        Column(
            Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 120.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (backdrop != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Diag1(backdrop, shape)
                    Diag2(backdrop, shape)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Diag3(backdrop, shape)
                    Diag4(backdrop, shape)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Diag5(backdrop, shape)
                }
            }
            Text(
                "tick=$tick sdk=${Build.VERSION.SDK_INT} style=${CandyGlass.current.key}\n" +
                    "backdrop=${if (backdrop == null) "NULL" else "ok"} ready=${backdrop?.ready} layer=${backdrop?.layer?.size}\n" +
                    "1 shifted copy | 2 current | 3 blur() | 4 shader | 5 RenderNode\n" +
                    "5: $diag5Err",
                color = Color.White,
                fontSize = 10.sp,
                modifier = Modifier.width(308.dp).background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(8.dp)).padding(6.dp),
            )
        }
    }
}

@Composable
private fun BoxScope.DiagLabel(t: String) {
    Text(
        t,
        color = Color.White,
        fontSize = 12.sp,
        modifier = Modifier.align(Alignment.TopStart).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 5.dp),
    )
}

@Composable
private fun Diag1(backdrop: GlassBackdrop, shape: Shape) {
    var pos by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.size(150.dp, 80.dp).clip(shape)
            .onGloballyPositioned { pos = it.positionInWindow() }
            .drawBehind {
                val rel = pos - backdrop.origin
                translate(-rel.x + 40f, -rel.y) { drawLayer(backdrop.layer) }
            }
            .border(1.dp, Color.White, shape),
    ) { DiagLabel("1") }
}

@Composable
private fun Diag2(backdrop: GlassBackdrop, shape: Shape) {
    val red = Brush.linearGradient(listOf(Color.Red.copy(alpha = 0.25f), Color.Red.copy(alpha = 0.25f)))
    val rim = Brush.linearGradient(listOf(Color.White, Color.White))
    Box(Modifier.size(150.dp, 80.dp).backdropGlass(backdrop, shape, GlassLook(red, rim, 1.dp, 50f, false, 1f))) { DiagLabel("2") }
}

@Composable
private fun Diag3(backdrop: GlassBackdrop, shape: Shape) {
    var pos by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.size(150.dp, 80.dp).clip(shape)
            .onGloballyPositioned { pos = it.positionInWindow() }
            .border(1.dp, Color.White, shape),
    ) {
        Box(
            Modifier.fillMaxSize()
                .blur(24.dp, BlurredEdgeTreatment.Unbounded)
                .drawBehind {
                    val rel = pos - backdrop.origin
                    translate(-rel.x, -rel.y) { drawLayer(backdrop.layer) }
                },
        )
        DiagLabel("3")
    }
}

@Composable
private fun Diag4(backdrop: GlassBackdrop, shape: Shape) {
    var pos by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val padDp = 40.dp
    val padPx = with(density) { padDp.roundToPx() }
    val wPx = with(density) { 150.dp.roundToPx() }
    val hPx = with(density) { 80.dp.roundToPx() }
    val eff = remember(wPx, hPx) {
        with(density) { diagLens(wPx, hPx, padPx, 20.dp.toPx(), 26.dp.toPx(), 39.dp.toPx(), 11.dp.toPx()) }
    }
    Box(
        Modifier.size(150.dp, 80.dp).clip(shape)
            .onGloballyPositioned { pos = it.positionInWindow() }
            .border(1.dp, Color.White, shape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.requiredSize(150.dp + padDp * 2, 80.dp + padDp * 2)
                .graphicsLayer { renderEffect = eff }
                .drawBehind {
                    val rel = pos - backdrop.origin
                    translate(padPx - rel.x, padPx - rel.y) { drawLayer(backdrop.layer) }
                },
        )
        DiagLabel(if (eff == null) "4 (no effect)" else "4")
    }
}

@Composable
private fun Diag5(backdrop: GlassBackdrop, shape: Shape) {
    var pos by remember { mutableStateOf(Offset.Zero) }
    val node: RenderNode? = remember { if (Build.VERSION.SDK_INT >= 31) RenderNode("diag5") else null }
    Box(
        Modifier.size(150.dp, 80.dp).clip(shape)
            .onGloballyPositioned { pos = it.positionInWindow() }
            .drawWithContent {
                val n = node
                if (n != null && Build.VERSION.SDK_INT >= 31) {
                    try {
                        val w = size.width.roundToInt()
                        val h = size.height.roundToInt()
                        val rel = pos - backdrop.origin
                        n.setPosition(0, 0, w, h)
                        val rc = n.beginRecording(w, h)
                        try {
                            val comp = androidx.compose.ui.graphics.Canvas(rc)
                            CanvasDrawScope().draw(this, layoutDirection, comp, size) {
                                translate(-rel.x, -rel.y) { drawLayer(backdrop.layer) }
                            }
                        } finally {
                            n.endRecording()
                        }
                        n.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(30f, 30f, Shader.TileMode.CLAMP))
                        drawIntoCanvas { it.nativeCanvas.drawRenderNode(n) }
                        diag5Err = "drawn OK"
                    } catch (t: Throwable) {
                        diag5Err = "FAILED: " + t.javaClass.simpleName + " " + (t.message ?: "").take(120)
                    }
                } else {
                    diag5Err = "needs sdk 31"
                }
                drawContent()
            }
            .border(1.dp, Color.White, shape),
    ) { DiagLabel("5") }
}
