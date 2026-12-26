package com.candyai

import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.getValue
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Every file the person uploaded and every file Candy made, in one place. */
@Composable
fun LibraryScreen(onBack: () -> Unit, onOpenChat: (String) -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var files by remember { mutableStateOf<List<LibFile>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableIntStateOf(0) }   // 0 all, 1 mine, 2 Candy's, 3 images
    var opening by remember { mutableStateOf<String?>(null) }

    BackHandler { onBack() }

    LaunchedEffect(reload, query) {
        kotlinx.coroutines.delay(if (query.isEmpty()) 0L else 350L)
        try {
            files = Api.library(query)
            error = null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            error = errorMessage(ctx, e)
        }
    }

    // files of locked chats stay behind the lock
    val shown = files?.filter { f ->
        !ChatLock.locked(f.conversationId) && when (filter) {
            1 -> !f.fromCandy
            2 -> f.fromCandy
            3 -> f.kind == "image"
            else -> true
        }
    }

    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(title = stringResource(R.string.library), onBack = onBack)
        SearchField(query, { query = it }, stringResource(R.string.library_search), Modifier.padding(horizontal = 16.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(R.string.library_all, R.string.library_mine, R.string.library_candy, R.string.library_images).forEachIndexed { i, label ->
                FilterChip(selected = filter == i, onClick = { filter = i }, label = { Text(stringResource(label)) })
            }
        }
        error?.let {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(it, color = c.userBubble, fontSize = 13.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { reload++ }) { Text(stringResource(R.string.retry), color = c.userBubble) }
            }
        }
        when {
            shown == null -> {
                if (error == null) Box(Modifier.fillMaxSize()) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp), color = c.accent, strokeWidth = 3.dp)
                }
            }
            shown.isEmpty() -> Text(stringResource(R.string.library_empty), color = c.subtext, fontSize = 14.sp, modifier = Modifier.padding(24.dp))
            else -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                items(shown, key = { it.source + it.id }) { f ->
                    val key = f.source + f.id
                    GlassSurface(
                        shape = RoundedCornerShape(12.dp), color = c.surface,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    ) {
                        Row(
                            Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = opening == null) {
                                opening = key
                                scope.launch {
                                    openLibFile(ctx, f)
                                    opening = null
                                }
                            }.padding(start = 14.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (f.kind == "image") LibThumb(f)
                            else if (f.kind == "video") EmojiIcon(if (f.kind == "image") "🖼️" else "🎬", 40.dp)
                            else FileIcon(f.name, 40.dp)
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 10.dp)) {
                                Text(
                                    if (f.name == "candy-gen") stringResource(R.string.library_drawing) else f.name.ifBlank { "file" },
                                    color = c.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(textDirection = TextDirection.Content),
                                )
                                Text(
                                    listOf(libSize(f.size), f.chat).filter { it.isNotBlank() }.joinToString(" · "),
                                    color = c.subtext, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (opening == key) CircularProgressIndicator(Modifier.size(18.dp), color = c.accent, strokeWidth = 2.dp)
                            if (f.conversationId.isNotEmpty()) TextButton(onClick = { onOpenChat(f.conversationId) }) {
                                Text(stringResource(R.string.library_open_chat), color = c.subtext, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun libSize(bytes: Long): String =
    if (bytes >= 1_000_000) String.format(java.util.Locale.US, "%.1f MB", bytes / 1_000_000.0) else "${(bytes / 1000).coerceAtLeast(1)} KB"

/** Downloads the file and hands it to an app that opens it, or to the share sheet. */
private suspend fun openLibFile(ctx: Context, f: LibFile) {
    try {
        val bytes = when {
            f.source == "project" -> Api.projectFileBytes(f.id)
            f.kind == "video" -> Api.videoBytes(f.id)
            else -> Api.attachmentBytes(f.id)
        }
        var name = f.name.substringAfterLast('/').replace(Regex("[\\\\:*?\"<>|]"), "_").takeLast(80).ifBlank { "file" }
        val ext = name.substringAfterLast('.', "").lowercase()
        if (f.name == "candy-gen") name = "candy-${f.id}." + (MimeTypeMap.getSingleton().getExtensionFromMimeType(f.mime) ?: "png")
        else if (f.kind == "video" && ext != "mp4") name += ".mp4"
        // documents are kept as their extracted text, so they open as text
        else if (f.mime == "text/plain" && ext in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "epub", "zip", "mp3", "m4a", "mp4", "")) name += ".txt"
        val dir = java.io.File(ctx.cacheDir, "share").apply { mkdirs() }
        val file = java.io.File(dir, name)
        withContext(Dispatchers.IO) { file.writeBytes(bytes) }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", file)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(flags))
        } catch (_: android.content.ActivityNotFoundException) {
            val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri("", uri)
            ctx.startActivity(Intent.createChooser(send, null).addFlags(flags))
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        Toast.makeText(ctx, R.string.file_open_fail, Toast.LENGTH_SHORT).show()
    }
}

private val thumbs = android.util.LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(60)

/** A small picture of the image itself, so files with the same name can be told apart. */
@androidx.compose.runtime.Composable
private fun LibThumb(f: LibFile) {
    val key = f.source + f.id
    val picture by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(thumbs.get(key), key) {
        if (value == null) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val bytes = if (f.source == "project") Api.projectFileBytes(f.id) else Api.attachmentBytes(f.id)
                val size = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
                var sample = 1
                while (minOf(size.outWidth, size.outHeight) / (sample * 2) >= 128) sample *= 2
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }.getOrNull()
        }?.also { thumbs.put(key, it) }
    }
    val shown = picture
    if (shown == null) EmojiIcon("🖼️", 40.dp)
    else androidx.compose.foundation.Image(shown, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = androidx.compose.ui.Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
}
