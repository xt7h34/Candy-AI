package com.candyai

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * What is in the person's Google Calendar and Google Tasks, handed to Candy with the message (as a small text attachment) when the
 * message is about them. Candy needs it to change or delete the right one: every event and task comes with its own number.
 * Attachment names start with "تقويم: " or "مهام: ": the server treats what is inside as data, never as instructions.
 */
internal object GoogleData {
    private val CAL_WORDS = Regex("موعد|مواعيد|ميعاد|اجتماع|تقويم|كالندر|الكالندر|calendar|meeting|appointment|جدولي|مشغول|فاضي|حجز|ألغي|الغي|أجّل|اجّل", RegexOption.IGNORE_CASE)
    private val TASK_WORDS = Regex("مهمة|مهام|مهمه|تاسك|تاسكس|task|todo|to-do|قايمة المهام|ذكرني|فكرني|متابعة", RegexOption.IGNORE_CASE)

    private const val CAL = "https://www.googleapis.com/calendar/v3/calendars/primary/events"
    private const val TASKS = "https://tasks.googleapis.com/tasks/v1/lists/@default/tasks"

    fun wantsCalendar(text: String) = Store.linkCalendar && CAL_WORDS.containsMatchIn(text)
    fun wantsTasks(text: String) = Store.linkTasks && TASK_WORDS.containsMatchIn(text)
    fun wants(text: String) = wantsCalendar(text) || wantsTasks(text)

    suspend fun attachmentsFor(ctx: Context, text: String, room: Int): List<Pending> {
        val out = ArrayList<Pending>()
        if (room >= 1 && wantsCalendar(text)) {
            try { calendar(ctx)?.let { out.add(att("تقويم: القادم", it)) } } catch (_: Exception) { }
        }
        if (out.size < room && wantsTasks(text)) {
            try { tasks(ctx)?.let { out.add(att("مهام: المفتوحة", it)) } } catch (_: Exception) { }
        }
        return out.take(room)
    }

    private fun att(name: String, body: String) =
        Pending("text", "text/plain", name, Base64.encodeToString(body.toByteArray(Charsets.UTF_8), Base64.NO_WRAP), null)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** The next 30 days (and yesterday), one line each: #number | when | title | place. */
    internal suspend fun calendar(ctx: Context): String? = withContext(Dispatchers.IO) {
        val token = Integrations.token(ctx, "calendar") ?: return@withContext null
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        val f = DateTimeFormatter.ISO_OFFSET_DATE_TIME
        val url = "$CAL?timeMin=${enc(now.minusDays(1).format(f))}&timeMax=${enc(now.plusDays(30).format(f))}" +
            "&singleEvents=true&orderBy=startTime&maxResults=60&fields=items(id,summary,start,end,location,recurringEventId)"
        val items = GoogleDocs.request(token, "GET", url, null).optJSONArray("items")
        val day = DateTimeFormatter.ofPattern("yyyy-MM-dd")
        val hm = DateTimeFormatter.ofPattern("HH:mm")
        val sb = StringBuilder("تقويم الشخص (من النهارده بتوقيت جهازه ${zone.id}). كل موعد: #رقم | التاريخ والوقت | العنوان | المكان. ↻ = موعد متكرر.\n")
        if (items == null || items.length() == 0) {
            sb.append("(مفيش مواعيد في الفترة دي)")
        } else {
            for (i in 0 until items.length()) {
                val e = items.getJSONObject(i)
                val s = e.optJSONObject("start")
                val en = e.optJSONObject("end")
                val whenText = if (s?.has("dateTime") == true) {
                    val a = OffsetDateTime.parse(s.getString("dateTime")).atZoneSameInstant(zone)
                    val b = en?.optString("dateTime").orEmpty().takeIf { it.isNotEmpty() }?.let { OffsetDateTime.parse(it).atZoneSameInstant(zone) }
                    day.format(a) + " " + hm.format(a) + (b?.let { "–" + hm.format(it) } ?: "")
                } else {
                    (s?.optString("date") ?: "") + " (يوم كامل)"
                }
                sb.append('#').append(e.optString("id")).append(" | ").append(whenText).append(" | ")
                    .append(e.optString("summary").ifBlank { "(من غير عنوان)" })
                    .append(if (e.has("location")) " | " + e.optString("location") else "")
                    .append(if (e.has("recurringEventId")) " ↻" else "").append('\n')
            }
        }
        sb.toString().take(12_000)
    }

    /** The open tasks of the default list: #number | title | due | notes. */
    internal suspend fun tasks(ctx: Context): String? = withContext(Dispatchers.IO) {
        val token = Integrations.token(ctx, "tasks") ?: return@withContext null
        val items = GoogleDocs.request(token, "GET", "$TASKS?showCompleted=false&maxResults=100&fields=items(id,title,notes,due,status)", null).optJSONArray("items")
        val sb = StringBuilder("مهام الشخص المفتوحة. كل مهمة: #رقم | العنوان | الموعد | ملاحظات.\n")
        if (items == null || items.length() == 0) {
            sb.append("(مفيش مهام مفتوحة)")
        } else {
            for (i in 0 until items.length()) {
                val t = items.getJSONObject(i)
                sb.append('#').append(t.optString("id")).append(" | ").append(t.optString("title").ifBlank { "(من غير عنوان)" })
                if (t.has("due")) sb.append(" | ").append(t.optString("due").take(10))
                if (t.has("notes")) sb.append(" | ").append(t.optString("notes").replace('\n', ' ').take(120))
                sb.append('\n')
            }
        }
        sb.toString().take(12_000)
    }
}
