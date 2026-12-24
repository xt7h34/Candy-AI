package com.candyai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom

class ApiException(val code: String, val status: Int) : Exception(code)

data class Conversation(val id: String, val title: String, val updatedAt: Long, val pinned: Boolean = false, val projectId: String? = null, val notebookId: String? = null)

data class Note(val id: String, val text: String, val color: Int, val pinned: Boolean, val updatedAt: Long, val remindAt: Long = 0, val analyzed: Boolean = true)

/** Candy found a future event in a note: [day] is yyyy-MM-dd, [time] is HH:mm or null when the note does not say. */
data class NoteSuggest(val event: String, val whenText: String, val day: String, val time: String?)


// ───── المذاكرة: اختبريني ─────
/** One question as the student sees it: no answer, no explanation. [type]: mcq, tf, fill or def. */
class StudyTable(val headers: List<String>, val rows: List<List<String>>)
class StudyQuestion(val id: String, val type: String, val q: String, val options: List<String>, val points: Double, val source: String, val table: StudyTable? = null)
class StudyQuiz(val id: String, val title: String, val notebookId: String, val minutes: Int, val questions: List<StudyQuestion>, val short: Boolean = false)
class StudyMeta(
    val id: String, val notebookId: String, val title: String, val count: Int, val minutes: Int, val attempts: Int,
    val lastAttemptId: String?, val lastScore: Double, val lastMax: Double,
)
class StudyStat(val name: String, val earned: Double, val max: Double)
/** [answer] is an Int (mcq), a Boolean (tf), a list of accepted words (fill) or the model answer text (def). [yours] is the same kind, or null when left blank. */
class StudyItem(
    val id: String, val type: String, val q: String, val options: List<String>, val answer: Any?, val explanation: String, val source: String,
    val yours: Any?, val points: Double, val earned: Double, val status: String, val feedback: String, val table: StudyTable? = null,
)
class StudyResult(
    val attemptId: String, val score: Double, val max: Double, val percent: Int, val seconds: Int,
    val correct: Int, val partial: Int, val wrong: Int, val blank: Int, val aiGraded: Boolean,
    val bySource: List<StudyStat>, val byType: List<StudyStat>, val items: List<StudyItem>,
)


// ───── المذاكرة: مراجعة محاضرتي ─────
class StudyProfile(val stage: String?, val grade: String)   // stage: "uni", "school" or null (not chosen yet)
class CandyTask(
    val id: String, val prompt: String, val hour: Int, val minute: Int, val days: Int, val enabled: Boolean,
    val conversationId: String, val nextRun: Long, val lastReplyId: Long, val running: Boolean, val error: String,
)
class CandySkill(val id: String, val name: String, val hint: String, val body: String, val enabled: Boolean)
class CandyConnector(val id: String, val name: String, val enabled: Boolean, val tools: List<String>)
class LibFile(
    val id: Long, val source: String, val kind: String, val mime: String, val name: String,
    val size: Long, val conversationId: String, val fromCandy: Boolean, val chat: String,
)
class ReviewCard(val id: String, val q: String, val source: String, val kind: String, val isNew: Boolean, val lapses: Int, val reason: String = "")
class ReviewAnswer(val score: Double, val teacher: String?, val aiFailed: Boolean, val answer: String, val explain: String, val dueDays: Double, val level: String, val forgetting: Boolean)
class ReviewNb(val id: String, val name: String, val cards: Int, val due: Int, val fresh: Int)
class ReviewToday(val due: Int, val fresh: Int, val notebooks: List<ReviewNb>)
class ForgetItem(val q: String, val source: String, val lapses: Int)
class ReviewProgress(
    val total: Int, val fresh: Int, val learning: Int, val reviewing: Int, val mastered: Int, val dueToday: Int,
    val forgetting: List<ForgetItem>, val last7: List<Int>, val reviewsTotal: Int,
)
class DeckCard(val id: String, val q: String, val a: String, val explain: String, val source: String, val level: String)
class SourcePoints(val sourceId: String, val name: String, val points: List<String>)
class BuildResult(val built: Int, val cards: Int, val skipped: Int)

// the study planner: subjects with exam days, today's tasks and the coming days
class PlanSubject(
    val id: String, val name: String, val examDay: String, val hours: Double, val notebookId: String?,
    val daysLeft: Int, val loggedMinutes: Int, val weak: Boolean, val shortMinutes: Int,
)
class PlanTask(val id: String, val subjectId: String, val name: String, val minutes: Int, val done: Boolean)
class PlanDay(val day: String, val items: List<PlanTask>)

// your study profile: mastery per notebook and file, weak points, trend and activity
class ProfSource(val name: String, val mastery: Int?, val cards: Int, val mastered: Int, val lapses: Int, val quizPercent: Int?)
class ProfNotebook(val id: String, val name: String, val mastery: Int?, val cards: Int, val mastered: Int, val due: Int, val sources: List<ProfSource>)
class ProfWeak(val kind: String, val q: String, val source: String, val notebookId: String)
class ProfDay(val day: String, val reviews: Int, val quizzes: Int, val minutes: Int)
class StudyMe(
    val mastery: Int?, val cards: Int, val mastered: Int, val due: Int, val quizzes: Int, val avgPercent: Int?, val streak: Int, val minutes14: Int, val reviews14: Int,
    val notebooks: List<ProfNotebook>, val weak: List<ProfWeak>, val trend: List<Int>, val activity: List<ProfDay>,
)
class NightData(val notebookId: String, val notebookName: String, val points: List<Pair<String, List<String>>>, val cards: List<ReviewCard>)

// quiz challenges between friends of a shared notebook
class ChallengeRow(val id: String, val title: String, val notebookName: String, val owner: String, val mine: Boolean, val played: Boolean, val myPercent: Int?, val players: Int, val topName: String?, val topPercent: Int?)
class BoardRow(val rank: Int, val name: String, val percent: Int, val seconds: Int)
class ChallengeTake(val id: String, val title: String, val played: Boolean, val quiz: StudyQuiz, val board: List<BoardRow>)

// "why did you say that": what Candy had in front of her when she answered
class WhyInfo(
    val known: Boolean, val memoryOn: Boolean, val memories: List<String>, val memoryCount: Int, val project: String?, val notebook: String?,
    val sources: List<String>, val shared: Boolean, val local: Boolean, val style: Boolean,
)

// the weekly summary: numbers from the last 7 days (no message text)
class WeekChat(val title: String, val messages: Int)
class WeekStats(
    val from: String, val to: String, val messages: Int, val activeDays: Int, val conversations: Int, val topChats: List<WeekChat>,
    val studyMinutes: Int, val cards: Int, val quizzes: Int, val avgPercent: Int?, val eventsDone: Int, val eventsTotal: Int, val notes: Int,
)
class PlanState(
    val today: String, val minutesPerDay: Int, val restDays: List<Int>, val subjects: List<PlanSubject>,
    val todayTasks: List<PlanTask>, val upcoming: List<PlanDay>, val missedMinutes: Int, val restToday: Boolean,
)

/** [role] is owner, editor or viewer; [ownerName] is empty when it is mine; [members] is how many people it is shared with. */
data class Notebook(
    val id: String, val name: String, val color: Int, val sources: Int, val chats: Int,
    val role: String = "owner", val ownerName: String = "", val members: Int = 0,
)

/** [mine]: I added this source (an editor can remove only their own). */
data class Source(val id: String, val name: String, val chars: Int, val mine: Boolean = true)

class AgentStep(
    val action: String, val id: Int?, val text: String, val direction: String, val x: Int?, val y: Int?,
    val app: String, val seconds: Int, val question: String, val summary: String, val note: String, val confirm: String,
)
data class ArtifactItem(val id: String, val title: String, val type: String, val updatedAt: Long)
data class JarItem(val id: String, val title: String, val files: Int, val updatedAt: Long)
data class JarFile(val path: String, val content: String)
data class JarFull(val id: String, val title: String, val current: Int, val files: List<JarFile>, val versions: List<Pair<Int, Long>>, val conversationId: String = "")
data class ArtifactFull(val id: String, val title: String, val type: String, val lang: String, val current: Int, val content: String, val versions: List<Pair<Int, Long>>, val conversationId: String = "")
/** The signed-in person: [kind] is "guest" or "google"; [gender] is "m", "f", "n" (prefers not to say) or empty (never asked). */
data class Profile(
    val id: String, val kind: String, val name: String, val username: String, val gender: String, val avatar: Int, val email: String,
    val canUsername: Boolean, val usernameNextChangeAt: Long, val needsProfile: Boolean,
)

/** A frozen copy of a chat that can be opened with [code]; [count] messages, valid until [expiresAt]. */
data class ShareInfo(val code: String, val count: Int, val expiresAt: Long)

data class WorkPreview(val kind: String, val title: String, val type: String, val files: Int, val fromName: String, val fromUsername: String, val fromAvatar: Int)
data class WorkImported(val kind: String, val id: String, val title: String)
data class SharePreview(val title: String, val count: Int, val fromName: String, val fromUsername: String, val fromAvatar: Int)

/** A status as the server sends it: [kind] is busy, study, sleep, work, free, custom, app or cat; [text] is the app name, the custom text or the category code. */
data class FriendStatus(val kind: String, val text: String, val since: Long, val expiresAt: Long = 0L)

data class PersonCard(val id: String, val name: String, val username: String, val avatar: Int, val gender: String)

data class Friend(val card: PersonCard, val status: FriendStatus?, val canSeeMine: Boolean)

data class FriendsData(val friends: List<Friend>, val incoming: List<PersonCard>, val outgoing: List<PersonCard>)

data class MyStatus(val manual: FriendStatus?, val auto: FriendStatus?, val effective: FriendStatus?)

/** [statusShare] is "all", "selected" or "none"; [allow] are the friends allowed to see it when it is "selected". */
data class SocialSettings(val friendCode: String, val username: String, val discoverable: Boolean, val statusShare: String, val allow: Set<String>)

/** [relation]: self, friend, pending_out, pending_in, blocked or none. */
data class Lookup(val user: PersonCard, val relation: String)

/** Something the server noticed in what was said in the chat: an exam, an interview, a doctor... (see [CapsuleEvents]). */
data class ChatEvent(val id: String, val event: String, val day: String, val time: String?, val morningDone: Boolean, val afterDone: Boolean)

data class DeviceItem(val id: Long, val label: String, val lastSeenAt: Long, val current: Boolean)

data class Project(
    val id: String, val name: String, val color: Int, val instructions: String, val count: Int, val updatedAt: Long,
    val role: String = "owner", val ownerName: String = "", val members: Int = 0,
)

/** Who wrote a message in a shared space (only for messages that are not mine). */
class Author(val name: String, val username: String, val avatar: Int)

/** A chat as opened: its messages, my role in it (owner, editor, viewer), whether it is in a shared space, and a reply someone else is waiting on. */
class ChatLoad(val msgs: List<AiMsg>, val role: String, val shared: Boolean, val running: String?, val candyMode: String? = null)

data class SpaceMember(val card: PersonCard, val role: String)
data class SpaceInvite(val id: Long, val card: PersonCard, val role: String)

/** [me] is my user id; [invites] are only filled for the owner. */
data class SpaceInfo(val me: String, val myRole: String, val owner: PersonCard, val members: List<SpaceMember>, val invites: List<SpaceInvite>, val candyMode: String = "medium")

/** An invitation to join someone's project or notebook. [kind] is "project" or "notebook". */
data class IncomingInvite(val id: Long, val kind: String, val name: String, val role: String, val from: PersonCard)

/** One message. [n] is the server id; a negative [n] means it was just sent and has no id yet. */
class AiMsg(
    val n: Long,
    val role: String,
    val text: String,
    val at: Long,
    val memAdded: List<String> = emptyList(),
    val memRemoved: List<String> = emptyList(),
    /** 1 = liked, -1 = disliked, 0 = nothing. */
    val react: Int = 0,
    val atts: List<AttRef> = emptyList(),
    /** Ids of SugarNote notes Candy wrote in this reply. */
    val notes: List<String> = emptyList(),
    /** In a shared space: the other member who wrote this message (null for mine and for Candy's). */
    val author: Author? = null,
) {
    val mine: Boolean get() = role == "user"
    fun withReact(v: Int) = AiMsg(n, role, text, at, memAdded, memRemoved, v, atts, notes, author)
    fun withText(t: String) = AiMsg(n, role, t, at, memAdded, memRemoved, react, atts, notes, author)
}

class PollResult(
    val status: String,
    val error: String?,
    val full: Boolean,
    val text: String,
    val delta: String,
    val next: Int,
    val final: String?,
    val memAdded: List<String>,
    val memRemoved: List<String>,
    val messageId: Long,
    /** Pictures Candy drew for this reply (empty most of the time). */
    val atts: List<AttRef> = emptyList(),
    /** Ids of SugarNote notes Candy wrote in this reply. */
    val notes: List<String> = emptyList(),
    /** Phone actions Candy prepared (alarm, call...). The app asks the person before doing any. */
    val actions: List<AgentAction> = emptyList(),
    /** Steps of a research that is running (shown as a card, not as text). */
    val progress: List<String> = emptyList(),
    /** One line of what Candy is thinking about right now. */
    val thought: String = "",
    /** What actually happened while answering (searches, links, thinking), oldest first. */
    val steps: List<String> = emptyList(),
)

class VoiceStatus(val ttsOn: Boolean, val ttsLeft: Int, val ttsLimit: Int, val sttOn: Boolean)
class MemItem(val id: Long, val text: String)
class MemState(val items: List<MemItem>, val on: Boolean, val max: Int)

private fun attRefs(arr: org.json.JSONArray?): List<AttRef> {
    val out = ArrayList<AttRef>()
    if (arr != null) for (k in 0 until arr.length()) arr.optJSONObject(k)?.let { out.add(AttRef(it.optLong("id"), it.optString("kind"), it.optString("name"), null, it.optString("status"))) }
    return out
}

private fun memLists(mem: JSONObject?): Pair<List<String>, List<String>> {
    val added = ArrayList<String>()
    mem?.optJSONArray("a")?.let { a ->
        for (i in 0 until a.length()) a.optJSONObject(i)?.optString("text")?.takeIf { it.isNotBlank() }?.let { added.add(it) }
    }
    val removed = ArrayList<String>()
    mem?.optJSONArray("r")?.let { a ->
        for (i in 0 until a.length()) a.optString(i).takeIf { it.isNotBlank() }?.let { removed.add(it) }
    }
    return added to removed
}

object Api {
    private class Raw(val status: Int, val bytes: ByteArray)

    private suspend fun raw(
        method: String,
        path: String,
        body: JSONObject? = null,
        auth: Boolean = true,
        readTimeoutMs: Int = 15000,
    ): Raw = withContext(Dispatchers.IO) {
        val conn = URL(Store.serverUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 10000
            conn.readTimeout = readTimeoutMs
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("ngrok-skip-browser-warning", "1")
            // the time zone of the phone: the server counts "today" and "tomorrow" by it
            try { conn.setRequestProperty("X-Timezone", java.time.ZoneId.systemDefault().id) } catch (_: Exception) { }
            if (auth) Store.token?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            Raw(status, stream?.use { it.readBytes() } ?: ByteArray(0))
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(r: Raw): JSONObject {
        val json = try { JSONObject(String(r.bytes, Charsets.UTF_8)) } catch (e: Exception) { JSONObject() }
        if (r.status !in 200..299) throw ApiException(json.optString("error", "http_${r.status}"), r.status)
        return json
    }

    private fun newSecret(): String {
        val b = ByteArray(32)
        SecureRandom().nextBytes(b)
        return b.joinToString("") { "%02x".format(it) }
    }

    private suspend fun login() {
        val secret = Store.guestSecret ?: newSecret().also { Store.guestSecret = it }
        val r = parse(raw("POST", "/auth/guest", JSONObject().put("secret", secret).put("device", deviceLabel()), auth = false))
        Store.token = r.getString("token")
    }

    /** The phone's model, so the devices list in "My account" can tell the phones apart. */
    private fun deviceLabel(): String = android.os.Build.MODEL ?: ""

    /** Sign in with a Google ID token. The current (guest) token is sent too, so the server can attach the account to it and keep the chats. */
    suspend fun googleLogin(idToken: String) {
        val r = parse(raw("POST", "/auth/google", JSONObject().put("id_token", idToken).put("device", deviceLabel())))
        Store.token = r.getString("token")
        // from now on this account is entered through Google only: the old guest secret is of no use
        Store.googleLinked = true
        Store.guestSecret = null
    }

    /** Runs a request with the saved token; logs in first if there is none, and once more if the server says 401. */
    private suspend fun <T> authed(block: suspend () -> T): T {
        if (Store.token == null) login()
        return try {
            block()
        } catch (e: ApiException) {
            if (e.status == 401) {
                // a Google account is only entered through Google: the server ended this session, so back to the login screen
                if (Store.googleLinked) { Session.expire(); throw e }
                login(); block()
            } else throw e
        }
    }

    private suspend fun json(method: String, path: String, body: JSONObject? = null, readTimeoutMs: Int = 15000): JSONObject =
        authed { parse(raw(method, path, body, readTimeoutMs = readTimeoutMs)) }

    // ───── shared spaces (a project or a notebook shared with friends) ─────
    private fun ownerNameOf(o: JSONObject?): String =
        if (o == null) "" else o.optString("name").ifBlank { "@" + o.optString("username") }

    /** [kind] is "projects" or "notebooks". */
    suspend fun spaceInfo(kind: String, id: String): SpaceInfo {
        val o = json("GET", "/$kind/$id/members")
        val ms = o.getJSONArray("members")
        val inv = o.optJSONArray("invites")
        return SpaceInfo(
            o.optString("me"), o.optString("my_role"), cardOf(o.getJSONObject("owner")),
            (0 until ms.length()).map { SpaceMember(cardOf(ms.getJSONObject(it)), ms.getJSONObject(it).optString("role")) },
            if (inv == null) emptyList() else (0 until inv.length()).map { SpaceInvite(inv.getJSONObject(it).getLong("id"), cardOf(inv.getJSONObject(it)), inv.getJSONObject(it).optString("role")) },
            o.optString("candy_mode", "medium").takeIf { it == "quiet" || it == "active" } ?: "medium"
        )
    }

    /** How much Candy talks in a shared space: "quiet" (only when called), "medium" or "active". Only the owner can change it. */
    suspend fun spaceSetCandyMode(kind: String, id: String, mode: String) {
        json("POST", "/$kind/$id/candy-mode", JSONObject().put("mode", mode))
    }

    suspend fun inviteToSpace(kind: String, id: String, friendId: String, role: String) {
        json("POST", "/$kind/$id/members", JSONObject().put("friend_id", friendId).put("role", role))
    }

    suspend fun setSpaceRole(kind: String, id: String, userId: String, role: String) {
        json("POST", "/$kind/$id/members/$userId", JSONObject().put("role", role))
    }

    suspend fun removeSpaceMember(kind: String, id: String, userId: String) { json("DELETE", "/$kind/$id/members/$userId") }

    suspend fun cancelSpaceInvite(kind: String, id: String, inviteId: Long) { json("DELETE", "/$kind/$id/invites/$inviteId") }

    suspend fun spaceInvites(): List<IncomingInvite> {
        val arr = json("GET", "/spaces/invites").getJSONArray("invites")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            IncomingInvite(o.getLong("id"), o.optString("kind"), o.optString("name"), o.optString("role"), cardOf(o.getJSONObject("from")))
        }
    }

    suspend fun answerSpaceInvite(id: Long, accept: Boolean) {
        json("POST", "/spaces/invites/$id/" + if (accept) "accept" else "decline", JSONObject())
    }

    // ───── the account ─────
    private fun profileOf(o: JSONObject) = Profile(
        o.getString("id"), o.optString("kind", "guest"), o.optString("name"), o.optString("username"), o.optString("gender"),
        o.optInt("avatar", 0), o.optString("email"), o.optBoolean("can_username", false),
        o.optLong("username_next_change_at", 0L), o.optBoolean("needs_profile", false),
    )

    /** Who is signed in. Also keeps [Store] in line (Google or guest, and the small cached copy Settings shows). */
    suspend fun me(): Profile {
        val p = profileOf(json("GET", "/me"))
        Store.googleLinked = p.kind == "google"
        Store.cacheProfile(p)
        return p
    }

    /** Changes only what is given. A username needs a Google account. */
    suspend fun updateMe(name: String? = null, gender: String? = null, avatar: Int? = null, username: String? = null): Profile {
        val b = JSONObject()
        if (name != null) b.put("name", name)
        if (gender != null) b.put("gender", gender)
        if (avatar != null) b.put("avatar", avatar)
        if (username != null) b.put("username", username)
        val p = profileOf(json("POST", "/me", b))
        Store.cacheProfile(p)
        return p
    }

    /** null when the username is free to take, otherwise why not: "taken" or "invalid". */
    suspend fun usernameFree(u: String): String? {
        val o = json("GET", "/me/username?u=" + java.net.URLEncoder.encode(u, "UTF-8"))
        return if (o.optBoolean("available")) null else o.optString("reason", "invalid")
    }

    suspend fun devices(): List<DeviceItem> {
        val arr = json("GET", "/devices").getJSONArray("devices")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            DeviceItem(o.getLong("id"), o.optString("label"), o.optLong("last_seen_at"), o.optBoolean("current"))
        }
    }

    suspend fun revokeDevice(id: Long) { json("DELETE", "/devices/$id") }

    suspend fun revokeOtherDevices() { json("POST", "/devices/revoke-others", JSONObject()) }

    /** Ends this phone's session on the server (if the server cannot be reached the phone still signs out). */
    suspend fun logout() {
        try { json("POST", "/auth/logout", JSONObject()) } catch (_: Exception) { }
    }

    suspend fun deleteAccount() { json("DELETE", "/account") }

    /** A crash report from the last run: version, phone, and the error. */
    suspend fun sendCrash(report: String) { json("POST", "/crash", JSONObject().put("report", report)) }

    // ───── friends and status ─────
    private fun cardOf(o: JSONObject) = PersonCard(o.getString("id"), o.optString("name"), o.optString("username"), o.optInt("avatar", 0), o.optString("gender"))

    private fun statusOf(o: JSONObject?): FriendStatus? =
        if (o == null) null else FriendStatus(o.optString("kind"), o.optString("text"), o.optLong("since"), o.optLong("expires_at", 0L))

    private fun cards(arr: org.json.JSONArray): List<PersonCard> = (0 until arr.length()).map { cardOf(arr.getJSONObject(it)) }

    suspend fun friends(): FriendsData {
        val o = json("GET", "/friends")
        val fr = o.getJSONArray("friends")
        return FriendsData(
            (0 until fr.length()).map {
                val f = fr.getJSONObject(it)
                Friend(cardOf(f), statusOf(f.optJSONObject("status")), f.optBoolean("can_see_mine", true))
            },
            cards(o.getJSONArray("incoming")), cards(o.getJSONArray("outgoing")),
        )
    }

    suspend fun lookupUsername(u: String): Lookup {
        val o = json("GET", "/users/lookup?u=" + java.net.URLEncoder.encode(u, "UTF-8"))
        return Lookup(cardOf(o.getJSONObject("user")), o.optString("relation", "none"))
    }

    suspend fun lookupCode(code: String): Lookup {
        val o = json("GET", "/users/lookup?code=" + java.net.URLEncoder.encode(code, "UTF-8"))
        return Lookup(cardOf(o.getJSONObject("user")), o.optString("relation", "none"))
    }

    /** "pending" (a request was sent, the other person has to accept) or "friend". */
    suspend fun requestFriend(username: String? = null, code: String? = null): String {
        val b = JSONObject()
        if (code != null) b.put("code", code) else b.put("username", username ?: "")
        return json("POST", "/friends/request", b).optString("state", "pending")
    }

    suspend fun acceptFriend(id: String) { json("POST", "/friends/$id/accept", JSONObject()) }
    suspend fun declineFriend(id: String) { json("POST", "/friends/$id/decline", JSONObject()) }
    suspend fun removeFriend(id: String) { json("DELETE", "/friends/$id") }
    suspend fun blockUser(id: String) { json("POST", "/friends/$id/block", JSONObject()) }
    suspend fun unblockUser(id: String) { json("DELETE", "/blocks/$id") }
    suspend fun blocked(): List<PersonCard> = cards(json("GET", "/blocks").getJSONArray("blocks"))
    suspend fun allowStatus(id: String, allow: Boolean) { json("POST", "/friends/$id/allow", JSONObject().put("allow", allow)) }

    private fun socialOf(o: JSONObject): SocialSettings {
        val al = o.optJSONArray("allow")
        return SocialSettings(
            o.optString("friend_code"), o.optString("username"), o.optBoolean("discoverable", true), o.optString("status_share", "all"),
            if (al == null) emptySet() else (0 until al.length()).map { al.getString(it) }.toSet(),
        )
    }

    suspend fun social(): SocialSettings = socialOf(json("GET", "/social"))

    suspend fun updateSocial(discoverable: Boolean? = null, statusShare: String? = null): SocialSettings {
        val b = JSONObject()
        if (discoverable != null) b.put("discoverable", discoverable)
        if (statusShare != null) b.put("status_share", statusShare)
        return socialOf(json("POST", "/social", b))
    }

    /** A new QR code: the old one stops working. */
    suspend fun rotateFriendCode(): SocialSettings = socialOf(json("POST", "/social/code", JSONObject()))

    private fun myStatusOf(o: JSONObject) = MyStatus(statusOf(o.optJSONObject("manual")), statusOf(o.optJSONObject("auto")), statusOf(o.optJSONObject("effective")))

    suspend fun myStatus(): MyStatus = myStatusOf(json("GET", "/status"))

    /** [source] is "manual" or "auto"; [ttlMin] only for manual (0 = until cleared). */
    suspend fun setStatus(kind: String, text: String = "", source: String = "manual", ttlMin: Int = 0): MyStatus {
        val b = JSONObject().put("kind", kind).put("text", text).put("source", source)
        if (ttlMin > 0) b.put("ttl_min", ttlMin)
        return myStatusOf(json("POST", "/status", b))
    }

    suspend fun clearStatus(source: String = "manual"): MyStatus = myStatusOf(json("DELETE", "/status?source=$source"))

    // ───── sharing a copy of a chat ─────
    /** Freezes a copy of the chat (all of it, or up to the server message id [upto]) and returns the code to send. */
    suspend fun createShare(convId: String, upto: Long? = null): ShareInfo {
        val b = JSONObject()
        if (upto != null) b.put("upto", upto)
        val o = json("POST", "/conversations/$convId/share", b)
        return ShareInfo(o.getString("code"), o.optInt("count"), o.optLong("expires_at"))
    }

    suspend fun sharePreview(code: String): SharePreview {
        val o = json("GET", "/shares/$code")
        val f = o.optJSONObject("from")
        return SharePreview(
            o.optString("title"), o.optInt("count"),
            f?.optString("name") ?: "", f?.optString("username") ?: "", f?.optInt("avatar", 0) ?: 0,
        )
    }

    /** Saves the shared copy as a new chat of this account; returns its id. */
    suspend fun importShare(code: String): String = json("POST", "/shares/$code/import", JSONObject()).getString("id")

    suspend fun revokeShare(code: String) { json("DELETE", "/shares/$code") }

    // ───── sharing a work or a jar (a frozen copy by code, like a shared chat) ─────
    suspend fun createWorkShare(kind: String, id: String): ShareInfo {
        val o = json("POST", "/works/share", JSONObject().put("kind", kind).put("id", id))
        return ShareInfo(o.getString("code"), 0, o.optLong("expires_at"))
    }

    suspend fun workSharePreview(code: String): WorkPreview {
        val o = json("GET", "/works/share/$code")
        val f = o.optJSONObject("from")
        return WorkPreview(
            o.optString("kind"), o.optString("title"), o.optString("type"), o.optInt("files"),
            f?.optString("name") ?: "", f?.optString("username") ?: "", f?.optInt("avatar", 0) ?: 0,
        )
    }

    suspend fun importWorkShare(code: String): WorkImported {
        val o = json("POST", "/works/share/$code/import", JSONObject())
        return WorkImported(o.optString("kind"), o.getString("id"), o.optString("title"))
    }

    suspend fun revokeWorkShare(code: String) { json("DELETE", "/works/share/$code") }

    // ───── conversations ─────
    suspend fun conversations(): List<Conversation> {
        val arr = json("GET", "/conversations").getJSONArray("conversations")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Conversation(o.getString("id"), o.getString("title"), o.getLong("updated_at"), o.optInt("pinned", 0) == 1, if (o.isNull("project_id")) null else o.optString("project_id"), if (o.isNull("notebook_id")) null else o.optString("notebook_id"))
        }
    }

    suspend fun createConversation(projectId: String? = null, notebookId: String? = null, temp: Boolean = false): String {
        val body = JSONObject()
        if (temp) body.put("temp", true)
        if (projectId != null) body.put("project_id", projectId)
        if (notebookId != null) body.put("notebook_id", notebookId)
        return json("POST", "/conversations", body).getString("id")
    }

    /** A new chat holding a copy of this one up to [messageId]. */
    suspend fun branch(conversationId: String, messageId: Long): String =
        json("POST", "/conversations/$conversationId/branch", JSONObject().put("message_id", messageId)).getString("id")

    // ───── project files and memory ─────
    suspend fun projectItems(id: String): List<JSONObject> {
        val a = json("GET", "/projects/$id/items", null).getJSONArray("items")
        return (0 until a.length()).map { a.getJSONObject(it) }
    }
    suspend fun addProjectItem(id: String, kind: String, name: String, text: String, data: String? = null) {
        json("POST", "/projects/$id/items", JSONObject().put("kind", kind).put("name", name).put("text", text).put("data", data))
    }
    suspend fun deleteProjectItem(id: String, item: Long) { json("DELETE", "/projects/$id/items/$item", null) }

    // ───── SugarNote ─────
    suspend fun notes(): List<Note> {
        val arr = json("GET", "/notes").getJSONArray("notes")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Note(o.getString("id"), o.getString("text"), o.optInt("color", 0), o.optInt("pinned", 0) == 1, o.optLong("updated_at"), if (o.isNull("remind_at")) 0L else o.optLong("remind_at"), o.optInt("analyzed", 1) == 1)
        }
    }

    suspend fun createNote(text: String, color: Int, pinned: Boolean, remindAt: Long? = null): String =
        json("POST", "/notes", JSONObject().put("text", text).put("color", color).put("pinned", pinned).put("remind_at", remindAt ?: JSONObject.NULL)).getString("id")

    suspend fun updateNote(id: String, text: String, color: Int, pinned: Boolean, remindAt: Long?) {
        json("POST", "/notes/$id", JSONObject().put("text", text).put("color", color).put("pinned", pinned).put("remind_at", remindAt ?: JSONObject.NULL))
    }

    /** Asks the server (once per note) whether the note mentions a future event. [now] is the phone's local date and time as text. */
    suspend fun analyzeNote(id: String, now: String): NoteSuggest? {
        val s = json("POST", "/notes/$id/analyze", JSONObject().put("now", now))
        if (s.isNull("suggest")) return null
        val o = s.getJSONObject("suggest")
        return NoteSuggest(o.optString("event"), o.optString("when_text"), o.getString("day"), if (o.isNull("time")) null else o.optString("time"))
    }

    suspend fun deleteNote(id: String) { json("DELETE", "/notes/$id") }

    // ───── events from the chat ─────
    suspend fun events(): List<ChatEvent> {
        val arr = json("GET", "/events").getJSONArray("events")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            ChatEvent(
                o.getString("id"), o.getString("event"), o.getString("day"),
                if (o.isNull("time")) null else o.optString("time").takeIf { t -> t.isNotBlank() },
                o.optInt("morning_done", 0) == 1, o.optInt("after_done", 0) == 1,
            )
        }
    }

    suspend fun eventRemove(id: String) { json("DELETE", "/events/$id") }

    suspend fun eventsClear() { json("DELETE", "/events") }

    /** action: "morning" (wished luck), "after" (asked how it went), "dismiss" (never bring it up again) */
    suspend fun eventMark(id: String, action: String) { json("POST", "/events/$id", JSONObject().put("action", action)) }


    // ───── المذاكرة: اختبريني ─────
    private fun strList(a: org.json.JSONArray?): List<String> = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }

    private fun tableOf(o: JSONObject?): StudyTable? {
        if (o == null) return null
        val rows = o.optJSONArray("rows") ?: return null
        return StudyTable(strList(o.optJSONArray("headers")), (0 until rows.length()).map { strList(rows.optJSONArray(it)) })
    }

    private fun quizOf(o: JSONObject): StudyQuiz {
        val qs = o.getJSONArray("questions")
        return StudyQuiz(
            o.getString("id"), o.optString("title"), o.optString("notebookId"), o.optInt("minutes", 0),
            (0 until qs.length()).map {
                val q = qs.getJSONObject(it)
                StudyQuestion(q.getString("id"), q.getString("type"), q.getString("q"), strList(q.optJSONArray("options")), q.optDouble("points", 1.0), q.optString("source"), tableOf(q.optJSONObject("table")))
            },
            o.optBoolean("short", false),
        )
    }

    /** Candy makes the questions from the notebook's sources; it can take a minute or more. [points] is by type (mcq, tf, fill, def). */
    suspend fun studyCreate(
        notebookId: String, sourceIds: List<String>, types: List<String>, difficulty: String, count: Int, minutes: Int, points: Map<String, Double>,
        distribution: Map<String, Int> = emptyMap(),
    ): StudyQuiz {
        val body = JSONObject().put("notebookId", notebookId).put("types", org.json.JSONArray(types)).put("difficulty", difficulty)
            .put("count", count).put("minutes", minutes).put("sourceIds", org.json.JSONArray(sourceIds))
            .put("points", JSONObject().also { j -> points.forEach { (k, v) -> j.put(k, v) } })
            .put("distribution", JSONObject().also { j -> distribution.forEach { (k, v) -> j.put(k, v) } })
        return quizOf(json("POST", "/study/quiz", body, readTimeoutMs = 300_000))
    }

    suspend fun studyList(): List<StudyMeta> {
        val arr = json("GET", "/study/quizzes").getJSONArray("quizzes")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            val last = o.optJSONObject("last")
            StudyMeta(
                o.getString("id"), o.optString("notebookId"), o.optString("title"), o.optInt("count"), o.optInt("minutes"), o.optInt("attempts"),
                last?.optString("attemptId"), last?.optDouble("score", 0.0) ?: 0.0, last?.optDouble("max", 0.0) ?: 0.0,
            )
        }
    }

    suspend fun studyQuiz(id: String): StudyQuiz = quizOf(json("GET", "/study/quiz/$id"))

    suspend fun studyDelete(id: String) { json("DELETE", "/study/quiz/$id") }

    /** [answers]: question id → Int (mcq), Boolean (tf) or String (fill, def). Questions left out count as blank. */
    suspend fun studySubmit(id: String, answers: Map<String, Any>, seconds: Int): StudyResult {
        val a = JSONObject()
        answers.forEach { (k, v) -> a.put(k, if (v is List<*>) org.json.JSONArray(v) else v) }
        return resultOf(json("POST", "/study/quiz/$id/submit", JSONObject().put("answers", a).put("seconds", seconds), readTimeoutMs = 90_000))
    }

    /** Changes the points of questions before the exam: question id → points. */
    suspend fun studyPoints(id: String, points: Map<String, Double>) {
        json("POST", "/study/quiz/$id/points", JSONObject().put("points", JSONObject().also { j -> points.forEach { (k, v) -> j.put(k, v) } }))
    }

    /** A new exam from the questions you got wrong (or left) in an attempt: new questions on the same ideas. */
    suspend fun studyMistakes(quizId: String, attemptId: String? = null): StudyQuiz {
        val body = JSONObject().also { if (attemptId != null) it.put("attemptId", attemptId) }
        return quizOf(json("POST", "/study/quiz/$quizId/mistakes", body, readTimeoutMs = 300_000))
    }

    suspend fun studyAttempt(attemptId: String): StudyResult = resultOf(json("GET", "/study/attempt/$attemptId"))

    private fun statsOf(a: org.json.JSONArray?): List<StudyStat> =
        if (a == null) emptyList() else (0 until a.length()).map { val o = a.getJSONObject(it); StudyStat(o.optString("name"), o.optDouble("earned"), o.optDouble("max")) }

    private fun resultOf(o: JSONObject): StudyResult {
        val its = o.getJSONArray("items")
        return StudyResult(
            o.optString("attemptId"), o.optDouble("score"), o.optDouble("max"), o.optInt("percent"), o.optInt("seconds"),
            o.optInt("correct"), o.optInt("partial"), o.optInt("wrong"), o.optInt("blank"), o.optBoolean("aiGraded"),
            statsOf(o.optJSONArray("bySource")), statsOf(o.optJSONArray("byType")),
            (0 until its.length()).map {
                val x = its.getJSONObject(it)
                val ans: Any? = when (val raw = x.opt("answer")) {
                    is org.json.JSONArray -> strList(raw)
                    JSONObject.NULL -> null
                    else -> raw
                }
                val yours: Any? = when (val raw = x.opt("yours")) {
                    null, JSONObject.NULL -> null
                    is org.json.JSONArray -> strList(raw)
                    else -> raw
                }
                StudyItem(
                    x.getString("id"), x.getString("type"), x.getString("q"), strList(x.optJSONArray("options")), ans,
                    x.optString("explanation"), x.optString("source"), yours, x.optDouble("points"), x.optDouble("earned"),
                    x.optString("status"), x.optString("feedback"), tableOf(x.optJSONObject("table")),
                )
            },
        )
    }


    // ───── المذاكرة: مراجعة محاضرتي ─────
    suspend fun reviewProfile(): StudyProfile {
        val o = json("GET", "/study/profile")
        return StudyProfile(o.optString("stage").takeIf { it.isNotBlank() && it != "null" }, o.optString("grade"))
    }

    suspend fun reviewSetProfile(stage: String, grade: String): StudyProfile {
        val o = json("POST", "/study/profile", JSONObject().put("stage", stage).put("grade", grade))
        return StudyProfile(o.optString("stage").takeIf { it.isNotBlank() && it != "null" }, o.optString("grade"))
    }

    /** Candy reads the sources and makes key points and cards. Sources already built are skipped unless [force]. Can take a minute or more. */
    suspend fun reviewBuild(notebookId: String, sourceIds: List<String> = emptyList(), force: Boolean = false): BuildResult {
        val o = json("POST", "/study/build", JSONObject().put("notebookId", notebookId).put("sourceIds", org.json.JSONArray(sourceIds)).put("force", force), readTimeoutMs = 300_000)
        val b = o.optJSONArray("built")
        val cards = if (b == null) 0 else (0 until b.length()).sumOf { b.getJSONObject(it).optInt("cards") }
        return BuildResult(b?.length() ?: 0, cards, o.optInt("skipped"))
    }

    suspend fun reviewToday(): ReviewToday {
        val o = json("GET", "/study/today")
        val a = o.getJSONArray("notebooks")
        return ReviewToday(
            o.optInt("due"), o.optInt("fresh"),
            (0 until a.length()).map { val n = a.getJSONObject(it); ReviewNb(n.getString("id"), n.optString("name"), n.optInt("cards"), n.optInt("due"), n.optInt("fresh")) },
        )
    }

    /** Today's cards: the ones that are due first (the ones you forget often before the rest), then new ones. [notebookId] null = all notebooks. */
    suspend fun reviewStart(notebookId: String?, size: Int = 10): Pair<List<ReviewCard>, StudyProfile> {
        val body = JSONObject().put("size", size).also { if (notebookId != null) it.put("notebookId", notebookId) }
        val o = json("POST", "/study/review/start", body)
        val a = o.getJSONArray("cards")
        val pr = o.optJSONObject("profile")
        return Pair(
            (0 until a.length()).map { val c = a.getJSONObject(it); ReviewCard(c.getString("id"), c.getString("q"), c.optString("source"), c.optString("kind"), c.optBoolean("isNew"), c.optInt("lapses")) },
            StudyProfile(pr?.optString("stage")?.takeIf { it.isNotBlank() && it != "null" }, pr?.optString("grade") ?: ""),
        )
    }

    /** Answer a card (or say you do not know). The teacher grades by meaning and replies; the schedule updates on the server. */
    suspend fun reviewAnswer(cardId: String, answer: String?, dontKnow: Boolean): ReviewAnswer {
        val o = json("POST", "/study/review/answer", JSONObject().put("cardId", cardId).put("answer", answer ?: "").put("dontKnow", dontKnow), readTimeoutMs = 90_000)
        return ReviewAnswer(
            o.optDouble("score"), o.optString("teacher").takeIf { it.isNotBlank() && it != "null" }, o.optBoolean("aiFailed"),
            o.optString("answer"), o.optString("explain"), o.optDouble("dueDays"), o.optString("level"), o.optBoolean("forgetting"),
        )
    }

    suspend fun reviewProgress(notebookId: String?): ReviewProgress {
        val o = json("GET", "/study/progress" + if (notebookId != null) "?notebookId=$notebookId" else "")
        val f = o.optJSONArray("forgetting")
        val l = o.optJSONArray("last7")
        return ReviewProgress(
            o.optInt("total"), o.optInt("new"), o.optInt("learning"), o.optInt("reviewing"), o.optInt("mastered"), o.optInt("dueToday"),
            if (f == null) emptyList() else (0 until f.length()).map { val x = f.getJSONObject(it); ForgetItem(x.optString("q"), x.optString("source"), x.optInt("lapses")) },
            if (l == null) List(7) { 0 } else (0 until l.length()).map { l.optInt(it) }, o.optInt("reviewsTotal"),
        )
    }

    suspend fun reviewDeck(notebookId: String): List<DeckCard> {
        val a = json("GET", "/study/deck?notebookId=$notebookId").getJSONArray("cards")
        return (0 until a.length()).map { val c = a.getJSONObject(it); DeckCard(c.getString("id"), c.optString("q"), c.optString("a"), c.optString("explain"), c.optString("source"), c.optString("level")) }
    }

    suspend fun reviewKeyPoints(notebookId: String): List<SourcePoints> {
        val a = json("GET", "/study/keypoints?notebookId=$notebookId").getJSONArray("sources")
        return (0 until a.length()).map { val x = a.getJSONObject(it); SourcePoints(x.getString("sourceId"), x.optString("name"), strList(x.optJSONArray("points"))) }
    }

    // ───── المذاكرة: مخطط المذاكرة ─────
    private fun planTask(x: JSONObject) = PlanTask(x.optString("id"), x.optString("subjectId"), x.optString("name"), x.optInt("minutes"), x.optBoolean("done"))

    private fun planOf(o: JSONObject): PlanState {
        val st = o.getJSONObject("settings")
        val rd = st.optJSONArray("restDays")
        val sj = o.getJSONArray("subjects")
        val tt = o.getJSONArray("todayTasks")
        val up = o.getJSONArray("upcoming")
        return PlanState(
            o.optString("today"), st.optInt("minutesPerDay", 120),
            if (rd == null) emptyList() else (0 until rd.length()).map { rd.optInt(it) },
            (0 until sj.length()).map {
                val s = sj.getJSONObject(it)
                PlanSubject(
                    s.getString("id"), s.optString("name"), s.optString("examDay"), s.optDouble("hours"),
                    s.optString("notebookId").takeIf { n -> n.isNotBlank() && n != "null" },
                    s.optInt("daysLeft"), s.optInt("loggedMinutes"), s.optBoolean("weak"), s.optInt("shortMinutes"),
                )
            },
            (0 until tt.length()).map { planTask(tt.getJSONObject(it)) },
            (0 until up.length()).map {
                val d = up.getJSONObject(it)
                val items = d.getJSONArray("items")
                PlanDay(d.optString("day"), (0 until items.length()).map { i -> planTask(items.getJSONObject(i)) })
            },
            o.optInt("missedMinutes"), o.optBoolean("restToday"),
        )
    }

    suspend fun planGet(): PlanState = planOf(json("GET", "/study/plan"))

    /** Adds a subject, or edits it when [id] is given. [examDay] is yyyy-MM-dd and must be after today. */
    suspend fun planSaveSubject(id: String?, name: String, examDay: String, hours: Double, notebookId: String?): PlanState {
        val b = JSONObject().put("name", name).put("examDay", examDay).put("hours", hours)
        if (id != null) b.put("id", id)
        if (notebookId != null) b.put("notebookId", notebookId)
        return planOf(json("POST", "/study/plan/subject", b))
    }

    suspend fun planRemoveSubject(id: String): PlanState = planOf(json("DELETE", "/study/plan/subject/$id"))

    /** [restDays]: 0 = Sunday ... 6 = Saturday. */
    suspend fun planSettings(minutesPerDay: Int, restDays: List<Int>): PlanState =
        planOf(json("POST", "/study/plan/settings", JSONObject().put("minutesPerDay", minutesPerDay).put("restDays", org.json.JSONArray(restDays))))

    suspend fun planDone(taskId: String, done: Boolean): PlanState =
        planOf(json("POST", "/study/plan/task/$taskId/done", JSONObject().put("done", done)))

    // ───── ملخص الأسبوع وتصدير البيانات ─────
    suspend fun weekSummary(): WeekStats {
        val o = json("GET", "/account/week")
        val st = o.getJSONObject("study")
        val ev = o.getJSONObject("events")
        val tc = o.getJSONArray("topChats")
        return WeekStats(
            o.optString("from"), o.optString("to"), o.optInt("messages"), o.optInt("activeDays"), o.optInt("conversations"),
            (0 until tc.length()).map { WeekChat(tc.getJSONObject(it).optString("title"), tc.getJSONObject(it).optInt("messages")) },
            st.optInt("minutes"), st.optInt("cards"), st.optInt("quizzes"), if (st.isNull("avgPercent")) null else st.optInt("avgPercent"),
            ev.optInt("done"), ev.optInt("total"), o.optInt("notes"),
        )
    }

    /** Everything the server keeps about you, as one JSON text (no sign-in keys, no other members' messages). */
    suspend fun exportData(): String = json("GET", "/account/export", readTimeoutMs = 180000).toString()

    // ───── الملف الدراسي والجلسة الذكية وليلة الامتحان ─────
    private fun strs(a: org.json.JSONArray?): List<String> = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }

    private fun cardsOf(a: org.json.JSONArray): List<ReviewCard> =
        (0 until a.length()).map { val c = a.getJSONObject(it); ReviewCard(c.getString("id"), c.getString("q"), c.optString("source"), c.optString("kind"), c.optBoolean("isNew"), c.optInt("lapses"), c.optString("reason")) }

    private fun studyProfileOf(o: JSONObject): StudyProfile {
        val pr = o.optJSONObject("profile")
        return StudyProfile(pr?.optString("stage")?.takeIf { it.isNotBlank() && it != "null" }, pr?.optString("grade") ?: "")
    }

    private fun intOrNull(o: JSONObject, k: String): Int? = if (o.isNull(k) || !o.has(k)) null else o.optInt(k)

    suspend fun studyMe(): StudyMe {
        val o = json("GET", "/study/me")
        val ov = o.getJSONObject("overall")
        val nbs = o.getJSONArray("notebooks")
        val wk = o.getJSONArray("weak")
        val tr = o.getJSONArray("trend")
        val ac = o.getJSONArray("activity")
        return StudyMe(
            intOrNull(ov, "mastery"), ov.optInt("cards"), ov.optInt("mastered"), ov.optInt("due"), ov.optInt("quizzes"), intOrNull(ov, "avgPercent"),
            ov.optInt("streak"), ov.optInt("minutes14"), ov.optInt("reviews14"),
            (0 until nbs.length()).map {
                val n = nbs.getJSONObject(it); val ss = n.getJSONArray("sources")
                ProfNotebook(n.optString("id"), n.optString("name"), intOrNull(n, "mastery"), n.optInt("cards"), n.optInt("mastered"), n.optInt("due"),
                    (0 until ss.length()).map { j -> val s = ss.getJSONObject(j); ProfSource(s.optString("name"), intOrNull(s, "mastery"), s.optInt("cards"), s.optInt("mastered"), s.optInt("lapses"), intOrNull(s, "quizPercent")) })
            },
            (0 until wk.length()).map { val w = wk.getJSONObject(it); ProfWeak(w.optString("kind"), w.optString("q"), w.optString("source"), w.optString("notebookId")) },
            (0 until tr.length()).map { tr.getJSONObject(it).optInt("percent") },
            (0 until ac.length()).map { val d = ac.getJSONObject(it); ProfDay(d.optString("day"), d.optInt("reviews"), d.optInt("quizzes"), d.optInt("minutes")) },
        )
    }

    /** A smart session: your quiz mistakes first, then what is due, then your weakest files. [notebookId] null = all notebooks. */
    suspend fun studySmart(size: Int, notebookId: String?): Pair<List<ReviewCard>, StudyProfile> {
        val body = JSONObject().put("size", size).also { if (notebookId != null) it.put("notebookId", notebookId) }
        val o = json("POST", "/study/smart", body)
        return Pair(cardsOf(o.getJSONArray("cards")), studyProfileOf(o))
    }

    suspend fun studyNight(notebookId: String): NightData {
        val o = json("POST", "/study/night", JSONObject().put("notebookId", notebookId))
        val nb = o.getJSONObject("notebook")
        val ps = o.getJSONArray("points")
        return NightData(
            nb.optString("id"), nb.optString("name"),
            (0 until ps.length()).map { val p = ps.getJSONObject(it); p.optString("source") to strs(p.optJSONArray("points")) },
            cardsOf(o.getJSONArray("cards")),
        )
    }

    // ───── تحدي الأصحاب ─────
    private fun boardOf(a: org.json.JSONArray?): List<BoardRow> =
        if (a == null) emptyList() else (0 until a.length()).map { val b = a.getJSONObject(it); BoardRow(b.optInt("rank"), b.optString("name"), b.optInt("percent"), b.optInt("seconds")) }

    /** Makes a challenge from your quiz. Fails with not_shared if its notebook is not shared with friends. */
    suspend fun challengeCreate(quizId: String): String = json("POST", "/study/quizzes/$quizId/challenge", JSONObject()).getString("id")

    suspend fun challenges(): List<ChallengeRow> {
        val a = json("GET", "/study/challenges").getJSONArray("challenges")
        return (0 until a.length()).map {
            val c = a.getJSONObject(it); val top = c.optJSONObject("top")
            ChallengeRow(c.optString("id"), c.optString("title"), c.optString("notebookName"), c.optString("owner"), c.optBoolean("mine"), c.optBoolean("played"),
                intOrNull(c, "myPercent"), c.optInt("players"), top?.optString("name"), top?.optInt("percent"))
        }
    }

    suspend fun challengeTake(id: String): ChallengeTake {
        val o = json("GET", "/study/challenges/$id")
        val ch = o.getJSONObject("challenge")
        return ChallengeTake(ch.optString("id"), ch.optString("title"), ch.optBoolean("played"), quizOf(o.getJSONObject("quiz")), boardOf(o.optJSONArray("board")))
    }

    suspend fun challengeSubmit(id: String, answers: Map<String, Any>, seconds: Int): Pair<StudyResult, List<BoardRow>> {
        val a = JSONObject()
        answers.forEach { (k, v) -> a.put(k, if (v is List<*>) org.json.JSONArray(v) else v) }
        val o = json("POST", "/study/challenges/$id/submit", JSONObject().put("answers", a).put("seconds", seconds), readTimeoutMs = 90_000)
        return resultOf(o.getJSONObject("result")) to boardOf(o.optJSONArray("board"))
    }

    suspend fun challengeBoard(id: String): List<BoardRow> = boardOf(json("GET", "/study/challenges/$id/board").optJSONArray("board"))

    // ───── تصوير صفحة كتاب ─────
    /** Sends a photo of a book page (JPEG); Candy copies its text into a new source of the notebook. Returns how many characters she read. */
    suspend fun scanPage(notebookId: String, jpeg: ByteArray): Int {
        val b64 = android.util.Base64.encodeToString(jpeg, android.util.Base64.NO_WRAP)
        return json("POST", "/notebooks/$notebookId/scan", JSONObject().put("mime", "image/jpeg").put("image", b64), readTimeoutMs = 120_000).optInt("chars")
    }

    // ───── ليه قلتي كده؟ ─────
    suspend fun whyOf(messageId: Long): WhyInfo {
        val w = json("GET", "/messages/$messageId/why").optJSONObject("why")
            ?: return WhyInfo(false, false, emptyList(), 0, null, null, emptyList(), false, false, false)
        val p = w.optJSONObject("project"); val n = w.optJSONObject("notebook")
        return WhyInfo(
            true, w.optBoolean("memoryOn"), strs(w.optJSONArray("memories")), w.optInt("memoryCount"), p?.optString("name"), n?.optString("name"),
            strs(n?.optJSONArray("sources")), w.optBoolean("shared"), w.optBoolean("local"), w.optBoolean("style"),
        )
    }

    // ───── Notella ─────
    suspend fun notebooks(): List<Notebook> {
        val arr = json("GET", "/notebooks").getJSONArray("notebooks")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Notebook(o.getString("id"), o.getString("name"), o.optInt("color", 0), o.optInt("sources", 0), o.optInt("chats", 0))
        }
    }

    suspend fun createNotebook(name: String, color: Int): String =
        json("POST", "/notebooks", JSONObject().put("name", name).put("color", color)).getString("id")

    suspend fun updateNotebook(id: String, name: String, color: Int) {
        json("POST", "/notebooks/$id", JSONObject().put("name", name).put("color", color))
    }

    suspend fun deleteNotebook(id: String) { json("DELETE", "/notebooks/$id") }

    suspend fun sources(notebookId: String): List<Source> {
        val arr = json("GET", "/notebooks/$notebookId/sources").getJSONArray("sources")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Source(o.getString("id"), o.getString("name"), o.optInt("chars", 0), o.optBoolean("mine", true))
        }
    }

    /** A file (base64) or pasted text becomes a source; the server extracts and indexes it, which can take a while for big files. */
    suspend fun addSource(notebookId: String, name: String, b64: String? = null, text: String? = null) {
        val body = JSONObject().put("name", name)
        if (b64 != null) body.put("data", b64) else body.put("text", text ?: "")
        json("POST", "/notebooks/$notebookId/sources", body, readTimeoutMs = 240000)
    }

    suspend fun deleteSource(id: String) { json("DELETE", "/sources/$id") }

    // ───── agent (Candy controls the screen, one step at a time) ─────
    suspend fun agentStart(goal: String): String = json("POST", "/agent/start", JSONObject().put("goal", goal)).getString("id")

    suspend fun agentStep(id: String, screen: String, shotB64: String?, last: String, app: String, size: String): AgentStep {
        val body = JSONObject().put("screen", screen).put("last", last).put("app", app).put("size", size)
        if (shotB64 != null) body.put("shot", JSONObject().put("mime", "image/jpeg").put("data", shotB64))
        val j = json("POST", "/agent/$id/step", body, 90000)
        fun intOrNull(k: String): Int? = if (j.has(k) && !j.isNull(k)) j.optInt(k) else null
        return AgentStep(
            j.optString("action", "wait"), intOrNull("id"), j.optString("text", ""), j.optString("direction", "down"), intOrNull("x"), intOrNull("y"),
            j.optString("app", ""), j.optInt("seconds", 2), j.optString("question", ""), j.optString("summary", ""), j.optString("note", ""), j.optString("confirm", ""),
        )
    }

    suspend fun agentEnd(id: String) { json("DELETE", "/agent/$id") }

    // ───── artifacts ─────
    suspend fun artifacts(q: String = ""): List<ArtifactItem> {
        val arr = json("GET", if (q.isBlank()) "/artifacts" else "/artifacts?q=" + java.net.URLEncoder.encode(q.trim(), "UTF-8")).getJSONArray("artifacts")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            ArtifactItem(o.getString("id"), o.getString("title"), o.optString("type", "code"), o.optLong("updated_at"))
        }
    }

    private fun parseArtifact(o: JSONObject): ArtifactFull {
        val vs = o.optJSONArray("versions")
        val versions = if (vs == null) emptyList() else (0 until vs.length()).map { vs.getJSONObject(it).let { v -> v.getInt("v") to v.optLong("created_at") } }
        return ArtifactFull(o.getString("id"), o.getString("title"), o.optString("type", "code"), o.optString("lang", ""), o.optInt("current", 1), o.optString("content", ""), versions, if (o.isNull("conversation_id")) "" else o.optString("conversation_id", ""))
    }

    /** window.candy.ask from a work: Candy answers one prompt (a short answer, no chat, no memory). */
    suspend fun artifactAsk(title: String, prompt: String): String =
        json("POST", "/artifacts/ask", JSONObject().put("title", title).put("prompt", prompt), 70000).getString("answer")

    suspend fun artifact(id: String): ArtifactFull = parseArtifact(json("GET", "/artifacts/$id", null, 30000))

    suspend fun artifactVersion(id: String, v: Int): String = json("GET", "/artifacts/$id/versions/$v", null, 30000).optString("content", "")

    suspend fun renameArtifact(id: String, title: String) { json("POST", "/artifacts/$id", JSONObject().put("title", title)) }

    suspend fun restoreArtifact(id: String, v: Int) { json("POST", "/artifacts/$id", JSONObject().put("restore", v)) }

    suspend fun deleteArtifact(id: String) { json("DELETE", "/artifacts/$id") }

    // ───── code jars ─────
    suspend fun jars(q: String = ""): List<JarItem> {
        val arr = json("GET", if (q.isBlank()) "/jars" else "/jars?q=" + java.net.URLEncoder.encode(q.trim(), "UTF-8")).getJSONArray("jars")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            JarItem(o.getString("id"), o.getString("title"), o.optInt("files"), o.optLong("updated_at"))
        }
    }

    private fun parseJarFiles(a: org.json.JSONArray?): List<JarFile> =
        if (a == null) emptyList() else (0 until a.length()).map { a.getJSONObject(it).let { f -> JarFile(f.getString("path"), f.optString("content", "")) } }

    /** Makes a jar from ready files (from GitHub), or a new version of the jar [id]. Returns the jar's id. */
    suspend fun importJar(title: String, files: Map<String, String>, id: String = ""): String {
        val f = JSONObject()
        for ((k, v) in files) f.put(k, v)
        val o = json("POST", "/jars/import", JSONObject().put("title", title).put("files", f).put("id", id), 60000)
        val got = o.optString("id")
        if (got.isBlank()) throw IllegalStateException("import_empty")
        return got
    }

    suspend fun jar(id: String): JarFull {
        val o = json("GET", "/jars/$id", null, 30000)
        val vs = o.optJSONArray("versions")
        val versions = if (vs == null) emptyList() else (0 until vs.length()).map { vs.getJSONObject(it).let { v -> v.getInt("v") to v.optLong("created_at") } }
        return JarFull(o.getString("id"), o.getString("title"), o.optInt("current", 1), parseJarFiles(o.optJSONArray("files")), versions, if (o.isNull("conversation_id")) "" else o.optString("conversation_id", ""))
    }

    suspend fun jarVersion(id: String, v: Int): List<JarFile> = parseJarFiles(json("GET", "/jars/$id/versions/$v", null, 30000).optJSONArray("files"))

    suspend fun renameJar(id: String, title: String) { json("POST", "/jars/$id", JSONObject().put("title", title)) }

    suspend fun restoreJar(id: String, v: Int) { json("POST", "/jars/$id", JSONObject().put("restore", v)) }

    suspend fun deleteJar(id: String) { json("DELETE", "/jars/$id") }

    // ───── projects ─────
    suspend fun projects(): List<Project> {
        val arr = json("GET", "/projects").getJSONArray("projects")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Project(
                o.getString("id"), o.getString("name"), o.optInt("color", 0), o.optString("instructions", ""), o.optInt("count", 0), o.optLong("updated_at"),
                o.optString("role", "owner"), ownerNameOf(o.optJSONObject("owner")), o.optInt("members", 0),
            )
        }
    }

    suspend fun createProject(name: String, color: Int, instructions: String): String =
        json("POST", "/projects", JSONObject().put("name", name).put("color", color).put("instructions", instructions)).getString("id")

    suspend fun updateProject(id: String, name: String, color: Int, instructions: String) {
        json("POST", "/projects/$id", JSONObject().put("name", name).put("color", color).put("instructions", instructions))
    }

    suspend fun deleteProject(id: String) { json("DELETE", "/projects/$id") }

    suspend fun moveToProject(convId: String, projectId: String?) {
        json("POST", "/conversations/$convId/project", JSONObject().put("project_id", projectId ?: JSONObject.NULL))
    }

    suspend fun deleteConversation(id: String) { json("DELETE", "/conversations/$id") }

    suspend fun renameConversation(id: String, title: String) {
        json("POST", "/conversations/$id/rename", JSONObject().put("title", title))
    }

    suspend fun pinConversation(id: String, pinned: Boolean) {
        json("POST", "/conversations/$id/pin", JSONObject().put("pinned", pinned))
    }

    suspend fun messages(id: String): List<AiMsg> = messagesFull(id).msgs

    /** The chat with my role in it; for a shared space also whether a reply is being written right now (its job id). */
    suspend fun messagesFull(id: String): ChatLoad {
        val root = json("GET", "/conversations/$id/messages")
        val arr = root.getJSONArray("messages")
        val list = (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            val (a, r) = memLists(o.optJSONObject("mem"))
            val atts = ArrayList<AttRef>()
            o.optJSONArray("attachments")?.let { arr ->
                for (k in 0 until arr.length()) arr.optJSONObject(k)?.let { atts.add(AttRef(it.optLong("id"), it.optString("kind"), it.optString("name"), null, it.optString("status"))) }
            }
            val role = o.getString("role")
            val content = o.getString("content").let { c -> if (role == "user") Persona.strip(c) else c }
            val author = o.optJSONObject("by")?.let { b -> Author(b.optString("name"), b.optString("username"), b.optInt("avatar", 0)) }
            AiMsg(o.getLong("id"), role, content, o.getLong("created_at"), a, r, o.optInt("react", 0), atts, author = author)
        }
        return ChatLoad(list, root.optString("role", "owner"), root.optBoolean("shared", false), root.optString("running", "").ifBlank { null },
            root.optString("candy_mode", "").takeIf { it.isNotBlank() && it != "null" })
    }

    // ───── replies (streaming) ─────
    suspend fun sendMessage(conversationId: String, text: String, files: List<Pending> = emptyList()): String =
        sendMessageOrNull(conversationId, text, files) ?: throw IllegalStateException("no_job")

    /** Sends a message. In a shared space Candy may only listen: then there is no reply to follow and the result is null. */
    suspend fun sendMessageOrNull(conversationId: String, text: String, files: List<Pending> = emptyList(), deep: Boolean = false, search: Boolean = ChatOpts.search(conversationId), research: Boolean = false): String? {
        Store.recordSend()
        val body = JSONObject().put("text", text).put("deep", deep).put("search", search).put("research", research)
        // Candy's character (settings): travels beside the message and goes into her instructions on the server
        Persona.compile().takeIf { it.isNotEmpty() }?.let { body.put("style", it) }
        // the Hijri date, today's occasions and the prayer times, worked out on the phone (never the place itself)
        IslamicDay.contextLine(Store.context())?.let { body.put("local", it) }
        body.put("google", GoogleLink.context())   // which Google services are connected, and how new files should be made
        if (files.isNotEmpty()) {
            val arr = org.json.JSONArray()
            for (f in files) arr.put(JSONObject().put("kind", f.kind).put("mime", f.mime).put("name", f.name).put("data", f.b64))
            body.put("attachments", arr)
        }
        return json("POST", "/conversations/$conversationId/messages", body, readTimeoutMs = if (files.any { it.kind == "doc" }) 180000 else 45000)
            .let { if (it.isNull("job_id")) null else it.getString("job_id") }
    }

    /** A picture or file attached to a message, as raw bytes. */
    suspend fun attachmentBytes(id: Long): ByteArray = authed {
        val r = raw("GET", "/attachments/$id", readTimeoutMs = 30000)
        if (r.status !in 200..299) parse(r)
        r.bytes
    }

    /** State of a video Candy is making: pending, running, done or failed. */
    suspend fun videoStatus(id: Long): Pair<String, String?> {
        val j = json("GET", "/videos/$id")
        return j.optString("status") to (if (j.isNull("error")) null else j.optString("error"))
    }

    /** A finished video, as raw bytes. */
    suspend fun videoBytes(id: Long): ByteArray = authed {
        val r = raw("GET", "/videos/$id/file", readTimeoutMs = 120000)
        if (r.status !in 200..299) parse(r)
        r.bytes
    }

    suspend fun regenerate(conversationId: String): String =
        json("POST", "/conversations/$conversationId/regenerate", JSONObject().also { b ->
            Persona.compile().takeIf { it.isNotEmpty() }?.let { b.put("style", it) }
            IslamicDay.contextLine(Store.context())?.let { b.put("local", it) }
            b.put("google", GoogleLink.context())
            b.put("search", ChatOpts.search(conversationId))
        }).getString("job_id")

    /** Long-poll: the server holds the request up to ~20s until there is something new. */
    suspend fun poll(jobId: String, since: Int): PollResult {
        val j = json("GET", "/jobs/$jobId?since=$since", readTimeoutMs = 35000)
        val (a, r) = memLists(j.optJSONObject("mem"))
        return PollResult(
            status = j.getString("status"),
            error = if (j.isNull("error")) null else j.getString("error"),
            full = j.optBoolean("full", false),
            text = j.optString("text", ""),
            delta = j.optString("delta", ""),
            next = j.optInt("next", since),
            final = if (j.has("final") && !j.isNull("final")) j.getString("final") else null,
            memAdded = a,
            memRemoved = r,
            messageId = j.optLong("message_id", 0L),
            atts = attRefs(j.optJSONArray("attachments")),
            notes = j.optJSONArray("notes")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
            progress = j.optJSONArray("progress")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
            thought = j.optString("thought", ""),
            steps = j.optJSONArray("steps")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
            actions = j.optJSONArray("actions")?.let { arr ->
                (0 until arr.length()).mapNotNull { k ->
                    val o = arr.optJSONObject(k) ?: return@mapNotNull null
                    val ar = o.optJSONArray("args")
                    AgentAction(o.optString("type"), if (ar == null) emptyList() else (0 until ar.length()).map { ar.optString(it) })
                }
            } ?: emptyList(),
        )
    }

    suspend fun cancel(jobId: String) { json("POST", "/jobs/$jobId/cancel", JSONObject()) }

    suspend fun react(messageId: Long, v: Int) { json("POST", "/messages/$messageId/react", JSONObject().put("v", v)) }

    // ───── voice ─────
    suspend fun voiceStatus(): VoiceStatus {
        val j = json("GET", "/voice/status")
        val t = j.optJSONObject("tts")
        val s = j.optJSONObject("stt")
        return VoiceStatus(
            ttsOn = t?.optBoolean("enabled") == true,
            ttsLeft = t?.optInt("left") ?: 0,
            ttsLimit = t?.optInt("limit") ?: 0,
            sttOn = s?.optBoolean("enabled") == true,
        )
    }

    /** Candy's reply read out loud, as mp3 bytes. The server keeps what it already voiced. */
    suspend fun voiceBytes(messageId: Long): ByteArray = authed {
        val r = raw("GET", "/messages/$messageId/voice", readTimeoutMs = 45000)
        if (r.status !in 200..299) parse(r)
        r.bytes
    }

    /** The spoken summary of a notebook's sources, as mp3 bytes. Writing and voicing it takes a while the first time. */
    suspend fun notebookAudio(notebookId: String): ByteArray = authed {
        val r = raw("POST", "/notebooks/$notebookId/audio", JSONObject(), readTimeoutMs = 240_000)
        if (r.status !in 200..299) parse(r)
        r.bytes
    }

    suspend fun library(q: String): List<LibFile> {
        val arr = json("GET", "/library?q=" + java.net.URLEncoder.encode(q.trim(), "UTF-8")).getJSONArray("files")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            LibFile(
                o.getLong("id"), o.getString("source"), o.getString("kind"), o.optString("mime"), o.optString("name"),
                o.optLong("size"), o.optString("conversationId"), o.optBoolean("fromCandy"), o.optString("chat"),
            )
        }
    }

    suspend fun projectFileBytes(id: Long): ByteArray = authed {
        val r = raw("GET", "/library/project/$id", readTimeoutMs = 60_000)
        if (r.status !in 200..299) parse(r)
        r.bytes
    }

    suspend fun tasks(): List<CandyTask> {
        val arr = json("GET", "/tasks").getJSONArray("tasks")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            CandyTask(
                o.getString("id"), o.getString("prompt"), o.getInt("hour"), o.getInt("minute"), o.getInt("days"), o.getBoolean("enabled"),
                o.optString("conversationId"), o.optLong("nextRun"), o.optLong("lastReplyId"), o.optBoolean("running"), o.optString("error"),
            )
        }
    }

    suspend fun saveTask(id: String?, prompt: String, hour: Int, minute: Int, days: Int, enabled: Boolean) {
        val body = JSONObject().put("prompt", prompt).put("hour", hour).put("minute", minute).put("days", days).put("enabled", enabled)
        json("POST", if (id == null) "/tasks" else "/tasks/$id", body)
    }

    suspend fun runTask(id: String) { json("POST", "/tasks/$id/run", JSONObject()) }
    suspend fun deleteTask(id: String) { json("DELETE", "/tasks/$id") }

    suspend fun skills(): List<CandySkill> {
        val arr = json("GET", "/skills").getJSONArray("skills")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            CandySkill(o.getString("id"), o.getString("name"), o.optString("hint"), o.getString("body"), o.getBoolean("enabled"))
        }
    }

    suspend fun saveSkill(id: String?, name: String, hint: String, body: String, enabled: Boolean) {
        val o = JSONObject().put("name", name).put("hint", hint).put("body", body).put("enabled", enabled)
        json("POST", if (id == null) "/skills" else "/skills/$id", o)
    }

    suspend fun deleteSkill(id: String) { json("DELETE", "/skills/$id") }

    suspend fun connectors(): List<CandyConnector> {
        val arr = json("GET", "/connectors").getJSONArray("connectors")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val t = o.getJSONArray("tools")
            CandyConnector(o.getString("id"), o.getString("name"), o.getBoolean("enabled"), (0 until t.length()).map { t.getString(it) })
        }
    }

    /** The sign-in page to open when the service needs one; null when it is already connected. */
    suspend fun addConnector(name: String, url: String, token: String, clientId: String = "", clientSecret: String = ""): String? {
        val body = JSONObject().put("name", name).put("url", url).put("token", token).put("clientId", clientId).put("clientSecret", clientSecret)
        return json("POST", "/connectors", body).optString("authorize").ifBlank { null }
    }

    suspend fun finishConnectorAuth(state: String, code: String, iss: String) {
        json("POST", "/connectors/oauth/finish", JSONObject().put("state", state).put("code", code).put("iss", iss))
    }

    suspend fun enableConnector(id: String, on: Boolean) { json("POST", "/connectors/$id", JSONObject().put("enabled", on)) }
    suspend fun deleteConnector(id: String) { json("DELETE", "/connectors/$id") }

    suspend fun callConnector(conversationId: String, id: String, tool: String, args: String) {
        json("POST", "/connectors/call", JSONObject().put("conversationId", conversationId).put("connectorId", id).put("tool", tool).put("args", args))
    }

    suspend fun downloadIntoChat(conversationId: String, url: String) {
        authed {
            val r = raw("POST", "/downloads", JSONObject().put("conversationId", conversationId).put("url", url), readTimeoutMs = 120_000)
            if (r.status !in 200..299) parse(r)
        }
    }

    suspend fun transcribe(audioBase64: String): String =
        json("POST", "/voice/transcribe", JSONObject().put("audio", audioBase64), readTimeoutMs = 45000).optString("text", "")

    // ───── memory ─────
    suspend fun memory(): MemState {
        val j = json("GET", "/memory")
        val a = j.optJSONArray("items")
        val items = ArrayList<MemItem>()
        if (a != null) for (i in 0 until a.length()) a.optJSONObject(i)?.let { items.add(MemItem(it.optLong("id"), it.optString("text"))) }
        return MemState(items, j.optBoolean("on", true), j.optInt("max", 50))
    }

    suspend fun memoryAdd(text: String) { json("POST", "/memory/add", JSONObject().put("text", text)) }
    suspend fun memoryDelete(id: Long) { json("POST", "/memory/delete", JSONObject().put("id", id)) }
    suspend fun memoryClear() { json("POST", "/memory/delete", JSONObject().put("all", true)) }
    suspend fun memoryToggle(on: Boolean) { json("POST", "/memory/toggle", JSONObject().put("on", on)) }
}

fun errorMessage(ctx: Context, e: Throwable): String = when {
    e is ApiException && e.code == "dl_too_big" -> ctx.getString(R.string.dl_too_big)
    e is ApiException && e.code.startsWith("dl_") -> ctx.getString(R.string.dl_failed)
    e is ApiException && e.code == "mcp_need_client" -> ctx.getString(R.string.mcp_need_client)
    e is ApiException && e.code == "mcp_auth" -> ctx.getString(R.string.mcp_err_auth)
    e is ApiException && e.code.startsWith("mcp_") -> ctx.getString(R.string.mcp_err)
    e is ApiException && e.code == "username_taken" -> ctx.getString(R.string.acc_err_taken)
    e is ApiException && e.code == "username_invalid" -> ctx.getString(R.string.acc_err_invalid)
    e is ApiException && e.code == "username_cooldown" -> ctx.getString(R.string.acc_err_cooldown)
    e is ApiException && e.code == "username_needs_account" -> ctx.getString(R.string.acc_err_needs_google)
    e is ApiException && e.code == "bad_name" -> ctx.getString(R.string.acc_err_name)
    e is ApiException && e.code == "slow_down" -> ctx.getString(R.string.acc_err_slow)
    e is ApiException && e.code == "user_not_found" -> ctx.getString(R.string.fr_err_notfound)
    e is ApiException && e.code == "needs_account" -> ctx.getString(R.string.fr_err_account)
    e is ApiException && e.code == "you_blocked" -> ctx.getString(R.string.fr_err_blocked)
    e is ApiException && e.code == "self" -> ctx.getString(R.string.fr_err_self)
    e is ApiException && (e.code == "too_many_friends" || e.code == "too_many_requests") -> ctx.getString(R.string.fr_err_many)
    e is ApiException && e.code == "forbidden" -> ctx.getString(R.string.sp_err_forbidden)
    e is ApiException && e.code == "read_only" -> ctx.getString(R.string.sp_err_readonly)
    e is ApiException && e.code == "already_member" -> ctx.getString(R.string.sp_err_already)
    e is ApiException && e.code == "friend_not_found" -> ctx.getString(R.string.sp_err_friend)
    e is ApiException && e.code == "too_many_members" -> ctx.getString(R.string.sp_err_members)
    e is ApiException && e.code == "share_not_found" -> ctx.getString(R.string.share_err_gone)
    e is ApiException && e.code == "empty_conversation" -> ctx.getString(R.string.share_err_empty)
    e is ApiException && e.code == "too_many_shares" -> ctx.getString(R.string.share_err_many)
    e is ApiException && e.code == "too_large" -> ctx.getString(R.string.share_err_large)
    e is ApiException && e.code == "daily_limit" -> ctx.getString(R.string.err_daily_limit)
    e is ApiException && e.code == "reply_in_progress" -> ctx.getString(R.string.err_busy)
    e is ApiException && e.code == "voice_limit" -> ctx.getString(R.string.ai_voice_limit)
    e is ApiException && e.code == "voice_empty" -> ctx.getString(R.string.ai_voice_empty)
    e is ApiException && e.code == "stt_empty" -> ctx.getString(R.string.ai_stt_empty)
    e is ApiException && e.code == "unsupported_file" -> ctx.getString(R.string.attach_unsupported)
    e is ApiException && e.code == "empty_doc" -> ctx.getString(R.string.attach_empty)
    e is ApiException && e.code == "too_many_notes" -> ctx.getString(R.string.sugar_too_many)
    e is ApiException && e.code == "too_many_sources" -> ctx.getString(R.string.notella_too_many)
    e is ApiException && e.code == "image_limit" -> ctx.getString(R.string.attach_image_limit)
    e is ApiException && e.code == "study_daily_limit" -> ctx.getString(R.string.study_err_limit)
    e is ApiException && e.code == "no_sources" -> ctx.getString(R.string.study_err_nosrc)
    e is ApiException && e.code == "study_generation_failed" -> ctx.getString(R.string.study_err_gen)
    e is ApiException && e.code == "no_mistakes" -> ctx.getString(R.string.study_err_nomistakes)
    e is ApiException && e.code == "not_shared" -> ctx.getString(R.string.study_err_notshared)
    e is ApiException && e.code == "already_played" -> ctx.getString(R.string.study_err_played)
    e is ApiException && e.code == "challenge_not_found" -> ctx.getString(R.string.study_err_nochallenge)
    e is ApiException && e.code == "nothing_to_review" -> ctx.getString(R.string.study_err_nothing)
    e is ApiException && e.code == "no_text" -> ctx.getString(R.string.study_err_notext)
    e is ApiException && e.code == "scan_daily_limit" -> ctx.getString(R.string.study_err_scanlimit)
    e is ApiException && (e.code == "scan_failed" || e.code == "scan_timeout" || e.code == "image_too_large" || e.code == "bad_image") -> ctx.getString(R.string.study_err_scan)
    e is ApiException && e.code == "export_too_soon" -> ctx.getString(R.string.err_export_soon)
    e is ApiException && (e.code == "bad_attachment" || e.code == "attachment_too_large" || e.code == "too_many_attachments" || e.status == 413) -> ctx.getString(R.string.attach_fail)
    e is ApiException && e.code == "not_found" -> ctx.getString(R.string.ai_voice_gone)
    e is ApiException && (e.code == "voice_unavailable" || e.code == "stt_unavailable") -> ctx.getString(R.string.ai_voice_fail)
    e is ApiException -> ctx.getString(R.string.err_generic)
    e is IOException -> ctx.getString(R.string.err_network)
    else -> ctx.getString(R.string.err_generic)
}
