package com.candyai

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * What the person chose to show for one app: [mode] is "name" (the app's name), "cat" (only its category),
 * "custom" (their own words, in [text]) or "hide" (nothing).
 */
data class AppRule(val mode: String, val text: String = "")

/** The automatic status settings. They live on this phone only: the server never learns which apps are hidden. */
object StatusPrefs {
    private val sp get() = Store.context().getSharedPreferences("candy_status", Context.MODE_PRIVATE)

    var autoOn: Boolean
        get() = sp.getBoolean("auto_on", false)
        set(v) { sp.edit().putBoolean("auto_on", v).apply() }

    /** For apps with no rule: "hide" (the safe default) or "cat". */
    var defaultMode: String
        get() = sp.getString("default", "hide") ?: "hide"
        set(v) { sp.edit().putString("default", v).apply() }

    private fun rules(): JSONObject = try { JSONObject(sp.getString("rules", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }

    fun rule(pkg: String): AppRule? {
        val o = rules().optJSONObject(pkg) ?: return null
        return AppRule(o.optString("m", "hide"), o.optString("t", ""))
    }

    fun setRule(pkg: String, rule: AppRule?) {
        val all = rules()
        if (rule == null) all.remove(pkg) else all.put(pkg, JSONObject().put("m", rule.mode).put("t", rule.text))
        sp.edit().putString("rules", all.toString()).apply()
    }

    fun clearAll() { sp.edit().clear().apply() }
}

/** The pieces of a status label, shared by the tracker, the rules screen and the friends list. */
object StatusText {
    private val HINTS = mapOf(
        "com.whatsapp" to "chat", "com.whatsapp.w4b" to "chat", "org.telegram.messenger" to "chat", "com.facebook.orca" to "chat",
        "org.thoughtcrime.securesms" to "chat", "com.discord" to "chat",
        "com.instagram.android" to "social", "com.facebook.katana" to "social", "com.twitter.android" to "social",
        "com.zhiliaoapp.musically" to "social", "com.snapchat.android" to "social", "com.reddit.frontpage" to "social",
        "com.google.android.youtube" to "video", "com.netflix.mediaclient" to "video",
        "com.spotify.music" to "audio", "com.anghami" to "audio",
    )

    fun appLabel(pm: PackageManager, pkg: String): String = try {
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Exception) {
        pkg
    }

    /** One of: social, chat, game, video, audio, news, maps, productivity, image, other. */
    fun categoryOf(pm: PackageManager, pkg: String): String {
        HINTS[pkg]?.let { return it }
        val cat = try { pm.getApplicationInfo(pkg, 0).category } catch (_: Exception) { ApplicationInfo.CATEGORY_UNDEFINED }
        return when (cat) {
            ApplicationInfo.CATEGORY_SOCIAL -> "social"
            ApplicationInfo.CATEGORY_GAME -> "game"
            ApplicationInfo.CATEGORY_VIDEO -> "video"
            ApplicationInfo.CATEGORY_AUDIO -> "audio"
            ApplicationInfo.CATEGORY_NEWS -> "news"
            ApplicationInfo.CATEGORY_MAPS -> "maps"
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> "productivity"
            ApplicationInfo.CATEGORY_IMAGE -> "image"
            else -> "other"
        }
    }

    /** What a rule (or the default) shows for an app: (kind, text) as the server stores it, or null for "show nothing". */
    fun resolve(pm: PackageManager, pkg: String, rule: AppRule?): Pair<String, String>? {
        val mode = rule?.mode ?: if (StatusPrefs.defaultMode == "cat") "cat" else "hide"
        return when (mode) {
            "name" -> "app" to appLabel(pm, pkg)
            "cat" -> "cat" to categoryOf(pm, pkg)
            "custom" -> {
                val t = rule?.text.orEmpty().trim()
                if (t.isEmpty()) null else "custom" to t
            }
            else -> null
        }
    }

    /** The words a viewer sees. [gender] is the owner's ("m", "f", "n" or empty) because Arabic changes with it. */
    fun label(ctx: Context, kind: String, text: String, gender: String): String {
        fun g(m: Int, f: Int, n: Int) = ctx.getString(when (gender) { "m" -> m; "f" -> f; else -> n })
        return when (kind) {
            "busy" -> g(R.string.st_busy_m, R.string.st_busy_f, R.string.st_busy_n)
            "study" -> g(R.string.st_study_m, R.string.st_study_f, R.string.st_study_n)
            "sleep" -> g(R.string.st_sleep_m, R.string.st_sleep_f, R.string.st_sleep_n)
            "work" -> g(R.string.st_work_m, R.string.st_work_f, R.string.st_work_n)
            "free" -> g(R.string.st_free_m, R.string.st_free_f, R.string.st_free_n)
            "app" -> ctx.getString(R.string.st_on_app, text)
            "cat" -> ctx.getString(
                when (text) {
                    "social" -> R.string.st_cat_social
                    "chat" -> R.string.st_cat_chat
                    "game" -> R.string.st_cat_game
                    "video" -> R.string.st_cat_video
                    "audio" -> R.string.st_cat_audio
                    "news" -> R.string.st_cat_news
                    "maps" -> R.string.st_cat_maps
                    "productivity" -> R.string.st_cat_productivity
                    "image" -> R.string.st_cat_image
                    else -> R.string.st_cat_other
                },
            )
            else -> text
        }
    }
}

/**
 * Watches which app is in front (events come from the accessibility service) and keeps the automatic status in line.
 * The person's rules are applied here, on the phone: the server only ever gets the label that may be shown.
 */
object StatusTracker {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var ticker: Job? = null
    private var appCtx: Context? = null

    /** What should show now; null means nothing. */
    private var wanted: Pair<String, String>? = null

    /** What the server has (the pair "?" means: unknown, so the first "nothing" is sent too). */
    private var sent: Pair<String, String>? = Pair("?", "?")
    private var sentAt = 0L

    fun onForeground(ctx: Context, pkg: String) {
        if (!StatusPrefs.autoOn || !Store.googleLinked || !Store.loginDone) return
        val app = ctx.applicationContext
        appCtx = app
        if (pkg == app.packageName) return                       // being in Candy changes nothing
        val pm = app.packageManager
        if (isHome(pm, pkg)) { schedule(null); return }
        if (pm.getLaunchIntentForPackage(pkg) == null) return    // keyboards, system dialogs, pop-ups...
        schedule(StatusText.resolve(pm, pkg, StatusPrefs.rule(pkg)))
    }

    private fun isHome(pm: PackageManager, pkg: String): Boolean {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return try { pm.queryIntentActivities(i, 0).any { it.activityInfo.packageName == pkg } } catch (_: Exception) { false }
    }

    private fun schedule(want: Pair<String, String>?) {
        wanted = want
        job?.cancel()
        job = scope.launch {
            delay(3000)                                          // quick app switching must not flicker on friends' screens
            send(want, false)
        }
        if (ticker?.isActive != true) {
            ticker = scope.launch {
                while (isActive) {
                    delay(240_000)                               // the server forgets an automatic status after 10 minutes
                    val ctx = appCtx
                    val pm = ctx?.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    if (StatusPrefs.autoOn && pm?.isInteractive == true && wanted != null) send(wanted, true)
                }
            }
        }
    }

    private suspend fun send(want: Pair<String, String>?, force: Boolean) {
        // signed out or turned off since this was scheduled: do nothing (and never open a new guest account from here)
        if (!StatusPrefs.autoOn || !Store.googleLinked || !Store.loginDone) return
        val t = System.currentTimeMillis()
        if (!force && want == sent && t - sentAt < 240_000) return
        try {
            if (want == null) Api.clearStatus("auto") else Api.setStatus(want.first, want.second, "auto")
            sent = want
            sentAt = t
        } catch (_: Exception) {
            // no network now: the next app change or the next beat tries again
        }
    }

    /** The person turned the automatic status off: stop watching and take it down. */
    fun stop() {
        job?.cancel()
        ticker?.cancel()
        wanted = null
        scope.launch {
            if (Store.googleLinked && Store.loginDone) {
                try { Api.clearStatus("auto") } catch (_: Exception) { }
            }
            sent = Pair("?", "?")
        }
    }
}
