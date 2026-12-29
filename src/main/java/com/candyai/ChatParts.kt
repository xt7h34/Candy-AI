package com.candyai

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.foundation.layout.statusBarsPadding
import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.text.format.DateUtils
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal fun aiDayLabel(ctx: Context, t: Long): String = when {
    DateUtils.isToday(t) -> ctx.getString(R.string.chat_today)
    DateUtils.isToday(t + DateUtils.DAY_IN_MILLIS) -> ctx.getString(R.string.chat_yesterday)
    else -> DateUtils.formatDateTime(ctx, t, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR)
}

internal fun sameDay(a: Long, b: Long): Boolean {
    val day = DateUtils.DAY_IN_MILLIS
    val tz = java.util.TimeZone.getDefault()
    return (a + tz.getOffset(a)) / day == (b + tz.getOffset(b)) / day
}


@Composable
internal fun AiTypingBubble(label: String, since: Long = 0L, thought: String = "") {
    // seconds since the message was sent (0 = no counter, e.g. while listening)
    var secs by remember(since) { mutableStateOf(0L) }
    LaunchedEffect(since) {
        while (since > 0L) {
            secs = (android.os.SystemClock.elapsedRealtime() - since) / 1000
            delay(1000)
        }
    }
    val unit = if (label.any { it in '\u0600'..'\u06FF' }) "ث" else "s"
    val shown = if (since > 0L) "$label · $secs $unit" else label
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start, verticalAlignment = Alignment.Bottom) {
        AiAvatar(32.dp)
        Spacer(Modifier.size(8.dp))
        GlassSurface(
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 6.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (Regex("بحث|بدوّ?ر|search", RegexOption.IGNORE_CASE).containsMatchIn(thought)) SpinningGlobe(22.dp) else TypingDots()
                Column(Modifier.weight(1f, fill = false)) {
                    Text(shown, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (thought.isNotBlank()) Text(
                        thought, maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The globe, rocking while she looks things up on the web. */
@Composable
internal fun SpinningGlobe(size: Dp) {
    val tilt by rememberInfiniteTransition(label = "globe").animateFloat(
        -14f, 14f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "tilt",
    )
    Image(painterResource(R.drawable.ic_globe), contentDescription = null, modifier = Modifier.size(size).graphicsLayer { rotationZ = tilt })
}

/** What Candy is doing right now, next to the menu button. Screen readers announce it when it changes. */
@Composable
internal fun StatusChip(pose: StagePose) {
    val cs = MaterialTheme.colorScheme
    val candy = LocalCandy.current
    val text = stringResource(
        when (pose) {
            StagePose.Idle -> R.string.ai_status_idle
            StagePose.Listening -> R.string.ai_status_listen
            StagePose.Thinking -> R.string.ai_status_think
            StagePose.Searching -> R.string.ai_status_search
            StagePose.Success -> R.string.ai_status_done
            StagePose.Sorry -> R.string.ai_status_sorry
        },
    )
    val dot = when (pose) {
        StagePose.Idle, StagePose.Success -> Color(0xFF2E9E5B)
        StagePose.Sorry -> cs.error
        else -> candy.cta
    }
    GlassSurface(
        shape = CircleShape,
        color = cs.background.copy(alpha = 0.88f),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
            Text(text, color = cs.onBackground, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

/** Three dots that fade in turn while Candy writes. Still (not animated) when the phone has animations switched off. */
@Composable
private fun TypingDots() {
    val dot = LocalCandy.current.cta
    val animate = remember { android.animation.ValueAnimator.areAnimatorsEnabled() }
    val t = rememberInfiniteTransition(label = "typing")
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0..2) {
            val a by t.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(600, delayMillis = i * 200), RepeatMode.Reverse),
                label = "dot$i",
            )
            Box(Modifier.size(7.dp).clip(CircleShape).graphicsLayer { alpha = if (animate) a else 0.7f }.background(dot))
        }
    }
}

@Composable
internal fun AiBubble(m: AiMsg) {
    val big = 20.dp
    val small = 6.dp
    val cs = MaterialTheme.colorScheme
    val candy = LocalCandy.current
    val mineShape = RoundedCornerShape(topStart = big, topEnd = big, bottomEnd = small, bottomStart = big)
    val aiShape = RoundedCornerShape(topStart = big, topEnd = big, bottomEnd = big, bottomStart = small)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // a bubble takes at most 82% of the width, so it also fits small phones and tablets (it was a fixed 300dp)
        val cap = maxWidth * CandyDims.bubbleFraction
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = if (m.mine && m.author == null) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Bottom,
        ) {
            // in a shared space a message from another member sits on the left with their picture and name
            val other = m.author
            if (other != null) {
                AvatarCircle(other.avatar, 32.dp)
                Spacer(Modifier.size(8.dp))
            } else if (!m.mine) {
                AiAvatar(32.dp)
                Spacer(Modifier.size(8.dp))
            }
            val appDir = LocalLayoutDirection.current
            val dir = messageDirection(m.text, appDir)
            if (m.mine) {
                // files and pictures stand on their own, with the words in their own bubble under them
                Column(
                    Modifier.widthIn(max = cap),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = if (other != null) Alignment.Start else Alignment.End,
                ) {
                    AttachGroup(m.atts)
                    if (m.text.isNotBlank() || other != null) {
                        val shape = if (other != null) aiShape else mineShape
                        val wash = Brush.horizontalGradient(NewLook.colors().map { it.copy(alpha = 0.3f) })
                        Column(
                            Modifier.clip(shape).background(cs.surfaceContainerHigh).background(wash)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            if (other != null) {
                                Text(
                                    other.name.ifBlank { "@" + other.username }, color = cs.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall, maxLines = 1,
                                )
                            }
                            if (m.text.isNotBlank()) CompositionLocalProvider(LocalLayoutDirection provides dir) {
                                Text(m.text, color = cs.onSurface, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            } else {
                // without her picture behind, a reply needs no box; over the picture it keeps one so it stays readable
                Box(
                    if (LivePrefs.seeChat) Modifier.widthIn(max = cap).clip(aiShape).background(cs.surfaceContainerHigh.copy(alpha = 0.8f))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                    else Modifier.weight(1f).padding(vertical = 6.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // a picture sits where she put it in the reply; without a mark it leads, as before
                        val marked = m.text.contains(PICTURE_MARK)
                        if (!marked) AttachGroup(m.atts, large = true)
                        val pieces = if (marked) m.text.split(PICTURE_MARK, limit = 2) else listOf(m.text)
                        pieces.forEachIndexed { n, piece ->
                            if (n == 1) AttachGroup(m.atts, large = true)
                            if (piece.isNotBlank()) CompositionLocalProvider(LocalLayoutDirection provides dir) {
                                SelectionContainer {
                                    // long answers read easier a step heavier and with more air between the lines
                                    val type = MaterialTheme.typography
                                    MaterialTheme(typography = type.copy(bodyLarge = type.bodyLarge.copy(fontWeight = FontWeight.Normal, lineHeight = 29.sp))) {
                                        AiMarkdown(piece.trim())
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MemChip(label: String, onClick: () -> Unit) {
    GlassSurface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        modifier = Modifier.clip(CircleShape).clickable(onClick = onClick),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

internal fun aiPlain(text: String): String = stripArtifacts(text).replace("**", "").trim()

internal fun copyAiText(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("Candy", aiPlain(text)))
    // Android 13 and newer show their own "copied" note
    if (Build.VERSION.SDK_INT < 33) Toast.makeText(ctx, R.string.ai_copied, Toast.LENGTH_SHORT).show()
}

@Composable
internal fun AiActionIcon(painter: Painter, description: Int, active: Boolean, flip: Boolean = false, size: Dp = 17.dp, onClick: () -> Unit) {
    Box(
        Modifier.size(CandyDims.tap).clip(CircleShape).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter,
            contentDescription = stringResource(description),
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(size).graphicsLayer { scaleY = if (flip) -1f else 1f },
        )
    }
}

/** Under each of Candy's replies: listen (Pro and Elite), copy, like, share, and "more" (dislike, and answer again on the last one). */
@Composable
internal fun AiActionRow(
    voice: Boolean,
    playing: Boolean,
    loading: Boolean,
    onVoice: () -> Unit,
    react: Int,
    onLike: () -> Unit,
    onDislike: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onResend: (() -> Unit)?,
    saved: Boolean = false,
    onSave: (() -> Unit)? = null,
    onShareUpTo: (() -> Unit)? = null,
    onBranch: (() -> Unit)? = null,
    onWhy: (() -> Unit)? = null,
    onQuote: (() -> Unit)? = null,
) {
    var more by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (voice) {
            if (playing) {
                AiActionIcon(rememberVectorPainter(Icons.Rounded.Stop), R.string.ai_voice_stop, true, size = 22.dp, onClick = onVoice)
            } else {
                AiActionIcon(painterResource(R.drawable.ic_ear), R.string.ai_voice_play, false, onClick = { if (!loading) onVoice() })
            }
        }
        AiActionIcon(painterResource(R.drawable.ic_copy), R.string.ai_act_copy, false, onClick = onCopy)
        Box {
            // tinted while a dislike is set, so the state is not hidden inside the menu
            AiActionIcon(rememberVectorPainter(Icons.Rounded.MoreVert), R.string.ai_act_more, react == -1, size = 22.dp, onClick = { more = true })
            DropdownMenu(containerColor = glassContainer(MenuDefaults.containerColor), shape = glassMenuShape(), modifier = Modifier.glassDialog(glassMenuShape()), expanded = more, onDismissRequest = { more = false }) {
                if (onQuote != null) DropdownMenuItem(text = { Text(stringResource(R.string.reply_part)) }, onClick = { more = false; onQuote() })
                DropdownMenuItem(text = { Text(stringResource(R.string.ai_act_like) + if (react == 1) " ✓" else "") }, onClick = { more = false; onLike() })
                if (onSave != null) DropdownMenuItem(text = { Text(stringResource(if (saved) R.string.ai_act_unsave else R.string.ai_act_save)) }, onClick = { more = false; onSave() })
                DropdownMenuItem(text = { Text(stringResource(R.string.ai_act_share)) }, onClick = { more = false; onShare() })
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.ai_act_dislike)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_like), contentDescription = null, modifier = Modifier.size(18.dp).graphicsLayer { scaleY = -1f }) },
                    onClick = { more = false; onDislike() },
                )
                if (onShareUpTo != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.share_menu_upto)) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_share), contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = { more = false; onShareUpTo() },
                    )
                }
                if (onWhy != null) {
                    DropdownMenuItem(
                        text = { Row(verticalAlignment = Alignment.CenterVertically) { Text(stringResource(R.string.ai_act_why)); NewTag("why") } },
                        leadingIcon = { Text("💭") },
                        onClick = { more = false; onWhy() },
                    )
                }
                if (onBranch != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.ai_act_branch)) },
                        leadingIcon = { Text("🌿") },
                        onClick = { more = false; onBranch() },
                    )
                }
                if (onResend != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.ai_act_resend)) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_resend), contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = { more = false; onResend() },
                    )
                }
            }
        }
    }
}

/** "Saved to memory: ..." under the reply that changed Candy's memory. */
@Composable
internal fun AiMemChips(m: AiMsg, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 40.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (t in m.memAdded) MemChip("🧠 " + stringResource(R.string.ai_mem_saved, t), onClick)
        for (t in m.memRemoved) MemChip("🧠 " + stringResource(R.string.ai_mem_removed, t), onClick)
    }
}

@Composable
internal fun AiDayChip(label: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        GlassSurface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}


/** What Candy is doing while she researches: the finished steps with a tick, and the current one with a spinner. */
@Composable
internal fun ResearchCard(steps: List<String>, searching: Boolean = true) {
    val c = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    val now = steps.lastOrNull().orEmpty()
    // the steps are written by the server in Arabic or with a search in another language
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.clip(shape).background(c.background.copy(alpha = 0.75f)).clickable { open = !open }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides messageDirection(now, LocalLayoutDirection.current)) {
            if (open) for (s in steps.dropLast(1)) Text("✓  $s", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (searching) SpinningGlobe(22.dp) else androidx.compose.material3.CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(now, style = MaterialTheme.typography.labelLarge, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(if (open) "⌄" else "›", color = c.onSurfaceVariant)
            }
        }
    }
}

/** Where the server says the picture belongs inside a reply. */
internal const val PICTURE_MARK = "⟦pic⟧"

/** A message that never reached the server: it stays in the chat, marked, with a button to send it again. */
internal class FailedSend(val text: String, val files: List<Pending>, val reason: String)

@Composable
internal fun FailedBubble(text: String, reason: String, onResend: () -> Unit, onEdit: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val candy = LocalCandy.current
    val shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 6.dp, bottomStart = 20.dp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cap = maxWidth * CandyDims.bubbleFraction
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier.widthIn(max = cap).clip(shape).glassBg(shape, cs.surfaceContainerHigh)
                    .border(1.5.dp, cs.error, shape).padding(horizontal = 14.dp, vertical = 10.dp),
            ) { Text(text, color = cs.onSurface, style = MaterialTheme.typography.bodyLarge) }
            Row(Modifier.widthIn(max = cap), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Warning, contentDescription = null, tint = cs.error, modifier = Modifier.size(16.dp))
                Text(stringResource(R.string.msg_not_sent) + " · " + reason, color = cs.error, style = MaterialTheme.typography.labelMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton(
                    onClick = onResend,
                    colors = ButtonDefaults.buttonColors(containerColor = candy.cta, contentColor = candy.onCta),
                    modifier = Modifier.heightIn(min = 44.dp),
                ) { Text(stringResource(R.string.msg_resend)) }
                OutlinedButton(
                    onClick = onEdit,
                    border = BorderStroke(1.dp, cs.outlineVariant),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.onSurface),
                    modifier = Modifier.heightIn(min = 44.dp),
                ) { Text(stringResource(R.string.msg_edit)) }
            }
        }
    }
}

/** A problem that needs the reader's attention: a card, with "try again" only when trying again can help. */
@Composable
internal fun ErrorCard(message: String, onRetry: (() -> Unit)?, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val candy = LocalCandy.current
    val dark = cs.background.luminance() < 0.5f
    val accent = if (onRetry != null) cs.error else if (dark) Color(0xFFFFD166) else Color(0xFFC77700)
    GlassSurface(
        shape = RoundedCornerShape(14.dp),
        color = candy.surface,
        border = BorderStroke(1.dp, candy.border),
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(accent))
            Column(Modifier.weight(1f).padding(start = 12.dp, top = 12.dp, bottom = 12.dp)) {
                Text(message, color = candy.text, style = MaterialTheme.typography.bodyMedium)
                if (onRetry != null) {
                    Spacer(Modifier.height(8.dp))
                    GlassButton(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = candy.cta, contentColor = candy.onCta),
                        modifier = Modifier.heightIn(min = 44.dp),
                    ) { Text(stringResource(R.string.retry)) }
                }
            }
            AppIconButton(Icons.Rounded.Close, stringResource(R.string.msg_dismiss), onDismiss, tint = candy.subtext)
        }
    }
}

/** A small note that goes away by itself (a file that cannot be read, a recording that was too short...). */
@Composable
internal fun NoteSnack(text: String, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val bg = LocalCandy.current.text
    val fg = LocalCandy.current.bg
    val act = paletteColors(ThemeMode.palette, !dark).cta
    Surface(shape = RoundedCornerShape(12.dp), color = bg, shadowElevation = 6.dp, modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Row(Modifier.heightIn(min = 48.dp).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, color = fg, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 44.dp)) {
                Text(stringResource(R.string.msg_ok), color = act, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Shown while the reader is higher up and something new arrived below: one tap goes to the newest text. */
@Composable
internal fun JumpChip(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val candy = LocalCandy.current
    GlassSurface(
        shape = CircleShape,
        accent = true,
        color = candy.cta,
        shadowElevation = 6.dp,
        modifier = modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            Modifier.heightIn(min = 44.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = candy.onCta)
            Text(label, color = candy.onCta, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** The server writes "🧩 بجهّز «…»…" into a reply while it builds something; it belongs in the summary's place, not in the text. */
private val preparingLine = Regex("(?m)^\\s*(?:🧩|✏️|🔌|⬇️|🫙)\\s*(بجهّز[^\\n]*)$")

internal fun splitPreparing(text: String): Pair<String, String?> {
    val found = preparingLine.findAll(text).lastOrNull() ?: return text to null
    return preparingLine.replace(text, "").trim() to found.groupValues[1].trim()
}
