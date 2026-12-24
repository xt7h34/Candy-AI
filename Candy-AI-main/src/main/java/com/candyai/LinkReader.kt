package com.candyai

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.util.Base64
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume

/** What a link turned out to hold. */
internal class LinkPage(val title: String, val text: String)

/**
 * Links this phone reads better than the server can, before the message is sent:
 *  - a Google Doc, Sheet or Slides file, through the person's own Google account (the "Connections" page);
 *  - a page that blocks the server's data centre (ChatGPT's shared chats), through the phone's own browser, which is a real device.
 * What is read goes with the message as a small text attachment named "رابط: <the link>"; the server sees that name and does not open the link again.
 */
internal object LinkReader {
    private val URL_RE = Regex("""https?://[^\s<>"'`\])}،؛]+""")
    private val PHONE = Regex("""^https?://([\w-]+\.)*(chatgpt\.com|chat\.openai\.com)/share/""", RegexOption.IGNORE_CASE)
    private val BLOCK = Regex(
        "unable to load site|just a moment|verify you are human|checking your browser|enable javascript and cookies|attention required|access denied|are you a robot|captcha",
        RegexOption.IGNORE_CASE,
    )
    private const val MAX_CHARS = 30_000

    fun urls(text: String, max: Int = 3): List<String> =
        URL_RE.findAll(text).map { it.value.trimEnd('.', ',', ';', ':', '!', '?', '؟', '…') }.distinct().take(max).toList()

    private fun wantsPhone(url: String) = Store.linkPhoneRead && PHONE.containsMatchIn(url)
    private fun wantsGoogle(url: String) = Store.linkGoogle && GoogleDocs.matches(url)

    /** Is there a link in [text] that this phone is going to read (so the chat can say "reading the link...")? */
    fun wants(text: String): Boolean = urls(text).any { wantsPhone(it) || wantsGoogle(it) }

    suspend fun attachmentsFor(ctx: Context, text: String, room: Int): List<Pending> {
        if (room <= 0) return emptyList()
        val out = ArrayList<Pending>()
        for (u in urls(text)) {
            if (out.size >= room) break
            val page = try { read(ctx, u) } catch (_: Exception) { null } ?: continue
            val body = (if (page.title.isNotBlank()) page.title + "\n\n" else "") + page.text
            out.add(
                Pending(
                    "text", "text/plain", ("رابط: $u").take(80),
                    Base64.encodeToString(body.toByteArray(Charsets.UTF_8), Base64.NO_WRAP), null,
                ),
            )
        }
        return out
    }

    private suspend fun read(ctx: Context, url: String): LinkPage? {
        if (wantsGoogle(url)) {
            val token = Integrations.googleToken(ctx) ?: return null
            return try { GoogleDocs.read(token, url) } catch (_: GoogleDocs.Failure) { null }
        }
        if (wantsPhone(url)) return viaWebView(ctx, url)
        return null
    }

    /** Opens the page in a hidden browser, waits until what it shows stops changing, and takes its text. */
    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun viaWebView(ctx: Context, url: String): LinkPage? = withContext(Dispatchers.Main) {
        val wv = WebView(ctx.applicationContext)
        try {
            wv.settings.javaScriptEnabled = true
            wv.settings.domStorageEnabled = true
            wv.settings.blockNetworkImage = true
            // a normal phone browser does not say "wv" in its name; the page is opened by the person's own request
            wv.settings.userAgentString = wv.settings.userAgentString.replace("; wv", "")
            var finished = false
            wv.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) { finished = true }
            }
            wv.loadUrl(url)
            val start = SystemClock.uptimeMillis()
            var last = ""
            var same = 0
            while (SystemClock.uptimeMillis() - start < 14_000) {
                delay(700)
                if (!finished) continue
                val now = evalText(wv)
                if (now.length >= 200 && now == last) { same++; if (same >= 2) break } else same = 0
                last = now
            }
            val text = last.trim()
            if (text.length < 200 || (text.length < 1500 && BLOCK.containsMatchIn(text))) null
            else LinkPage(wv.title ?: "", text.take(MAX_CHARS))
        } finally {
            wv.stopLoading()
            wv.destroy()
        }
    }

    private suspend fun evalText(wv: WebView): String = suspendCancellableCoroutine { cont ->
        wv.evaluateJavascript("(document.body && document.body.innerText) || ''") { v ->
            val s = try { (JSONTokener(v ?: "\"\"").nextValue() as? String) ?: "" } catch (_: Exception) { "" }
            if (cont.isActive) cont.resume(s)
        }
    }
}

/** Reads a Google Doc, Sheet or Slides file with the person's own token (read-only). */
internal object GoogleDocs {
    class Failure(val reason: String) : Exception(reason)

    private val FILE = Regex("""https://docs\.google\.com/(document|spreadsheets|presentation)/d/([\w-]+)""")
    private const val MAX = 60_000

    fun matches(url: String) = FILE.containsMatchIn(url)

    suspend fun read(token: String, url: String): LinkPage = withContext(Dispatchers.IO) {
        val m = FILE.find(url) ?: throw Failure("not_a_google_file")
        val id = m.groupValues[2]
        when (m.groupValues[1]) {
            "document" -> doc(token, id)
            "spreadsheets" -> sheet(token, id, Regex("""[#?&]gid=(\d+)""").find(url)?.groupValues?.get(1))
            else -> slides(token, id)
        }
    }

    private fun get(token: String, url: String): JSONObject = request(token, "GET", url, null)

    /** One call to a Google API with the person's token. Writes go through here too (always after the person confirmed in the card). */
    fun request(token: String, method: String, url: String, body: JSONObject?): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            if (method == "PATCH") {
                // HttpURLConnection has no PATCH: Google APIs accept a POST with this header instead
                c.requestMethod = "POST"
                c.setRequestProperty("X-HTTP-Method-Override", "PATCH")
            } else {
                c.requestMethod = method
            }
            c.connectTimeout = 15_000
            c.readTimeout = 45_000
            c.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            when {
                code == 401 -> throw Failure("reconnect")
                code == 403 -> throw Failure("no_access")   // not allowed for this account (view only?), or the API is off in the Google project, or the permission is read-only
                code == 404 -> throw Failure("not_found")
                code == 400 -> throw Failure("bad_request:" + (try { JSONObject(text).optJSONObject("error")?.optString("message") } catch (_: Exception) { null }).orEmpty().take(160))
                code !in 200..299 -> throw Failure("http_$code")
            }
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            c.disconnect()
        }
    }

    /** What Google's answer means for the person (the same mapping for every call). */
    fun failureFor(code: Int, text: String): Failure = when (code) {
        401 -> Failure("reconnect")
        403 -> Failure("no_access")
        404 -> Failure("not_found")
        400 -> Failure("bad_request:" + (try { JSONObject(text).optJSONObject("error")?.optString("message") } catch (_: Exception) { null }).orEmpty().take(160))
        else -> Failure("http_$code")
    }

    /** A raw GET (file contents or an export), up to [maxBytes]. */
    fun download(token: String, url: String, maxBytes: Int): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "GET"
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.setRequestProperty("Authorization", "Bearer $token")
            val code = c.responseCode
            if (code !in 200..299) throw failureFor(code, c.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty())
            val out = java.io.ByteArrayOutputStream()
            c.inputStream.use { ins ->
                val buf = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val n = ins.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) throw Failure("too_large")
                    out.write(buf, 0, n)
                }
            }
            return out.toByteArray()
        } finally {
            c.disconnect()
        }
    }

    /** A POST with a body that is not JSON (a file upload). */
    fun upload(token: String, url: String, contentType: String, body: ByteArray): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.doOutput = true
            c.setRequestProperty("Authorization", "Bearer $token")
            c.setRequestProperty("Content-Type", contentType)
            c.outputStream.use { it.write(body) }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw failureFor(code, text)
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            c.disconnect()
        }
    }

    /** The file id and kind ("document", "spreadsheets", "presentation") of a Google file link. */
    fun parse(url: String): Pair<String, String>? = FILE.find(url)?.let { it.groupValues[1] to it.groupValues[2] }

    // ---- Docs ----
    private fun doc(token: String, id: String): LinkPage {
        val j = get(token, "https://docs.googleapis.com/v1/documents/$id")
        val sb = StringBuilder()
        docBody(j.optJSONObject("body")?.optJSONArray("content"), sb)
        return LinkPage(j.optString("title"), sb.toString().take(MAX))
    }

    private fun docBody(content: JSONArray?, sb: StringBuilder) {
        if (content == null) return
        for (i in 0 until content.length()) {
            if (sb.length > MAX) return
            val el = content.getJSONObject(i)
            val els = el.optJSONObject("paragraph")?.optJSONArray("elements")
            if (els != null) {
                for (k in 0 until els.length()) {
                    val run = els.getJSONObject(k).optJSONObject("textRun")
                    if (run != null) sb.append(run.optString("content"))
                }
            }
            val rows = el.optJSONObject("table")?.optJSONArray("tableRows")
            if (rows != null) {
                for (r in 0 until rows.length()) {
                    val cells = rows.getJSONObject(r).optJSONArray("tableCells") ?: continue
                    for (k in 0 until cells.length()) {
                        val cell = StringBuilder()
                        docBody(cells.getJSONObject(k).optJSONArray("content"), cell)
                        sb.append(cell.toString().trim().replace('\n', ' ')).append('\t')
                    }
                    sb.append('\n')
                }
            }
        }
    }

    // ---- Sheets ----
    private fun sheet(token: String, id: String, gid: String?): LinkPage {
        val meta = get(token, "https://sheets.googleapis.com/v4/spreadsheets/$id?fields=properties.title,sheets.properties(sheetId,title)")
        val sheets = meta.optJSONArray("sheets") ?: JSONArray()
        val names = ArrayList<String>()
        for (i in 0 until sheets.length()) {
            val p = sheets.getJSONObject(i).getJSONObject("properties")
            if (gid == null || p.optLong("sheetId").toString() == gid) names.add(p.getString("title"))
        }
        val sb = StringBuilder()
        for (name in names.take(if (gid != null) 1 else 5)) {
            val range = URLEncoder.encode("'" + name.replace("'", "''") + "'", "UTF-8").replace("+", "%20")
            val v = get(token, "https://sheets.googleapis.com/v4/spreadsheets/$id/values/$range?valueRenderOption=FORMATTED_VALUE")
            // every cell with its own address (B33=...), empty cells left out: a model cannot be trusted to count 33 lines down
            sb.append("=== ").append(name).append(" (كل سطر = صف، وكل خلية مكتوبة بعنوانها، والخلايا الفاضية مش ظاهرة) ===\n")
            val rows = v.optJSONArray("values") ?: continue
            for (r in 0 until minOf(rows.length(), 1000)) {
                val row = rows.getJSONArray(r)
                val line = StringBuilder()
                for (k in 0 until row.length()) {
                    val cell = row.optString(k)
                    if (cell.isEmpty()) continue
                    if (line.isNotEmpty()) line.append(" | ")
                    line.append(colName(k)).append(r + 1).append('=').append(cell.replace('\n', ' '))
                }
                if (line.isNotEmpty()) sb.append(line).append('\n')
            }
            if (sb.length > MAX) break
        }
        return LinkPage(meta.optJSONObject("properties")?.optString("title") ?: "", sb.toString().take(MAX))
    }

    /** 0 -> A, 25 -> Z, 26 -> AA ... */
    fun colName(index: Int): String {
        var n = index
        val sb = StringBuilder()
        do {
            sb.insert(0, ('A' + n % 26))
            n = n / 26 - 1
        } while (n >= 0)
        return sb.toString()
    }

    // ---- Slides ----
    private fun slides(token: String, id: String): LinkPage {
        val j = get(token, "https://slides.googleapis.com/v1/presentations/$id")
        val list = j.optJSONArray("slides") ?: JSONArray()
        val sb = StringBuilder()
        for (i in 0 until list.length()) {
            sb.append("--- شريحة ").append(i + 1).append(" ---\n")
            val els = list.getJSONObject(i).optJSONArray("pageElements") ?: continue
            for (k in 0 until els.length()) element(els.getJSONObject(k), sb)
            if (sb.length > MAX) break
        }
        return LinkPage(j.optString("title"), sb.toString().take(MAX))
    }

    private fun element(el: JSONObject, sb: StringBuilder) {
        el.optJSONObject("shape")?.optJSONObject("text")?.let { slideText(it, sb) }
        val rows = el.optJSONObject("table")?.optJSONArray("tableRows")
        if (rows != null) {
            for (r in 0 until rows.length()) {
                val cells = rows.getJSONObject(r).optJSONArray("tableCells") ?: continue
                for (k in 0 until cells.length()) cells.getJSONObject(k).optJSONObject("text")?.let { slideText(it, sb) }
            }
        }
        val kids = el.optJSONObject("elementGroup")?.optJSONArray("children")
        if (kids != null) for (k in 0 until kids.length()) element(kids.getJSONObject(k), sb)
    }

    private fun slideText(t: JSONObject, sb: StringBuilder) {
        val te = t.optJSONArray("textElements") ?: return
        for (i in 0 until te.length()) {
            val run = te.getJSONObject(i).optJSONObject("textRun")
            if (run != null) sb.append(run.optString("content"))
        }
        if (sb.isNotEmpty() && sb[sb.length - 1] != '\n') sb.append('\n')
    }
}
