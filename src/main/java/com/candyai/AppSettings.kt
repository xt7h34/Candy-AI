package com.candyai

/**
 * The settings Candy may change when the person asks ("make creating go through a card", "turn the vibration off").
 * She only prepares a "toggle" action; nothing here runs before the person pressed "do it" on the card.
 * The list is on purpose short and safe: permissions, the Google connections, "don't ask before actions", crash reports,
 * the custom instructions and the account are NOT here. The server keeps the same list (src/appsettings.js);
 * test-phase10.js compares the two, so when you add one, add it in both.
 */
internal object AppSettings {
    class Def(
        val key: String, val kind: String, val ar: String, val en: String,
        val choices: List<Pair<String, String>> = emptyList(), val min: Int = 0, val max: Int = 0,
    )

    /** "value:Arabic label" pairs. */
    private fun ch(vararg items: String) = items.map { it.substringBefore(':') to it.substringAfter(':') }

    val DEFS: List<Def> = listOf(
        Def("theme", "choice", "الثيم (فاتح/داكن)", "Theme", ch("system:زي الموبايل", "light:فاتح", "dark:داكن")),
        Def("palette", "choice", "لوحة الألوان", "Colour palette", ch("candy:كاندي", "matcha:ماتشا", "sky:سما")),
        Def("font", "choice", "خط التطبيق", "App font", ch("amman:عمّان", "cairo:القاهرة")),
        Def("glass_style", "choice", "شكل الأسطح (الزجاج)", "Surface style", ch("solid:سادة", "frosted:زجاج مصنفر", "liquid:زجاج سائل", "tinted:ملوّن", "smoked:دخاني", "aurora:شفق")),
        Def("tab_skin", "choice", "شكل كاندي وهي متخبية", "Hidden Candy look", ch("rect:مستطيل", "donut:دونات", "crown:تاج", "bear:دبدوب", "faces:وشوش")),
        Def("text_size", "choice", "حجم الخط", "Text size", ch("0:صغير", "1:عادي", "2:كبير", "3:كبير جدًا")),
        Def("show_candy", "bool", "إظهار شخصية كاندي (رسمتها) في كل الأماكن. مقفول = الرسمة بس بتختفي، مش طريقة كلامك", "Show Candy’s character"),
        Def("show_candy_chat", "bool", "ظهور رسمة كاندي في الشات", "Character in the chat"),
        Def("show_candy_capsule", "bool", "ظهور كاندي مع الكبسولة", "The capsule"),
        Def("show_candy_float", "bool", "ظهور رسمة كاندي العايمة فوق التطبيقات (مقفول = أيقونة بس)", "Floating character"),
        Def("home_icons", "bool", "أيقونات خطوط في كروت الشاشة الفاضية", "Line icons on the empty chat cards"),
        Def("persona", "choice", "شخصية كاندي", "Candy's character", ch("default:عادي", "friend:صديقة", "teacher:مدرّسة", "brief:مختصرة", "formal:رسمية")),
        Def("talk_level", "choice", "كاندي بتتكلم قد إيه", "How much Candy talks", ch("0:قليل", "1:عادي", "2:كتير")),
        Def("proactive", "choice", "اقتراحات كاندي من نفسها", "Suggestions on her own", ch("0:لما أسأل بس", "1:عادي", "2:تقترح خطوة جاية")),
        Def("dialect", "choice", "لغة كتابة كاندي", "How Candy writes", ch("auto:تلقائي", "masri:مصري", "fusha:فصحى", "en:English")),
        Def("quick_replies", "bool", "ردود سريعة تحت آخر رد", "Quick replies"),
        Def("calm_candy", "bool", "كاندي الهادية (من غير حركات الانتظار)", "Calm Candy"),
        Def("sleep_after", "choice", "كاندي بتنام بعد قد إيه", "Candy falls asleep after", ch("0:بسرعة", "1:عادي", "2:بعد وقت طويل", "3:متنامش أبدًا")),
        Def("voice_speed", "choice", "سرعة صوت كاندي", "Voice speed", ch("0.75:بطيء", "1:عادي", "1.25:سريع", "1.5:أسرع")),
        Def("auto_read", "bool", "قراءة الردود بصوت عالي تلقائيًا", "Read replies out loud"),
        Def("voice_live", "bool", "ظهور كلامك مكتوب وإنت بتتكلم", "Live words while speaking"),
        Def("auto_save_images", "bool", "حفظ الصور المرسومة في المعرض تلقائيًا", "Save drawn pictures automatically"),
        Def("create_google_files", "bool", "الملفات الجديدة تتعمل ملفات جوجل (لو لأ: artifact)", "New files as Google files"),
        Def("auto_create", "bool", "الإنشاء الجديد من غير كارت (لو لأ: بكارت)", "Create new things without a card"),
        Def("open_mode", "choice", "بعد ما كاندي تعمل ملف جديد", "After Candy makes a file", ch("0:يتفتح لوحده", "1:زر «فتح» على الكبسولة", "2:ولا حاجة")),
        Def("phone_read", "bool", "قراءة الصفحات اللي السيرفر مش بيفتحها بمتصفح الموبايل", "Read pages with the phone's browser"),
        Def("capsule_look", "choice", "شكل الكبسولة", "Capsule look", ch("0:كاملة", "1:نقطة بس", "2:مخفية")),
        Def("capsule_side", "choice", "مكان الكبسولة", "Capsule side", ch("0:الناحية التانية من زرار القايمة", "1:جنب زرار القايمة", "2:في النص")),
        Def("capsule_care", "bool", "الكبسولة تسلّم وتسأل وتنبّه من نفسها", "Capsule cares on its own"),
        Def("capsule_vibrate", "bool", "هزّة خفيفة لما كارت يظهر", "Vibrate on a card"),
        Def("capsule_mood_tone", "bool", "تتكلم أهدى بعد كلام زي «تعبان»", "Calmer after \"tired\""),
        Def("capsule_dot_by_time", "bool", "لون النقطة مع وقت اليوم", "Dot colour follows the time"),
        Def("capsule_soon_exempt", "bool", "تنبيه تذكير قرّب يعدّي من الحد اليومي", "Soon reminders skip the limits"),
        Def("capsule_max_per_day", "int", "أقصى عدد كروت في اليوم (0 = من غير حد)", "Most cards a day", min = 0, max = 20),
        Def("capsule_gap_min", "int", "دقايق بين كارتين (0 = من غير فاصل)", "Minutes between cards", min = 0, max = 720),
        Def("capsule_backoff_n", "int", "بعد كام كارت متشال ورا بعض تسكت يوم", "Quiet a day after N dismissed", min = 0, max = 10),
        Def("capsule_quiet_on", "bool", "ساعات الهدوء", "Quiet hours"),
        Def("capsule_quiet_from", "int", "ساعات الهدوء: من الساعة", "Quiet hours from", min = 0, max = 23),
        Def("capsule_quiet_to", "int", "ساعات الهدوء: لحد الساعة", "Quiet hours to", min = 0, max = 23),
        Def("capsule_daily", "bool", "كروت الكبسولة: اليومية", "Cards: daily"),
        Def("capsule_soon", "bool", "كروت الكبسولة: تذكير قرّب", "Cards: reminder soon"),
        Def("capsule_study", "bool", "كروت الكبسولة: المذاكرة", "Cards: study"),
        Def("capsule_events", "bool", "كروت الكبسولة: أحداث من المحادثات", "Cards: events"),
        Def("capsule_holidays", "bool", "كروت الكبسولة: المناسبات", "Cards: occasions"),
        Def("capsule_occasions", "bool", "كروت الكبسولة: مناسباتي", "Cards: my occasions"),
        Def("capsule_own", "bool", "كروت الكبسولة: أسئلتي", "Cards: my questions"),
        Def("capsule_absence", "bool", "كروت الكبسولة: وحشتيني", "Cards: absence"),
        Def("capsule_tools", "bool", "كروت الكبسولة: أدواتي (أداة بتستخدمها وما فتحتهاش)", "Cards: my tools"),
        Def("auto_fix_works", "bool", "تصليح الأعمال تلقائيًا لما تطلّع خطأ (مرتين في اليوم للعمل)", "Fix works automatically when they error"),
        Def("capsule_weekly", "bool", "ملخص الأسبوع على الكبسولة", "Weekly summary"),
        Def("week_day", "choice", "يوم ملخص الأسبوع", "Weekly summary day", ch("1:الاتنين", "2:التلات", "3:الأربع", "4:الخميس", "5:الجمعة", "6:السبت", "7:الأحد")),
    )

    private val BY_KEY = DEFS.associateBy { it.key }
    private val TRUE = setOf("on", "true", "1", "yes", "y", "نعم", "تشغيل")
    private val FALSE = setOf("off", "false", "0", "no", "n", "لا", "إيقاف", "ايقاف")

    private fun norm(x: String) = x.toDoubleOrNull()?.let { if (it == Math.floor(it)) it.toLong().toString() else x } ?: x

    /** The value as the app keeps it ("on"/"off", a number, or a word from the list), or null when the key or value is not allowed. */
    fun check(key: String, value: String): String? {
        val d = BY_KEY[key.trim().lowercase()] ?: return null
        val v = value.trim().lowercase()
        return when (d.kind) {
            "bool" -> if (v in TRUE) "on" else if (v in FALSE) "off" else null
            "int" -> v.toIntOrNull()?.takeIf { it in d.min..d.max }?.toString()
            else -> d.choices.firstOrNull { norm(it.first) == norm(v) }?.first?.let { norm(it) }
        }
    }

    fun isValid(a: AgentAction): Boolean = a.type == "toggle" && check(a.arg(0), a.arg(1)) != null

    private fun english() = Store.language == "en"

    /** The card's sentence: what changes, from what to what. */
    fun describe(a: AgentAction): String {
        val d = BY_KEY[a.arg(0)] ?: return a.arg(0)
        val now = current(d.key)
        val en = english()
        val name = if (en) d.en else d.ar
        return (if (en) "⚙️ Change a setting\n\n" else "⚙️ تغيير إعداد في التطبيق\n\n") + "«$name»\n" +
            valueLabel(d, now) + "  ←  " + valueLabel(d, check(d.key, a.arg(1)) ?: a.arg(1))
    }

    private fun valueLabel(d: Def, v: String): String = when (d.kind) {
        "bool" -> if (english()) (if (v == "on") "On" else "Off") else (if (v == "on") "شغّال" else "مقفول")
        "int" -> v
        else -> d.choices.firstOrNull { norm(it.first) == norm(v) }?.let { if (english()) it.first else it.second } ?: v
    }

    /** What the setting is now, in the same form [check] gives. */
    fun current(key: String): String = when (key) {
        "theme" -> Store.themeMode
        "palette" -> Store.paletteChoice
        "font" -> Store.fontChoice
        "glass_style" -> Store.glassStyle
        "tab_skin" -> Store.tabSkin
        "text_size" -> Store.fontStep.toString()
        "show_candy" -> onOff(LivePrefs.showAll)
        "show_candy_chat" -> onOff(LivePrefs.showChat)
        "show_candy_capsule" -> onOff(LivePrefs.showCapsule)
        "show_candy_float" -> onOff(LivePrefs.showFloat)
        "home_icons" -> onOff(Store.homeIcons)
        "persona" -> Store.persona
        "talk_level" -> Store.talkLevel.toString()
        "proactive" -> Store.proactive.toString()
        "dialect" -> Store.dialect
        "quick_replies" -> onOff(Store.quickReplies)
        "calm_candy" -> onOff(Store.calmCandy)
        "sleep_after" -> Store.sleepAfter.toString()
        "voice_speed" -> norm(Store.voiceSpeed.toString())
        "auto_read" -> onOff(Store.autoRead)
        "voice_live" -> onOff(Store.voiceLive)
        "auto_save_images" -> onOff(Store.autoSaveImages)
        "create_google_files" -> onOff(Store.gCreateGoogle)
        "auto_create" -> onOff(Store.gAutoCreate)
        "open_mode" -> Store.gOpenMode.toString()
        "phone_read" -> onOff(Store.linkPhoneRead)
        "capsule_look" -> Store.capsuleLook.toString()
        "capsule_side" -> Store.capsuleSide.toString()
        "capsule_care" -> onOff(Store.capsuleCare)
        "capsule_vibrate" -> onOff(Store.capsuleVibrate)
        "capsule_mood_tone" -> onOff(Store.capsuleMoodTone)
        "capsule_dot_by_time" -> onOff(Store.capsuleDotByTime)
        "capsule_soon_exempt" -> onOff(Store.capsuleSoonExempt)
        "capsule_max_per_day" -> Store.capsuleMaxPerDay.toString()
        "capsule_gap_min" -> Store.capsuleGapMin.toString()
        "capsule_backoff_n" -> Store.capsuleBackoffN.toString()
        "capsule_quiet_on" -> onOff(Store.capsuleQuietOn)
        "capsule_quiet_from" -> Store.capsuleQuietFrom.toString()
        "capsule_quiet_to" -> Store.capsuleQuietTo.toString()
        "capsule_daily" -> onOff(Store.capsuleTypeDaily)
        "capsule_soon" -> onOff(Store.capsuleTypeSoon)
        "capsule_study" -> onOff(Store.capsuleTypeStudy)
        "capsule_events" -> onOff(Store.capsuleTypeEvents)
        "capsule_holidays" -> onOff(Store.capsuleTypeHolidays)
        "capsule_occasions" -> onOff(Store.capsuleTypeOccasions)
        "capsule_own" -> onOff(Store.capsuleTypeOwn)
        "capsule_absence" -> onOff(Store.capsuleTypeAbsence)
        "capsule_tools" -> onOff(Store.capsuleTypeTools)
        "auto_fix_works" -> onOff(Store.artifactAutoFix)
        "capsule_weekly" -> onOff(Store.capsuleTypeWeekly)
        "week_day" -> Store.weekDay.toString()
        else -> ""
    }

    private fun onOff(b: Boolean) = if (b) "on" else "off"

    /** Changes the setting (after the card was confirmed). False when the key or value is not allowed. */
    fun apply(key: String, raw: String): Boolean {
        val v = check(key, raw) ?: return false
        val on = v == "on"
        val n = v.toIntOrNull() ?: 0
        when (key.trim().lowercase()) {
            "theme" -> ThemeMode.set(v)
            "palette" -> ThemeMode.choosePalette(v)
            "font" -> ThemeMode.chooseFont(v)
            "glass_style" -> CandyGlass.choose(GlassStyle.of(v))
            "tab_skin" -> Store.tabSkin = v
            "text_size" -> UiScale.set(n)
            "show_candy" -> LivePrefs.updateShow(all = on)
            "show_candy_chat" -> LivePrefs.updateShow(chat = on)
            "show_candy_capsule" -> LivePrefs.updateShow(capsule = on)
            "show_candy_float" -> LivePrefs.updateShow(float = on)
            "home_icons" -> LivePrefs.updateHomeIcons(on)
            "persona" -> Store.persona = v
            "talk_level" -> Store.talkLevel = n
            "proactive" -> Store.proactive = n
            "dialect" -> Store.dialect = v
            "quick_replies" -> LivePrefs.updateQuick(on)
            "calm_candy" -> LivePrefs.updateCalm(on)
            "sleep_after" -> Store.sleepAfter = n
            "voice_speed" -> Store.voiceSpeed = v.toFloat()
            "auto_read" -> Store.autoRead = on
            "voice_live" -> Store.voiceLive = on
            "auto_save_images" -> Store.autoSaveImages = on
            "create_google_files" -> Store.gCreateGoogle = on
            "auto_create" -> Store.gAutoCreate = on
            "open_mode" -> Store.gOpenMode = n
            "phone_read" -> Store.linkPhoneRead = on
            "capsule_look" -> LivePrefs.updateCapsuleLook(n)
            "capsule_side" -> LivePrefs.updateCapsuleSide(n)
            "capsule_care" -> LivePrefs.updateCapsuleCare(on)
            "capsule_vibrate" -> Store.capsuleVibrate = on
            "capsule_mood_tone" -> Store.capsuleMoodTone = on
            "capsule_dot_by_time" -> Store.capsuleDotByTime = on
            "capsule_soon_exempt" -> Store.capsuleSoonExempt = on
            "capsule_max_per_day" -> Store.capsuleMaxPerDay = n
            "capsule_gap_min" -> Store.capsuleGapMin = n
            "capsule_backoff_n" -> Store.capsuleBackoffN = n
            "capsule_quiet_on" -> Store.capsuleQuietOn = on
            "capsule_quiet_from" -> Store.capsuleQuietFrom = n
            "capsule_quiet_to" -> Store.capsuleQuietTo = n
            "capsule_daily" -> Store.capsuleTypeDaily = on
            "capsule_soon" -> Store.capsuleTypeSoon = on
            "capsule_study" -> Store.capsuleTypeStudy = on
            "capsule_events" -> Store.capsuleTypeEvents = on
            "capsule_holidays" -> Store.capsuleTypeHolidays = on
            "capsule_occasions" -> Store.capsuleTypeOccasions = on
            "capsule_own" -> Store.capsuleTypeOwn = on
            "capsule_absence" -> Store.capsuleTypeAbsence = on
            "capsule_tools" -> Store.capsuleTypeTools = on
            "auto_fix_works" -> Store.artifactAutoFix = on
            "capsule_weekly" -> Store.capsuleTypeWeekly = on
            "week_day" -> Store.weekDay = n
            else -> return false
        }
        return true
    }
}
