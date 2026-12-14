package com.candyai

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Edits and new files in the person's Google Docs, Sheets and Slides. Candy only prepares a "gedit" action;
 * nothing here runs before the person pressed "do it" in the confirmation card.
 * Action arguments: [operation, file link, title / range / the old text, the content / the new text].
 */
internal object GoogleEdit {
    /** What happened: a short sentence for the toast, and the link to open when a new file was made. */
    class Done(val text: String, val openLink: String?)

    // The change runs in the app's own scope, not the card's: the card goes away the moment the person presses "do it",
    // and anything tied to it would be cancelled in the middle of the request.
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Called when the person pressed "do it" on the card. */
    fun run(ctx: Context, a: AgentAction) {
        val app = ctx.applicationContext
        Toast.makeText(app, R.string.gedit_working, Toast.LENGTH_SHORT).show()
        appScope.launch {
            try {
                val done = perform(app, a)
                Toast.makeText(app, done.text, Toast.LENGTH_LONG).show()
                done.openLink?.let { link ->
                    try { app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GoogleDocs.Failure) {
                Log.w("GoogleEdit", "failed: ${e.reason}")
                Toast.makeText(app, errorText(app, e), Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Log.w("GoogleEdit", "failed", e)
                Toast.makeText(app, app.getString(R.string.gedit_err_exc, e.javaClass.simpleName + (e.message?.let { ": " + it.take(80) } ?: "")), Toast.LENGTH_LONG).show()
            }
        }
    }

    val OPS = setOf("doc_append", "doc_replace", "doc_new", "sheet_set", "sheet_append", "sheet_new", "slide_add", "slide_replace", "slide_new")

    fun isValid(a: AgentAction): Boolean {
        val op = a.arg(0)
        if (op !in OPS) return false
        if (op.endsWith("_new")) return a.arg(2).isNotBlank() && (op != "slide_new" || a.arg(3).isNotBlank())
        val kind = GoogleDocs.parse(a.arg(1))?.first ?: return false   // parse() = (kind, file id)
        val want = when (op.substringBefore('_')) { "doc" -> "document"; "sheet" -> "spreadsheets"; else -> "presentation" }
        if (kind != want) return false
        return when {
            op.endsWith("_replace") -> a.arg(2).isNotBlank()
            op == "sheet_set" -> a.arg(2).isNotBlank() && a.arg(3).isNotBlank()
            else -> a.arg(3).isNotBlank()
        }
    }

    /** The card's sentence for the person: what is about to change, with a short preview of the new text. */
    fun describe(ctx: Context, a: AgentAction): String {
        val head = ctx.getString(
            when (a.arg(0)) {
                "doc_append" -> R.string.gedit_doc_append
                "doc_replace" -> R.string.gedit_doc_replace
                "doc_new" -> R.string.gedit_doc_new
                "sheet_set" -> R.string.gedit_sheet_set
                "sheet_append" -> R.string.gedit_sheet_append
                "sheet_new" -> R.string.gedit_sheet_new
                "slide_add" -> R.string.gedit_slide_add
                "slide_replace" -> R.string.gedit_slide_replace
                else -> R.string.gedit_slide_new
            },
        )
        val what = when {
            a.arg(0).endsWith("_replace") -> "«${a.arg(2).take(80)}»  ←  «${a.arg(3).take(120)}»"
            a.arg(0).endsWith("_new") -> "«${a.arg(2).take(80)}»\n" + a.arg(3).take(200)
            a.arg(0) == "sheet_set" || a.arg(0) == "sheet_append" -> a.arg(2) + "\n" + a.arg(3).take(240)
            else -> a.arg(3).take(240)
        }
        val more = if (a.arg(3).length > 240 && !a.arg(0).endsWith("_replace")) "…" else ""
        return "$head\n\n$what$more"
    }

    /** For the card: what is in the cells now, so a wrong cell is obvious before pressing "do it". Empty when there is nothing to show. */
    suspend fun preview(ctx: Context, a: AgentAction): String {
        if (a.arg(0) != "sheet_set") return ""
        return try {
            withContext(Dispatchers.IO) {
                val token = Integrations.googleToken(ctx) ?: return@withContext ""
                val id = GoogleDocs.parse(a.arg(1))?.second ?: return@withContext ""
                val range = resolveRange(token, id, a.arg(2))
                val v = GoogleDocs.request(token, "GET", "https://sheets.googleapis.com/v4/spreadsheets/$id/values/${enc(range)}?valueRenderOption=FORMATTED_VALUE", null)
                val rows = v.optJSONArray("values")
                val now = if (rows == null || rows.length() == 0) {
                    ctx.getString(R.string.gedit_cell_empty)
                } else {
                    (0 until minOf(rows.length(), 4)).joinToString("\n") { r ->
                        val row = rows.getJSONArray(r)
                        (0 until minOf(row.length(), 6)).joinToString(" | ") { row.optString(it) }
                    }
                }
                "\n\n" + ctx.getString(R.string.gedit_current, range.replace("'", ""), now.take(200))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ""
        }
    }

    /** Does it with the person's own token. Throws [GoogleDocs.Failure] when Google says no. */
    suspend fun perform(ctx: Context, a: AgentAction): Done = withContext(Dispatchers.IO) {
        val token = Integrations.googleToken(ctx) ?: throw GoogleDocs.Failure("reconnect")
        val op = a.arg(0)
        val fileId = if (op.endsWith("_new")) "" else (GoogleDocs.parse(a.arg(1))?.second ?: throw GoogleDocs.Failure("not_a_google_file"))
        val find = a.arg(2)
        val text = a.args.getOrNull(3).orEmpty()   // not trimmed: the new text keeps its own spaces and lines
        when (op) {
            "doc_append" -> {
                GoogleDocs.request(token, "POST", "https://docs.googleapis.com/v1/documents/$fileId:batchUpdate",
                    JSONObject().put("requests", JSONArray().put(JSONObject().put("insertText", JSONObject().put("text", "\n" + text).put("endOfSegmentLocation", JSONObject())))))
                Done(ctx.getString(R.string.gedit_done_doc_append), null)
            }
            "doc_replace", "slide_replace" -> {
                val url = if (op == "doc_replace") "https://docs.googleapis.com/v1/documents/$fileId:batchUpdate" else "https://slides.googleapis.com/v1/presentations/$fileId:batchUpdate"
                val r = GoogleDocs.request(token, "POST", url, JSONObject().put("requests", JSONArray().put(JSONObject().put("replaceAllText",
                    JSONObject().put("containsText", JSONObject().put("text", find).put("matchCase", true)).put("replaceText", text)))))
                val n = r.optJSONArray("replies")?.optJSONObject(0)?.optJSONObject("replaceAllText")?.optInt("occurrencesChanged", 0) ?: 0
                if (n == 0) throw GoogleDocs.Failure("nothing_found")
                Done(ctx.getString(R.string.gedit_done_replace, n), null)
            }
            "doc_new" -> {
                val d = GoogleDocs.request(token, "POST", "https://docs.googleapis.com/v1/documents", JSONObject().put("title", find))
                val id = d.getString("documentId")
                if (text.isNotBlank()) {
                    GoogleDocs.request(token, "POST", "https://docs.googleapis.com/v1/documents/$id:batchUpdate",
                        JSONObject().put("requests", JSONArray().put(JSONObject().put("insertText", JSONObject().put("text", text).put("location", JSONObject().put("index", 1))))))
                }
                Done(ctx.getString(R.string.gedit_done_new), "https://docs.google.com/document/d/$id/edit")
            }
            "sheet_set" -> {
                val range = resolveRange(token, fileId, find)
                val r = GoogleDocs.request(token, "PUT", "https://sheets.googleapis.com/v4/spreadsheets/$fileId/values/${enc(range)}?valueInputOption=USER_ENTERED",
                    JSONObject().put("range", range).put("majorDimension", "ROWS").put("values", rows(text)))
                Done(ctx.getString(R.string.gedit_done_cells, r.optInt("updatedCells", 0)), null)
            }
            "sheet_append" -> {
                val range = resolveRange(token, fileId, find.ifBlank { "A1" })
                val r = GoogleDocs.request(token, "POST", "https://sheets.googleapis.com/v4/spreadsheets/$fileId/values/${enc(range)}:append?valueInputOption=USER_ENTERED&insertDataOption=INSERT_ROWS",
                    JSONObject().put("majorDimension", "ROWS").put("values", rows(text)))
                Done(ctx.getString(R.string.gedit_done_cells, r.optJSONObject("updates")?.optInt("updatedCells", 0) ?: 0), null)
            }
            "sheet_new" -> {
                val s = GoogleDocs.request(token, "POST", "https://sheets.googleapis.com/v4/spreadsheets", JSONObject().put("properties", JSONObject().put("title", find)))
                val id = s.getString("spreadsheetId")
                if (text.isNotBlank()) {
                    GoogleDocs.request(token, "PUT", "https://sheets.googleapis.com/v4/spreadsheets/$id/values/A1?valueInputOption=USER_ENTERED",
                        JSONObject().put("range", "A1").put("majorDimension", "ROWS").put("values", rows(text)))
                }
                Done(ctx.getString(R.string.gedit_done_new), "https://docs.google.com/spreadsheets/d/$id/edit")
            }
            "slide_add" -> {
                GoogleDocs.request(token, "POST", "https://slides.googleapis.com/v1/presentations/$fileId:batchUpdate", JSONObject().put("requests", slideRequests(text)))
                Done(ctx.getString(R.string.gedit_done_slides), null)
            }
            else -> {   // slide_new
                val p = GoogleDocs.request(token, "POST", "https://slides.googleapis.com/v1/presentations", JSONObject().put("title", find))
                val id = p.getString("presentationId")
                val first = p.optJSONArray("slides")?.optJSONObject(0)?.optString("objectId").orEmpty()   // the empty first slide goes away
                val reqs = slideRequests(text)
                if (first.isNotEmpty()) reqs.put(JSONObject().put("deleteObject", JSONObject().put("objectId", first)))
                GoogleDocs.request(token, "POST", "https://slides.googleapis.com/v1/presentations/$id:batchUpdate", JSONObject().put("requests", reqs))
                Done(ctx.getString(R.string.gedit_done_new), "https://docs.google.com/presentation/d/$id/edit")
            }
        }
    }

    /** What to tell the person when Google said no (or the permission is missing). */
    fun errorText(ctx: Context, f: GoogleDocs.Failure): String = when {
        f.reason == "reconnect" -> ctx.getString(R.string.gedit_err_reconnect)
        f.reason == "no_access" -> ctx.getString(R.string.gedit_err_access)
        f.reason == "nothing_found" -> ctx.getString(R.string.gedit_err_nothing)
        f.reason == "not_found" -> ctx.getString(R.string.gedit_err_notfound)
        f.reason.startsWith("bad_request:") -> ctx.getString(R.string.gedit_err_bad, f.reason.removePrefix("bad_request:"))
        else -> ctx.getString(R.string.gedit_err_http, f.reason)
    }

    private val CELLS = Regex("^\\$?[A-Za-z]{1,3}\\$?\\d*(:\\$?[A-Za-z]{1,3}\\$?\\d*)?$")

    /** For comparing tab names loosely: case, spaces, Arabic diacritics and the common letter variants do not matter. */
    private fun loose(t: String) = t.lowercase()
        .replace(Regex("[\\u064B-\\u065F\\u0670\\u0640\\u200E\\u200F\\s]"), "")
        .replace(Regex("[أإآ]"), "ا").replace('ى', 'ي').replace('ة', 'ه')

    /** The tab the model meant: the exact name, else the same name loosely, else the only tab there is. Null when it is ambiguous. */
    fun matchTab(titles: List<String>, wanted: String): String? =
        titles.firstOrNull { it == wanted } ?: titles.firstOrNull { loose(it) == loose(wanted) } ?: titles.singleOrNull()

    /**
     * Turns the range the model wrote ("الصفحة!D17", "Sheet1", "D17") into one Google accepts: the tab name is checked
     * against the real tabs of the file and always put in quotes. A range with no tab name means the first tab.
     */
    private fun resolveRange(token: String, fileId: String, range: String): String {
        val bang = range.lastIndexOf('!')
        val wanted: String
        val cell: String
        if (bang >= 0) {
            wanted = range.substring(0, bang).trim().removeSurrounding("'")
            cell = range.substring(bang + 1).trim()
        } else if (CELLS.matches(range.trim())) {
            return range.trim()
        } else {
            wanted = range.trim().removeSurrounding("'")
            cell = ""
        }
        val meta = GoogleDocs.request(token, "GET", "https://sheets.googleapis.com/v4/spreadsheets/$fileId?fields=sheets.properties.title", null)
        val sheets = meta.optJSONArray("sheets") ?: JSONArray()
        val titles = (0 until sheets.length()).map { sheets.getJSONObject(it).getJSONObject("properties").getString("title") }
        val tab = matchTab(titles, wanted)
            ?: throw GoogleDocs.Failure("bad_request:ملقتش ورقة اسمها «$wanted». الأوراق في الملف: " + titles.joinToString("، "))
        val quoted = "'" + tab.replace("'", "''") + "'"
        return if (cell.isEmpty()) quoted else "$quoted!$cell"
    }

    private fun enc(range: String) = URLEncoder.encode(range, "UTF-8").replace("+", "%20")

    /** Tab-separated lines into the rows Sheets wants. */
    private fun rows(text: String): JSONArray {
        val out = JSONArray()
        for (line in text.split('\n')) {
            val row = JSONArray()
            for (cell in line.trimEnd('\r').split('\t')) row.put(cell)
            out.put(row)
        }
        return out
    }

    /** Slides are separated by a line with only "---"; the first line of each is its title and the rest is the body. */
    private fun slideRequests(text: String): JSONArray {
        val reqs = JSONArray()
        val stamp = System.currentTimeMillis()
        val slides = text.split(Regex("(?m)^\\s*---\\s*$")).map { it.trim() }.filter { it.isNotEmpty() }
        for ((i, s) in slides.withIndex()) {
            val title = s.lineSequence().first().trim()
            val body = s.lineSequence().drop(1).joinToString("\n").trim()
            val sid = "candy_s${i}_$stamp"
            val tid = "candy_t${i}_$stamp"
            val bid = "candy_b${i}_$stamp"
            reqs.put(JSONObject().put("createSlide", JSONObject()
                .put("objectId", sid)
                .put("slideLayoutReference", JSONObject().put("predefinedLayout", "TITLE_AND_BODY"))
                .put("placeholderIdMappings", JSONArray()
                    .put(JSONObject().put("layoutPlaceholder", JSONObject().put("type", "TITLE").put("index", 0)).put("objectId", tid))
                    .put(JSONObject().put("layoutPlaceholder", JSONObject().put("type", "BODY").put("index", 0)).put("objectId", bid)))))
            reqs.put(JSONObject().put("insertText", JSONObject().put("objectId", tid).put("text", title)))
            if (body.isNotEmpty()) reqs.put(JSONObject().put("insertText", JSONObject().put("objectId", bid).put("text", body)))
        }
        return reqs
    }
}
