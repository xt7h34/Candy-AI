package com.candyai

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** A phone action Candy prepared (alarm, timer, calendar event, call, SMS, open an app / link / map / search). Always confirmed first. */
class AgentAction(val type: String, val args: List<String>, val label: String = "") {
    fun arg(i: Int): String = args.getOrNull(i)?.trim() ?: ""
    /** Who it is for: the contact's name with the number, or just what Candy wrote. */
    fun who(): String = if (label.isBlank()) arg(0) else "$label (${arg(0)})"
    /** The recipient is a name, not a number: it has to be looked up in the contacts first. */
    fun needsContact(): Boolean = type in setOf("call", "sms", "whatsapp") && arg(0).count { it.isDigit() } < 5
}

object AgentActions {
    private val dateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    private fun time(s: String): Pair<Int, Int>? {
        val m = Regex("^(\\d{1,2}):(\\d{2})$").find(s.trim()) ?: return null
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        return if (h in 0..23 && min in 0..59) h to min else null
    }

    private fun begin(s: String): Long? = try {
        LocalDateTime.parse(s.trim(), dateFmt).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    } catch (_: Exception) { null }

    private fun isHttps(s: String) = Regex("^https://\\S+$", RegexOption.IGNORE_CASE).matches(s.trim())

    /** Never run without the card, and never offered "don't ask again": Google changes, a change of an app setting, and a report to the developer. */
    fun alwaysAsk(a: AgentAction): Boolean = a.type == "gedit" || a.type == "toggle" || a.type == "report" || a.type == "mcp" ||
        a.type == "download" || a.type == "repo" || a.type == "connect"

    /** The kinds the person can allow without asking (Settings → agent). */
    val GROUPS = listOf("clock", "calendar", "phone", "sms", "open", "agent")

    fun group(a: AgentAction): String = when (a.type) {
        "alarm", "timer" -> "clock"
        "calendar" -> "calendar"
        "call", "whatsapp" -> "phone"
        "sms" -> "sms"
        "agent" -> "agent"
        else -> "open"
    }

    /** Only actions with usable details are shown. */
    fun valid(a: AgentAction): Boolean = when (a.type) {
        "alarm" -> time(a.arg(0)) != null
        "timer" -> (a.arg(0).toLongOrNull() ?: 0) in 1..86400
        "calendar" -> a.arg(0).isNotBlank() && begin(a.arg(1)) != null
        "call" -> a.arg(0).isNotBlank()
        "sms" -> a.arg(0).isNotBlank() && a.arg(1).isNotBlank()
        "whatsapp" -> a.arg(0).isNotBlank()
        "open", "map", "search" -> a.arg(0).isNotBlank()
        "url" -> isHttps(a.arg(0))
        "agent" -> a.arg(0).isNotBlank()
        "settings" -> a.arg(0).isNotBlank()
        "capsule" -> a.arg(0).isNotBlank()
        "gedit" -> GoogleEdit.isValid(a)
        "toggle" -> AppSettings.isValid(a)
        "report" -> a.arg(0).length >= 5
        "mcp" -> a.arg(0).isNotBlank() && a.arg(1).isNotBlank()
        "download", "repo" -> isHttps(a.arg(0))
        "connect" -> isHttps(a.arg(0)) && a.arg(1).isNotBlank()
        else -> false
    }

    private fun duration(ctx: Context, sec: Long): String = when {
        sec % 3600 == 0L -> ctx.getString(R.string.agent_dur_h, sec / 3600)
        sec % 60 == 0L -> ctx.getString(R.string.agent_dur_m, sec / 60)
        else -> ctx.getString(R.string.agent_dur_s, sec)
    }

    fun describe(ctx: Context, a: AgentAction): String = when (a.type) {
        "alarm" -> ctx.getString(R.string.agent_alarm, a.arg(0)) + a.arg(1).let { if (it.isBlank()) "" else " ($it)" }
        "timer" -> ctx.getString(R.string.agent_timer, duration(ctx, a.arg(0).toLongOrNull() ?: 0)) + a.arg(1).let { if (it.isBlank()) "" else " ($it)" }
        "calendar" -> ctx.getString(R.string.agent_calendar, a.arg(0), a.arg(1))
        "call" -> ctx.getString(R.string.agent_call, a.who())
        "sms" -> ctx.getString(R.string.agent_sms_direct, a.who(), a.arg(1))
        "whatsapp" -> ctx.getString(R.string.agent_whatsapp, a.who(), a.arg(1))
        "open" -> ctx.getString(R.string.agent_open, a.arg(0))
        "url" -> ctx.getString(R.string.agent_url, a.arg(0))
        "map" -> ctx.getString(R.string.agent_map, a.arg(0))
        "search" -> ctx.getString(R.string.agent_search, a.arg(0))
        "agent" -> ctx.getString(R.string.agent_goal, a.arg(0))
        "settings" -> ctx.getString(R.string.agent_settings_open, a.arg(0))
        "capsule" -> a.arg(0)
        "gedit" -> GoogleEdit.describe(ctx, a)
        "toggle" -> AppSettings.describe(a)
        "report" -> ctx.getString(R.string.agent_report_card, a.arg(0).take(600))
        "mcp" -> ctx.getString(R.string.mcp_card, a.arg(3), a.arg(1), a.arg(2))
        "download" -> ctx.getString(R.string.dl_card, a.arg(0))
        "repo" -> ctx.getString(R.string.repo_card, a.arg(0))
        else -> a.type
    }

    private fun go(ctx: Context, i: Intent): Boolean = try {
        ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: Exception) { false }

    /** Does it. Returns false when the phone had nothing to handle it. */
    fun run(ctx: Context, a: AgentAction): Boolean = when (a.type) {
        "alarm" -> {
            val (h, m) = time(a.arg(0))!!
            val base = Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, h).putExtra(AlarmClock.EXTRA_MINUTES, m).putExtra(AlarmClock.EXTRA_MESSAGE, a.arg(1))
            // already confirmed in Candy's card, so the clock app just sets it; if the phone refuses that, it opens the clock instead
            go(ctx, Intent(base).putExtra(AlarmClock.EXTRA_SKIP_UI, true)) || go(ctx, base)
        }
        "timer" -> {
            val secs = (a.arg(0).toIntOrNull() ?: 60)
            val base = Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, secs).putExtra(AlarmClock.EXTRA_MESSAGE, a.arg(1))
            val ok = go(ctx, Intent(base).putExtra(AlarmClock.EXTRA_SKIP_UI, true)) || go(ctx, base)
            // the capsule counts it down while the chat is open
            if (ok) {
                Store.capsuleTimerEnd = System.currentTimeMillis() + secs * 1000L
                Store.capsuleTimerLabel = a.arg(1)
            }
            ok
        }
        "calendar" -> {
            val start = begin(a.arg(1)) ?: 0L
            val mins = (a.arg(2).toLongOrNull() ?: 60L).coerceIn(5, 1440)
            go(
                ctx,
                Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                    .putExtra(CalendarContract.Events.TITLE, a.arg(0))
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + mins * 60_000),
            )
        }
        // the dialer opens with the number; the person presses call / send themselves
        "call" -> go(ctx, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", a.arg(0).replace(Regex("[^\\d+*#]"), ""), null)))
        "sms" -> sendSms(ctx, a)
        "whatsapp" -> whatsapp(ctx, a)
        "open" -> openApp(ctx, a.arg(0)) || (settingsAction(a.arg(0)) != null && openSettings(ctx, a.arg(0)))
        "agent" -> startAgent(ctx, a.arg(0))
        "settings" -> openSettings(ctx, a.arg(0))
        "toggle" -> AppSettings.apply(a.arg(0), a.arg(1)).also { if (it) Toast.makeText(ctx, R.string.agent_toggle_done, Toast.LENGTH_SHORT).show() }
        "report" -> DevReport.send(ctx, a.arg(0))
        "url" -> go(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(a.arg(0))))
        "map" -> go(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(a.arg(0)))))
        "search" -> go(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(a.arg(0)))))
        else -> false
    }

    /** Sent straight away when the SMS permission was granted; otherwise the composer opens with the text ready. */
    private fun sendSms(ctx: Context, a: AgentAction): Boolean {
        val num = a.arg(0).replace(Regex("[^\\d+*#]"), "")
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.SEND_SMS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) {
            try {
                @Suppress("DEPRECATION")
                val sm = if (android.os.Build.VERSION.SDK_INT >= 31) ctx.getSystemService(android.telephony.SmsManager::class.java) else android.telephony.SmsManager.getDefault()
                sm.sendMultipartTextMessage(num, null, sm.divideMessage(a.arg(1)), null, null)
                Toast.makeText(ctx, R.string.agent_sms_sent, Toast.LENGTH_SHORT).show()
                return true
            } catch (_: Exception) { /* falls back to the composer */ }
        }
        return go(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$num")).putExtra("sms_body", a.arg(1)))
    }

    private val callingCodes = mapOf(
        "JO" to "962", "EG" to "20", "SA" to "966", "AE" to "971", "KW" to "965", "QA" to "974", "BH" to "973", "OM" to "968",
        "IQ" to "964", "SY" to "963", "LB" to "961", "PS" to "970", "YE" to "967", "LY" to "218", "TN" to "216", "DZ" to "213",
        "MA" to "212", "SD" to "249", "TR" to "90", "US" to "1", "GB" to "44", "DE" to "49", "FR" to "33",
    )

    /** wa.me wants the number in international form, no plus. A local number (0791…) gets the country code of the SIM or the phone's region. */
    private fun waNumber(ctx: Context, raw: String): String {
        var n = raw.replace(Regex("[^\\d+]"), "")
        if (n.startsWith("+")) return n.drop(1)
        if (n.startsWith("00")) return n.drop(2)
        if (n.startsWith("0")) {
            val iso = try { (ctx.getSystemService(Context.TELEPHONY_SERVICE) as android.telephony.TelephonyManager).let { it.simCountryIso.ifBlank { it.networkCountryIso } } } catch (_: Exception) { "" }
            val code = callingCodes[iso.uppercase()] ?: callingCodes[java.util.Locale.getDefault().country.uppercase()]
            if (code != null) n = code + n.drop(1)
        }
        return n
    }

    private fun whatsapp(ctx: Context, a: AgentAction): Boolean {
        val uri = Uri.parse("https://wa.me/${waNumber(ctx, a.arg(0))}" + if (a.arg(1).isNotBlank()) "?text=" + Uri.encode(a.arg(1)) else "")
        // the third word "business" means WhatsApp Business; otherwise the regular one goes first
        val pkgs = if (a.arg(2).lowercase().startsWith("business")) listOf("com.whatsapp.w4b", "com.whatsapp") else listOf("com.whatsapp", "com.whatsapp.w4b")
        return pkgs.any { p -> go(ctx, Intent(Intent.ACTION_VIEW, uri).setPackage(p)) } || go(ctx, Intent(Intent.ACTION_VIEW, uri))
    }

    /** Candy takes the screen: needs the accessibility service. Without it, the person is sent to switch it on. */
    private fun startAgent(ctx: Context, goal: String): Boolean {
        val svc = CandyAgentService.inst
        if (svc == null || !CandyAgentService.enabled(ctx)) {
            Toast.makeText(ctx, R.string.agent_need_service, Toast.LENGTH_LONG).show()
            return go(ctx, Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        svc.start(goal)
        return true
    }

    /** The system settings page for a word like "wifi", "واي فاي" or "الإشعارات"; null when it is not about settings. */
    private fun settingsAction(key: String): String? {
        val k = key.lowercase()
        fun has(vararg w: String) = w.any { k.contains(it) }
        return when {
            has("wifi", "wi-fi", "واي", "وايفاي", "وای") -> android.provider.Settings.ACTION_WIFI_SETTINGS
            has("bluetooth", "بلوتوث", "بلوتث") -> android.provider.Settings.ACTION_BLUETOOTH_SETTINGS
            has("airplane", "طيران") -> android.provider.Settings.ACTION_AIRPLANE_MODE_SETTINGS
            has("hotspot", "هوت سبوت", "هوتسبوت", "نقطة اتصال", "نقطة الاتصال") -> android.provider.Settings.ACTION_WIRELESS_SETTINGS
            has("mobiledata", "mobile data", "بيانات", "شبكة") -> android.provider.Settings.ACTION_NETWORK_OPERATOR_SETTINGS
            has("battery", "بطاري") -> android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS
            has("location", "gps", "موقع") -> android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS
            has("sound", "volume", "صوت", "رنين") -> android.provider.Settings.ACTION_SOUND_SETTINGS
            has("display", "brightness", "شاشة", "سطوع", "إضاءة", "اضاءة") -> android.provider.Settings.ACTION_DISPLAY_SETTINGS
            has("notification", "اشعار", "إشعار") -> if (android.os.Build.VERSION.SDK_INT >= 26) android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS else android.provider.Settings.ACTION_SETTINGS
            has("apps", "تطبيقات") -> android.provider.Settings.ACTION_APPLICATION_SETTINGS
            has("security", "أمان", "امان") -> android.provider.Settings.ACTION_SECURITY_SETTINGS
            has("accessib", "وصول", "امكانية", "إمكانية") -> android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS
            has("storage", "تخزين") -> android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            has("date", "time", "تاريخ", "وقت") -> android.provider.Settings.ACTION_DATE_SETTINGS
            has("language", "لغة", "لغات") -> android.provider.Settings.ACTION_LOCALE_SETTINGS
            has("nfc") -> android.provider.Settings.ACTION_NFC_SETTINGS
            has("main", "settings", "إعدادات", "اعدادات") -> android.provider.Settings.ACTION_SETTINGS
            else -> null
        }
    }

    private fun openSettings(ctx: Context, key: String): Boolean {
        val action = settingsAction(key) ?: android.provider.Settings.ACTION_SETTINGS
        val i = Intent(action)
        if (action == android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS) i.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName)
        return go(ctx, i) || go(ctx, Intent(android.provider.Settings.ACTION_SETTINGS))
    }

    private fun norm(s: String) = s.lowercase().replace(Regex("\\s+"), "")

    private fun openApp(ctx: Context, name: String): Boolean {
        val pm = ctx.packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val want = norm(name)
        val hit = apps.firstOrNull { norm(it.loadLabel(pm).toString()) == want }
            ?: apps.firstOrNull { norm(it.loadLabel(pm).toString()).contains(want) }
            ?: apps.firstOrNull { want.contains(norm(it.loadLabel(pm).toString())) && norm(it.loadLabel(pm).toString()).length >= 3 }
        val launch = hit?.activityInfo?.packageName?.let { pm.getLaunchIntentForPackage(it) } ?: return false
        return go(ctx, launch)
    }
}

/** Looks a name up in the contacts: (display name, number) pairs, one per number. */
private fun findContacts(ctx: Context, name: String): List<Pair<String, String>> {
    val out = LinkedHashMap<String, Pair<String, String>>()
    try {
        ctx.contentResolver.query(
            android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
            android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?", arrayOf("%" + name.trim() + "%"), null,
        )?.use { cur ->
            while (cur.moveToNext() && out.size < 8) {
                val n = cur.getString(1) ?: continue
                val key = n.replace(Regex("[^\\d]"), "").takeLast(9)
                if (key.isNotEmpty() && key !in out) out[key] = (cur.getString(0) ?: name) to n
            }
        }
    } catch (_: Exception) { }
    return out.values.toList()
}

/** Turns "Ahmed" into a number: reads the contacts (asks for the permission once), and lets the person pick when several match. null = give up on this action. */
@Composable
private fun ContactResolver(a: AgentAction, onResult: (AgentAction?) -> Unit) {
    val ctx = LocalContext.current
    val c = LocalCandy.current
    var granted by remember(a) {
        mutableStateOf(androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.READ_CONTACTS) == android.content.pm.PackageManager.PERMISSION_GRANTED)
    }
    var asked by remember(a) { mutableStateOf(false) }
    var matches by remember(a) { mutableStateOf<List<Pair<String, String>>?>(null) }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted = it; asked = true }
    LaunchedEffect(a, granted, asked) {
        if (!granted) {
            if (!asked) launcher.launch(android.Manifest.permission.READ_CONTACTS)
            else { Toast.makeText(ctx, R.string.agent_contacts_denied, Toast.LENGTH_LONG).show(); onResult(null) }
            return@LaunchedEffect
        }
        val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { findContacts(ctx, a.arg(0)) }
        when {
            found.isEmpty() -> { Toast.makeText(ctx, ctx.getString(R.string.agent_contact_none, a.arg(0)), Toast.LENGTH_LONG).show(); onResult(null) }
            found.size == 1 -> onResult(AgentAction(a.type, listOf(found[0].second) + a.args.drop(1), found[0].first))
            else -> matches = found
        }
    }
    val m = matches
    if (m != null) {
        AlertDialog(
            modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
            onDismissRequest = { onResult(null) },
            containerColor = glassContainer(c.surface),
            title = { Text(stringResource(R.string.agent_pick_contact, a.arg(0)), color = c.text) },
            text = {
                Column {
                    for ((n, num) in m) {
                        Text(
                            "$n — $num", color = c.text, fontSize = 15.sp,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onResult(AgentAction(a.type, listOf(num) + a.args.drop(1), n)) }.padding(vertical = 12.dp, horizontal = 4.dp),
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { onResult(null) }) { Text(stringResource(R.string.agent_skip), color = c.subtext) } },
        )
    }
}

/** The confirmation card: one action at a time. A kind the person allowed with "don't ask again" runs straight away. */
@Composable
fun ActionConfirm(
    actions: List<AgentAction>,
    onFollowUp: (String, Pending) -> Unit = { _, _ -> },
    conversationId: String = "",
    onRan: () -> Unit = {},
    onDone: () -> Unit,
) {
    val ctx = LocalContext.current
    val c = LocalCandy.current
    // a connector's result is written into a chat, so its card only shows inside one
    val list = remember(actions) { actions.filter { AgentActions.valid(it) && ((it.type != "mcp" && it.type != "download") || conversationId.isNotEmpty()) } }
    // Candy prepared something this version of the app cannot show (an old app, or data missing): say so instead of showing nothing
    LaunchedEffect(actions) {
        if (list.size < actions.size) Toast.makeText(ctx, R.string.agent_not_shown, Toast.LENGTH_LONG).show()
    }
    var i by remember(actions) { mutableIntStateOf(0) }
    var cur by remember(actions, i) { mutableStateOf<AgentAction?>(null) }       // the action with its recipient resolved
    var dontAsk by remember(actions, i) { mutableStateOf(false) }
    var pendingSms by remember(actions, i) { mutableStateOf<AgentAction?>(null) }
    var extra by remember(actions, i) { mutableStateOf("") }   // for a Google edit: what is in the cell now
    fun next() { i++ }
    fun doIt(x: AgentAction) {
        if (x.type == "mcp") {
            runConnectorTool(ctx, conversationId, x, onRan)
        } else if (x.type == "download") {
            runDownload(ctx, conversationId, x.arg(0), onRan)
        } else if (x.type == "repo") {
            runRepoImport(ctx, x.arg(0))
        } else if (x.type == "gedit" && GoogleEdit.isRead(x)) {
            // a search or a read in Drive or Gmail: after this card the result goes back to Candy as a new message
            GoogleEdit.runRead(ctx, x, onFollowUp)
        } else if (x.type == "gedit") {
            // a change to the person's Google file: asked first (this card), then done with their own token, outside this card
            GoogleEdit.run(ctx, x)
        } else if (!AgentActions.run(ctx, x)) Toast.makeText(ctx, R.string.agent_failed, Toast.LENGTH_SHORT).show()
    }
    val smsPerm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
        // granted: sent directly; denied: the composer opens instead (run() falls back by itself)
        pendingSms?.let { doIt(it) }
        pendingSms = null
        next()
    }
    fun smsReady() = androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.SEND_SMS) == android.content.pm.PackageManager.PERMISSION_GRANTED
    fun perform(x: AgentAction) {
        if (x.type == "sms" && !smsReady()) { pendingSms = x; smsPerm.launch(android.Manifest.permission.SEND_SMS) }
        else { doIt(x); next() }
    }

    if (i >= list.size) { LaunchedEffect(actions, i) { onDone() }; return }
    val a = list[i]
    val ready = cur
    LaunchedEffect(ready) { if (ready != null && ready.type == "gedit") extra = GoogleEdit.preview(ctx, ready) }
    when {
        ready == null && a.needsContact() -> ContactResolver(a) { r -> if (r == null) { next() } else { cur = r } }
        ready == null -> LaunchedEffect(a) { cur = a }
        ready.type == "connect" -> ConnectCard(ready.arg(0), ready.arg(1)) { next() }
        !AgentActions.alwaysAsk(ready) && AgentActions.group(ready) in Store.autoActions -> LaunchedEffect(ready) { perform(ready) }
        else -> AlertDialog(
            modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
            onDismissRequest = { onDone() },
            containerColor = glassContainer(c.surface),
            title = { Text(stringResource(R.string.agent_ask_title), color = c.text) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // the alarm card shows the little clock picture instead of the ⏰ emoji
                        if (ready.type == "alarm") {
                            Image(painterResource(R.drawable.ic_alarm), null, Modifier.size(28.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        EmojiText(
                            AgentActions.describe(ctx, ready) + extra, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                            style = TextStyle(textDirection = TextDirection.Content),
                        )
                    }
                    if (!AgentActions.alwaysAsk(ready)) {
                        Row(
                            Modifier.padding(top = 14.dp).clip(RoundedCornerShape(10.dp)).clickable { dontAsk = !dontAsk },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = dontAsk, onCheckedChange = { dontAsk = it })
                            Text(stringResource(R.string.agent_dont_ask), color = c.subtext, fontSize = 13.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (dontAsk && !AgentActions.alwaysAsk(ready)) Store.autoActions = Store.autoActions + AgentActions.group(ready)
                    perform(ready)
                }) { Text(stringResource(R.string.agent_do), color = c.userBubble, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { next() }) { Text(stringResource(R.string.agent_skip), color = c.subtext) } },
        )
    }
}
