package com.candyai

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Where a video is: waiting for the server to make it, ready to play from [file], or failed ([offline] = the server could not be reached). */
private class VideoState(val phase: String, val file: File? = null)

object VideoKit {
    private fun cacheFile(ctx: Context, id: Long) = File(File(ctx.cacheDir, "videos").apply { mkdirs() }, "candy_$id.mp4")

    fun cached(ctx: Context, id: Long): File? = cacheFile(ctx, id).takeIf { it.exists() && it.length() > 0 }

    /** Downloads the finished video once; later it plays from the phone. Null when it did not work. */
    suspend fun download(ctx: Context, id: Long): File? {
        cached(ctx, id)?.let { return it }
        val bytes = try { Api.videoBytes(id) } catch (_: Exception) { return null }
        if (bytes.isEmpty()) return null
        return withContext(Dispatchers.IO) {
            try {
                val f = cacheFile(ctx, id)
                val tmp = File(f.parentFile, f.name + ".part")
                tmp.writeBytes(bytes)
                if (tmp.renameTo(f)) f else null
            } catch (_: Exception) {
                null
            }
        }
    }

    /** Puts the video in the gallery (Movies/Candy). Only Android 10 and newer; true when it worked. */
    suspend fun saveToGallery(ctx: Context, f: File): Boolean = withContext(Dispatchers.IO) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                val v = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, "candy_${System.currentTimeMillis()}.mp4")
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Candy")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val uri = ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v) ?: return@withContext false
                val out = ctx.contentResolver.openOutputStream(uri) ?: return@withContext false
                out.use { o -> f.inputStream().use { it.copyTo(o) } }
                val done = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                ctx.contentResolver.update(uri, done, null, null)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }
}

/** A video Candy made. Shows a waiting card while the server prepares it (it takes minutes), then a player: tap to play or pause. */
@Composable
fun VideoCard(a: AttRef) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    var retry by remember { mutableIntStateOf(0) }

    val state by produceState(VideoState(if (a.status == "failed") "failed" else "wait"), a.id, retry) {
        if (a.id <= 0) { value = VideoState("failed"); return@produceState }
        VideoKit.cached(ctx, a.id)?.let { value = VideoState("ready", it); return@produceState }
        value = VideoState("wait")
        var misses = 0
        while (true) {
            val st = try { Api.videoStatus(a.id).first } catch (_: Exception) { null }
            if (st == null) {
                misses++
                if (misses > 30) { value = VideoState("offline"); return@produceState }
            } else {
                misses = 0
                if (st == "done") {
                    val f = VideoKit.download(ctx, a.id)
                    value = if (f != null) VideoState("ready", f) else VideoState("offline")
                    return@produceState
                }
                if (st == "failed") { value = VideoState("failed"); return@produceState }
            }
            delay(4000)
        }
    }

    val shape = RoundedCornerShape(14.dp)
    val boxMod = Modifier.fillMaxWidth().widthIn(max = 280.dp).aspectRatio(16f / 9f).clip(shape)

    val file = state.file
    if (state.phase == "ready" && file != null) {
        var playing by remember { mutableStateOf(false) }
        var view by remember { mutableStateOf<VideoView?>(null) }
        val scope = rememberCoroutineScope()
        DisposableEffect(file) { onDispose { view?.stopPlayback() } }
        Box(boxMod.background(Color.Black)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { c ->
                    VideoView(c).apply {
                        setVideoURI(Uri.fromFile(file))
                        setOnPreparedListener { mp ->
                            mp.isLooping = true
                            seekTo(1)   // shows the first frame before it is played
                        }
                        view = this
                    }
                },
            )
            // a layer above the player takes the taps (a VideoView on its own swallows them)
            Box(
                Modifier.fillMaxSize().clickable {
                    val v = view ?: return@clickable
                    if (v.isPlaying) { v.pause(); playing = false } else { v.start(); playing = true }
                },
                contentAlignment = Alignment.Center,
            ) {
                if (!playing) {
                    Box(Modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= 29) {
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(6.dp).size(32.dp).clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable {
                            scope.launch {
                                val ok = VideoKit.saveToGallery(ctx, file)
                                Toast.makeText(ctx, if (ok) R.string.video_saved else R.string.video_save_fail, Toast.LENGTH_SHORT).show()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Download, stringResource(R.string.save), tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }
    } else {
        val waiting = state.phase == "wait"
        Box(
            boxMod.background(cs.surfaceContainerHighest)
                .then(if (state.phase == "offline") Modifier.clickable { retry++ } else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (waiting) CircularProgressIndicator(Modifier.size(28.dp), color = cs.primary, strokeWidth = 3.dp)
                else Icon(Icons.Rounded.Movie, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(28.dp))
                Text(
                    stringResource(
                        when (state.phase) {
                            "wait" -> R.string.video_wait
                            "offline" -> R.string.video_offline
                            else -> R.string.video_failed
                        },
                    ),
                    color = cs.onSurfaceVariant,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
