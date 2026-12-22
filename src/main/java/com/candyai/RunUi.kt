package com.candyai

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A strip under a work that shows the errors it threw while running, with one tap to ask Candy to fix them. */
@Composable
internal fun RunBanner(errors: String, onFix: () -> Unit, onShow: () -> Unit) {
    val c = LocalCandy.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            .glassBg(RoundedCornerShape(14.dp), c.surface).padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.run_error_banner, errors.lineSequence().firstOrNull().orEmpty().take(90)),
            color = c.text, style = MaterialTheme.typography.bodyMedium, maxLines = 2, modifier = Modifier.weight(1f).clickable { onShow() }.padding(vertical = 6.dp),
        )
        TextButton(onClick = onFix, modifier = Modifier.heightIn(min = 44.dp)) { Text(stringResource(R.string.run_fix), color = c.userBubble, style = MaterialTheme.typography.labelLarge) }
    }
}

/** What the page printed, red for errors, with "clear" and, when there are errors, "ask Candy to fix". */
@Composable
internal fun RunOutputPanel(lines: List<RunKit.RunLine>, onClear: () -> Unit, onFix: (() -> Unit)?, modifier: Modifier = Modifier, images: List<ByteArray> = emptyList()) {
    val c = LocalCandy.current
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).glassBg(RoundedCornerShape(14.dp), c.surface).padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.run_output), color = c.subtext, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            if (onFix != null && lines.any { it.isError }) TextButton(onClick = onFix, modifier = Modifier.heightIn(min = 40.dp)) { Text(stringResource(R.string.run_fix), color = c.userBubble, style = MaterialTheme.typography.labelLarge) }
            TextButton(onClick = onClear, modifier = Modifier.heightIn(min = 40.dp)) { Text(stringResource(R.string.run_clear), color = c.subtext, style = MaterialTheme.typography.labelLarge) }
        }
        SelectionContainer {
            Column(Modifier.heightIn(max = if (images.isEmpty()) 190.dp else 360.dp).verticalScroll(rememberScrollState())) {
                for (png in images) {
                    val bmp = remember(png) { android.graphics.BitmapFactory.decodeByteArray(png, 0, png.size) }
                    if (bmp != null) androidx.compose.foundation.Image(bmp.asImageBitmap(), null, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                }
                if (lines.isEmpty() && images.isEmpty()) Text(stringResource(R.string.run_empty), color = c.subtext, fontSize = 13.sp)
                for (l in lines) {
                    Text(
                        l.text + if (l.isError && l.line > 0) "  (${l.line})" else "",
                        color = if (l.isError) Color(0xFFE5484D) else if (l.level == "WARNING") Color(0xFFD9A400) else c.text,
                        fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp,
                    )
                }
            }
        }
    }
}

/**
 * Full screen run of a page: the work on top (JavaScript on, no network), what it printed below, "run again" and "ask Candy to fix".
 * [page] is the HTML to run (see [RunKit.inlineAssets]); [onFix] gets the error lines.
 */
@Composable
internal fun RunScreen(title: String, page: String, onBack: () -> Unit, onFix: (List<String>) -> Unit) {
    val c = LocalCandy.current
    BackHandler { onBack() }
    val lines = remember(page) { mutableStateListOf<RunKit.RunLine>() }
    var runKey by remember(page) { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(title, onBack) {
            IconButton(onClick = { lines.clear(); runKey++ }) { Icon(Icons.Rounded.Refresh, stringResource(R.string.run_again), tint = c.subtext) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            androidx.compose.runtime.key(runKey) {
                SandboxView("html", page, Modifier.fillMaxSize(), onConsole = { RunKit.push(lines, it) })
            }
        }
        RunOutputPanel(lines, onClear = { lines.clear() }, onFix = { onFix(RunKit.errorLines(lines)) })
    }
}

/**
 * The bar under a work or a jar: quick ideas, a box for what to change, and a list of requests that are sent together as one message
 * (so Candy changes everything in one pass and the work gets one new version).
 */
@Composable
internal fun ContinueBar(onSend: (List<String>) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalCandy.current
    val queue = remember { mutableStateListOf<String>() }
    var draft by remember { mutableStateOf("") }
    var open by remember { mutableStateOf(false) }
    val look = stringResource(R.string.cont_req_look)
    val fix = stringResource(R.string.cont_req_fix)
    val featurePrefix = stringResource(R.string.cont_req_feature_prefix)
    fun add(t: String) { val s = t.trim(); if (s.isNotEmpty() && queue.size < 8 && s !in queue) queue.add(s.take(400)) }
    if (!open) {
        Row(
            modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(14.dp)).glassBg(RoundedCornerShape(14.dp), c.surface)
                .clickable { open = true }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { Text(stringResource(R.string.cont_open), color = c.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f)) }
        return
    }
    Column(modifier.fillMaxWidth().imePadding().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.cont_open), color = c.subtext, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = { open = false }, modifier = Modifier.heightIn(min = 40.dp)) { Icon(Icons.Rounded.Close, stringResource(R.string.cont_close), tint = c.subtext) }
        }
        if (queue.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                queue.forEachIndexed { i, q ->
                    Row(
                        Modifier.fillMaxWidth().glassBg(RoundedCornerShape(12.dp), c.surface).padding(start = 12.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${i + 1}. $q", color = c.text, style = MaterialTheme.typography.bodyMedium, maxLines = 2, modifier = Modifier.weight(1f).padding(vertical = 6.dp))
                        IconButton(onClick = { queue.removeAt(i) }, modifier = Modifier.heightIn(min = 40.dp)) { Icon(Icons.Rounded.Close, stringResource(R.string.cont_remove), tint = c.subtext) }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChipPill(look, false, { add(look) })
            ChipPill(stringResource(R.string.cont_chip_feature), false, { if (draft.isBlank()) draft = featurePrefix })
            ChipPill(fix, false, { add(fix) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = draft, onValueChange = { draft = it.take(400) }, modifier = Modifier.weight(1f).glassDialog(androidx.compose.material3.OutlinedTextFieldDefaults.shape),
                placeholder = { Text(stringResource(R.string.cont_hint), color = c.subtext) }, maxLines = 3,
            )
            TextButton(onClick = { add(draft); draft = "" }, enabled = draft.isNotBlank(), modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.cont_add), color = c.userBubble) }
        }
        GlassButton(
            onClick = {
                add(draft); draft = ""
                if (queue.isNotEmpty()) { val all = queue.toList(); queue.clear(); open = false; onSend(all) }
            },
            enabled = queue.isNotEmpty() || draft.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 4.dp),
        ) { Text(stringResource(R.string.cont_send, (queue.size + if (draft.isNotBlank()) 1 else 0).coerceAtLeast(1))) }
    }
}
