package com.candyai

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The photos on the phone, read from MediaStore (newest first), for the picker inside the app.
 * [access]: 0 = no permission, 1 = only the photos the person chose (Android 14+), 2 = all photos.
 */
internal object PhotoStore {
    class Item(val id: Long, val uri: Uri)

    private val thumbs = LruCache<Long, ImageBitmap>(160)

    fun access(ctx: Context): Int {
        fun granted(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
        return when {
            Build.VERSION.SDK_INT >= 33 -> when {
                granted(Manifest.permission.READ_MEDIA_IMAGES) -> 2
                Build.VERSION.SDK_INT >= 34 && granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> 1
                else -> 0
            }
            granted(Manifest.permission.READ_EXTERNAL_STORAGE) -> 2
            else -> 0
        }
    }

    fun permissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    suspend fun recent(ctx: Context, max: Int = 150): List<Item> = withContext(Dispatchers.IO) {
        val out = ArrayList<Item>()
        try {
            ctx.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media._ID),
                null, null,
                MediaStore.Images.Media.DATE_ADDED + " DESC",
            )?.use { c ->
                val col = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                while (c.moveToNext() && out.size < max) {
                    val id = c.getLong(col)
                    out.add(Item(id, ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)))
                }
            }
        } catch (_: Exception) { }
        out
    }

    suspend fun thumb(ctx: Context, item: Item): ImageBitmap? {
        thumbs.get(item.id)?.let { return it }
        val bmp: Bitmap? = withContext(Dispatchers.IO) {
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    ctx.contentResolver.loadThumbnail(item.uri, Size(320, 320), null)
                } else {
                    val o = BitmapFactory.Options().apply { inSampleSize = 4 }
                    ctx.contentResolver.openInputStream(item.uri)?.use { BitmapFactory.decodeStream(it, null, o) }
                }
            } catch (_: Exception) { null }
        }
        val img = bmp?.asImageBitmap() ?: return null
        thumbs.put(item.id, img)
        return img
    }
}

/**
 * The "+" sheet of the chat: big buttons (camera, photos, files, and on some screens "look at my screen") and under them the newest
 * photos of the phone, picked right here (several at once). [onPhotos] is null on screens that still use the phone's own picker
 * for pictures: there the sheet is only the buttons, and "photos" opens that picker through [onGallery].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onFile: () -> Unit,
    onScreen: (() -> Unit)? = null,
    onCircle: (() -> Unit)? = null,
    onPhotos: ((List<Uri>) -> Unit)? = null,
    room: Int = AttachKit.MAX_FILES,
    deep: Boolean = false,
    onDeep: ((Boolean) -> Unit)? = null,
    search: Boolean = true,
    onSearch: ((Boolean) -> Unit)? = null,
    research: Boolean = false,
    onResearch: ((Boolean) -> Unit)? = null,
) {
    if (!expanded) return
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = false)

    var access by remember { mutableIntStateOf(PhotoStore.access(ctx)) }
    var photos by remember { mutableStateOf<List<PhotoStore.Item>>(emptyList()) }
    val picked = remember { mutableStateListOf<Long>() }
    val inApp = onPhotos != null

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        access = PhotoStore.access(ctx)
    }
    LaunchedEffect(access, inApp) {
        if (inApp && access > 0) photos = PhotoStore.recent(ctx)
    }

    fun close() = scope.launch { state.hide() }.invokeOnCompletion { onDismiss() }
    fun confirm() {
        val uris = photos.filter { it.id in picked }.map { it.uri }
        close()
        if (uris.isNotEmpty()) onPhotos?.invoke(uris)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        shape = sheetShape,
        containerColor = glassContainer(cs.surfaceContainerHigh),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        modifier = Modifier.glassDialog(sheetShape),
    ) {
        Box(Modifier.fillMaxWidth()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = if (picked.isNotEmpty()) 84.dp else 24.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // the title and the close button
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(CandyDims.tap).clip(CircleShape).clickable { close() },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Close, stringResource(R.string.attach_close), tint = cs.onSurface) }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(if (inApp) R.string.attach_all_photos else R.string.attach),
                            color = cs.onSurface, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                        )
                    }
                }
                // the big buttons
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionTile(Icons.Rounded.CameraAlt, stringResource(R.string.attach_camera), Modifier.weight(1f)) { close(); onCamera() }
                        if (!inApp) ActionTile(Icons.Rounded.PhotoLibrary, stringResource(R.string.attach_photos), Modifier.weight(1f)) { close(); onGallery() }
                        ActionTile(Icons.Rounded.AttachFile, stringResource(R.string.attach_files), Modifier.weight(1f)) { close(); onFile() }
                        if (onCircle != null) ActionTile(Icons.Rounded.Gesture, stringResource(R.string.see_circle), Modifier.weight(1f)) { close(); onCircle() }
                        if (onScreen != null) ActionTile(Icons.Rounded.Fullscreen, stringResource(R.string.see_screenshot), Modifier.weight(1f)) { close(); onScreen() }
                    }
                }
                if (onDeep != null || onSearch != null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                            if (onDeep != null) OptRow(stringResource(R.string.opt_deep), deep, onDeep)
                            if (onResearch != null) OptRow(stringResource(R.string.opt_research), research, onResearch)
                            if (onSearch != null) OptRow(stringResource(R.string.opt_search), search, onSearch)
                        }
                    }
                }
                if (inApp) {
                    if (access < 2) {
                        // no permission yet, or only the photos the person chose: the way to give more, and the phone's own picker
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            AccessCard(
                                partial = access == 1,
                                onAllow = { permLauncher.launch(PhotoStore.permissions()) },
                                onOther = { close(); onGallery() },
                            )
                        }
                    }
                    items(photos, key = { it.id }) { p ->
                        val n = picked.indexOf(p.id)
                        PhotoCell(p, selected = n >= 0, number = n + 1) {
                            if (n >= 0) picked.remove(p.id) else if (picked.size < room) picked.add(p.id)
                        }
                    }
                }
            }
            if (picked.isNotEmpty()) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                    GlassButton(
                        onClick = { confirm() },
                        modifier = Modifier.fillMaxWidth().height(CandyDims.tapLarge),
                        shape = RoundedCornerShape(24.dp),
                    ) { Text(stringResource(R.string.attach_add_n, picked.size), fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun OptRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = CandyDims.tap).clickable { onChange(!on) }.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        androidx.compose.material3.Switch(checked = on, onCheckedChange = null)
    }
}

@Composable
private fun ActionTile(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    GlassSurface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surfaceContainerHighest,
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = modifier.clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(cs.primary.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = cs.primary, modifier = Modifier.size(24.dp))
            }
            Text(label, color = cs.onSurface, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun AccessCard(partial: Boolean, onAllow: () -> Unit, onOther: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    GlassSurface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surfaceContainerHighest,
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(if (partial) R.string.attach_partial_hint else R.string.attach_allow_hint),
                color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onAllow) { Text(stringResource(if (partial) R.string.attach_allow_all else R.string.attach_allow)) }
                TextButton(onClick = onOther) { Text(stringResource(R.string.attach_pick_other)) }
            }
        }
    }
}

@Composable
private fun PhotoCell(item: PhotoStore.Item, selected: Boolean, number: Int, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val bmp by produceState<ImageBitmap?>(null, item.id) { value = PhotoStore.thumb(ctx, item) }
    Box(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp))
            .background(cs.surfaceContainerHighest)
            .clickable(onClick = onClick),
    ) {
        bmp?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (selected) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
        Box(
            Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp).clip(CircleShape)
                .then(if (selected) Modifier.background(cs.primary) else Modifier.background(Color.Black.copy(alpha = 0.25f)).border(1.5.dp, Color.White, CircleShape)),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Text(number.toString(), color = cs.onPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}
