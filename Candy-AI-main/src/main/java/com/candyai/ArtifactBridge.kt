package com.candyai

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** The small private notebook each work keeps on this phone (window.candy.store), and the helpers that put text into a page safely. */
internal object ArtStore {
    const val MAX_BYTES = 200_000
    const val MAX_KEYS = 200
    const val MAX_KEY = 100

    private fun parse(blob: String): JSONObject = try { if (blob.isBlank()) JSONObject() else JSONObject(blob) } catch (_: Exception) { JSONObject() }

    /** The JSON text saved under [key], or "" when there is none. */
    fun get(blob: String, key: String): String = parse(blob).optString(key, "")

    /** The notebook after saving [json] under [key], or null when it would not fit (too big, too many keys, or a bad key). */
    fun set(blob: String, key: String, json: String): String? {
        if (key.isBlank() || key.length > MAX_KEY) return null
        val o = parse(blob)
        if (!o.has(key) && o.length() >= MAX_KEYS) return null
        o.put(key, json)
        val out = o.toString()
        return if (out.toByteArray(Charsets.UTF_8).size > MAX_BYTES) null else out
    }

    fun remove(blob: String, key: String): String { val o = parse(blob); o.remove(key); return o.toString() }

    /** The keys as a JSON array text. */
    fun keys(blob: String): String { val a = JSONArray(); val it = parse(blob).keys(); while (it.hasNext()) a.put(it.next()); return a.toString() }

    /** [s] as a JavaScript string literal that can sit inside evaluateJavascript. */
    fun jsStr(s: String): String {
        val sb = StringBuilder("\"")
        for (ch in s) when (ch) {
            '\\' -> sb.append("\\\\")
            '"' -> sb.append("\\\"")
            '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r")
            '<' -> sb.append("\\u003c")
            '\u2028' -> sb.append("\\u2028")
            '\u2029' -> sb.append("\\u2029")
            else -> if (ch < ' ') sb.append(String.format("\\u%04x", ch.code)) else sb.append(ch)
        }
        return sb.append('"').toString()
    }
}

/**
 * What a work opened from "Works" can use besides its own code: window.candy.ask (Candy answers a question), candy.store (it remembers things on this phone),
 * and candy.calendar / candy.tasks (read-only, only after the person agreed on a card for that work). Nothing else leaves the page.
 * The page text that defines window.candy is [SHIM]; it goes in the head so it exists before the work's own scripts run.
 */
internal class ArtifactBridge(
    private val ctx: Context,
    private val artifactId: String,
    private val title: String,
    private val scope: CoroutineScope,
    /** Ask the person whether this work may read [service] ("calendar" or "tasks"); [done] gets the answer. Runs on the main thread. */
    private val askConsent: (service: String, done: (Boolean) -> Unit) -> Unit,
) {
    var web: WebView? = null
    private var asks = 0
    private val main = Handler(Looper.getMainLooper())
    private val store get() = ctx.getSharedPreferences("artifact_store", Context.MODE_PRIVATE)
    private val consent get() = ctx.getSharedPreferences("artifact_consent", Context.MODE_PRIVATE)

    @JavascriptInterface fun storeGet(key: String): String = ArtStore.get(store.getString(artifactId, "") ?: "", key)

    @JavascriptInterface fun storeSet(key: String, json: String): Boolean = synchronized(this) {
        val n = ArtStore.set(store.getString(artifactId, "") ?: "", key, json) ?: return false
        store.edit().putString(artifactId, n).apply()
        true
    }

    @JavascriptInterface fun storeRemove(key: String) = synchronized(this) {
        store.edit().putString(artifactId, ArtStore.remove(store.getString(artifactId, "") ?: "", key)).apply()
    }

    @JavascriptInterface fun storeKeys(): String = ArtStore.keys(store.getString(artifactId, "") ?: "")

    @JavascriptInterface fun ask(id: String, prompt: String) {
        if (asks >= MAX_ASKS) { done(id, false, "too_many"); return }
        asks++
        scope.launch {
            try { done(id, true, Api.artifactAsk(title, prompt)) }
            catch (e: ApiException) { done(id, false, if (e.status == 429) "limit" else "failed") }
            catch (_: Exception) { done(id, false, "offline") }
        }
    }

    @JavascriptInterface fun read(id: String, what: String) {
        val service = if (what == "tasks") "tasks" else "calendar"
        if (!(if (service == "tasks") Store.linkTasks else Store.linkCalendar)) { done(id, false, "not_linked"); return }
        main.post {
            if (consent.getBoolean("$artifactId:$service", false)) fetch(id, service)
            else askConsent(service) { ok ->
                if (ok) { consent.edit().putBoolean("$artifactId:$service", true).apply(); fetch(id, service) } else done(id, false, "denied")
            }
        }
    }

    private fun fetch(id: String, service: String) {
        scope.launch {
            try {
                val text = if (service == "tasks") GoogleData.tasks(ctx) else GoogleData.calendar(ctx)
                if (text == null) done(id, false, "not_linked") else done(id, true, text)
            } catch (_: Exception) { done(id, false, "failed") }
        }
    }

    private fun done(id: String, ok: Boolean, text: String) {
        main.post { web?.evaluateJavascript("window.__candyDone(${ArtStore.jsStr(id)},$ok,${ArtStore.jsStr(text)})", null) }
    }

    companion object {
        const val MAX_ASKS = 20

        /** In the head of the page: defines window.candy on top of the native object. Errors are short codes: too_many, limit, failed, offline, not_linked, denied, storage_full. */
        const val SHIM = "<script>(function(){var N=window.CandyNative;if(!N)return;var P={},n=0;" +
            "window.__candyDone=function(i,ok,v){var p=P[i];if(!p)return;delete P[i];ok?p.r(v):p.j(new Error(v))};" +
            "function call(f,a){return new Promise(function(r,j){var i='c'+(++n);P[i]={r:r,j:j};try{f(i,String(a))}catch(e){delete P[i];j(e)}})}" +
            "function parse(s){try{return s?JSON.parse(s):null}catch(e){return null}}" +
            "window.candy={ask:function(p){return call(function(i,a){N.ask(i,a)},p)}," +
            "calendar:function(){return call(function(i,a){N.read(i,a)},'calendar')},tasks:function(){return call(function(i,a){N.read(i,a)},'tasks')}," +
            "store:{get:function(k){return Promise.resolve(parse(N.storeGet(String(k))))}," +
            "set:function(k,v){return new Promise(function(r,j){var s=JSON.stringify(v===undefined?null:v);N.storeSet(String(k),s)?r():j(new Error('storage_full'))})}," +
            "remove:function(k){N.storeRemove(String(k));return Promise.resolve()},keys:function(){return Promise.resolve(parse(N.storeKeys())||[])}}}})()</script>"
    }
}
