package com.candyai

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream

/**
 * Runs a JavaScript file of a code jar in the same sealed WebView the artifacts use (no network, no files, no bridge, no popups)
 * and collects what it prints and the errors it throws, so the person can see them and ask Candy to fix them.
 * JavaScript and HTML run here, and Python through [PyRunner]. Other languages stay as they were (the person runs them).
 */
internal object CodeRunner {
    class Line(val level: String, val text: String)   // level: "log", "warn" or "error"

    /** [hung]: the page never finished loading (an endless loop). [stopped]: it was still printing or waiting when the time ran out. */
    class Result(val lines: List<Line>, val hung: Boolean, val stopped: Boolean, val images: List<ByteArray> = emptyList()) {   // images: charts drawn by Python
        val failed: Boolean get() = hung || lines.any { it.level == "error" }
        /** The lines worth sending to Candy: all errors with the lines around them, or the whole output when it is short. */
        fun forCandy(ctx: Context): List<String> {
            val out = lines.map { (if (it.level == "error") "✗ " else if (it.level == "warn") "! " else "") + it.text }.toMutableList()
            if (hung) out.add(ctx.getString(R.string.run_hung))
            return out
        }
    }

    private const val MAX_LINES = 300
    private const val MAX_CHARS = 20_000

    fun runnable(path: String): Boolean = path.lowercase().let { it.endsWith(".js") || it.endsWith(".mjs") || it.endsWith(".py") }
    fun previewable(path: String): Boolean = path.lowercase().let { it.endsWith(".html") || it.endsWith(".htm") }

    /** An HTML file of a jar with its local scripts and stylesheets written inside it (nothing can be loaded from outside anyway). */
    fun inlineAssets(files: List<JarFile>, entry: JarFile): String = RunKit.inlineAssets(files, entry)

    /** The result as lines for the output panel. */
    fun panelLines(r: Result): List<RunKit.RunLine> =
        r.lines.map { RunKit.RunLine(if (it.level == "error") "ERROR" else if (it.level == "warn") "WARNING" else "LOG", it.text) }

    /** Small stand-ins so a script written for Node (module.exports, process.stdout.write) does not fail on the first line, and objects print as JSON. */
    private const val PREAMBLE = "(function(){var f=function(v){if(typeof v==='string')return v;if(v instanceof Error)return v.stack||String(v);var s;try{s=JSON.stringify(v)}catch(e){}return s===undefined?String(v):s};" +
        "['log','info','debug','warn','error'].forEach(function(k){var o=console[k];console[k]=function(){o.apply(console,Array.prototype.map.call(arguments,f).concat([]).join(' ').split('\\u0000'))}});})();" +
        "var module={exports:{}},exports=module.exports;var process={argv:[],env:{},platform:'web',exit:function(){},stdout:{write:function(s){console.log(String(s).replace(/\\n$/,''))}},nextTick:function(f){setTimeout(f,0)}};"

    /** The page for a .js file, and the number of lines before the file's own first line (to turn an error's line into the file's line). */
    private fun jsPage(code: String): Pair<String, Int> {
        val full = artifactPage("html", "<script>\n$PREAMBLE\n</script><script>\n$code\n</script>")
        val idx = full.indexOf("</script><script>\n") + "</script><script>\n".length
        return full to full.substring(0, idx).count { it == '\n' }
    }

    suspend fun run(ctx: Context, files: List<JarFile>, entry: JarFile, timeoutMs: Long = 8000): Result {
        if (PyRunner.runnable(entry.path)) return PyRunner.run(ctx, files, entry)   // Python runs in its own sealed page
        return runJs(ctx, files, entry, timeoutMs)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun runJs(ctx: Context, files: List<JarFile>, entry: JarFile, timeoutMs: Long): Result = withContext(Dispatchers.Main) {
        val lines = ArrayList<Line>()
        var chars = 0
        val started = SystemClock.uptimeMillis()
        var lastAt = started
        var finished = false
        val (page, offset) = jsPage(entry.content)
        val web = WebView(ctx.applicationContext)
        try {
            web.settings.javaScriptEnabled = true
            web.settings.domStorageEnabled = false
            web.settings.allowFileAccess = false
            web.settings.allowContentAccess = false
            web.settings.javaScriptCanOpenWindowsAutomatically = false
            web.settings.setSupportMultipleWindows(false)
            web.settings.setGeolocationEnabled(false)
            web.settings.databaseEnabled = false
            try { web.settings.blockNetworkLoads = true } catch (_: Exception) { }
            web.webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                    val level = when (m.messageLevel()) {
                        ConsoleMessage.MessageLevel.ERROR -> "error"
                        ConsoleMessage.MessageLevel.WARNING -> "warn"
                        else -> "log"
                    }
                    var text = m.message().orEmpty()
                    val at = m.lineNumber() - offset
                    if (level == "error" && at in 1..entry.content.count { it == '\n' } + 1) text += "  (سطر $at)"
                    lastAt = SystemClock.uptimeMillis()
                    if (lines.size < MAX_LINES && chars < MAX_CHARS) { lines.add(Line(level, text.take(2000))); chars += text.length }
                    return true
                }
            }
            web.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) { finished = true; lastAt = SystemClock.uptimeMillis() }
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    val s = request.url.scheme ?: ""
                    return if (s == "data" || s == "blob" || s == "about") null
                    else WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                }
            }
            web.loadDataWithBaseURL(null, page, "text/html", "utf-8", null)
            var timedOut = false
            while (true) {
                delay(150)
                val t = SystemClock.uptimeMillis()
                if (finished && t - lastAt > 1200) break   // it has finished and been quiet for a moment
                if (t - started > timeoutMs) { timedOut = true; break }
            }
            Result(lines, hung = !finished, stopped = timedOut && finished)
        } finally {
            try { web.stopLoading(); web.destroy() } catch (_: Exception) { }
        }
    }
}
