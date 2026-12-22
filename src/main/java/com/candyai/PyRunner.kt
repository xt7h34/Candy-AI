package com.candyai

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.util.Base64
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream

/**
 * Runs a Python file of a jar on the phone with Pyodide (CPython compiled to WebAssembly, bundled in the app under assets/pyodide), in a WebView that
 * has no way out: every request is answered by the app itself (only the Pyodide files and the libraries already downloaded exist, everything else is
 * refused) and a content policy keeps the page from reaching any other address. There is no network and no pip; libraries from Pyodide's list are
 * downloaded by the app beforehand (see [PyPackages]), and input() ends at once.
 * What the program prints and the errors it throws come back through the console, like for JavaScript.
 */
internal object PyRunner {
    const val DONE = "__CANDY_PY_DONE__"
    private const val IMG = "__CANDY_IMG__"
    private const val HOST = "pyodide.local"
    private const val MAX_LINES = 300
    private const val MAX_CHARS = 20_000
    private const val MAX_INPUT_CHARS = 2_000_000

    private val ASSETS = mapOf(
        "pyodide.js" to "text/javascript", "runner.js" to "text/javascript", "pyodide.asm.mjs" to "text/javascript",
        "pyodide.asm.wasm" to "application/wasm", "python_stdlib.zip" to "application/zip", "pyodide-lock.json" to "application/json",
    )

    fun runnable(path: String) = path.lowercase().endsWith(".py")

    /** The page: it can load scripts and data only from the app's own Pyodide folder, and connect nowhere else. */
    private val PAGE = "<!doctype html><html><head><meta charset=\"utf-8\">" +
        "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; script-src https://$HOST 'unsafe-inline' 'unsafe-eval' 'wasm-unsafe-eval' blob:; connect-src https://$HOST data: blob:; img-src data:\">" +
        "</head><body><script src=\"/pyodide/pyodide.js\"></script><script src=\"/pyodide/runner.js\"></script></body></html>"

    /** The jar's files as the JSON text the page receives (path -> content), within a size limit. */
    fun filesJson(files: List<JarFile>): String {
        val o = JSONObject()
        var n = 0
        for (f in files) {
            if (n + f.content.length > MAX_INPUT_CHARS) continue
            o.put(f.path, f.content)
            n += f.content.length
        }
        return o.toString()
    }

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun run(ctx: Context, files: List<JarFile>, entry: JarFile, timeoutMs: Long = 60_000L): CodeRunner.Result = withContext(Dispatchers.Main) {
        val packages = withContext(Dispatchers.IO) { PyPackages.needed(ctx, files).filter { PyPackages.has(ctx, it) } }
        val names = JSONArray().also { a -> packages.forEach { a.put(PyPackages.lock(ctx)[it]?.name ?: it) } }.toString()
        val limit = if (packages.isEmpty()) timeoutMs else maxOf(timeoutMs, 180_000L)   // unpacking big libraries takes a while on a phone
        val images = ArrayList<ByteArray>()
        val lines = ArrayList<CodeRunner.Line>()
        var chars = 0
        var done = false
        var loaded = false
        val started = SystemClock.uptimeMillis()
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
            web.webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                    val text = m.message().orEmpty()
                    if (text == DONE) { done = true; return true }
                    if (text.startsWith(IMG)) {   // a chart, as a PNG
                        if (images.size < 4) try { images.add(Base64.decode(text.substring(IMG.length), Base64.DEFAULT)) } catch (_: Exception) { }
                        return true
                    }
                    val level = when (m.messageLevel()) {
                        ConsoleMessage.MessageLevel.ERROR -> "error"
                        ConsoleMessage.MessageLevel.WARNING -> "warn"
                        else -> "log"
                    }
                    if (lines.size < MAX_LINES && chars < MAX_CHARS) { lines.add(CodeRunner.Line(level, text.take(2000))); chars += text.length }
                    return true
                }
            }
            web.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    if (loaded) return
                    loaded = true
                    view.evaluateJavascript("window.__runPy(" + ArtStore.jsStr(filesJson(files)) + "," + ArtStore.jsStr(entry.path) + ",\"https://$HOST/pyodide/\"," + ArtStore.jsStr(names) + ")", null)
                }
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    val u = request.url
                    val s = u.scheme ?: ""
                    if (s == "data" || s == "blob" || s == "about") return null
                    val name = u.lastPathSegment
                    val ours = u.host == HOST && u.path?.startsWith("/pyodide/") == true && name != null
                    if (ours && name != null && name.endsWith(".whl")) {   // a library the app downloaded earlier
                        val f = PyPackages.cached(ctx.applicationContext, name)
                        if (f != null) return WebResourceResponse("application/zip", null, 200, "OK", mapOf("Access-Control-Allow-Origin" to "*"), f.inputStream())
                    }
                    val mime = if (ours) ASSETS[name] else null
                    if (mime != null) {
                        try {
                            return WebResourceResponse(
                                mime, if (mime.startsWith("text")) "utf-8" else null, 200, "OK",
                                mapOf("Access-Control-Allow-Origin" to "*", "Cache-Control" to "no-store"), ctx.applicationContext.assets.open("pyodide/$name"),
                            )
                        } catch (_: Exception) { /* falls through to the refusal */ }
                    }
                    return WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                }
            }
            web.loadDataWithBaseURL("https://$HOST/", PAGE, "text/html", "utf-8", null)
            var timedOut = false
            while (!done) {
                delay(200)
                if (SystemClock.uptimeMillis() - started > limit) { timedOut = true; break }
            }
            if (timedOut) lines.add(CodeRunner.Line("error", ctx.getString(R.string.run_py_timeout)))
            CodeRunner.Result(lines, hung = timedOut, stopped = false, images = images)
        } finally {
            try { web.stopLoading(); web.destroy() } catch (_: Exception) { }
        }
    }
}
