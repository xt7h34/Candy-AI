package com.candyai

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Gmail: Candy searches and reads your mail (level 1, read only), and with the wider permission (level 2) saves drafts, sends,
 * replies, archives and moves mail to the trash. Every read waits for your OK on a card and its result goes to Candy as a new message
 * (processed by Claude only); every send or change waits for a card too, and a send shows the whole message. Nothing is deleted for good.
 */
internal object GoogleMail {
    private const val API = "https://gmail.googleapis.com/gmail/v1/users/me"
    private const val MAX_BODY = 8_000

    // ---- small pure helpers (also tested on their own) ----

    fun clean(s: String) = s.replace(Regex("[\\r\\n]+"), " ").trim()

    /** "to: a@x.com\ncc: b@y.com\n\nthe text" -> (to, cc, text). */
    fun splitCompose(body: String): Triple<String, String, String> {
        val i = body.indexOf("\n\n")
        val head = if (i >= 0) body.substring(0, i) else body
        val text = if (i >= 0) body.substring(i + 2) else ""
        val f = GoogleEdit.fields(head)
        return Triple(f["to"].orEmpty(), f["cc"].orEmpty(), text)
    }

    fun reSubject(s: String) = if (s.trimStart().startsWith("Re:", ignoreCase = true) || s.trimStart().startsWith("رد:")) s else "Re: $s"

    /** The message as Gmail wants it (RFC 2822), with the subject and the text in UTF-8/base64 so Arabic is safe. */
    fun mimeMessage(to: String, cc: String, subject: String, text: String, inReplyTo: String, refs: String, b64: (ByteArray) -> String): String {
        val lines = ArrayList<String>()
        lines.add("To: ${clean(to)}")
        if (cc.isNotBlank()) lines.add("Cc: ${clean(cc)}")
        lines.add("Subject: =?UTF-8?B?${b64(clean(subject).toByteArray(Charsets.UTF_8))}?=")
        if (inReplyTo.isNotBlank()) {
            lines.add("In-Reply-To: ${clean(inReplyTo)}")
            lines.add("References: ${clean(refs.ifBlank { inReplyTo })}")
        }
        lines.add("MIME-Version: 1.0")
        lines.add("Content-Type: text/plain; charset=UTF-8")
        lines.add("Content-Transfer-Encoding: base64")
        lines.add("")
        lines.addAll(b64(text.toByteArray(Charsets.UTF_8)).chunked(76))
        return lines.joinToString("\r\n")
    }

    fun htmlToText(html: String): String = html
        .replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
        .replace(Regex("(?i)<br\\s*/?>|</(p|div|li|tr|h[1-6])>"), "\n")
        .replace(Regex("<[^>]+>"), " ")
        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")
        .replace(Regex("[ \\t]+"), " ").replace(Regex(" ?\\n ?"), "\n").replace(Regex("\\n{3,}"), "\n\n").trim()

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    private fun b64(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun raw(mime: String) = Base64.encodeToString(mime.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    private fun header(headers: JSONArray?, name: String): String {
        if (headers == null) return ""
        for (i in 0 until headers.length()) {
            val h = headers.getJSONObject(i)
            if (h.optString("name").equals(name, ignoreCase = true)) return h.optString("value")
        }
        return ""
    }

    private fun decode(data: String) = String(Base64.decode(data, Base64.URL_SAFE), Charsets.UTF_8)

    private fun collect(part: JSONObject, plain: StringBuilder, html: StringBuilder, files: MutableList<String>) {
        val mime = part.optString("mimeType")
        val fname = part.optString("filename")
        val data = part.optJSONObject("body")?.optString("data").orEmpty()
        if (fname.isNotEmpty()) files.add(fname)
        else if (data.isNotEmpty() && mime == "text/plain") plain.append(decode(data))
        else if (data.isNotEmpty() && mime == "text/html") html.append(decode(data))
        val kids = part.optJSONArray("parts")
        if (kids != null) for (i in 0 until kids.length()) collect(kids.getJSONObject(i), plain, html, files)
    }

    // ---- reading (level 1) ----

    suspend fun search(ctx: Context, q: String): String = withContext(Dispatchers.IO) {
        val token = Integrations.token(ctx, "gmail") ?: throw GoogleDocs.Failure("reconnect")
        val ids = GoogleDocs.request(token, "GET", "$API/messages?q=${enc(q)}&maxResults=10&fields=messages(id)", null).optJSONArray("messages")
        val sb = StringBuilder("نتيجة البحث في الإيميل عن «$q». كل رسالة: #رقم | المرسل | العنوان | التاريخ | مقتطف.\n")
        if (ids == null || ids.length() == 0) {
            sb.append("(مفيش رسايل)")
        } else {
            for (i in 0 until ids.length()) {
                val id = ids.getJSONObject(i).getString("id")
                val m = GoogleDocs.request(token, "GET", "$API/messages/$id?format=metadata&metadataHeaders=From&metadataHeaders=Subject&metadataHeaders=Date&fields=id,snippet,labelIds,payload/headers", null)
                val h = m.optJSONObject("payload")?.optJSONArray("headers")
                val unread = m.optJSONArray("labelIds")?.let { l -> (0 until l.length()).any { l.getString(it) == "UNREAD" } } == true
                sb.append('#').append(id).append(" | ").append(clean(header(h, "From"))).append(" | ").append(clean(header(h, "Subject")).ifBlank { "(من غير عنوان)" })
                    .append(" | ").append(clean(header(h, "Date"))).append(" | ").append(clean(m.optString("snippet")).take(120)).append(if (unread) " | غير مقروءة" else "").append('\n')
            }
        }
        sb.toString()
    }

    class Mail(val subject: String, val text: String)

    suspend fun read(ctx: Context, id: String): Mail = withContext(Dispatchers.IO) {
        val token = Integrations.token(ctx, "gmail") ?: throw GoogleDocs.Failure("reconnect")
        val m = GoogleDocs.request(token, "GET", "$API/messages/${enc(id)}?format=full", null)
        val payload = m.optJSONObject("payload") ?: JSONObject()
        val h = payload.optJSONArray("headers")
        val plain = StringBuilder()
        val html = StringBuilder()
        val files = ArrayList<String>()
        collect(payload, plain, html, files)
        val body = (if (plain.isNotBlank()) plain.toString() else htmlToText(html.toString())).trim()
        val subject = clean(header(h, "Subject")).ifBlank { "(من غير عنوان)" }
        val sb = StringBuilder()
        sb.append("From: ").append(clean(header(h, "From"))).append('\n')
        sb.append("To: ").append(clean(header(h, "To"))).append('\n')
        header(h, "Cc").takeIf { it.isNotBlank() }?.let { sb.append("Cc: ").append(clean(it)).append('\n') }
        sb.append("Date: ").append(clean(header(h, "Date"))).append('\n')
        sb.append("Subject: ").append(subject).append("\n\n")
        sb.append(body.take(MAX_BODY)).append(if (body.length > MAX_BODY) "\n[... اتقطع باقي الرسالة ...]" else "")
        if (files.isNotEmpty()) sb.append("\n\n[مرفقات (مش بتتفتح): ").append(files.joinToString("، ")).append(']')
        Mail(subject, sb.toString())
    }

    // ---- changing (level 2) ----

    suspend fun manage(ctx: Context, a: AgentAction): GoogleEdit.Done = withContext(Dispatchers.IO) {
        val token = Integrations.token(ctx, "gmail") ?: throw GoogleDocs.Failure("reconnect")
        val id = enc(a.arg(1))
        when (a.arg(0)) {
            "mail_draft", "mail_send" -> {
                val (to, cc, text) = splitCompose(a.args.getOrNull(3).orEmpty())
                val message = raw(mimeMessage(to, cc, a.arg(2), text, "", "", ::b64))
                if (a.arg(0) == "mail_send") {
                    GoogleDocs.request(token, "POST", "$API/messages/send", JSONObject().put("raw", message))
                    GoogleEdit.Done(ctx.getString(R.string.gedit_done_mail_send), null)
                } else {
                    GoogleDocs.request(token, "POST", "$API/drafts", JSONObject().put("message", JSONObject().put("raw", message)))
                    GoogleEdit.Done(ctx.getString(R.string.gedit_done_mail_draft), null)
                }
            }
            "mail_reply" -> {
                val (to, cc, text) = splitCompose(a.args.getOrNull(3).orEmpty())
                val o = GoogleDocs.request(token, "GET", "$API/messages/$id?format=metadata&metadataHeaders=Message-ID&metadataHeaders=Subject&metadataHeaders=From&metadataHeaders=Reply-To&metadataHeaders=References&fields=threadId,payload/headers", null)
                val h = o.optJSONObject("payload")?.optJSONArray("headers")
                val msgId = header(h, "Message-ID")
                val sendTo = to.ifBlank { header(h, "Reply-To").ifBlank { header(h, "From") } }
                val message = raw(mimeMessage(sendTo, cc, reSubject(header(h, "Subject")), text, msgId, (header(h, "References") + " " + msgId).trim(), ::b64))
                GoogleDocs.request(token, "POST", "$API/messages/send", JSONObject().put("raw", message).put("threadId", o.optString("threadId")))
                GoogleEdit.Done(ctx.getString(R.string.gedit_done_mail_send), null)
            }
            "mail_archive" -> {
                GoogleDocs.request(token, "POST", "$API/messages/$id/modify", JSONObject().put("removeLabelIds", JSONArray().put("INBOX")))
                GoogleEdit.Done(ctx.getString(R.string.gedit_done_mail_archive), null)
            }
            else -> {   // mail_trash: to the trash, never deleted for good
                GoogleDocs.request(token, "POST", "$API/messages/$id/trash", JSONObject())
                GoogleEdit.Done(ctx.getString(R.string.gedit_done_mail_trash), null)
            }
        }
    }
}
