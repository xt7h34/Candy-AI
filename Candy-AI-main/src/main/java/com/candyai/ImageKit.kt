package com.candyai

import android.Manifest
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.coroutines.resume

/** Saving and sharing the pictures Candy draws (and the SVG drawings she writes as artifacts). */
object ImageKit {
    private fun mimeOf(b: ByteArray): String = when {
        b.size > 3 && b[0] == 0x89.toByte() && b[1] == 'P'.code.toByte() -> "image/png"
        b.size > 3 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() -> "image/jpeg"
        b.size > 12 && b[8] == 'W'.code.toByte() && b[9] == 'E'.code.toByte() -> "image/webp"
        else -> "image/png"
    }

    private fun extOf(mime: String) = when (mime) { "image/jpeg" -> "jpg"; "image/webp" -> "webp"; else -> "png" }

    /** Android 10 and newer save to the gallery freely; older ones need the storage permission. */
    fun canSaveSilently(ctx: Context): Boolean =
        Build.VERSION.SDK_INT >= 29 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    /** Puts the picture in the gallery (Pictures/Candy). True when it worked. */
    suspend fun saveToGallery(ctx: Context, bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
        try {
            val mime = mimeOf(bytes)
            val name = "candy_${System.currentTimeMillis()}.${extOf(mime)}"
            if (Build.VERSION.SDK_INT >= 29) {
                val v = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, mime)
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Candy")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: return@withContext false
                val out = ctx.contentResolver.openOutputStream(uri) ?: return@withContext false
                out.use { it.write(bytes) }
                val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                ctx.contentResolver.update(uri, done, null, null)
                true
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Candy")
                dir.mkdirs()
                val f = File(dir, name)
                f.writeBytes(bytes)
                MediaScannerConnection.scanFile(ctx, arrayOf(f.absolutePath), arrayOf(mime), null)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    /** Opens the share sheet with the picture. */
    fun share(ctx: Context, bytes: ByteArray): Boolean = try {
        val mime = mimeOf(bytes)
        val dir = File(ctx.cacheDir, "share").apply {
            mkdirs()
            listFiles()?.forEach { it.delete() }
        }
        val f = File(dir, "candy_${System.currentTimeMillis()}.${extOf(mime)}")
        f.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", f)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
        true
    } catch (_: Exception) {
        false
    }

    /** What the visible SVG preview looks like, as PNG bytes, cropped to the drawing itself (null when it cannot be read). */
    suspend fun captureSvg(web: WebView): ByteArray? {
        val box = withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<String?> { cont ->
                try {
                    web.evaluateJavascript(
                        "(function(){var s=document.querySelector('svg');if(!s)return '';var r=s.getBoundingClientRect();return r.left+','+r.top+','+r.width+','+r.height;})()",
                    ) { cont.resume(it) }
                } catch (_: Exception) {
                    cont.resume(null)
                }
            }
        }
        val shot = withContext(Dispatchers.Main) {
            try {
                if (web.width <= 0 || web.height <= 0) null else {
                    val bmp = Bitmap.createBitmap(web.width, web.height, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    canvas.drawColor(android.graphics.Color.WHITE)
                    web.draw(canvas)
                    bmp
                }
            } catch (_: Exception) {
                null
            } catch (_: OutOfMemoryError) {
                null
            }
        } ?: return null
        return withContext(Dispatchers.Default) {
            try {
                var out = shot
                val parts = box?.trim('"')?.split(',')?.mapNotNull { it.toFloatOrNull() }
                if (parts != null && parts.size == 4 && parts[2] > 4f && parts[3] > 4f) {
                    val d = web.resources.displayMetrics.density
                    val x = (parts[0] * d).toInt().coerceIn(0, shot.width - 2)
                    val y = (parts[1] * d).toInt().coerceIn(0, shot.height - 2)
                    val w = (parts[2] * d).toInt().coerceIn(2, shot.width - x)
                    val h = (parts[3] * d).toInt().coerceIn(2, shot.height - y)
                    out = Bitmap.createBitmap(shot, x, y, w, h)
                }
                val bos = ByteArrayOutputStream()
                out.compress(Bitmap.CompressFormat.PNG, 100, bos)
                bos.toByteArray()
            } catch (_: Exception) {
                null
            }
        }
    }
}

/** Saves picture bytes to the gallery, asking for the storage permission first on Android 9 and older. Returns the function to call. */
@Composable
fun rememberGallerySaver(): (ByteArray) -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var waiting by remember { mutableStateOf<ByteArray?>(null) }
    fun run(bytes: ByteArray) {
        scope.launch {
            val ok = ImageKit.saveToGallery(ctx, bytes)
            Toast.makeText(ctx, if (ok) R.string.img_saved else R.string.img_save_fail, Toast.LENGTH_SHORT).show()
        }
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val b = waiting
        waiting = null
        if (b != null) {
            if (granted) run(b) else Toast.makeText(ctx, R.string.img_perm, Toast.LENGTH_LONG).show()
        }
    }
    return { bytes ->
        if (ImageKit.canSaveSilently(ctx)) run(bytes) else {
            waiting = bytes
            perm.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }
}

/** Screens that can show a picture full screen provide this; where it is missing, pictures are not tappable. */
val LocalOpenImage = compositionLocalOf<((AttRef) -> Unit)?> { null }

/** A picture full screen: pinch to zoom, double tap to reset, save to the gallery, share. Drawn inside the screen (no dialog window). */
@Composable
fun ImageViewerOverlay(att: AttRef, onClose: () -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val save = rememberGallerySaver()
    var bmp by remember(att.id) { mutableStateOf<ImageBitmap?>(att.thumb) }
    var scale by remember(att.id) { mutableFloatStateOf(1f) }
    var offset by remember(att.id) { mutableStateOf(Offset.Zero) }
    val canAct = att.id > 0
    LaunchedEffect(att.id) {
        if (att.id > 0) AttCache.load(att.id)?.let { bmp = it }
    }
    BackHandler { onClose() }

    fun bytesThen(block: (ByteArray) -> Unit) {
        scope.launch {
            val bytes = try { Api.attachmentBytes(att.id) } catch (_: Exception) { null }
            if (bytes == null) Toast.makeText(ctx, R.string.img_save_fail, Toast.LENGTH_SHORT).show() else block(bytes)
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.95f))
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        bmp?.let { img ->
            Image(
                bitmap = img,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(top = 72.dp, bottom = 120.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 5f)
                            offset = if (scale <= 1f) Offset.Zero else offset + pan
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { scale = 1f; offset = Offset.Zero })
                    },
            )
        }
        Box(
            Modifier.statusBarsPadding().padding(10.dp).size(48.dp).clip(CircleShape)
                .background(Color.White.copy(alpha = 0.16f)).clickable { onClose() }
                .align(Alignment.TopStart),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Close, stringResource(R.string.img_close), tint = Color.White) }

        if (canAct) {
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassButton(
                    onClick = { bytesThen { save(it) } },
                    colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta),
                    modifier = Modifier.weight(1f).height(52.dp),
                ) {
                    Icon(Icons.Rounded.Download, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.img_save))
                }
                OutlinedButton(
                    onClick = { bytesThen { if (!ImageKit.share(ctx, it)) Toast.makeText(ctx, R.string.img_save_fail, Toast.LENGTH_SHORT).show() } },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
                    modifier = Modifier.weight(1f).height(52.dp),
                ) {
                    Icon(Icons.Rounded.Share, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.img_share))
                }
            }
        }
    }
}

/** The small round save button on a picture Candy drew. */
@Composable
fun ImageSaveBadge(att: AttRef, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val save = rememberGallerySaver()
    Box(
        modifier.size(40.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).clickable {
            scope.launch {
                val bytes = try { Api.attachmentBytes(att.id) } catch (_: Exception) { null }
                if (bytes == null) Toast.makeText(ctx, R.string.img_save_fail, Toast.LENGTH_SHORT).show() else save(bytes)
            }
        },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.Download, stringResource(R.string.img_save), tint = Color.White, modifier = Modifier.size(22.dp)) }
}
