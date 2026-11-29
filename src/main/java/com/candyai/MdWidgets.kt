package com.candyai

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The extra blocks Candy's replies can show on top of plain markdown: colour badges, callout boxes,
 * reminder cards, tick boxes and pictures. The parsing is in AiMarkdown.kt; the drawing is here.
 */

/** The seven badge colours: a bright one for the dark theme, a deeper one for the light theme. */
internal fun badgeTint(name: String, dark: Boolean): Color? = when (name) {
    "green" -> if (dark) Color(0xFF7EE0A0) else Color(0xFF1F7A45)
    "blue" -> if (dark) Color(0xFF7FB9E9) else Color(0xFF2A74B8)
    "yellow", "amber", "orange" -> if (dark) Color(0xFFFFD166) else Color(0xFF8A5E00)
    "red" -> if (dark) Color(0xFFFF8A8A) else Color(0xFFB3261E)
    "purple" -> if (dark) Color(0xFFBC96E6) else Color(0xFF6E3FB0)
    "pink" -> if (dark) Color(0xFFFF8FB1) else Color(0xFFB02F8A)
    "gray", "grey" -> if (dark) Color(0xFFC9B6DB) else Color(0xFF5B4B63)
    else -> null
}

/** A line made only of badges: small rounded pills. */
@Composable
internal fun MdBadges(items: List<MdBadge>, dark: Boolean) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (b in items) {
            val tint = badgeTint(b.color, dark) ?: badgeTint("gray", dark)!!
            Text(
                b.text,
                color = tint,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.16f))
                    .border(1.dp, tint.copy(alpha = 0.32f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 3.dp),
            )
        }
    }
}

/** A tinted box with an icon and a bold keyword: tip, warn, note or danger. */
@Composable
internal fun MdCallout(kind: String, dark: Boolean, body: AnnotatedString) {
    val cs = MaterialTheme.colorScheme
    val tint = badgeTint(
        when (kind) { "tip" -> "purple"; "warn" -> "yellow"; "danger" -> "red"; else -> "blue" },
        dark,
    )!!
    val icon = when (kind) {
        "tip" -> Icons.Rounded.Lightbulb
        "warn" -> Icons.Rounded.Warning
        "danger" -> Icons.Rounded.Error
        else -> Icons.Rounded.Info
    }
    val label = stringResource(
        when (kind) { "tip" -> R.string.md_tip; "warn" -> R.string.md_warn; "danger" -> R.string.md_danger; else -> R.string.md_note },
    )
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(tint.copy(alpha = 0.12f)).border(1.dp, tint.copy(alpha = 0.34f), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.padding(top = 2.dp).size(22.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = tint, fontWeight = FontWeight.Bold)) { append("$label: ") }
                append(body)
            },
            color = cs.onSurface,
            style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
            modifier = Modifier.weight(1f),
        )
    }
}

/** A tick box: green and ticked, or an empty outline. */
@Composable
internal fun MdCheckBox(on: Boolean, dark: Boolean) {
    val cs = MaterialTheme.colorScheme
    val green = badgeTint("green", dark)!!
    val shape = RoundedCornerShape(7.dp)
    Box(
        Modifier.padding(top = 2.dp).size(22.dp).clip(shape)
            .background(if (on) green else Color.Transparent)
            .border(2.dp, if (on) green else cs.onSurface.copy(alpha = 0.5f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (on) Icon(Icons.Rounded.Check, null, tint = if (dark) Color(0xFF1E0F2A) else Color.White, modifier = Modifier.size(15.dp))
    }
}

/** The thin bar and "2 of 5" under a list with tick boxes. */
@Composable
internal fun MdProgress(done: Int, total: Int, dark: Boolean) {
    val cs = MaterialTheme.colorScheme
    val green = badgeTint("green", dark)!!
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(cs.onSurface.copy(alpha = 0.16f))) {
            Box(Modifier.fillMaxWidth(if (total == 0) 0f else done.toFloat() / total).height(6.dp).clip(CircleShape).background(green))
        }
        Text(stringResource(R.string.md_progress, done, total), color = cs.onSurfaceVariant, fontSize = 12.sp)
    }
}

private fun askNotifications(ctx: Context) {
    if (android.os.Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
    ) {
        var c: Context = ctx
        while (c is ContextWrapper) {
            if (c is Activity) {
                ActivityCompat.requestPermissions(c, arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 77)
                break
            }
            c = c.baseContext
        }
    }
}

/**
 * A date and time from Candy's reply as a small card. "Remind me" saves a SugarNote with that reminder
 * (the same bell and alarm as any note), and the card then stays green and says it is set.
 */
@Composable
internal fun MdRemind(at: Long, title: String, dark: Boolean) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val key = "$at|$title"
    var done by remember(key) { mutableStateOf(Store.reminderDone(key)) }
    var busy by remember(key) { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val past = at <= now
    val tint = badgeTint(if (done) "green" else "yellow", dark)!!
    val whenText = remember(at) { SimpleDateFormat("EEEE d MMMM · h:mm a", Locale.getDefault()).format(Date(at)) }
    val days = ((at - now) / 86_400_000L).toInt()
    val rel = when {
        past -> stringResource(R.string.md_remind_past)
        days <= 0 -> stringResource(R.string.md_remind_today)
        else -> stringResource(R.string.md_remind_days, days)
    }
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(tint.copy(alpha = 0.10f)).border(1.dp, tint.copy(alpha = 0.32f), shape)
            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(painterResource(R.drawable.ic_bell), null, Modifier.size(26.dp))
        Column(Modifier.weight(1f)) {
            Text(whenText, color = cs.onSurface, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            Text("$title · $rel", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content))
        }
        if (done) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(end = 4.dp)) {
                Icon(Icons.Rounded.Check, null, tint = tint, modifier = Modifier.size(16.dp))
                Text(stringResource(R.string.md_remind_done), color = tint, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        } else if (!past) {
            Text(
                stringResource(R.string.md_remind_btn),
                color = if (dark) Color(0xFF1E0F2A) else Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(tint)
                    .clickable(enabled = !busy, role = Role.Button) {
                        busy = true
                        scope.launch {
                            try {
                                Api.createNote(title, 0, false, at)
                                try { Reminders.sync(ctx, Api.notes()) } catch (_: Exception) { }
                                Store.markReminderDone(key)
                                done = true
                                askNotifications(ctx)
                            } catch (_: Exception) {
                                Toast.makeText(ctx, R.string.md_remind_failed, Toast.LENGTH_SHORT).show()
                            }
                            busy = false
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
}

private val imageCache = android.util.LruCache<String, ImageBitmap>(8)

/** Downloads a picture from an https link: at most 6 MB, shrunk so it never needs more than about 1200 px of width. */
private suspend fun fetchImage(url: String): ImageBitmap? = withContext(Dispatchers.IO) {
    try {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 12000
        conn.setRequestProperty("User-Agent", "CandyAI")
        if (conn.responseCode != 200 || !(conn.contentType ?: "").startsWith("image/")) return@withContext null
        val out = java.io.ByteArrayOutputStream()
        conn.inputStream.use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > 6 * 1024 * 1024) return@withContext null
            }
        }
        val bytes = out.toByteArray()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 1200) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}

/** ![alt](https://...) on its own line: the picture with its description under it. */
@Composable
internal fun MdImage(alt: String, url: String) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    var failed by remember(url) { mutableStateOf(false) }
    val bmp by produceState<ImageBitmap?>(imageCache.get(url), url) {
        if (value == null) {
            val got = fetchImage(url)
            if (got == null) failed = true else { imageCache.put(url, got); value = got }
        }
    }
    Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, cs.onSurface.copy(alpha = 0.18f), shape)) {
        val b = bmp
        if (b != null) {
            Image(b, alt.ifBlank { null }, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
        } else {
            Box(Modifier.fillMaxWidth().height(120.dp).background(cs.onSurface.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(if (failed) R.string.md_image_failed else R.string.md_image_loading),
                    color = cs.onSurfaceVariant, fontSize = 13.sp,
                )
            }
        }
        if (alt.isNotBlank()) {
            Text(alt, color = cs.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
        }
    }
}
