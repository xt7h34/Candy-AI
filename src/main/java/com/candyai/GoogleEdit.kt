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
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * Edits and new files in the person's Google Docs, Sheets and Slides. Candy only prepares a "gedit" action;
 * nothing here runs before the person pressed "do it" in the confirmation card.
 * Action arguments: [operation, file link, title / range / the old text, the content / the new text].
 */
internal object GoogleEdit {
    /** What happened: a short sentence for the toast, and the link to open when a new file was made. */
    class Done(val text: String, val openLink: String?, val name: String = "")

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
                    when (Store.gOpenMode) {
                        0 -> try { app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { }
                        1 -> if (Store.capsuleLook != 2) CapsuleOutbox.say(done.text, done.name, link)   // a button on the capsule
                        else -> { }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GoogleDocs.Failure) {
                Log.w("GoogleEdit", "failed: ${e.reason}"); Store.lastError = "${a.arg(0)}: ${e.reason.take(120)}"
                Toast.makeText(app, errorText(app, e), Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Log.w("GoogleEdit", "failed", e); Store.lastError = "${a.arg(0)}: ${e.javaClass.simpleName}"
                Toast.makeText(app, app.getString(R.string.gedit_err_exc, e.javaClass.simpleName + (e.message?.let { ": " + it.take(80) } ?: "")), Toast.LENGTH_LONG).show()
            }
        }
    }

    /**
     * A read (Drive or Gmail search, or opening one file or message) after the person approved the card. It runs in the app's own scope,
     * and the result is handed back through [onResult] as the text of a new message plus what was read, which goes to Candy.
     */
    fun runRead(ctx: Context, a: AgentAction, onResult: (String, Pending) -> Unit) {
        val app = ctx.applicationContext
        Toast.makeText(app, R.string.gedit_working, Toast.LENGTH_SHORT).show()
        appScope.launch {
            try {
                val (text, pending) = when (a.arg(0)) {
                    "drive_search" -> {
                        val r = GoogleDrive.search(app, a.arg(1), a.arg(2))
                        app.getString(R.string.gedit_read_search_drive, a.arg(1).ifBlank { a.arg(2) }) to textAtt("درايف: نتيجة البحث", r)
                    }
                    "drive_read" -> {
                        val r = GoogleDrive.read(app, a.arg(1))
                        app.getString(R.string.gedit_read_file, r.title) to (r.file ?: textAtt("درايف: ${r.title}", "${r.title}\n\n${r.text.orEmpty()}"))
                    }
                    "mail_search" -> {
                        val r = GoogleMail.search(app, a.arg(1))
                        app.getString(R.string.gedit_read_search_mail, a.arg(1)) to textAtt("إيميل: نتيجة البحث", r)
                    }
                    "form_read" -> {
                        val (t, body) = GoogleForms.read(app, a.arg(1))
                        app.getString(R.string.gedit_read_form, t) to textAtt("فورم: $t", body)
                    }
                    else -> {
                        val r = GoogleMail.read(app, a.arg(1))
                        app.getString(R.string.gedit_read_mail, r.subject) to textAtt("إيميل: ${r.subject}", r.text)
                    }
                }
                onResult(text, pending)
            } catch (e: CancellationException) {
                throw e
            } catch (e: GoogleDocs.Failure) {
                Log.w("GoogleEdit", "read failed: ${e.reason}"); Store.lastError = "${a.arg(0)}: ${e.reason.take(120)}"
                Toast.makeText(app, errorText(app, e), Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Log.w("GoogleEdit", "read failed", e); Store.lastError = "${a.arg(0)}: ${e.javaClass.simpleName}"
                Toast.makeText(app, app.getString(R.string.gedit_err_exc, e.javaClass.simpleName + (e.message?.let { ": " + it.take(80) } ?: "")), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun textAtt(name: String, body: String) =
        Pending("text", "text/plain", name.take(80), android.util.Base64.encodeToString(body.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP), null)

    val FILE_OPS = setOf("doc_append", "doc_replace", "doc_new", "sheet_set", "sheet_append", "sheet_new", "slide_add", "slide_replace", "slide_new")
    val CAL_OPS = setOf("cal_add", "cal_edit", "cal_delete")
    val TASK_OPS = setOf("task_add", "task_edit", "task_done", "task_delete")
    val DRIVE_READ = setOf("drive_search", "drive_read")
    val DRIVE_WRITE = setOf("drive_new_file", "drive_new_folder", "drive_rename", "drive_move", "drive_copy", "drive_trash")
    val MAIL_READ = setOf("mail_search", "mail_read")
    val MAIL_WRITE = setOf("mail_draft", "mail_send", "mail_reply", "mail_trash", "mail_archive")
    val FORM_READ = setOf("form_read")
    val FORM_WRITE = setOf("form_new", "form_add", "form_edit")
    val OPS = FILE_OPS + CAL_OPS + TASK_OPS + DRIVE_READ + DRIVE_WRITE + MAIL_READ + MAIL_WRITE + FORM_READ + FORM_WRITE

    /** Reading Drive or Gmail: asks first, then the result goes back to Candy as a new message. */
    fun isRead(a: AgentAction): Boolean = a.type == "gedit" && (a.arg(0) in DRIVE_READ || a.arg(0) in MAIL_READ || a.arg(0) in FORM_READ)

    /** The "key: value" lines of an event or a task ("start: 2026-12-20T15:00"). */
    fun fields(body: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (line in body.lines()) {
            val i = line.indexOf(':')
            if (i <= 0) continue
            val key = line.substring(0, i).trim().lowercase()
            if (!key.matches(Regex("[a-z_]+"))) continue
            out[key] = line.substring(i + 1).trim()
        }
        return out
    }

    /**
     * Should this action run at once, with no card? New files, new tasks and new events WITHOUT guests (the person can turn
     * this off in the settings). Changing and deleting always ask, and so does anything that sends an invitation.
     */
    fun autoRun(a: AgentAction): Boolean {
        if (a.type != "gedit" || !Store.gAutoCreate || !isValid(a)) return false
        val op = a.arg(0)
        return when {
            op == "form_new" -> Store.linkForms   // a new form changes nothing that exists
            op.endsWith("_new") -> Store.linkGoogle && Store.gCreateGoogle
            op == "cal_add" -> Store.linkCalendar && fields(a.arg(3))["guests"].isNullOrBlank()
            op == "task_add" -> Store.linkTasks
            op == "drive_new_file" || op == "drive_new_folder" -> Store.linkDrive >= 2
            op == "mail_draft" -> Store.linkMail >= 2   // a draft is not sent, so it is safe to make at once
            else -> false
        }
    }

    fun isValid(a: AgentAction): Boolean {
        val op = a.arg(0)
        if (op !in OPS) return false
        if (op in FORM_READ || op in FORM_WRITE) {
            if (!Store.linkForms) return false
            return when (op) {
                "form_new" -> a.arg(2).isNotBlank() && a.arg(3).isNotBlank()
                "form_add" -> a.arg(1).isNotBlank() && a.arg(3).isNotBlank()
                "form_edit" -> a.arg(1).isNotBlank() && a.arg(2).isNotBlank() && a.args.size > 3
                else -> a.arg(1).isNotBlank()   // form_read
            }
        }
        if (op in DRIVE_READ || op in DRIVE_WRITE) {
            if (Store.linkDrive < (if (op in DRIVE_WRITE) 2 else 1)) return false
            return when (op) {
                "drive_search" -> a.arg(1).isNotBlank() || a.arg(2).isNotBlank()
                "drive_new_file" -> a.arg(2).isNotBlank() && a.arg(3).isNotBlank()
                "drive_new_folder" -> a.arg(2).isNotBlank()
                "drive_rename" -> a.arg(1).isNotBlank() && a.arg(2).isNotBlank()
                "drive_move" -> a.arg(1).isNotBlank() && !fields(a.arg(3))["to"].isNullOrBlank()
                else -> a.arg(1).isNotBlank()   // drive_read, drive_copy, drive_trash
            }
        }
        if (op in MAIL_READ || op in MAIL_WRITE) {
            if (Store.linkMail < (if (op in MAIL_WRITE) 2 else 1)) return false
            val (to, _, text) = GoogleMail.splitCompose(a.args.getOrNull(3).orEmpty())
            return when (op) {
                "mail_search" -> a.arg(1).isNotBlank()
                "mail_draft", "mail_send" -> to.isNotBlank() && a.arg(2).isNotBlank() && text.isNotBlank()
                "mail_reply" -> a.arg(1).isNotBlank() && text.isNotBlank()
                else -> a.arg(1).isNotBlank()   // mail_read, mail_trash, mail_archive
            }
        }
        if (op in CAL_OPS) return when (op) {
            "cal_add" -> a.arg(2).isNotBlank() && fields(a.arg(3)).let { it.containsKey("start") || it.containsKey("date") }
            "cal_edit" -> a.arg(1).isNotBlank() && (a.arg(2).isNotBlank() || a.arg(3).isNotBlank())
            else -> a.arg(1).isNotBlank()
        }
        if (op in TASK_OPS) return when (op) {
            "task_add" -> a.arg(2).isNotBlank()
            "task_edit" -> a.arg(1).isNotBlank() && (a.arg(2).isNotBlank() || a.arg(3).isNotBlank())
            else -> a.arg(1).isNotBlank()
        }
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
        val op = a.arg(0)
        if (op in FORM_READ || op in FORM_WRITE) {
            val head = ctx.getString(when (op) {
                "form_new" -> R.string.gedit_form_new
                "form_add" -> R.string.gedit_form_add
                "form_edit" -> R.string.gedit_form_edit
                else -> R.string.gedit_form_read
            })
            val what = when (op) {
                "form_new" -> "«${a.arg(2).take(80)}»\n" + GoogleForms.preview(a.arg(3))
                "form_add" -> GoogleForms.preview(a.arg(3))
                "form_edit" -> "«${a.arg(2).take(80)}»  ←  «${a.arg(3).take(120)}»"
                else -> ""
            }
            val warn = if (op == "form_new" || op == "form_add") GoogleForms.problem(a.arg(3))?.let { "\n\n⚠️ $it" }.orEmpty() else ""
            return (head + (if (what.isNotBlank()) "\n\n$what" else "") + warn).trim()
        }
        if (op in DRIVE_READ || op in DRIVE_WRITE || op in MAIL_READ || op in MAIL_WRITE) {
            val head = ctx.getString(when (op) {
                "drive_search" -> R.string.gedit_drive_search
                "drive_read" -> R.string.gedit_drive_read
                "drive_new_file" -> R.string.gedit_drive_new_file
                "drive_new_folder" -> R.string.gedit_drive_new_folder
                "drive_rename" -> R.string.gedit_drive_rename
                "drive_move" -> R.string.gedit_drive_move
                "drive_copy" -> R.string.gedit_drive_copy
                "drive_trash" -> R.string.gedit_drive_trash
                "mail_search" -> R.string.gedit_mail_search
                "mail_read" -> R.string.gedit_mail_read
                "mail_draft" -> R.string.gedit_mail_draft
                "mail_send" -> R.string.gedit_mail_send
                "mail_reply" -> R.string.gedit_mail_reply
                "mail_trash" -> R.string.gedit_mail_trash
                else -> R.string.gedit_mail_archive
            })
            val f = fields(a.arg(3))
            val what = when (op) {
                "drive_search" -> "«${a.arg(1).ifBlank { a.arg(2) }}»"
                "mail_search" -> "«${a.arg(1)}»"
                "drive_new_file" -> "«${a.arg(2)}»\n" + a.arg(3).take(300)
                "drive_move" -> "«${a.arg(2)}»  ←  «${f["to_name"].orEmpty().ifBlank { f["to"].orEmpty() }}»"
                "drive_rename" -> "«${f["was"].orEmpty().ifBlank { a.arg(1) }}»  ←  «${a.arg(2)}»"
                "mail_draft", "mail_send", "mail_reply" -> {
                    val (to, cc, text) = GoogleMail.splitCompose(a.args.getOrNull(3).orEmpty())
                    (if (to.isNotBlank()) ctx.getString(R.string.gedit_mail_to, to) + "\n" else "") +
                        (if (cc.isNotBlank()) ctx.getString(R.string.gedit_mail_cc, cc) + "\n" else "") +
                        (if (a.arg(2).isNotBlank()) ctx.getString(R.string.gedit_mail_subject, a.arg(2)) + "\n\n" else "\n") + text.take(1500)
                }
                "mail_trash", "mail_archive" -> "«${a.arg(2)}»" + (f["from"]?.takeIf { it.isNotBlank() }?.let { "\n" + it } ?: "")
                else -> "«${a.arg(2).ifBlank { a.arg(1) }}»"
            }
            val warn = if (op == "mail_send" || op == "mail_reply") "\n\n" + ctx.getString(R.string.gedit_mail_send_warn) else ""
            return "$head\n\n$what$warn"
        }
        if (a.arg(0) in CAL_OPS || a.arg(0) in TASK_OPS) {
            val head = ctx.getString(
                when (a.arg(0)) {
                    "cal_add" -> R.string.gedit_cal_add
                    "cal_edit" -> R.string.gedit_cal_edit
                    "cal_delete" -> R.string.gedit_cal_delete
                    "task_add" -> R.string.gedit_task_add
                    "task_edit" -> R.string.gedit_task_edit
                    "task_done" -> R.string.gedit_task_done
                    else -> R.string.gedit_task_delete
                },
            )
            val f = fields(a.arg(3))
            val warn = f["guests"]?.takeIf { it.isNotBlank() }?.let { "\n\n" + ctx.getString(R.string.gedit_guests_warn, it) }.orEmpty()
            return "$head\n\n«${a.arg(2)}»" + (if (a.arg(3).isNotBlank()) "\n" + a.arg(3).take(300) else "") + warn
        }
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
        when (a.arg(0)) {
            "form_new" -> return@withContext GoogleForms.create(ctx, a.arg(2), a.arg(3))
            "form_add" -> return@withContext GoogleForms.add(ctx, a.arg(1), a.arg(3))
            "form_edit" -> return@withContext GoogleForms.edit(ctx, a.arg(1), a.arg(2), a.arg(3))
        }
        if (a.arg(0) in DRIVE_WRITE) return@withContext GoogleDrive.manage(ctx, a)
        if (a.arg(0) in MAIL_WRITE) return@withContext GoogleMail.manage(ctx, a)
        if (a.arg(0) in CAL_OPS) return@withContext calendar(ctx, a)
        if (a.arg(0) in TASK_OPS) return@withContext tasks(ctx, a)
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
                Done(ctx.getString(R.string.gedit_done_new), "https://docs.google.com/document/d/$id/edit", find)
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
                Done(ctx.getString(R.string.gedit_done_new), "https://docs.google.com/spreadsheets/d/$id/edit", find)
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
                Done(ctx.getString(R.string.gedit_done_new), "https://docs.google.com/presentation/d/$id/edit", find)
            }
        }
    }

    /** What to tell the person when Google said no (or the permission is missing). */
    fun errorText(ctx: Context, f: GoogleDocs.Failure): String = when {
        f.reason == "reconnect" -> ctx.getString(R.string.gedit_err_reconnect)
        f.reason == "no_access" -> ctx.getString(R.string.gedit_err_access)
        f.reason == "nothing_found" -> ctx.getString(R.string.gedit_err_nothing)
        f.reason == "not_found" -> ctx.getString(R.string.gedit_err_notfound)
        f.reason == "too_large" -> ctx.getString(R.string.gedit_err_large)
        f.reason == "forms_responses" -> ctx.getString(R.string.gedit_err_forms_responses)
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


    // ================= Google Calendar and Google Tasks =================

    private const val CAL = "https://www.googleapis.com/calendar/v3/calendars/primary/events"
    private const val TASKS = "https://tasks.googleapis.com/tasks/v1/lists/@default/tasks"
    private val DT = DateTimeFormatter.ISO_LOCAL_DATE_TIME

    fun parseLocal(text: String): LocalDateTime = try {
        LocalDateTime.parse(text.trim().replace(' ', 'T'))
    } catch (_: DateTimeParseException) {
        throw GoogleDocs.Failure("bad_request:وقت مش مفهوم «$text» (لازم شكله 2026-12-20T15:00)")
    }

    fun parseDay(text: String): LocalDate = try {
        LocalDate.parse(text.trim())
    } catch (_: DateTimeParseException) {
        throw GoogleDocs.Failure("bad_request:تاريخ مش مفهوم «$text» (لازم شكله 2026-12-20)")
    }

    /** "weekly" -> "RRULE:FREQ=WEEKLY" (and ";COUNT=n" when a count is given), or null. */
    fun rrule(f: Map<String, String>): String? {
        val freq = when (f["repeat"]?.trim()?.lowercase()) {
            "daily" -> "DAILY"; "weekly" -> "WEEKLY"; "monthly" -> "MONTHLY"; "yearly" -> "YEARLY"; else -> return null
        }
        val count = f["count"]?.trim()?.toIntOrNull()?.takeIf { it in 1..999 }
        return "RRULE:FREQ=$freq" + (count?.let { ";COUNT=$it" } ?: "")
    }

    /** The start and end of an event from its fields, or null when it has none (an edit that does not move it). */
    private fun times(f: Map<String, String>, fallback: Duration): Pair<JSONObject, JSONObject>? {
        val day = f["date"]
        if (day != null) {
            val first = parseDay(day)
            val last = f["end_date"]?.let { parseDay(it) } ?: first
            return JSONObject().put("date", first.toString()) to JSONObject().put("date", last.plusDays(1).toString())   // Google's end day is exclusive
        }
        val start = f["start"] ?: return null
        val s = parseLocal(start)
        val e = f["end"]?.let { parseLocal(it) } ?: s.plus(fallback)
        val tz = ZoneId.systemDefault().id
        return JSONObject().put("dateTime", DT.format(s)).put("timeZone", tz) to JSONObject().put("dateTime", DT.format(e)).put("timeZone", tz)
    }

    private fun eventBody(f: Map<String, String>, title: String, fallback: Duration): JSONObject {
        val o = JSONObject()
        if (title.isNotBlank()) o.put("summary", title)
        f["location"]?.takeIf { it.isNotBlank() }?.let { o.put("location", it) }
        (f["notes"] ?: f["description"])?.takeIf { it.isNotBlank() }?.let { o.put("description", it) }
        times(f, fallback)?.let { (s, e) -> o.put("start", s); o.put("end", e) }
        rrule(f)?.let { o.put("recurrence", JSONArray().put(it)) }
        f["reminder"]?.trim()?.toIntOrNull()?.takeIf { it in 0..40320 }?.let {
            o.put("reminders", JSONObject().put("useDefault", false).put("overrides", JSONArray().put(JSONObject().put("method", "popup").put("minutes", it))))
        }
        val guests = f["guests"]?.split(',', ';')?.map { it.trim() }?.filter { it.contains('@') }.orEmpty()
        if (guests.isNotEmpty()) o.put("attendees", JSONArray().also { arr -> guests.forEach { arr.put(JSONObject().put("email", it)) } })
        return o
    }

    private suspend fun calendar(ctx: Context, a: AgentAction): Done {
        val token = Integrations.token(ctx, "calendar") ?: throw GoogleDocs.Failure("reconnect")
        val f = fields(a.arg(3))
        val id = URLEncoder.encode(a.arg(1), "UTF-8")
        return when (a.arg(0)) {
            "cal_add" -> {
                val guests = !f["guests"].isNullOrBlank()
                GoogleDocs.request(token, "POST", "$CAL?sendUpdates=${if (guests) "all" else "none"}", eventBody(f, a.arg(2), Duration.ofHours(1)))
                Done(ctx.getString(R.string.gedit_done_cal_add), null)
            }
            "cal_edit" -> {
                // a new start with no end keeps the event as long as it was
                val keep = if (f.containsKey("start") && !f.containsKey("end")) existingLength(token, id) else Duration.ofHours(1)
                val guests = !f["guests"].isNullOrBlank()
                GoogleDocs.request(token, "PATCH", "$CAL/$id?sendUpdates=${if (guests) "all" else "none"}", eventBody(f, a.arg(2), keep))
                Done(ctx.getString(R.string.gedit_done_cal_edit), null)
            }
            else -> {
                GoogleDocs.request(token, "DELETE", "$CAL/$id", null)
                Done(ctx.getString(R.string.gedit_done_cal_delete), null)
            }
        }
    }

    private fun existingLength(token: String, encodedId: String): Duration = try {
        val ev = GoogleDocs.request(token, "GET", "$CAL/$encodedId?fields=start,end", null)
        val s = ev.optJSONObject("start")?.optString("dateTime").orEmpty()
        val e = ev.optJSONObject("end")?.optString("dateTime").orEmpty()
        if (s.isNotEmpty() && e.isNotEmpty()) Duration.between(OffsetDateTime.parse(s), OffsetDateTime.parse(e)) else Duration.ofHours(1)
    } catch (_: Exception) {
        Duration.ofHours(1)
    }

    private suspend fun tasks(ctx: Context, a: AgentAction): Done {
        val token = Integrations.token(ctx, "tasks") ?: throw GoogleDocs.Failure("reconnect")
        val f = fields(a.arg(3))
        val id = URLEncoder.encode(a.arg(1), "UTF-8")
        fun body(): JSONObject {
            val o = JSONObject()
            if (a.arg(2).isNotBlank()) o.put("title", a.arg(2))
            f["notes"]?.takeIf { it.isNotBlank() }?.let { o.put("notes", it) }
            f["due"]?.takeIf { it.isNotBlank() }?.let { o.put("due", parseDay(it).toString() + "T00:00:00.000Z") }
            return o
        }
        return when (a.arg(0)) {
            "task_add" -> { GoogleDocs.request(token, "POST", TASKS, body()); Done(ctx.getString(R.string.gedit_done_task_add), null) }
            "task_edit" -> { GoogleDocs.request(token, "PATCH", "$TASKS/$id", body()); Done(ctx.getString(R.string.gedit_done_task_edit), null) }
            "task_done" -> { GoogleDocs.request(token, "PATCH", "$TASKS/$id", JSONObject().put("status", "completed")); Done(ctx.getString(R.string.gedit_done_task_done), null) }
            else -> { GoogleDocs.request(token, "DELETE", "$TASKS/$id", null); Done(ctx.getString(R.string.gedit_done_task_delete), null) }
        }
    }

    private fun enc(range: String) = URLEncoder.encode(range, "UTF-8").replace("+", "%20")

    /**
     * A model sometimes writes a table as Markdown ("| a | b |") or as CSV instead of with tabs, and then the whole table lands in one
     * column. The server already converts those; this is the same safety net on the phone. Text with tabs in it is left as it is.
     */
    fun normalizeTable(text: String): String {
        if (text.isBlank() || text.contains('\t')) return text
        val lines = text.split('\n')
        if (lines.any { it.contains('|') }) {
            val sep = Regex("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$")
            return lines.filter { !sep.matches(it) }.joinToString("\n") { l ->
                var s = l.trim()
                if (s.startsWith("|")) s = s.drop(1)
                if (s.endsWith("|")) s = s.dropLast(1)
                s.split('|').joinToString("\t") { it.trim() }
            }
        }
        val rows = lines.filter { it.isNotBlank() }
        val commas = rows.map { r -> r.count { it == ',' } }
        if (rows.size >= 2 && commas[0] >= 1 && commas.all { it == commas[0] }) {
            return lines.joinToString("\n") { l -> l.split(',').joinToString("\t") { it.trim() } }
        }
        return text
    }

    /** Tab-separated lines into the rows Sheets wants. */
    private fun rows(text: String): JSONArray {
        val out = JSONArray()
        for (line in normalizeTable(text).split('\n')) {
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
