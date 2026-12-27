package com.candyai

import android.content.Context
import android.content.SharedPreferences

/** Small local storage: server address, guest secret and the login token. */
object Store {
    private lateinit var sp: SharedPreferences
    private lateinit var app: Context

    /** A light tap under the finger when a message goes and when the reply lands. */
    var haptics: Boolean
        get() = sp.getBoolean("haptics", true)
        set(v) { sp.edit().putBoolean("haptics", v).apply() }

    fun init(ctx: Context) {
        app = ctx.applicationContext ?: ctx
        sp = ctx.getSharedPreferences("candy", Context.MODE_PRIVATE)
    }

    /** The application context (for small helpers that keep their own preference files). */
    fun context(): Context = app

    var token: String?
        get() = sp.getString("token", null)
        set(v) { sp.edit().putString("token", v).apply() }

    var guestSecret: String?
        get() = sp.getString("guest_secret", null)
        set(v) { sp.edit().putString("guest_secret", v).apply() }

    /** Candy on the phone's screen (over every app) is switched on. */
    var overlayOn: Boolean
        get() = sp.getBoolean("overlay_on", false)
        set(v) { sp.edit().putBoolean("overlay_on", v).apply() }

    /** The server address always comes from the build (api-url.txt), so every user is on the same one. */
    val serverUrl: String
        get() = BuildConfig.SERVER_URL.ifBlank { "http://127.0.0.1:8788" }

    /** The app language: "ar" (default) or "en". Lang reads the same key before Store exists. */
    var language: String
        get() = sp.getString("lang", "ar").let { if (it == "en") "en" else "ar" }
        set(v) { sp.edit().putString("lang", if (v == "en") "en" else "ar").apply() }

    /** Which edge the conversations drawer opens from. Until the person picks one it follows the language (right for Arabic, left for English). */
    var drawerSide: String
        get() = (sp.getString("drawer_side", null) ?: if (language == "en") "left" else "right").let { if (it == "left") "left" else "right" }
        set(v) { sp.edit().putString("drawer_side", if (v == "left") "left" else "right").apply() }

    /** Which edge the send / voice button sits on in the message box. Default: left for Arabic (as before), right for English. */
    var sendSide: String
        get() = (sp.getString("send_side", null) ?: if (language == "en") "right" else "left").let { if (it == "left") "left" else "right" }
        set(v) { sp.edit().putString("send_side", if (v == "left") "left" else "right").apply() }

    /** The login screen has been passed once (as a guest for now), so it is not shown again. */
    var loginDone: Boolean
        get() = sp.getBoolean("login_done", false)
        set(v) { sp.edit().putBoolean("login_done", v).apply() }

    /** Kinds of phone action Candy may do without asking first (see AgentActions.GROUPS). Sensitive steps inside screen control still ask. */
    var autoActions: Set<String>
        get() = sp.getStringSet("auto_actions", emptySet())?.toSet() ?: emptySet()
        set(v) { sp.edit().putStringSet("auto_actions", v.toSet()).apply() }

    /** The wake word ("Hey Candy") listening is on. */
    var wakeOn: Boolean
        get() = sp.getBoolean("wake_on", false)
        set(v) { sp.edit().putBoolean("wake_on", v).apply() }

    /** What the wake word does: "edge_voice" (default), "edge_type" or "voice_only" (answers out loud with no screen). */
    var wakeAction: String
        get() = sp.getString("wake_action", "edge_voice").let { if (it == "edge_type" || it == "voice_only") it!! else "edge_voice" }
        set(v) { sp.edit().putString("wake_action", v).apply() }

    /** 0 low, 1 normal, 2 high: how sure the phone must be that it heard the phrase. */
    var wakeSens: Int
        get() = sp.getInt("wake_sens", 1).coerceIn(0, 2)
        set(v) { sp.edit().putInt("wake_sens", v.coerceIn(0, 2)).apply() }

    /** Circle to Search (the assistant gesture opens a frozen screenshot to draw on) is switched on. */
    var ctsOn: Boolean
        get() = sp.getBoolean("cts_on", true)
        set(v) { sp.edit().putBoolean("cts_on", v).apply() }

    /** Keep the screenshot in the gallery (Pictures/Candy) after Circle to Search closes. Default: it is forgotten. */
    var ctsSave: Boolean
        get() = sp.getBoolean("cts_save", false)
        set(v) { sp.edit().putBoolean("cts_save", v).apply() }

    /** What an assistant gesture that Candy cannot tell apart (home vs power) opens: "cts" (default) or "voice". */
    var seeUnknown: String
        get() = sp.getString("see_unknown", "cts").let { if (it == "voice") "voice" else "cts" }
        set(v) { sp.edit().putString("see_unknown", if (v == "voice") "voice" else "cts").apply() }

    /** Diagnostic: how the assistant was invoked the last time (shown in Settings). */
    var lastAssist: String
        get() = sp.getString("last_assist", "") ?: ""
        set(v) { sp.edit().putString("last_assist", v).apply() }

    /** When the person sent messages (millis, newest last, the last 40 only): the mood of the face skin is worked out from these. */
    private var sends: List<Long>
        get() = (sp.getString("sends", "") ?: "").split(',').mapNotNull { it.toLongOrNull() }
        set(v) { sp.edit().putString("sends", v.takeLast(40).joinToString(",")).apply() }

    fun recordSend() { sends = sends + System.currentTimeMillis() }
    val lastSend: Long get() = sends.lastOrNull() ?: 0L
    fun sendsSince(since: Long): Int = sends.count { it >= since }

    /** What floating Candy looks like while she is tucked away: rect (default), donut, crown or bear. */
    var tabSkin: String
        get() = sp.getString("tab_skin", "rect") ?: "rect"
        set(v) { sp.edit().putString("tab_skin", v).apply() }

    /** "system" (follow the phone, default), "light" or "dark". */
    var themeMode: String
        get() = sp.getString("theme", "system").let { if (it == "light" || it == "dark") it else "system" }
        set(v) { sp.edit().putString("theme", if (v == "light" || v == "dark") v else "system").apply() }

    /** Colour palette: "candy" (default), "matcha" or "sky". Light/dark is [themeMode]. */
    var paletteChoice: String
        get() = sp.getString("palette", "candy").let { if (it != null && it in PALETTE_IDS) it else "candy" }
        set(v) { sp.edit().putString("palette", if (v in PALETTE_IDS) v else "candy").apply() }

    /** The app font: "amman" (default, bundled) or "cairo" (needs cairo_light.ttf and cairo_bold.ttf in res/font; falls back to Amman without them). */
    var fontChoice: String
        get() = sp.getString("font", "amman").let { if (it == "cairo") "cairo" else "amman" }
        set(v) { sp.edit().putString("font", if (v == "cairo") "cairo" else "amman").apply() }

    /** Which outfit Candy wears: "default", "rain", "green", "stars" or "academy" (see CandyOutfits). */
    var outfit: String
        get() = sp.getString("outfit", "default") ?: "default"
        set(v) { sp.edit().putString("outfit", v).apply() }

    /** The outfits screen has been opened once, so the "New" capsule on its settings row goes away. */
    var outfitSeen: Boolean
        get() = sp.getBoolean("outfit_seen", false)
        set(v) { sp.edit().putBoolean("outfit_seen", v).apply() }

    /** The guide has been opened once, so the "New" mark on the App page goes away. */
    var guideSeen: Boolean
        get() = sp.getBoolean("guide_seen", false)
        set(v) { sp.edit().putBoolean("guide_seen", v).apply() }

    /** What to do with a crash report after a crash: 0 ask, 1 send by itself, 2 never send. */
    var crashMode: Int
        get() = sp.getInt("crash_mode", 0).coerceIn(0, 2)
        set(v) { sp.edit().putInt("crash_mode", v.coerceIn(0, 2)).apply() }

    /** The capsule page of the settings has been opened once, so its "New" capsule goes away. */
    var capsuleSeen: Boolean
        get() = sp.getBoolean("capsule_seen", false)
        set(v) { sp.edit().putBoolean("capsule_seen", v).apply() }

    /** The Connections page of the settings has been opened once, so its "New" mark goes away. */
    var linksSeen: Boolean
        get() = sp.getBoolean("links_seen", false)
        set(v) { sp.edit().putBoolean("links_seen", v).apply() }

    /** The version code whose "what's new" window the person already saw (0 = none yet). */
    var whatsNewSeen: Int
        get() = sp.getInt("whats_new_seen", 0)
        set(v) { sp.edit().putInt("whats_new_seen", v).apply() }

    /** How the surfaces of the app look: "solid" (default), "frosted", "liquid", "tinted", "smoked" or "aurora" (see CandyGlass). */
    var glassStyle: String
        get() = sp.getString("glass_style", "solid") ?: "solid"
        set(v) { sp.edit().putString("glass_style", v).apply() }

    // ───────────── v0.73: personal settings ─────────────

    /** Text size: 0 small, 1 normal (default), 2 large, 3 extra large. See [UiScale]. */
    var fontStep: Int
        get() = sp.getInt("font_step", 1).coerceIn(0, 3)
        set(v) { sp.edit().putInt("font_step", v.coerceIn(0, 3)).apply() }

    /** How fast Candy's voice reads: 0.75, 1.0, 1.25 or 1.5. */
    var voiceSpeed: Float
        get() = sp.getFloat("voice_speed", 1f).let { if (it in 0.5f..2f) it else 1f }
        set(v) { sp.edit().putFloat("voice_speed", v).apply() }

    /** Read every reply of Candy out loud as soon as it is complete (uses the daily voice allowance). */
    var autoRead: Boolean
        get() = sp.getBoolean("auto_read", false)
        set(v) { sp.edit().putBoolean("auto_read", v).apply() }

    /** "Connections": Candy may open Google Docs, Sheets and Slides through the person's own Google account (read-only). */
    var linkGoogle: Boolean
        // version 2 = read and edit; someone who connected the old read-only way has to connect again to give the new permission
        get() = sp.getBoolean("link_google", false) && sp.getInt("link_google_v", 1) >= 2
        set(v) { sp.edit().putBoolean("link_google", v).putInt("link_google_v", 2).apply() }

    /** Google Calendar and Google Tasks connections (each asked for on its own, so connecting one does not need the others). */
    var linkCalendar: Boolean
        get() = sp.getBoolean("link_calendar", false)
        set(v) { sp.edit().putBoolean("link_calendar", v).apply() }

    var linkTasks: Boolean
        get() = sp.getBoolean("link_tasks", false)
        set(v) { sp.edit().putBoolean("link_tasks", v).apply() }

    /** Google Forms connection (forms and quizzes: make them, add questions, read the responses). */
    var linkForms: Boolean
        get() = sp.getBoolean("link_forms", false)
        set(v) { sp.edit().putBoolean("link_forms", v).apply() }

    /** The last thing that failed in a Google action or a report, with its time: added to a report Candy sends to the developer. Never holds a chat. */
    var lastError: String
        get() = if (System.currentTimeMillis() - sp.getLong("last_error_at", 0L) < 24 * 3600_000L) sp.getString("last_error", "") ?: "" else ""
        set(v) { sp.edit().putString("last_error", v.take(300)).putLong("last_error_at", System.currentTimeMillis()).apply() }

    /** Google Drive and Gmail: 0 = not connected, 1 = read only, 2 = read and change (asked for separately, as a wider permission). */
    var linkDrive: Int
        get() = sp.getInt("link_drive", 0)
        set(v) { sp.edit().putInt("link_drive", v).apply() }

    var linkMail: Int
        get() = sp.getInt("link_mail", 0)
        set(v) { sp.edit().putInt("link_mail", v).apply() }

    /** New documents, sheets and presentations: true = real Google files (when connected), false = Candy's artifacts. */
    var gCreateGoogle: Boolean
        get() = sp.getBoolean("g_create_google", true)
        set(v) { sp.edit().putBoolean("g_create_google", v).apply() }

    /** New files, events (without guests) and tasks are made at once, with no card. Changing or deleting something always asks. */
    var gAutoCreate: Boolean
        get() = sp.getBoolean("g_auto_create", true)
        set(v) { sp.edit().putBoolean("g_auto_create", v).apply() }

    /** After Candy makes a new file: 0 = open it, 1 = a button on the capsule, 2 = nothing. */
    var gOpenMode: Int
        get() = sp.getInt("g_open_mode", 1)
        set(v) { sp.edit().putInt("g_open_mode", v).apply() }

    /** Which "what's new" window the person has seen (its number changes only when its text does). */
    var whatsNewId: Int
        get() = sp.getInt("whats_new_id", 0)
        set(v) { sp.edit().putInt("whats_new_id", v).apply() }

    /** Read pages the server cannot open (ChatGPT's shared chats) with this phone's own browser before the message is sent. */
    var linkPhoneRead: Boolean
        get() = sp.getBoolean("link_phone_read", true)
        set(v) { sp.edit().putBoolean("link_phone_read", v).apply() }

    /** Where Candy's character is drawn: the master switch, then one per place. */
    var showCandy: Boolean
        get() = sp.getBoolean("show_candy", true)
        set(v) { sp.edit().putBoolean("show_candy", v).apply() }
    var showCandyChat: Boolean
        get() = sp.getBoolean("show_candy_chat", true)
        set(v) { sp.edit().putBoolean("show_candy_chat", v).apply() }
    var showCandyCapsule: Boolean
        get() = sp.getBoolean("show_candy_capsule", true)
        set(v) { sp.edit().putBoolean("show_candy_capsule", v).apply() }
    var showCandyFloat: Boolean
        get() = sp.getBoolean("show_candy_float", true)
        set(v) { sp.edit().putBoolean("show_candy_float", v).apply() }

    /** Quick reply chips under Candy's last answer. */
    var quickReplies: Boolean
        get() = sp.getBoolean("quick_replies", true)
        set(v) { sp.edit().putBoolean("quick_replies", v).apply() }

    /** Reminder cards in Candy's replies that the person already set, so they still say "set" after a restart. */
    fun reminderDone(key: String): Boolean = sp.getStringSet("md_reminded", emptySet())?.contains(key) == true

    fun markReminderDone(key: String) {
        val set = (sp.getStringSet("md_reminded", emptySet()) ?: emptySet()).toMutableSet()
        if (set.size > 200) set.clear()
        set.add(key)
        sp.edit().putStringSet("md_reminded", set).apply()
    }

    /** Ticks on the boxes of checklists in replies: "id:1" is ticked, "id:0" is empty (so a box a reply started ticked can be cleared). */
    fun checkStates(): Map<String, Boolean> =
        (sp.getStringSet("md_checks", emptySet()) ?: emptySet()).associate { it.substringBeforeLast(':') to it.endsWith(":1") }

    fun setCheck(id: String, on: Boolean) {
        val set = (sp.getStringSet("md_checks", emptySet()) ?: emptySet()).filterNot { it.substringBeforeLast(':') == id }.toMutableSet()
        if (set.size > 400) set.clear()
        set.add("$id:" + (if (on) "1" else "0"))
        sp.edit().putStringSet("md_checks", set).apply()
    }

    /** The four cards on the empty chat screen: line icons (true) or emoji (false). */
    var homeIcons: Boolean
        get() = sp.getBoolean("home_icons", true)
        set(v) { sp.edit().putBoolean("home_icons", v).apply() }

    /** Candy's character: "default", "friend", "teacher", "brief" or "formal" (see [Persona]). */
    var persona: String
        get() = sp.getString("persona", "default") ?: "default"
        set(v) { sp.edit().putString("persona", v).apply() }

    /** Free text instructions that apply to every conversation. */
    var customInstructions: String
        get() = sp.getString("custom_instr", "") ?: ""
        set(v) { sp.edit().putString("custom_instr", v.take(3000)).apply() }

    /** How much Candy talks: 0 little, 1 normal (default), 2 a lot. */
    var talkLevel: Int
        get() = sp.getInt("talk_level", 1).coerceIn(0, 2)
        set(v) { sp.edit().putInt("talk_level", v.coerceIn(0, 2)).apply() }

    /** Does Candy suggest things on her own: 0 only when asked, 1 normal (default), 2 she suggests a next step. */
    var proactive: Int
        get() = sp.getInt("proactive", 1).coerceIn(0, 2)
        set(v) { sp.edit().putInt("proactive", v.coerceIn(0, 2)).apply() }

    /** The way Candy writes: "auto" (default), "masri", "fusha" or "en". */
    var dialect: String
        get() = sp.getString("dialect", "auto") ?: "auto"
        set(v) { sp.edit().putString("dialect", v).apply() }

    /** The welcome tour has been seen. */
    var swipeChats: Boolean
        get() = sp.getBoolean("swipe_chats", true)
        set(v) { sp.edit().putBoolean("swipe_chats", v).apply() }

    var tourDone: Boolean
        get() = sp.getBoolean("tour_done", false)
        set(v) { sp.edit().putBoolean("tour_done", v).apply() }

    /** Pictures Candy draws are saved to the gallery as soon as they arrive. */
    var autoSaveImages: Boolean
        get() = sp.getBoolean("auto_save_images", false)
        set(v) { sp.edit().putBoolean("auto_save_images", v).apply() }

    /** Ids of pictures already saved to the gallery (so nothing is saved twice). */
    fun imageSaved(id: Long): Boolean = (sp.getString("saved_imgs", "") ?: "").split(',').contains(id.toString())
    fun markImageSaved(id: Long) {
        val all = ((sp.getString("saved_imgs", "") ?: "").split(',').filter { it.isNotBlank() } + id.toString()).takeLast(200)
        sp.edit().putString("saved_imgs", all.joinToString(",")).apply()
    }

    /** How long Candy stays awake on the chat screen: 0 short, 1 normal (default), 2 long, 3 she never falls asleep. */
    var sleepAfter: Int
        get() = sp.getInt("sleep_after", 1).coerceIn(0, 3)
        set(v) { sp.edit().putInt("sleep_after", v.coerceIn(0, 3)).apply() }

    /** Calm Candy: no idle animations (blinking, yawning) on the chat screen. */
    var calmCandy: Boolean
        get() = sp.getBoolean("calm_candy", false)
        set(v) { sp.edit().putBoolean("calm_candy", v).apply() }

    /** The capsule may greet you, ask how you are and warn about a close reminder on its own (see [CapsuleBrain]). */
    var capsuleCare: Boolean
        get() = sp.getBoolean("capsule_care", true)
        set(v) { sp.edit().putBoolean("capsule_care", v).apply() }

    /** How the capsule looks: 0 full (default), 1 just a dot, 2 hidden. */
    var capsuleLook: Int
        get() = sp.getInt("capsule_look", 0).coerceIn(0, 2)
        set(v) { sp.edit().putInt("capsule_look", v.coerceIn(0, 2)).apply() }

    /** The day (yyyy-MM-dd) the capsule already started a conversation on its own: once a day at most. */
    var capsuleDay: String
        get() = sp.getString("capsule_day", "") ?: ""
        set(v) { sp.edit().putString("capsule_day", v).apply() }

    /** Reminders the capsule already warned about, so each one is announced once. */
    fun capsuleSoonShown(id: String): Boolean = (sp.getString("capsule_soon", "") ?: "").split(',').contains(id)
    fun markCapsuleSoon(id: String) {
        val all = ((sp.getString("capsule_soon", "") ?: "").split(',').filter { it.isNotBlank() } + id).takeLast(50)
        sp.edit().putString("capsule_soon", all.joinToString(",")).apply()
    }

    /** The events the server found in the chat, kept here so the capsule can decide without waiting for the network (see [CapsuleEvents]). */
    var capsuleEventsJson: String
        get() = sp.getString("capsule_events", "[]") ?: "[]"
        set(v) { sp.edit().putString("capsule_events", v).apply() }

    /** The day an event card was shown: one a day. */
    var capsuleEventDay: String
        get() = sp.getString("capsule_event_day", "") ?: ""
        set(v) { sp.edit().putString("capsule_event_day", v).apply() }

    // ───────────── the capsule's limits: all optional, and none of them is on by default ─────────────
    /** The most cards the capsule may show in a day. 0 = no limit. */
    var capsuleMaxPerDay: Int
        get() = sp.getInt("capsule_max_day", 0).coerceIn(0, 20)
        set(v) { sp.edit().putInt("capsule_max_day", v.coerceIn(0, 20)).apply() }

    /** Minutes that must pass between two cards. 0 = none. */
    var capsuleGapMin: Int
        get() = sp.getInt("capsule_gap_min", 0).coerceIn(0, 720)
        set(v) { sp.edit().putInt("capsule_gap_min", v.coerceIn(0, 720)).apply() }

    /** Quiet hours: no cards from [capsuleQuietFrom] to [capsuleQuietTo] (hours 0 to 23, may cross midnight). */
    var capsuleQuietOn: Boolean
        get() = sp.getBoolean("capsule_quiet_on", false)
        set(v) { sp.edit().putBoolean("capsule_quiet_on", v).apply() }
    var capsuleQuietFrom: Int
        get() = sp.getInt("capsule_quiet_from", 23).coerceIn(0, 23)
        set(v) { sp.edit().putInt("capsule_quiet_from", v.coerceIn(0, 23)).apply() }
    var capsuleQuietTo: Int
        get() = sp.getInt("capsule_quiet_to", 5).coerceIn(0, 23)
        set(v) { sp.edit().putInt("capsule_quiet_to", v.coerceIn(0, 23)).apply() }

    /** After this many cards sent away in a row she stays quiet for a day. 0 = never. */
    var capsuleBackoffN: Int
        get() = sp.getInt("capsule_backoff_n", 0).coerceIn(0, 10)
        set(v) { sp.edit().putInt("capsule_backoff_n", v.coerceIn(0, 10)).apply() }

    /** A card about a reminder that is about to ring ignores the daily maximum and the gap between cards. */
    var capsuleSoonExempt: Boolean
        get() = sp.getBoolean("capsule_soon_exempt", true)
        set(v) { sp.edit().putBoolean("capsule_soon_exempt", v).apply() }

    /** Which kinds of cards she may show. */
    var capsuleTypeDaily: Boolean
        get() = sp.getBoolean("capsule_t_daily", true)
        set(v) { sp.edit().putBoolean("capsule_t_daily", v).apply() }
    var capsuleTypeSoon: Boolean
        get() = sp.getBoolean("capsule_t_soon", true)
        set(v) { sp.edit().putBoolean("capsule_t_soon", v).apply() }
    /** The exams and today's study time from the planner, kept for the capsule (see [CapsuleStudy]). */
    var capsuleStudyJson: String
        get() = sp.getString("capsule_study", "") ?: ""
        set(v) { sp.edit().putString("capsule_study", v).apply() }
    var capsuleStudyDay: String
        get() = sp.getString("capsule_study_day", "") ?: ""
        set(v) { sp.edit().putString("capsule_study_day", v).apply() }
    var capsuleTypeStudy: Boolean
        get() = sp.getBoolean("capsule_t_study", true)
        set(v) { sp.edit().putBoolean("capsule_t_study", v).apply() }
    /** Islamic and Egyptian occasions on the capsule (see [IslamicDay]): its switch, and the day it was last shown. */
    /** How the prayer times are worked out ("auto" = by the country of the phone), the Asr shadow (0 auto, 1 most schools, 2 Hanafi) and the Hijri day shift. */
    var prayerMethod: String
        get() = sp.getString("prayer_method", "auto") ?: "auto"
        set(v) { sp.edit().putString("prayer_method", v).apply() }
    var prayerAsr: Int
        get() = sp.getInt("prayer_asr", 0)
        set(v) { sp.edit().putInt("prayer_asr", v.coerceIn(0, 2)).apply() }
    var hijriAdjust: Int
        get() = sp.getInt("hijri_adjust", 0).coerceIn(-2, 2)
        set(v) { sp.edit().putInt("hijri_adjust", v.coerceIn(-2, 2)).apply() }
    /** What you use Candy for ("study", "work", "chat"), asked once; it tunes the capsule, the home suggestions and the order of the guide. */
    var goalsCsv: String
        get() = sp.getString("goals", "") ?: ""
        set(v) { sp.edit().putString("goals", v).apply() }
    var goalsAsked: Boolean
        get() = sp.getBoolean("goals_asked", false)
        set(v) { sp.edit().putBoolean("goals_asked", v).apply() }
    fun goalSet(): Set<String> = goalsCsv.split(',').filter { it.isNotBlank() }.toSet()

    /** The weekly summary on the capsule: off until you turn it on, on the day you pick (1 = Monday ... 7 = Sunday, default Friday). */
    var capsuleTypeWeekly: Boolean
        get() = sp.getBoolean("capsule_t_week", false)
        set(v) { sp.edit().putBoolean("capsule_t_week", v).apply() }
    /** A card on the capsule about a tool (html work) you use often and have not opened for a day or more. On by default. */
    var capsuleTypeTools: Boolean
        get() = sp.getBoolean("capsule_t_tools", true)
        set(v) { sp.edit().putBoolean("capsule_t_tools", v).apply() }

    /** When a work throws an error while it runs, ask Candy to fix it without waiting for a tap (at most twice a day for the same work). Off until you turn it on. */
    var artifactAutoFix: Boolean
        get() = sp.getBoolean("artifact_auto_fix", false)
        set(v) { sp.edit().putBoolean("artifact_auto_fix", v).apply() }

    var weekDay: Int
        get() = sp.getInt("week_day", 5).coerceIn(1, 7)
        set(v) { sp.edit().putInt("week_day", v.coerceIn(1, 7)).apply() }
    var capsuleWeekDone: String
        get() = sp.getString("capsule_week_done", "") ?: ""
        set(v) { sp.edit().putString("capsule_week_done", v).apply() }
    /** Quiet until this time (exam night): the capsule shows no cards. */
    var quietUntil: Long
        get() = sp.getLong("quiet_until", 0L)
        set(v) { sp.edit().putLong("quiet_until", v).apply() }

    /** The focus session (25 minutes of study, then a 5 minute break): the phase ("focus" or "break"), the planner task and the subject. */
    var focusPhase: String
        get() = sp.getString("focus_phase", "") ?: ""
        set(v) { sp.edit().putString("focus_phase", v).apply() }
    var focusTask: String
        get() = sp.getString("focus_task", "") ?: ""
        set(v) { sp.edit().putString("focus_task", v).apply() }
    var focusSubject: String
        get() = sp.getString("focus_subject", "") ?: ""
        set(v) { sp.edit().putString("focus_subject", v).apply() }
    var focusRounds: Int
        get() = sp.getInt("focus_rounds", 0)
        set(v) { sp.edit().putInt("focus_rounds", v).apply() }

    /** Which "new" marks you have already seen (see [Seen]). */
    var seenCsv: String
        get() = sp.getString("seen_new", "") ?: ""
        set(v) { sp.edit().putString("seen_new", v).apply() }
    var badgesInit: Boolean
        get() = sp.getBoolean("badges_init", false)
        set(v) { sp.edit().putBoolean("badges_init", v).apply() }
    var capsuleTypeHolidays: Boolean
        get() = sp.getBoolean("capsule_t_holi", true)
        set(v) { sp.edit().putBoolean("capsule_t_holi", v).apply() }
    var capsuleHolidayDay: String
        get() = sp.getString("capsule_holi_day", "") ?: ""
        set(v) { sp.edit().putString("capsule_holi_day", v).apply() }
    var capsuleTypeEvents: Boolean
        get() = sp.getBoolean("capsule_t_events", true)
        set(v) { sp.edit().putBoolean("capsule_t_events", v).apply() }
    var capsuleTypeAbsence: Boolean
        get() = sp.getBoolean("capsule_t_absence", true)
        set(v) { sp.edit().putBoolean("capsule_t_absence", v).apply() }

    // what the limits count (not settings)
    var capsuleCountDay: String
        get() = sp.getString("capsule_count_day", "") ?: ""
        set(v) { sp.edit().putString("capsule_count_day", v).apply() }
    var capsuleCountToday: Int
        get() = sp.getInt("capsule_count_today", 0)
        set(v) { sp.edit().putInt("capsule_count_today", v).apply() }
    var capsuleLastAt: Long
        get() = sp.getLong("capsule_last_at", 0L)
        set(v) { sp.edit().putLong("capsule_last_at", v).apply() }
    var capsuleDailyKey: String
        get() = sp.getString("capsule_daily_key", "") ?: ""
        set(v) { sp.edit().putString("capsule_daily_key", v).apply() }
    var capsuleStreak: Int
        get() = sp.getInt("capsule_streak", 0)
        set(v) { sp.edit().putInt("capsule_streak", v).apply() }
    var capsuleBackoffUntil: Long
        get() = sp.getLong("capsule_backoff_until", 0L)
        set(v) { sp.edit().putLong("capsule_backoff_until", v).apply() }
    var capsuleLastOpen: Long
        get() = sp.getLong("capsule_last_open", 0L)
        set(v) { sp.edit().putLong("capsule_last_open", v).apply() }

    /** Show the words while she speaks (the phone's own recogniser). Off = record and turn it into text on the server, as before. */
    var voiceLive: Boolean
        get() = sp.getBoolean("voice_live", true)
        set(v) { sp.edit().putBoolean("voice_live", v).apply() }

    // ───────────── more kinds of capsule cards, and how they feel ─────────────
    var capsuleTypeOccasions: Boolean
        get() = sp.getBoolean("capsule_t_occ", true)
        set(v) { sp.edit().putBoolean("capsule_t_occ", v).apply() }
    var capsuleTypeOwn: Boolean
        get() = sp.getBoolean("capsule_t_own", true)
        set(v) { sp.edit().putBoolean("capsule_t_own", v).apply() }

    /** A light buzz when a card appears (two for a reminder). Off by default. */
    var capsuleVibrate: Boolean
        get() = sp.getBoolean("capsule_vibrate", false)
        set(v) { sp.edit().putBoolean("capsule_vibrate", v).apply() }

    /** After words like "tired" or "stressed" she speaks calmer for the rest of the day. */
    var capsuleMoodTone: Boolean
        get() = sp.getBoolean("capsule_mood_tone", true)
        set(v) { sp.edit().putBoolean("capsule_mood_tone", v).apply() }
    var capsuleCalmUntil: Long
        get() = sp.getLong("capsule_calm_until", 0L)
        set(v) { sp.edit().putLong("capsule_calm_until", v).apply() }

    /** The colour of the idle dot follows the time of day. */
    var capsuleDotByTime: Boolean
        get() = sp.getBoolean("capsule_dot_time", true)
        set(v) { sp.edit().putBoolean("capsule_dot_time", v).apply() }

    /** The person's own occasions and questions (see [CapsuleMine]), and which of them were already shown today. */
    var capsuleOccasionsJson: String
        get() = sp.getString("capsule_occasions", "[]") ?: "[]"
        set(v) { sp.edit().putString("capsule_occasions", v).apply() }
    var capsuleOwnJson: String
        get() = sp.getString("capsule_own", "[]") ?: "[]"
        set(v) { sp.edit().putString("capsule_own", v).apply() }
    var capsuleMineShown: String
        get() = sp.getString("capsule_mine_shown", "[]") ?: "[]"
        set(v) { sp.edit().putString("capsule_mine_shown", v).apply() }

    /** A timer Candy set for the person: when it ends (millis) and its label. 0 = none. */
    var capsuleTimerEnd: Long
        get() = sp.getLong("capsule_timer_end", 0L)
        set(v) { sp.edit().putLong("capsule_timer_end", v).apply() }
    var capsuleTimerLabel: String
        get() = sp.getString("capsule_timer_label", "") ?: ""
        set(v) { sp.edit().putString("capsule_timer_label", v).apply() }

    /** Where the capsule sits: 0 on the other side of the screen from the menu button (default), 1 next to the menu button. */
    var capsuleSide: Int
        get() = sp.getInt("capsule_side", 0).coerceIn(0, 2)
        set(v) { sp.edit().putInt("capsule_side", v.coerceIn(0, 2)).apply() }

    // ───────────── v0.82: the account ─────────────
    /** This phone is signed in with Google. A "401" then means the server ended the session (signed out elsewhere, or the account was deleted), not "make a new guest". */
    var googleLinked: Boolean
        get() = sp.getBoolean("google_linked", false)
        set(v) { sp.edit().putBoolean("google_linked", v).apply() }

    /** The name / gender screen has been shown once (saved or skipped), so it does not open by itself again. */
    var profileAsked: Boolean
        get() = sp.getBoolean("profile_asked", false)
        set(v) { sp.edit().putBoolean("profile_asked", v).apply() }

    /** The last profile the server sent, so Settings can show it at once. */
    val profileName: String get() = sp.getString("p_name", "") ?: ""
    val profileUsername: String get() = sp.getString("p_user", "") ?: ""
    val profileGender: String get() = sp.getString("p_gender", "") ?: ""
    val profileAvatar: Int get() = sp.getInt("p_avatar", 0)
    val profileKind: String get() = sp.getString("p_kind", "guest") ?: "guest"
    val profileEmail: String get() = sp.getString("p_email", "") ?: ""

    fun cacheProfile(p: Profile) {
        sp.edit()
            .putString("p_name", p.name).putString("p_user", p.username).putString("p_gender", p.gender)
            .putInt("p_avatar", p.avatar).putString("p_kind", p.kind).putString("p_email", p.email)
            .apply()
    }

    /** Forgets the person on this phone (signed out, deleted the account, or the server ended the session). The look of the app and other settings stay. */
    fun clearSession() {
        sp.edit()
            .remove("token").remove("guest_secret").remove("login_done").remove("google_linked").remove("profile_asked")
            .remove("p_name").remove("p_user").remove("p_gender").remove("p_avatar").remove("p_kind").remove("p_email")
            .apply()
    }
}
