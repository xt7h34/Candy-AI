package com.candyai

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * Google Drive: Candy searches and reads your files (level 1, read only), and with the wider permission (level 2) makes files and
 * folders, renames, moves, copies and sends to the trash. Reads wait for your OK on a card and hand the result back to Candy as a
 * new message; every change waits for a card too. Nothing is ever deleted for good and nothing is shared with anyone.
 */
internal object GoogleDrive {
    private const val API = "https://www.googleapis.com/drive/v3"
    private const val FOLDER = "application/vnd.google-apps.folder"
    private const val MAX_TEXT = 60_000

    // ---- small pure helpers (also tested on their own) ----

    fun esc(s: String) = s.replace("\\", "\\\\").replace("'", "\\'")

    fun mimeFilter(type: String): String? = when (type.trim().lowercase()) {
        "folder" -> "mimeType = '$FOLDER'"
        "doc" -> "mimeType = 'application/vnd.google-apps.document'"
        "sheet" -> "mimeType = 'application/vnd.google-apps.spreadsheet'"
        "slide" -> "mimeType = 'application/vnd.google-apps.presentation'"
        "pdf" -> "mimeType = 'application/pdf'"
        "image" -> "mimeType contains 'image/'"
        else -> null
    }

    /** The Drive query for plain words (name or content) and an optional kind of file; trashed files never show. */
    fun searchQuery(words: String, type: String): String {
        val parts = arrayListOf("trashed = false")
        val w = words.trim()
        if (w.isNotEmpty()) parts.add("(name contains '${esc(w)}' or fullText contains '${esc(w)}')")
        mimeFilter(type)?.let { parts.add(it) }
        return parts.joinToString(" and ")
    }

    fun kindName(mime: String): String = when {
        mime == FOLDER -> "فولدر"
        mime.endsWith(".document") -> "مستند"
        mime.endsWith(".spreadsheet") -> "جدول"
        mime.endsWith(".presentation") -> "عرض"
        mime == "application/pdf" -> "PDF"
        mime.startsWith("image/") -> "صورة"
        mime.startsWith("video/") -> "فيديو"
        mime.startsWith("audio/") -> "صوت"
        mime.startsWith("text/") -> "نص"
        else -> "ملف"
    }

    fun mimeForName(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "md" -> "text/markdown"
        "csv" -> "text/csv"
        "json" -> "application/json"
        "html", "htm" -> "text/html"
        "xml" -> "application/xml"
        else -> "text/plain"
    }

    private fun isText(mime: String) = mime.startsWith("text/") || mime in setOf("application/json", "application/xml", "application/javascript", "application/x-yaml")

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    // ---- reading (level 1) ----

    class Read(val title: String, val text: String?, val file: Pending?)

    suspend fun search(ctx: Context, words: String, type: String): String = withContext(Dispatchers.IO) {
        val token = Integrations.token(ctx, "drive") ?: throw GoogleDocs.Failure("reconnect")
        val url = "$API/files?q=${enc(searchQuery(words, type))}&pageSize=12&orderBy=${enc("modifiedTime desc")}" +
            "&fields=${enc("files(id,name,mimeType,modifiedTime,parents)")}"
        val files = GoogleDocs.request(token, "GET", url, null).optJSONArray("files")
        val zone = ZoneId.systemDefault()
        val sb = StringBuilder("نتيجة البحث في درايف عن «${words.ifBlank { type }}». كل ملف: #رقم | الاسم | النوع | آخر تعديل | الفولدر #رقم.\n")
        if (files == null || files.length() == 0) {
            sb.append("(مفيش نتايج)")
        } else {
            for (i in 0 until files.length()) {
                val f = files.getJSONObject(i)
                val day = f.optString("modifiedTime").takeIf { it.isNotEmpty() }?.let { OffsetDateTime.parse(it).atZoneSameInstant(zone).toLocalDate().toString() }.orEmpty()
                sb.append('#').append(f.optString("id")).append(" | ").append(f.optString("name")).append(" | ").append(kindName(f.optString("mimeType")))
                    .append(" | ").append(day).append(f.optJSONArray("parents")?.optString(0)?.takeIf { it.isNotEmpty() }?.let { " | فولدر #$it" } ?: "").append('\n')
            }
        }
        sb.toString()
    }

    suspend fun read(ctx: Context, id: String): Read = withContext(Dispatchers.IO) {
        val token = Integrations.token(ctx, "drive") ?: throw GoogleDocs.Failure("reconnect")
        val meta = GoogleDocs.request(token, "GET", "$API/files/${enc(id)}?fields=id,name,mimeType", null)
        val name = meta.optString("name")
        val mime = meta.optString("mimeType")
        when {
            mime == FOLDER -> {
                val kids = GoogleDocs.request(token, "GET", "$API/files?q=${enc("'${esc(id)}' in parents and trashed = false")}&pageSize=50&fields=${enc("files(id,name,mimeType)")}", null).optJSONArray("files")
                val sb = StringBuilder("محتوى الفولدر «$name»:\n")
                if (kids == null || kids.length() == 0) sb.append("(فاضي)") else for (i in 0 until kids.length()) {
                    val f = kids.getJSONObject(i)
                    sb.append('#').append(f.optString("id")).append(" | ").append(f.optString("name")).append(" | ").append(kindName(f.optString("mimeType"))).append('\n')
                }
                Read(name, sb.toString(), null)
            }
            mime.startsWith("application/vnd.google-apps.") -> {
                val out = when {
                    mime.endsWith(".document") || mime.endsWith(".presentation") -> "text/plain"
                    mime.endsWith(".spreadsheet") -> "text/csv"
                    else -> throw GoogleDocs.Failure("bad_request:نوع الملف ده مش بيتقري")
                }
                val bytes = GoogleDocs.download(token, "$API/files/${enc(id)}/export?mimeType=${enc(out)}", 4_000_000)
                Read(name, bytes.toString(Charsets.UTF_8).take(MAX_TEXT), null)
            }
            else -> {
                val bytes = GoogleDocs.download(token, "$API/files/${enc(id)}?alt=media", 12_000_000)
                if (isText(mime)) Read(name, bytes.toString(Charsets.UTF_8).take(MAX_TEXT), null)
                else Read(name, null, Pending("doc", mime, name.take(80), Base64.encodeToString(bytes, Base64.NO_WRAP), null))   // PDF, Word, Excel, zip...: the server reads it
            }
        }
    }

    // ---- changing (level 2) ----

    suspend fun manage(ctx: Context, a: AgentAction): GoogleEdit.Done = withContext(Dispatchers.IO) {
        val token = Integrations.token(ctx, "drive") ?: throw GoogleDocs.Failure("reconnect")
        val id = enc(a.arg(1))
        val f = GoogleEdit.fields(a.arg(3))
        when (a.arg(0)) {
            "drive_new_file" -> {
                val name = a.arg(2)
                val mime = mimeForName(name)
                val meta = JSONObject().put("name", name).put("mimeType", mime)
                if (a.arg(1).isNotBlank()) meta.put("parents", JSONArray().put(a.arg(1)))
                val boundary = "candy" + System.currentTimeMillis()
                val body = ("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n" +
                    "--$boundary\r\nContent-Type: $mime; charset=UTF-8\r\n\r\n${a.args.getOrNull(3).orEmpty()}\r\n--$boundary--").toByteArray(Charsets.UTF_8)
                val r = GoogleDocs.upload(token, "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,webViewLink", "multipart/related; boundary=$boundary", body)
                GoogleEdit.Done(ctx.getString(R.string.gedit_done_new), r.optString("webViewLink").ifEmpty { null }, name)
            }
            "drive_new_folder" -> {
                val meta = JSONObject().put("name", a.arg(2)).put("mimeType", FOLDER)
                if (a.arg(1).isNotBlank()) meta.put("parents", JSONArray().put(a.arg(1)))
                val r = GoogleDocs.request(token, "POST", "$API/files?fields=id,webViewLink", meta)
                GoogleEdit.Done(ctx.getString(R.string.gedit_done_new), r.optString("webViewLink").ifEmpty { null }, a.arg(2))
            }
            "drive_rename" -> {
                GoogleDocs.request(token, "PATCH", "$API/files/$id", JSONObject().put("name", a.arg(2)))
                GoogleEdit.Done(ctx.getString(R.string.gedit_done_drive_rename), null)
            }
            "drive_move" -> {
                val to = f["to"].orEmpty()
                val parents = GoogleDocs.request(token, "GET", "$API/files/$id?fields=parents", null).optJSONArray("parents")
                val old = (0 until (parents?.length() ?: 0)).joinToString(",") { parents!!.getString(it) }
                GoogleDocs.request(token, "PATCH", "$API/files/$id?addParents=${enc(to)}" + (if (old.isNotEmpty()) "&removeParents=${enc(old)}" else ""), JSONObject())
                GoogleEdit.Done(ctx.getString(R.string.gedit_done_drive_move), null)
            }
            "drive_copy" -> {
                val body = JSONObject()
                if (a.arg(2).isNotBlank()) body.put("name", a.arg(2))
                GoogleDocs.request(token, "POST", "$API/files/$id/copy?fields=id,webViewLink", body)
                GoogleEdit.Done(ctx.getString(R.string.gedit_done_drive_copy), null)
            }
            else -> {   // drive_trash: to the trash, never deleted for good
                GoogleDocs.request(token, "PATCH", "$API/files/$id", JSONObject().put("trashed", true))
                GoogleEdit.Done(ctx.getString(R.string.gedit_done_drive_trash), null)
            }
        }
    }
}
