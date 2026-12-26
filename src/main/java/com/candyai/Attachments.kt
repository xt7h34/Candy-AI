package com.candyai

import androidx.compose.foundation.border
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import kotlinx.coroutines.launch
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

/** One thing the person is about to send: a (shrunk) picture or the text of a file. */
class Pending(val kind: String, val mime: String, val name: String, val b64: String, val thumb: ImageBitmap?)

/** An attachment of a message already in the chat. [thumb] is set for what was just sent from this phone; otherwise it is loaded from the server by [id]. */
class AttRef(val id: Long, val kind: String, val name: String, val thumb: ImageBitmap? = null, val status: String = "")

object AttachKit {
    const val MAX_FILES = 10
    private const val MAX_SIDE = 1280
    private const val MAX_TEXT_BYTES = 2_000_000

    private fun displayName(ctx: Context, uri: Uri, fallback: String): String = try {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: fallback
    } catch (_: Exception) { fallback }

    /** Reads a picture, turns it upright, shrinks it to about 1280px and packs it as JPEG. */
    suspend fun fromImage(ctx: Context, uri: Uri): Pending? = withContext(Dispatchers.IO) {
        try {
            val cr = ctx.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE * 2) sample *= 2
            val decoded = cr.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@withContext null

            val degrees = try {
                cr.openInputStream(uri)?.use {
                    when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                } ?: 0f
            } catch (_: Exception) { 0f }

            val m = Matrix()
            if (degrees != 0f) m.postRotate(degrees)
            val scale = MAX_SIDE.toFloat() / max(decoded.width, decoded.height)
            if (scale < 1f) m.postScale(scale, scale)
            val bmp = if (m.isIdentity) decoded else Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)

            pack(bmp, "photo.jpg")
        } catch (_: Exception) {
            null
        }
    }

    /** Shrinks a bitmap (e.g. a circled part of the screen) to about 1280px and packs it as JPEG, ready to send. */
    suspend fun fromBitmap(bmp: Bitmap, name: String = "region.jpg"): Pending? = withContext(Dispatchers.Default) {
        try { pack(bmp, name) } catch (_: Exception) { null }
    }

    private fun pack(src: Bitmap, name: String): Pending? {
        val scale = MAX_SIDE.toFloat() / max(src.width, src.height)
        val bmp = if (scale < 1f) {
            Bitmap.createScaledBitmap(src, max(1, (src.width * scale).toInt()), max(1, (src.height * scale).toInt()), true)
        } else src
        var q = 82
        var bytes: ByteArray
        do {
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, q, out)
            bytes = out.toByteArray()
            q -= 15
        } while (bytes.size > 1_400_000 && q > 30)
        if (bytes.size > 1_450_000) return null
        val tw = 256
        val th = max(1, bmp.height * tw / max(1, bmp.width))
        val thumb = Bitmap.createScaledBitmap(bmp, tw, th, true).asImageBitmap()
        return Pending("image", "image/jpeg", name, Base64.encodeToString(bytes, Base64.NO_WRAP), thumb)
    }

    /** Reads a plain-text file (txt, md, csv, json, code...). Anything binary (PDF, Word...) is refused. */
    private const val MAX_DOC_BYTES = 50_000_000

    /** Any file (PDF, Word, Excel, PowerPoint, text...): it goes as it is and the server pulls the text out of it. */
    suspend fun fromDocument(ctx: Context, uri: Uri): Pending? = withContext(Dispatchers.IO) {
        try {
            val out = java.io.ByteArrayOutputStream()
            ctx.contentResolver.openInputStream(uri)?.use { s ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val r = s.read(buf)
                    if (r < 0) break
                    out.write(buf, 0, r)
                    if (out.size() > MAX_DOC_BYTES) return@withContext null
                }
            } ?: return@withContext null
            if (out.size() == 0) return@withContext null
            Pending("doc", ctx.contentResolver.getType(uri) ?: "application/octet-stream", displayName(ctx, uri, "file"), Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP), null)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fromText(ctx: Context, uri: Uri): Pending? = withContext(Dispatchers.IO) {
        try {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { s ->
                // read by hand: InputStream.readNBytes is missing on older Android versions
                val buf = ByteArray(MAX_TEXT_BYTES)
                var n = 0
                while (n < buf.size) {
                    val r = s.read(buf, n, buf.size - n)
                    if (r < 0) break
                    n += r
                }
                buf.copyOf(n)
            } ?: return@withContext null
            if (bytes.isEmpty() || bytes.any { it == 0.toByte() }) return@withContext null
            Pending("text", "text/plain", displayName(ctx, uri, "file.txt"), Base64.encodeToString(bytes, Base64.NO_WRAP), null)
        } catch (_: Exception) {
            null
        }
    }
}

/** Pictures of messages already sent, kept in memory so scrolling does not download them again. */
object AttCache {
    private val cache = LruCache<Long, ImageBitmap>(24)

    suspend fun load(id: Long): ImageBitmap? {
        if (id <= 0) return null
        cache.get(id)?.let { return it }
        val bytes = try { Api.attachmentBytes(id) } catch (_: Exception) { return null }
        val bmp = withContext(Dispatchers.Default) {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } ?: return null
        cache.put(id, bmp)
        return bmp
    }
}

/** What is waiting to be sent, above the message box. The x takes one away. */
@Composable
fun PendingStrip(list: List<Pending>, onRemove: (Pending) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (p in list) {
            Box {
                Box(Modifier.padding(top = 8.dp, end = 8.dp)) {
                    if (p.thumb != null) {
                        Image(p.thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.size(68.dp).clip(RoundedCornerShape(16.dp)))
                    } else {
                        // solid, so the message buttons behind the bar do not show through
                        Box(Modifier.height(68.dp).clip(RoundedCornerShape(16.dp)).background(cs.surfaceContainerHigh).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                            FileLabel(p.name, cs.onSurface)
                        }
                    }
                }
                Box(
                    Modifier.align(Alignment.TopEnd).size(24.dp).clip(CircleShape).background(cs.inverseSurface)
                        .clickable { onRemove(p) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.attach_remove), tint = cs.inverseOnSurface, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

private fun extensionOf(name: String) =
    name.substringAfterLast('.', "").lowercase().takeIf { e -> e.length in 1..5 && e.all { it.isLetterOrDigit() } } ?: "file"

/** The colour of a kind of file, or null for the kinds that wear the theme's. */
private fun kindColor(ext: String): Color? = when (ext) {
    "pdf" -> Color(0xFFD93A3A)
    "doc", "docx", "odt", "rtf" -> Color(0xFF2F6FDB)
    "xls", "xlsx", "csv", "ods" -> Color(0xFF23864A)
    "ppt", "pptx", "odp" -> Color(0xFFD96A12)
    "zip", "rar", "7z", "tar", "gz" -> Color(0xFFF2C230)
    "html", "htm", "css", "js", "ts", "json", "xml", "py", "kt", "java", "c", "cpp", "sql", "sh" -> Color(0xFF7C4DCC)
    else -> null
}

/** For the library: our own page icon in the colour of the file's kind. */
@Composable
internal fun FileIcon(name: String, size: androidx.compose.ui.unit.Dp) {
    EmojiIcon("📄", size, tint = kindColor(extensionOf(name)) ?: MaterialTheme.colorScheme.primary)
}

/** The square that says what kind of file it is, in that kind's colour; other kinds wear the theme's. */
@Composable
internal fun FileTile(name: String, size: androidx.compose.ui.unit.Dp) {
    val ext = extensionOf(name)
    val kind = kindColor(ext)
    val fill = kind ?: MaterialTheme.colorScheme.primaryContainer
    val ink = when {
        kind == null -> MaterialTheme.colorScheme.onPrimaryContainer
        ext in listOf("zip", "rar", "7z", "tar", "gz") -> Color(0xFF3A2A00) // dark letters on yellow
        else -> Color.White
    }
    Box(Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(fill), contentAlignment = Alignment.Center) {
        Text(ext.take(4).uppercase(), color = ink, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** A file as a tile with its type, then its name. */
@Composable
private fun FileLabel(name: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FileTile(name, 44.dp)
        Text(name.ifBlank { "file" }, color = color, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp))
    }
}

/** All the attachments of one message: two or more pictures sit in a grid of two columns. */
@Composable
fun AttachGroup(atts: List<AttRef>, large: Boolean = false) {
    val (pics, rest) = atts.partition { it.kind == "image" }
    for (a in rest) AttachView(a, large)
    if (pics.size < 2) {
        for (a in pics) AttachView(a, large)
    } else {
        Column(Modifier.width(248.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (row in pics.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                // a lone last picture takes the whole row
                for (a in row) AttachView(a, large, Modifier.weight(1f).height(if (row.size == 1) 150.dp else 122.dp))
            }
        }
    }
}

/** An attachment inside a message bubble: the picture, or the name of the file. */
@Composable
fun AttachView(a: AttRef, large: Boolean = false, cell: Modifier? = null) {
    // a video Candy made: a card that waits for it, then plays it
    if (a.kind == "video") { VideoCard(a); return }
    val cs = MaterialTheme.colorScheme
    if (a.kind != "image") {
        // a file Candy made opens with a tap (other attached files are only names)
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        Box(
            Modifier.clip(RoundedCornerShape(18.dp)).background(cs.surfaceContainerHigh).border(1.dp, cs.outlineVariant, RoundedCornerShape(18.dp))
                .then(if (a.kind == "file" && a.id > 0) Modifier.clickable { scope.launch { openMadeFile(ctx, a) } } else Modifier)
                .padding(8.dp),
        ) { FileLabel(a.name, cs.onSurface) }
    } else {
        val bmp by produceState<ImageBitmap?>(a.thumb, a.id) {
            if (value == null) value = AttCache.load(a.id)
        }
        // where the screen can show pictures full screen, a tap opens one; Candy's own pictures also get a save button
        val open = LocalOpenImage.current
        Box(
            (cell ?: Modifier.size(if (large) 250.dp else 150.dp)).clip(RoundedCornerShape(14.dp)).glassBg(RoundedCornerShape(14.dp), cs.surfaceContainerHighest)
                .then(if (open != null && bmp != null) Modifier.clickable { open(a) } else Modifier),
        ) {
            bmp?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            if (large && open != null && a.id > 0 && bmp != null) {
                ImageSaveBadge(a, Modifier.align(Alignment.BottomEnd).padding(6.dp))
            }
        }
    }
}

/** Downloads a file Candy made and hands it to an app that opens it, or to the share sheet (to save it somewhere). */
private suspend fun openMadeFile(ctx: android.content.Context, a: AttRef) {
    try {
        val bytes = Api.attachmentBytes(a.id)
        val dir = java.io.File(ctx.cacheDir, "share").apply { mkdirs() }
        val name = a.name.substringAfterLast('/').replace(Regex("[\\\\:*?\"<>|]"), "_").takeLast(80).ifBlank { "file" }
        val file = java.io.File(dir, name)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { file.writeBytes(bytes) }
        val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", file)
        val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"
        val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK
        try {
            ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(flags))
        } catch (_: android.content.ActivityNotFoundException) {
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType(mime)
                .putExtra(android.content.Intent.EXTRA_STREAM, uri).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = android.content.ClipData.newRawUri("", uri)
            ctx.startActivity(android.content.Intent.createChooser(send, null).addFlags(flags))
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        android.widget.Toast.makeText(ctx, R.string.file_open_fail, android.widget.Toast.LENGTH_SHORT).show()
    }
}
