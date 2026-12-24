package com.candyai

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.AlertDialogDefaults
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color as AColor
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream

// ───────────── what Candy's reply contains ─────────────

/** The server replaces every <artifact> in a reply with this marker: [[artifact:ID|type|Title]]. */
private val ArtifactToken = Regex("\\[\\[artifact:([a-z0-9]+)\\|([a-z]+)\\|([^\\]]*)\\]\\]")

internal sealed class ArtPart {
    class Text(val s: String) : ArtPart()
    class Card(val id: String, val type: String, val title: String) : ArtPart()
    class Jar(val id: String, val title: String, val changed: Int, val failed: Int) : ArtPart()
}

internal fun splitArtifacts(text: String): List<ArtPart> {
    val out = ArrayList<ArtPart>()
    var at = 0
    val found = ArtifactToken.findAll(text).map { it to false }.toList() + JarToken.findAll(text).map { it to true }.toList()
    for ((m, isJar) in found.sortedBy { it.first.range.first }) {
        if (m.range.first > at) out.add(ArtPart.Text(text.substring(at, m.range.first)))
        if (isJar) out.add(ArtPart.Jar(m.groupValues[1], m.groupValues[2], m.groupValues[3].toIntOrNull() ?: 0, m.groupValues[4].toIntOrNull() ?: 0))
        else out.add(ArtPart.Card(m.groupValues[1], m.groupValues[2], m.groupValues[3]))
        at = m.range.last + 1
    }
    if (at < text.length) out.add(ArtPart.Text(text.substring(at)))
    return out
}

/** Text without the markers (for copying and sharing). */
internal fun stripArtifacts(text: String): String = JarToken.replace(ArtifactToken.replace(text, ""), "").replace(Regex("\n{3,}"), "\n\n")

/** Opens an artifact. The default (null) starts the main screen with it, which also works from the edge panel. */
val LocalOpenArtifact = compositionLocalOf<((String) -> Unit)?> { null }

private fun launchArtifact(ctx: Context, id: String) {
    ctx.startActivity(
        Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("open_artifact", id)
    )
}

@Composable
private fun typeName(type: String): String = stringResource(
    when (type) {
        "html", "widget" -> R.string.artifact_type_html
        "svg" -> R.string.artifact_type_svg
        else -> R.string.artifact_type_code
    }
)

private fun typeGlyph(type: String) = when (type) {
    "html", "widget" -> "</>"
    "svg" -> "◇"
    else -> "{ }"
}

private fun typeColor(type: String) = when (type) {
    "html", "widget" -> Color(0xFF5B8DEF)
    "svg" -> Color(0xFFF7567C)
    else -> Color(0xFF4CC38A)
}

/** The card Candy's reply shows instead of the work itself. */
@Composable
internal fun ArtifactCard(id: String, type: String, title: String) {
    if (type == "widget") {
        InlineWidget(id, title)
        return
    }
    ArtifactChip(id, type, title)
}

/** Widgets already fetched in this session (id -> content and the time it was fetched), so scrolling the chat doesn't reload them. */
private object WidgetCache {
    val map = HashMap<String, Pair<String, Long>>()
}

private fun widgetHex(c: Color): String = "#" + (c.toArgb() and 0xFFFFFF).toString(16).padStart(6, '0')

/** The colors of the app as CSS variables, so a widget follows the light / dark theme of the chat. */
internal fun widgetHead(c: CandyColors): String {
    val dark = c.bg.luminance() < 0.5f
    val blue = if (dark) "#6EA8FF" else "#2F6FE4"
    val green = if (dark) "#4CC38A" else "#1C8F5A"
    val amber = if (dark) "#F2B84B" else "#B7791F"
    val red = if (dark) "#FF6B6B" else "#D64545"
    val pink = if (dark) "#F7567C" else "#C93A5E"
    val css = ":root{color-scheme:" + (if (dark) "dark" else "light") +
        ";--bg:" + widgetHex(c.bg) + ";--fg:" + widgetHex(c.text) + ";--muted:" + widgetHex(c.subtext) +
        ";--card:" + widgetHex(c.surface) + ";--line:" + widgetHex(c.border) + ";--accent:" + widgetHex(c.accent) +
        ";--blue:" + blue + ";--green:" + green + ";--amber:" + amber + ";--red:" + red + ";--pink:" + pink + "}" +
        "*{box-sizing:border-box}html,body{margin:0;padding:0;background:transparent;color:var(--fg);font-family:sans-serif;line-height:1.5}"
    return "<style>" + css + "</style>"
}

/** A small visual (<artifact type="widget">) drawn inside the reply itself; tapping the caption opens it full screen. */
@Composable
internal fun InlineWidget(id: String, title: String) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val open = LocalOpenArtifact.current
    var content by remember(id) {
        mutableStateOf<String?>(WidgetCache.map[id]?.takeIf { System.currentTimeMillis() - it.second < 120_000L }?.first)
    }
    var failed by remember(id) { mutableStateOf(false) }
    var heightDp by remember(id) { mutableIntStateOf(48) }
    LaunchedEffect(id) {
        if (content == null) {
            try {
                val a = Api.artifact(id)
                WidgetCache.map[id] = Pair(a.content, System.currentTimeMillis())
                content = a.content
            } catch (e: Exception) {
                failed = true
            }
        }
    }
    if (failed) {
        ArtifactChip(id, "widget", title)
        return
    }
    val head = remember(c) { widgetHead(c) }
    val body = content
    Column(Modifier.fillMaxWidth()) {
        if (body == null) {
            Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), color = c.accent, strokeWidth = 2.dp)
            }
        } else {
            SandboxView(
                type = "widget",
                content = body,
                modifier = Modifier.fillMaxWidth().height(heightDp.coerceIn(40, 1800).dp),
                transparent = true,
                extraHead = head,
                onHeight = { h -> if (h != heightDp) heightDp = h },
            )
        }
        Text(
            title + " · " + stringResource(R.string.artifact_tap),
            color = c.subtext,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { if (open != null) open(id) else launchArtifact(ctx, id) }
                .padding(vertical = 4.dp),
        )
    }
}

@Composable
private fun ArtifactChip(id: String, type: String, title: String) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val open = LocalOpenArtifact.current
    GlassSurface(
        shape = RoundedCornerShape(16.dp), color = c.bg, border = BorderStroke(1.dp, c.border),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { if (open != null) open(id) else launchArtifact(ctx, id) },
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(typeColor(type)), contentAlignment = Alignment.Center) {
                Text(typeGlyph(type), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(textDirection = TextDirection.Content))
                Text("${typeName(type)} · ${stringResource(R.string.artifact_tap)}", color = c.subtext, fontSize = 12.sp)
            }
        }
    }
}

// ───────────── the list ─────────────

private fun timeText(at: Long): String =
    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(at))

@Composable
fun ArtifactsScreen(onBack: () -> Unit, onOpen: (String) -> Unit, reloadKey: Int = 0, onStartChat: (String) -> Unit = {}) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    var items by remember { mutableStateOf<List<ArtifactItem>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    var pins by remember { mutableStateOf(Pins.all(ctx)) }
    BackHandler { onBack() }
    LaunchedEffect(reload, reloadKey, query) {
        if (query.isNotBlank()) kotlinx.coroutines.delay(350)   // wait for the typing to stop
        try { items = Api.artifacts(query); error = null } catch (e: Exception) { error = errorMessage(ctx, e) }
    }
    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(stringResource(R.string.artifacts), onBack)
        WorkSearchField(query, { query = it }, stringResource(R.string.works_search_hint))
        WorkFilters(
            listOf("all" to stringResource(R.string.works_all), "pinned" to stringResource(R.string.works_pinned), "page" to typeName("html"), "code" to typeName("code"), "svg" to typeName("svg")),
            filter, { filter = it },
        )
        val list = items
        when {
            list == null && error != null -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(error ?: "", color = c.subtext, fontSize = 14.sp)
                TextButton(onClick = { reload++ }) { Text(stringResource(R.string.retry), color = c.userBubble) }
            }
            list == null -> Box(Modifier.fillMaxSize()) { CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp), color = c.accent, strokeWidth = 3.dp) }
            else -> {
                val shown = Pins.pinnedFirst(
                    list.filter { filter == "all" || (filter == "pinned" && Pins.key("a", it.id) in pins) || (filter == "page" && (it.type == "html" || it.type == "widget")) || it.type == filter }, pins,
                ) { Pins.key("a", it.id) }
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (query.isBlank() && filter == "all") item(key = "templates") { TemplatesRow(WorkTemplates.works, onStartChat) }
                    if (shown.isEmpty()) item(key = "empty") {
                        Text(
                            stringResource(if (query.isNotBlank() || filter != "all") R.string.works_no_results else R.string.artifacts_empty),
                            color = c.subtext, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                    items(shown, key = { it.id }) { a ->
                        ListCard(
                            title = a.title,
                            subtitle = "${typeName(a.type)} · ${timeText(a.updatedAt)}",
                            onClick = { onOpen(a.id) },
                            icon = {
                                Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(typeColor(a.type)), contentAlignment = Alignment.Center) {
                                    Text(typeGlyph(a.type), color = Color.White, style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace))
                                }
                            },
                            trailing = { PinButton(Pins.key("a", a.id) in pins) { pins = Pins.toggle(ctx, "a", a.id) } },
                        )
                    }
                }
            }
        }
    }
}

// ───────────── the viewer ─────────────

private val Csp = "default-src 'none'; img-src data: blob:; style-src 'unsafe-inline'; script-src 'unsafe-inline'; font-src data:; media-src data: blob:"

/** Wraps the work in a page with no network access (CSP) and a phone viewport. */
internal fun artifactPage(type: String, content: String, extraHead: String = ""): String {
    val meta = "<meta http-equiv=\"Content-Security-Policy\" content=\"$Csp\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" + extraHead
    if (type == "svg") {
        return "<!doctype html><html><head><meta charset=\"utf-8\">$meta<style>html,body{margin:0;height:100%;background:#fff}body{display:flex;align-items:center;justify-content:center}svg{max-width:100%;max-height:100vh;height:auto}</style></head><body>$content</body></html>"
    }
    val head = Regex("<head[^>]*>", RegexOption.IGNORE_CASE).find(content)
    if (head != null) return content.substring(0, head.range.last + 1) + meta + content.substring(head.range.last + 1)
    val html = Regex("<html[^>]*>", RegexOption.IGNORE_CASE).find(content)
    if (html != null) return content.substring(0, html.range.last + 1) + "<head>$meta</head>" + content.substring(html.range.last + 1)
    return "<!doctype html><html><head><meta charset=\"utf-8\">$meta</head><body>$content</body></html>"
}

/** Lets the viewer reach the WebView that is on the screen (to turn an SVG drawing into a picture). */
internal class SandboxHolder { var view: WebView? = null }

/** A WebView that runs the work with JavaScript but without any way out: no network, no files, no popups. The only door is [bridge] (window.candy), and only for works opened from "Works". */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun SandboxView(
    type: String,
    content: String,
    modifier: Modifier,
    holder: SandboxHolder? = null,
    transparent: Boolean = false,
    extraHead: String = "",
    onHeight: ((Int) -> Unit)? = null,
    onConsole: ((RunKit.RunLine) -> Unit)? = null,   // what the page prints and the errors it throws (the viewer shows them and offers "fix")
    bridge: ArtifactBridge? = null,                  // window.candy for a work opened from "Works" (ask Candy, a small notebook, calendar and tasks to read)
) {
    val page = remember(type, content, extraHead) { artifactPage(type, content, extraHead) }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                holder?.view = this
                if (bridge != null) { bridge.web = this; addJavascriptInterface(bridge, "CandyNative") }
                setBackgroundColor(if (transparent) AColor.TRANSPARENT else AColor.WHITE)
                if (transparent) {
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    overScrollMode = android.view.View.OVER_SCROLL_NEVER
                }
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                settings.setGeolocationEnabled(false)
                settings.databaseEnabled = false
                @Suppress("DEPRECATION")
                settings.allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                settings.allowUniversalAccessFromFileURLs = false
                try { settings.blockNetworkLoads = true } catch (_: Exception) { }
                if (onConsole != null) {
                    webChromeClient = object : android.webkit.WebChromeClient() {
                        override fun onConsoleMessage(m: android.webkit.ConsoleMessage): Boolean {
                            onConsole(RunKit.RunLine(m.messageLevel().name, m.message().orEmpty(), m.lineNumber()))
                            return true
                        }
                    }
                }
                webViewClient = object : WebViewClient() {
                    // inline widgets: ask the page how tall it is, a few times because it may still be laying out
                    override fun onPageFinished(view: WebView, url: String?) {
                        val cb = onHeight ?: return
                        val measure = Runnable {
                            view.evaluateJavascript("(function(){var b=document.body;if(!b)return 0;return Math.ceil(Math.max(b.scrollHeight,b.getBoundingClientRect().height))})()") { r ->
                                val h = r?.trim('"')?.toDoubleOrNull()?.toInt() ?: 0
                                if (h > 0) cb(h)
                            }
                        }
                        view.post(measure)
                        view.postDelayed(measure, 250)
                        view.postDelayed(measure, 800)
                        view.postDelayed(measure, 2000)
                    }

                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                        val u = request.url.scheme ?: ""
                        return if (u == "data" || u == "blob" || u == "about") null
                        else WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                    }
                }
            }
        },
        update = { w ->
            if (w.tag != page) {
                w.tag = page
                w.loadDataWithBaseURL(null, page, "text/html", "utf-8", null)
            }
        },
        onRelease = { if (holder?.view === it) holder?.view = null; it.stopLoading(); it.destroy() },
    )
}

private fun extFor(type: String, lang: String): String = when (type) {
    "html", "widget" -> "html"
    "svg" -> "svg"
    else -> when (lang.lowercase()) {
        "python", "py" -> "py"
        "javascript", "js" -> "js"
        "typescript", "ts" -> "ts"
        "kotlin", "kt" -> "kt"
        "java" -> "java"
        "css" -> "css"
        "json" -> "json"
        "sql" -> "sql"
        "bash", "sh", "shell" -> "sh"
        "c" -> "c"
        "cpp", "c++" -> "cpp"
        "csharp", "c#" -> "cs"
        "go" -> "go"
        "rust", "rs" -> "rs"
        "php" -> "php"
        "swift" -> "swift"
        "dart" -> "dart"
        else -> "txt"
    }
}

@Composable
fun ArtifactViewer(id: String, onBack: () -> Unit, onChanged: () -> Unit = {}, onContinue: (conversationId: String?, text: String) -> Unit = { _, _ -> }) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var art by remember(id) { mutableStateOf<ArtifactFull?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var tab by remember(id) { mutableIntStateOf(0) }
    var viewV by remember(id) { mutableIntStateOf(0) }            // 0 = the current version
    var oldContent by remember(id) { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var versionsMenu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    BackHandler { onBack() }

    // what the preview printed or broke on (HTML works), and a run of a JavaScript file (code works)
    val lines = remember(id) { mutableStateListOf<RunKit.RunLine>() }
    var showOutput by remember(id) { mutableStateOf(false) }
    var runLines by remember(id) { mutableStateOf<List<RunKit.RunLine>?>(null) }
    var runForCandy by remember(id) { mutableStateOf<List<String>>(emptyList()) }
    var runImages by remember(id) { mutableStateOf<List<ByteArray>>(emptyList()) }
    var pyAsk by remember(id) { mutableStateOf<PyAsk?>(null) }
    var running by remember(id) { mutableStateOf(false) }
    // the work asks to read the calendar or the tasks: the person decides on a card
    var consentAsk by remember(id) { mutableStateOf<Pair<String, (Boolean) -> Unit>?>(null) }
    val bridge = remember(id, art?.type) { art?.takeIf { it.type == "html" }?.let { w -> ArtifactBridge(ctx, w.id, w.title, scope) { svc, done -> consentAsk = svc to done } } }

    // an SVG drawing as a picture: saved to the gallery (1) or shared (2); it is taken from the preview that is on the screen
    val holder = remember(id) { SandboxHolder() }
    val saveToGallery = rememberGallerySaver()
    var captureMode by remember { mutableIntStateOf(0) }
    var captureTick by remember { mutableIntStateOf(0) }
    var captureWait by remember { mutableIntStateOf(0) }
    fun requestCapture(mode: Int) {
        captureMode = mode
        captureWait = if (tab != 0) 900 else 0
        if (tab != 0) tab = 0
        captureTick++
    }
    LaunchedEffect(captureTick) {
        if (captureTick == 0) return@LaunchedEffect
        if (captureWait > 0) delay(captureWait.toLong())
        val web = holder.view
        val bytes = if (web != null) ImageKit.captureSvg(web) else null
        when {
            bytes == null -> Toast.makeText(ctx, R.string.img_save_fail, Toast.LENGTH_SHORT).show()
            captureMode == 1 -> saveToGallery(bytes)
            else -> if (!ImageKit.share(ctx, bytes)) Toast.makeText(ctx, R.string.img_save_fail, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(id, reload) {
        try { art = Api.artifact(id); error = null } catch (e: Exception) { error = errorMessage(ctx, e) }
    }
    val a = art
    val content = if (viewV != 0 && oldContent != null) oldContent!! else a?.content ?: ""
    LaunchedEffect(content) { lines.clear() }
    // asks Candy (in the chat this work came from) to fix what went wrong: the errors are the message
    fun askFix(errors: List<String>) {
        val w = art ?: return
        onContinue(w.conversationId.ifBlank { null }, AskKit.fixPage(ctx, w.title, w.id, errors))
    }
    // remember which tools the person opens (for the capsule card "you have not opened your tool since yesterday")
    LaunchedEffect(a?.id) { if (a != null && a.type == "html") ToolUse.note(ctx, a.id, a.title) }
    // automatic fixing (if turned on): the page threw an error while running, so ask Candy once; at most twice a day for the same work
    var autoSent by remember(id, a?.current) { mutableStateOf(false) }
    var autoFix by remember { mutableStateOf(Store.artifactAutoFix) }
    var shareWork by remember(id) { mutableStateOf(false) }
    LaunchedEffect(lines.size) {
        val w = art ?: return@LaunchedEffect
        if (!autoFix || autoSent || viewV != 0 || w.type != "html" || !lines.any { it.isError }) return@LaunchedEffect
        if (!ToolUseLogic.canAutoFix(ToolUse.autoTries(ctx, w.id))) return@LaunchedEffect
        kotlinx.coroutines.delay(1500)   // let the page finish, so one message carries all the errors
        if (!lines.any { it.isError }) return@LaunchedEffect
        autoSent = true
        ToolUse.bumpAutoTries(ctx, w.id)
        Toast.makeText(ctx, R.string.run_auto_fixing, Toast.LENGTH_LONG).show()
        askFix(RunKit.errorLines(lines))
    }
    val savedMsg = stringResource(R.string.artifact_saved)
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                Toast.makeText(ctx, savedMsg, Toast.LENGTH_SHORT).show()
            } catch (_: Exception) { }
        }
    }

    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(a?.title ?: "", onBack) {
            if (a != null) {
                if (a.type == "svg") {
                    IconButton(onClick = { requestCapture(1) }) { Icon(Icons.Rounded.PhotoLibrary, stringResource(R.string.img_save), tint = c.subtext) }
                }
                if (a.type == "code" && CodeRunner.runnable("x." + extFor(a.type, a.lang))) {
                    IconButton(enabled = !running, onClick = {
                        val f = JarFile("main." + extFor(a.type, a.lang), content)
                        val start: () -> Unit = {
                            running = true
                            if (PyRunner.runnable(f.path)) Toast.makeText(ctx, R.string.py_starting, Toast.LENGTH_LONG).show()
                            scope.launch {
                                try {
                                    val r = CodeRunner.run(ctx, listOf(f), f)
                                    runLines = CodeRunner.panelLines(r)
                                    runImages = r.images
                                    runForCandy = r.forCandy(ctx)
                                } catch (e: Exception) { Toast.makeText(ctx, errorMessage(ctx, e), Toast.LENGTH_SHORT).show() }
                                running = false
                            }
                        }
                        if (!PyRunner.runnable(f.path)) start()
                        else scope.launch {   // a Python program may need libraries: ask before downloading them
                            val missing = PyPackages.missing(ctx, listOf(f))
                            if (missing.isEmpty()) start() else pyAsk = PyAsk(missing, start)
                        }
                    }) { Icon(Icons.Rounded.PlayArrow, stringResource(R.string.run_button), tint = c.subtext) }
                }
                IconButton(onClick = { copyRawText(ctx, content) }) { Icon(Icons.Rounded.ContentCopy, stringResource(R.string.artifact_copy), tint = c.subtext) }
                IconButton(onClick = { saver.launch("${a.title.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().ifBlank { "candy" }}.${extFor(a.type, a.lang)}") }) {
                    Icon(Icons.Rounded.Download, stringResource(R.string.artifact_save), tint = c.subtext)
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, null, tint = c.subtext) }
                    DropdownMenu(containerColor = glassContainer(MenuDefaults.containerColor), shape = glassMenuShape(), modifier = Modifier.glassDialog(glassMenuShape()), expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.artifact_share)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Send, null) },
                            onClick = {
                                menu = false
                                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, content).putExtra(Intent.EXTRA_SUBJECT, a.title)
                                ctx.startActivity(Intent.createChooser(send, null))
                            },
                        )
                        if (a.type == "svg") DropdownMenuItem(
                            text = { Text(stringResource(R.string.artifact_share_png)) },
                            leadingIcon = { Icon(Icons.Rounded.Share, null) },
                            onClick = { menu = false; requestCapture(2) },
                        )
                        if (a.type == "html") DropdownMenuItem(
                            text = { Text(stringResource(if (autoFix) R.string.artifact_autofix_on else R.string.artifact_autofix_off)) },
                            leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                            onClick = { autoFix = !autoFix; Store.artifactAutoFix = autoFix; menu = false },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.wshare_menu)) },
                            leadingIcon = { Icon(Icons.Rounded.Share, null) },
                            onClick = { menu = false; shareWork = true },
                        )
                        if (Store.linkDrive >= 2) DropdownMenuItem(
                            text = { Text(stringResource(R.string.artifact_to_drive)) },
                            leadingIcon = { Icon(Icons.Rounded.Download, null) },
                            onClick = {
                                menu = false
                                scope.launch {
                                    val name = a.title.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().ifBlank { "candy" } + "." + extFor(a.type, a.lang)
                                    try {
                                        GoogleDrive.manage(ctx, AgentAction("gedit", listOf("drive_new_file", "", name, content)))
                                        Toast.makeText(ctx, ctx.getString(R.string.artifact_drive_done, name), Toast.LENGTH_LONG).show()
                                    } catch (e: Exception) {
                                        Toast.makeText(ctx, if (e is GoogleDocs.Failure) GoogleEdit.errorText(ctx, e) else errorMessage(ctx, e), Toast.LENGTH_LONG).show()
                                    }
                                }
                            },
                        )
                        if (a.versions.size > 1) DropdownMenuItem(
                            text = { Text(stringResource(R.string.artifact_versions)) },
                            leadingIcon = { Icon(Icons.Rounded.History, null) },
                            onClick = { menu = false; versionsMenu = true },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.artifact_rename)) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                            onClick = { menu = false; renaming = true },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; deleting = true },
                        )
                    }
                }
            }
        }

        when {
            a == null && error != null -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(error ?: "", color = c.subtext, fontSize = 14.sp)
                TextButton(onClick = { reload++ }) { Text(stringResource(R.string.retry), color = c.userBubble) }
            }
            a == null -> Box(Modifier.fillMaxSize()) { CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp), color = c.accent, strokeWidth = 3.dp) }
            else -> {
                if (viewV != 0 && viewV != a.current) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).glassBg(RoundedCornerShape(14.dp), c.surface).padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.artifact_old_version, viewV), color = c.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { viewV = 0; oldContent = null }, modifier = Modifier.heightIn(min = 44.dp)) { Text(stringResource(R.string.artifact_back_current), color = c.subtext, style = MaterialTheme.typography.labelLarge) }
                        GlassButton(
                            colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta),
                            modifier = Modifier.heightIn(min = 44.dp),
                            onClick = {
                            scope.launch {
                                try {
                                    Api.restoreArtifact(a.id, viewV)
                                    viewV = 0; oldContent = null; reload++; onChanged()
                                } catch (e: Exception) { Toast.makeText(ctx, errorMessage(ctx, e), Toast.LENGTH_SHORT).show() }
                            }
                        }) { Text(stringResource(R.string.artifact_restore)) }
                    }
                }
                val canPreview = a.type == "html" || a.type == "widget" || a.type == "svg"
                if (canPreview) {
                    PillTabs(listOf(stringResource(R.string.artifact_preview), stringResource(R.string.artifact_code)), tab) { tab = it }
                }
                if (canPreview && tab == 0 && a.type != "svg" && lines.any { it.isError }) {
                    RunBanner(RunKit.errorText(lines), onFix = { askFix(RunKit.errorLines(lines)) }, onShow = { showOutput = !showOutput })
                }
                Box(Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp)) {
                    if (canPreview && tab == 0) {
                        SandboxView(a.type, content, Modifier.fillMaxSize(), holder, extraHead = if (bridge != null) ArtifactBridge.SHIM else "", onConsole = if (a.type == "svg") null else ({ l: RunKit.RunLine -> RunKit.push(lines, l) }), bridge = bridge)
                    } else {
                        // code always reads left to right, and scrolls both ways
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            SelectionContainer {
                                Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).padding(16.dp)) {
                                    Text(content, color = c.text, fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp, softWrap = false)
                                }
                            }
                        }
                    }
                }
                if (showOutput && canPreview && tab == 0 && lines.isNotEmpty()) {
                    RunOutputPanel(lines, onClear = { lines.clear() }, onFix = { askFix(RunKit.errorLines(lines)) })
                }
                runLines?.let { rl ->
                    RunOutputPanel(rl, onClear = { runLines = null; runImages = emptyList() }, onFix = { askFix(runForCandy) }, images = runImages)
                }
                if (viewV == 0) {
                    ContinueBar(onSend = { reqs -> onContinue(a.conversationId.ifBlank { null }, AskKit.request(ctx, a.title, a.id, "artifact", reqs)) })
                }
            }
        }
    }

    pyAsk?.let { ask -> PyInstallDialog(ask) { pyAsk = null } }

    if (shareWork && a != null) WorkShareDialog("artifact", a.id, a.title) { shareWork = false }

    consentAsk?.let { (svc, done) ->
        AlertDialog(
            modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
            onDismissRequest = { consentAsk = null; done(false) },
            title = { Text(stringResource(R.string.art_consent_title)) },
            text = {
                val foreign = art?.let { ImportedWorks.has(ctx, it.id) } == true
                Text(stringResource(if (svc == "tasks") R.string.art_consent_tasks else R.string.art_consent_calendar, art?.title.orEmpty()) + if (foreign) "\n\n" + stringResource(R.string.art_consent_foreign) else "")
            },
            confirmButton = { TextButton(onClick = { consentAsk = null; done(true) }) { Text(stringResource(R.string.art_consent_allow)) } },
            dismissButton = { TextButton(onClick = { consentAsk = null; done(false) }) { Text(stringResource(R.string.art_consent_deny)) } },
        )
    }

    if (versionsMenu && a != null) {
        AlertDialog(
            containerColor = glassContainer(AlertDialogDefaults.containerColor),
            modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
            onDismissRequest = { versionsMenu = false },
            confirmButton = { TextButton(onClick = { versionsMenu = false }) { Text(stringResource(R.string.cancel)) } },
            title = { Text(stringResource(R.string.artifact_versions)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    for ((v, at) in a.versions) {
                        Text(
                            "${stringResource(R.string.artifact_version_n, v)}${if (v == a.current) " ✓" else ""} · ${timeText(at)}",
                            color = c.text, fontSize = 14.sp,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                versionsMenu = false
                                if (v == a.current) { viewV = 0; oldContent = null }
                                else scope.launch {
                                    try { oldContent = Api.artifactVersion(a.id, v); viewV = v } catch (e: Exception) { Toast.makeText(ctx, errorMessage(ctx, e), Toast.LENGTH_SHORT).show() }
                                }
                            }.padding(vertical = 12.dp, horizontal = 4.dp),
                        )
                    }
                }
            },
        )
    }
    if (renaming && a != null) {
        var name by remember { mutableStateOf(a.title) }
        AlertDialog(
            containerColor = glassContainer(AlertDialogDefaults.containerColor),
            modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
            onDismissRequest = { renaming = false },
            title = { Text(stringResource(R.string.artifact_rename)) },
            text = { OutlinedTextField(modifier = Modifier.glassDialog(OutlinedTextFieldDefaults.shape), value = name, onValueChange = { name = it.take(60) }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    renaming = false
                    scope.launch {
                        try { Api.renameArtifact(a.id, name.trim()); reload++; onChanged() } catch (e: Exception) { Toast.makeText(ctx, errorMessage(ctx, e), Toast.LENGTH_SHORT).show() }
                    }
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (deleting && a != null) {
        AlertDialog(
            containerColor = glassContainer(AlertDialogDefaults.containerColor),
            modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.artifact_delete_title)) },
            text = { Text(stringResource(R.string.artifact_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    scope.launch {
                        try { Api.deleteArtifact(a.id); ToolUse.forget(ctx, a.id); onChanged(); onBack() } catch (e: Exception) { Toast.makeText(ctx, errorMessage(ctx, e), Toast.LENGTH_SHORT).show() }
                    }
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
