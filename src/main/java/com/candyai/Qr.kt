package com.candyai

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

object Qr {
    /** The QR modules of [text] with the highest error correction, so the round style below still scans. */
    fun encode(text: String): BitMatrix? = try {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.H,
            EncodeHintType.MARGIN to 0,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        )
        QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
    } catch (_: Exception) {
        null
    }

    /** Opens Google's scanner (no camera permission needed). Returns the text, or null if the person closed it. */
    suspend fun scan(ctx: android.content.Context): String? = suspendCancellableCoroutine { cont ->
        val opts = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        GmsBarcodeScanning.getClient(ctx, opts).startScan()
            .addOnSuccessListener { if (cont.isActive) cont.resume(it.rawValue) }
            .addOnCanceledListener { if (cont.isActive) cont.resume(null) }
            .addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
    }
}

/** A QR code drawn with round dots, ring-shaped corners and a deep blue-to-violet gradient (dark enough to scan well) on white. */
@Composable
fun QrView(text: String, size: Dp, modifier: Modifier = Modifier) {
    val bm = remember(text) { Qr.encode(text) } ?: return
    val n = bm.width
    Canvas(modifier.size(size).clip(RoundedCornerShape(20.dp)).background(Color.White).padding(10.dp)) {
        val quiet = 1.5f
        val cell = this.size.width / (n + quiet * 2)
        val brush = Brush.linearGradient(
            listOf(Color(0xFF1D4ED8), Color(0xFF7C3AED)),
            start = Offset(0f, 0f), end = Offset(this.size.width, this.size.height),
        )
        fun inFinder(x: Int, y: Int) = (x < 7 && y < 7) || (x >= n - 7 && y < 7) || (x < 7 && y >= n - 7)
        for (y in 0 until n) for (x in 0 until n) {
            if (inFinder(x, y) || !bm.get(x, y)) continue
            drawCircle(brush, radius = cell * 0.46f, center = Offset((x + 0.5f + quiet) * cell, (y + 0.5f + quiet) * cell))
        }
        // the three corners: a ring, a gap, and a solid centre
        for ((fx, fy) in listOf(0 to 0, n - 7 to 0, 0 to n - 7)) {
            val left = (fx + quiet) * cell
            val top = (fy + quiet) * cell
            val ring = cell * 0.5f
            drawRoundRect(
                brush, topLeft = Offset(left + ring, top + ring), size = Size(cell * 6f, cell * 6f),
                cornerRadius = CornerRadius(cell * 2f), style = Stroke(width = cell),
            )
            drawRoundRect(
                brush, topLeft = Offset(left + cell * 2f, top + cell * 2f), size = Size(cell * 3f, cell * 3f),
                cornerRadius = CornerRadius(cell * 1.1f),
            )
        }
    }
}
