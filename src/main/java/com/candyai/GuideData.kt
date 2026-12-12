package com.candyai

/** A text in both languages; the guide picks the one the app is in. */
class Txt(val ar: String, val en: String) {
    fun get(arabic: Boolean) = if (arabic) ar else en
}

private fun t(ar: String, en: String) = Txt(ar, en)

/** One screen of a chapter. [demo] is a moving picture from the tour (0..8), or -1 for a plain big [emoji]. */
class GuideStep(val title: Txt, val body: Txt, val demo: Int = -1, val emoji: String = "✨")

/** A chapter explains one feature from start to end. [tryKey] opens the feature itself (see MainActivity). */
class GuideChapter(
    val id: String,
    val emoji: String,
    val title: Txt,
    val sub: Txt,
    val steps: List<GuideStep>,
    val tryKey: String? = null,
    val tryLabel: Txt? = null,
)

/** The guide, written from what the app itself says about each feature. */
object GuideData {
    /** The chapter ids that fit each answer to "what do you use Candy for?" (they go first in the index). */
    private val forGoal = mapOf(
        "study" to setOf("study", "review", "planner", "notella", "capsule"),
        "work" to setOf("chat", "voice", "agent", "tools", "projects", "see"),
        "chat" to setOf("chat", "voice", "friends", "memory", "look"),
    )

    fun relevant(goals: Set<String>): Set<String> = goals.flatMap { forGoal[it] ?: emptySet() }.toSet()

    /** The chapters with yours first (same order inside each group). */
    fun chaptersFor(goals: Set<String>): List<GuideChapter> {
        val r = relevant(goals)
        return chapters.filter { it.id in r } + chapters.filter { it.id !in r }
    }

    val chapters: List<GuideChapter> = listOf(
                GuideStep(t("ليه قلتي كده؟", "Why did you say that?"), t("تحت أي رد دوس ⋮ ← «ليه قلتي كده؟» وتشوف اللي كان قدام كاندي وقت الرد: الذاكرة، المشروع، دفتر Notella وملفاته، وإعداداتك. ده اللي كان متاح ليها مش بالضرورة كله اتستخدم، والردود القديمة مفيهاش تفاصيل.", "Under any reply tap ⋮ → Why did you say that? to see what Candy had in front of her: your memory, the project, the Notella notebook and its files, and your settings. It is what was available to her, not necessarily all used, and old replies have no details."), emoji = "💭"),
                GuideStep(t("جلسة التركيز 25 / 5", "The 25 / 5 focus session"), t("جنب أي مهمة النهارده دوس «▶ 25»: بيبدأ مؤقت 25 دقيقة في الكبسولة. لما يخلص كاندي تشجّعك وتعرض عليك راحة 5 دقايق، أو تعلّم المهمة خلصت، أو جولة تانية.", "Next to any task today tap ▶ 25: it starts a 25 minute timer in the capsule. When it ends Candy cheers you on and offers a 5 minute break, marking the task done, or another round."), emoji = "⏱️"),
                GuideStep(t("تحدّى أصحابك", "Challenge your friends"), t("لو الدفتر مشترك مع أصحابك، بعد ما تخلّص اختبار دوس «تحدّى أصحابك» في التقرير. أصحاب الدفتر هيلاقوه في المذاكرة ← «تحديات الأصحاب» ويحلوه مرة واحدة، والترتيب بالدرجة وبعدين الأسرع.", "If the notebook is shared with friends, after an exam tap Challenge your friends in the report. Its members find it in Study → Friends' challenges and take it once; the ranking goes by score and then speed."), emoji = "🏆"),
                GuideStep(t("ملفي الدراسي والجلسة الذكية", "My study profile and the smart session"), t("من المذاكرة ← «ملفي الدراسي»: إتقانك العام ولكل دفتر وملف، نقاط ضعفك، آخر درجات اختباراتك، ونشاطك آخر 14 يوم وأيامك ورا بعض. وزرار «ابدأ جلسة مذاكرة ذكية» بيجمّع في جلسة واحدة: أسئلة غلطت فيها في آخر اختباراتك (بتتحوّل لبطاقات مراجعة تلقائي)، وبعدها المستحق، وبعدها أضعف ملفاتك. الإتقان بيتحسب من درجات بطاقاتك ونتايج اختباراتك.", "From Study → My study profile: your overall mastery and per notebook and file, your weak points, your latest test scores, and your last 14 days and streak. Start a smart session puts it together in one go: questions you got wrong in your recent tests (they turn into review cards automatically), then what is due, then your weakest files. Mastery comes from your card scores and test results."), emoji = "📊"),
                GuideStep(t("راجع بالصوت", "Review by voice"), t("في أي جلسة مراجعة دوس «🎙️ راجع بالصوت» (بيطلب إذن المايك): كاندي بتقرا السؤال بصوت جوالك، وبتسمعك وإنت بتجاوب، وتدوس «خلصت». بتصحّح وتقرا ردها والإجابة الصح، وتروح للسؤال اللي بعده لوحدها. محتاج تفعّل «الكلمات وإنت بتتكلم» من إعدادات الصوت.", "In any review session tap Voice review (it asks for the microphone): Candy reads the question in your phone's voice, listens while you answer, and you tap Done. She grades, reads her reply and the right answer, and moves on to the next one. You need Live words turned on in the voice settings."), emoji = "🎙️"),
                GuideStep(t("ليلة الامتحان", "Exam night"), t("من المذاكرة ← «ليلة الامتحان»: اختار الدفتر فتشوف النقاط المهمة لكل ملف، وزرار يراجع معاك أضعف 15 بطاقة. وفيه مفتاح «هدوء لحد الصبح» بيوقف كروت الكبسولة لحد 7 الصبح.", "From Study → Exam night: pick the notebook to see the key points of each file, and a button that reviews its weakest 15 cards with you. There is a Quiet until morning switch that stops the capsule's cards until 7 a.m."), emoji = "🌙"),
                GuideStep(t("صوّر صفحة كتاب", "Scan a book page"), t("من المذاكرة ← «صوّر صفحة كتاب»: اختار الدفتر وصوّر الصفحة (أو اختار صورة)، وكاندي تقرا النص وتضيفه مصدر جديد في الدفتر. بعدها اعمل منه بطاقات واختبارات. الصورة بتتبعت لموديل بيشوف الصور ومش بتتخزّن، وفيه حد يومي.", "From Study → Scan a book page: pick the notebook and photograph the page (or pick a picture), and Candy reads the text and adds it as a new source in the notebook. Then make cards and tests from it. The picture goes to a vision model and is not stored, and there is a daily limit."), emoji = "📷"),
        GuideChapter(
            "chat", "💬", t("المحادثة والصور والردود", "Chat, images and replies"), t("الكتابة والمرفقات والصور والردود السريعة", "Typing, attachments, images and quick replies"),
            listOf(
                GuideStep(t("لهجتك وكتابة الشارع", "Your dialect and street writing"), t("كاندي بتفهم الفرانكو (3arabizi) وكتابة الشارع بحروفها المكرّرة واختصاراتها وأخطائها، وبتردّ بالحروف العربية إلا لو طلبت فرانكو. على «تلقائي» بتتبع لهجتك: مصري أو خليجي أو شامي أو مغاربي أو فصحى أو إنجليزي، وترجع للمصري لو مش واضح. تثبّت لغة معينة من الإعدادات ← لغة الرد. وتقدر تسألها عن التاريخ الهجري أو مواعيد الصلاة وتجاوبك من حساب على جوالك. مواعيد الصلاة محتاجة تحفظ مكانك مرة من الإعدادات ← كاندي ← الصلاة والتاريخ الهجري ← «احفظ مكاني الحالي». طريقة حساب الصلاة بتتحدد من بلد جوالك (مثلًا مصر أو السعودية أو تركيا أو باكستان أو أمريكا)، وتقدر تغيّرها من الإعدادات ← كاندي ← الصلاة والتاريخ الهجري، وتضبط يوم التاريخ الهجري لو بلدك معلن يوم مختلف. ولو سافرت لمنطقة وقت بعيدة عن بيتك، مواعيد الصلاة بتقف بدل ما تطلع غلط.", "Candy understands Franco-Arabic (3arabizi) and street writing with stretched letters, shortcuts and typos, and answers in Arabic letters unless you ask for Franco. On Auto she follows your dialect: Egyptian, Gulf, Levantine, Maghrebi, standard Arabic or English, and falls back to Egyptian when unclear. Fix a language in Settings → Reply language. You can ask her for the Hijri date or the prayer times and she answers from a calculation on your phone. Prayer times need your place saved once: Settings → Candy → Prayer times and Hijri date → Save my current place. The prayer method follows the country of your phone (for example Egypt, Saudi Arabia, Turkey, Pakistan or the United States); change it in Settings → Candy → Prayer times and Hijri date, and shift the Hijri day if your country announces a different one. If you travel to a time zone far from your home, prayer times stop instead of being wrong."), emoji = "🗣️"),
                GuideStep(t("اكتب أو اتكلم", "Type or talk"), t("اكتب في الخانة اللي تحت، أو دوس المايك. كاندي بترد بنفس اللغة اللي بتكتب بيها.", "Type in the box at the bottom, or tap the mic. Candy answers in the language you write in."), 0),
                GuideStep(t("المرفقات", "Attachments"), t("دوس + وارفق صورة أو ملف نصي (txt أو md أو csv أو json). الملف الممسوح ضوئيًا (صور) كاندي ما بتقراهوش، وفيه حد يومي للصور.", "Tap + and attach an image or a text file (txt, md, csv, json). A scanned file (just pictures) cannot be read, and there is a daily limit for images."), emoji = "📎"),
                GuideStep(t("اطلب صورة", "Ask for a picture"), t("اطلب من كاندي ترسم أي فكرة. لو فعّلت «حفظ صور كاندي تلقائيًا» بتتحفظ في المعرض، وتقدر تحفظها بإيدك بزرار الحفظ على الصورة.", "Ask Candy to draw any idea. If you turn on saving her images automatically they go to your gallery, and you can also save one with the save button on it."), 7),
                GuideStep(t("الردود السريعة", "Quick replies"), t("تحت آخر رد بتظهر أزرار جاهزة (اشرح أكتر، مثال، تلخيص) تبعت بيها طلب بدوسة. تقفلها من الإعدادات ← المحادثة.", "Under the last reply you get ready buttons (explain more, example, summary) that send a request in one tap. Turn them off in Settings → Chat."), emoji = "⚡"),
                GuideStep(t("المفضلة", "Favorites"), t("دوس علامة الحفظ تحت أي رد من كاندي، وتلاقيه بعد كده في المفضلة.", "Tap the save mark under any reply from Candy and find it later in Favorites."), emoji = "🔖"),
                GuideStep(t("كروت البداية", "Start cards"), t("في الشاشة الفاضية قبل أول رسالة بتظهر كروت (رسم، مذاكرة، كود، أفكار، ترجمة) بتديك بداية جاهزة. شكلها من الإعدادات ← المحادثة.", "On the empty screen before your first message you get cards (draw, study, code, ideas, translate) with a ready start. Their look is in Settings → Chat."), emoji = "🃏"),
                GuideStep(t("أسلوب كاندي", "Candy's style"), t("من الإعدادات ← كاندي: الشخصية، وطول الردود، ولهجة الرد، وتعليمات عامة تراعيها في كل محادثاتك.", "In Settings → Candy: her character, how long replies are, the dialect, and general instructions she follows in all your chats."), emoji = "🎭"),
            ),
            "chat", t("افتح إعدادات المحادثة", "Open chat settings"),
        ),
        GuideChapter(
            "voice", "🎤", t("الصوت: المايك والكلمات اللحظية وHey Candy", "Voice: mic, live words and Hey Candy"), t("اتكلم، شوف كلامك، وخلّي كاندي تقرا الردود", "Talk, see your words, and have Candy read replies"),
            listOf(
                GuideStep(t("المايك", "The mic"), t("دوس المايك واتكلم. الكلمات بتظهر مكتوبة وإنت بتتكلم، من غير ما تستنى لحد ما تخلّص.", "Tap the mic and talk. Your words appear as you speak, without waiting until you finish."), 1),
                GuideStep(t("إرسال وحذف وإيقاف", "Send, delete and pause"), t("وإنت بتسجّل تقدر توقف مؤقتًا، أو تحذف، أو ترسل. التسجيل الواحد بحد 60 ثانية.", "While recording you can pause, delete or send. One recording can be up to 60 seconds."), emoji = "⏸️"),
                GuideStep(t("لو الكلمات ما بتظهرش", "If words do not show"), t("الإعدادات ← الصوت ← «الكلمات وإنت بتتكلم». لو قفلتها، التسجيل بيتحوّل لنص على السيرفر بعد ما تخلّص، من غير ما تشوف الكلمات وقت الكلام.", "Settings → Voice → live words. If you turn it off, the recording is turned into text on the server after you finish, and you do not see words while talking."), emoji = "🔧"),
                GuideStep(t("كاندي تقرا الردود", "Candy reads replies"), t("تقدر تحدد سرعة صوتها، وتخليها تقرا كل رد أول ما يخلص. القراءة التلقائية بتاخد من رصيد الردود الصوتية اليومي.", "You can set her voice speed and have her read every reply as soon as it ends. Automatic reading uses your daily voice-reply allowance."), emoji = "🔊"),
                GuideStep(t("Hey Candy", "Hey Candy"), t("كاندي تسمع في الخلفية على موبايلك نفسه (من غير إنترنت، والصوت ما بيتبعتش لأي حد) وتصحى لما تقول الكلمة. فتح اللوحة من الخلفية محتاج إذن «العرض فوق التطبيقات».", "Candy listens in the background on the phone itself (no internet, and the sound is not sent anywhere) and wakes when you say the word. Opening the panel from the background needs the display over other apps permission."), emoji = "👂"),
                GuideStep(t("لو مش بتسمعك كويس", "If she hears you badly"), t("كلمة التنبيه بتوقف نفسها وقت التسجيل وترجع بعده. لو لسه الصوت واطي جرّب تقفل «الكلمات وإنت بتتكلم» وتستخدم التحويل على السيرفر.", "The wake word stops itself while recording and comes back after. If the sound is still low, turn live words off and use the server conversion."), emoji = "🛠️"),
            ),
            "voice", t("افتح إعدادات الصوت", "Open voice settings"),
        ),
        GuideChapter(
            "capsule", "💊", t("الكبسولة", "The capsule"), t("بطاقة فوق الشات بتذكّرك وتسأل عنك، وإنت اللي بتتحكم فيها", "A card above the chat that reminds you and checks on you, under your control"),
            listOf(
                GuideStep(t("إيه هي الكبسولة", "What is the capsule"), t("البطاقة اللي فوق في الشات بتورّيك كاندي بتعمل إيه: تحييك الصبح، وتسألك سؤال خفيف، وتنبّهك لميعاد قريب.", "The card at the top of the chat shows what Candy is doing: it greets you in the morning, asks a light question and warns you about a close appointment."), 2),
                GuideStep(t("تم وأجّل", "Done and snooze"), t("على تذكير الميعاد: دوس «تم» فترد بكلمة مختلفة كل مرة، أو «أجّل 15 دقيقة» فبيتغير الميعاد في ملاحظتك وفي منبّه الموبايل.", "On an appointment reminder, tap Done and she answers with a different line each time, or Snooze 15 minutes, which changes the time in your note and in the phone alarm."), emoji = "✅"),
                GuideStep(t("متابعة بعد كلامك", "Follow-up after you talk"), t("لما تقول في الشات إن عندك امتحان أو مقابلة أو دكتور، كاندي بتسجّل اسمه واليوم بس (مش كلامك). يومها تتمنالك التوفيق، وبعده بتسألك كان إزاي. محتاجة الذاكرة شغالة.", "When you say in chat that you have an exam, an interview or a doctor, Candy notes only its name and the day (not your words). That day she wishes you luck and afterwards asks how it went. Memory must be on."), emoji = "📅"),
                GuideStep(t("عدّ تنازلي لامتحاناتك", "Countdown to your exams"), t("لو ضفت امتحانات في مخطط المذاكرة، الكبسولة بتقولك مرة في اليوم لما يفضل أسبوع أو أقل: كام يوم فاضل، وكام ساعة مذاكرة باقية النهارده، وفيها زرار يفتح المخطط. ليه مفتاح لوحده في حدود الكبسولة، وبتتبع نفس الحدود (عدد البطاقات والفاصل وساعات الهدوء).", "If you added exams in the study planner, the capsule tells you once a day when a week or less is left: how many days remain and how much study is left today, with a button that opens the planner. It has its own switch in the capsule limits and follows the same limits (cards a day, gap, quiet hours)."), emoji = "⏳"),
                GuideStep(t("مناسبات دينية ووطنية", "Religious and national occasions"), t("في يوم العيد أو أول رمضان أو عاشوراء أو المولد أو (لو جوالك في مصر) عيد وطني زي 6 أكتوبر وشم النسيم، الكبسولة بتقولك مرة في اليوم. وفي باقي البلاد بتظهر المناسبات الإسلامية بس. كله بيتحسب على جوالك من غير نت. التاريخ الهجري تقريبي وممكن يختلف يوم عن إعلان دار الإفتاء، والإجازات الرسمية بتقررها الحكومة كل سنة فده تنبيه بالمناسبة مش وعد بإجازة. ليه مفتاح لوحده في حدود الكبسولة.", "On the day of an Eid, the first of Ramadan, Ashura, the Mawlid or (if your phone is in Egypt) a national day like 6 October and Sham el-Nessim, the capsule tells you once a day. In other countries only the Islamic occasions appear. It is all worked out on your phone with no network. The Hijri date is approximate and can be a day off from the Dar al-Ifta announcement, and official days off are decided by the government each year, so this is a heads-up about the occasion, not a promise of a day off. It has its own switch in the capsule limits."), emoji = "🌙"),
                GuideStep(t("ملخص أسبوعك", "Your week"), t("أرقام آخر 7 أيام: رسايلك وأيامك النشطة ومذاكرتك وبطاقاتك واختباراتك ومواعيدك، وأكتر محادثاتك. تشوفه من الإعدادات ← التطبيق ← «ملخص أسبوعك» وتشاركه كصورة بتتعمل على جوالك. وتقدر تخلّي الكبسولة تفكّرك بيه يوم في الأسبوع تختاره (مقفول لحد ما تفتحه من حدود الكبسولة). مفيش نص رسايل فيه، بس أعداد وعناوين.", "The numbers of the last 7 days: your messages, active days, study time, cards, tests and plans, and your busiest chats. See it in Settings → App → Your week and share it as a picture made on your phone. You can also have the capsule remind you on a day you pick (off until you turn it on in the capsule limits). It holds no message text, only counts and titles."), emoji = "📊"),
                GuideStep(t("اختصارات اللمس", "Touch shortcuts"), t("المس الكبسولة وهي هادية فتفتح بطاقة فيها: اسألني بالصوت، شوفي شاشتي، محادثة جديدة، ملاحظاتي، ذاكرتي.", "Touch the capsule while it is quiet and a card opens with: ask by voice, look at my screen, new chat, my notes, my memory."), emoji = "👆"),
                GuideStep(t("حدودها بإيدك", "Its limits are yours"), t("الإعدادات ← الكبسولة ← حدود الكبسولة: حد أقصى للبطاقات في اليوم، وفاصل بينها، وساعات هدوء، وسكوت يوم كامل لو قفلتها كذا مرة ورا بعض، وقفل أي نوع لوحده. كلها مقفولة لحد ما تفتحها.", "Settings → Capsule → capsule limits: a daily maximum, a gap between cards, quiet hours, a full day of silence after closing it several times in a row, and switching any type off. All are off until you turn them on."), emoji = "🎚️"),
                GuideStep(t("مناسباتك وأسئلتك", "Your occasions and questions"), t("ضيف مناسبة بتاريخ ورسالة (كل سنة أو مرة)، أو سؤال خاص بتختار وقته (صبح أو ضهر أو مغرب) وتحته زرارين: أيوه ولسه.", "Add an occasion with a date and a message (yearly or once), or your own question at a time you choose (morning, noon or evening) with two buttons: yes and not yet."), emoji = "🎂"),
                GuideStep(t("حاجات صغيرة", "Little things"), t("مؤقت بيعدّ تنازليًا في الكبسولة، ومشغّل صوتي مصغّر للرسائل الصوتية، واهتزاز خفيف (مقفول افتراضيًا)، ولون النقطة بيتغير حسب الوقت.", "A countdown timer in the capsule, a mini audio player for voice messages, a light vibration (off by default), and a dot colour that changes with the time of day."), emoji = "✨"),
            ),
            "capsule", t("افتح إعدادات الكبسولة", "Open capsule settings"),
        ),
        GuideChapter(
            "see", "👁️", t("كاندي تشوف شاشتك", "Candy sees your screen"), t("Circle to Search وشوفي شاشتي وكاندي العايمة", "Circle to Search, look at my screen and floating Candy"),
            listOf(
                GuideStep(t("Circle to Search", "Circle to Search"), t("ارسم دايرة حوالين أي حاجة على شاشتك واسأل كاندي عنها. بتشتغل بالضغطة الطويلة على الهوم أو الباور، حسب إعدادات موبايلك.", "Draw a circle around anything on your screen and ask Candy about it. It works with a long press on Home or Power, depending on your phone settings."), 3),
                GuideStep(t("الإعداد المطلوب", "The setup it needs"), t("لازم خيار «استخدام لقطة الشاشة» يكون شغّال في إعدادات المساعد الرقمي في موبايلك، وإلا هيفتح لوح السؤال العادي.", "The option to use the screenshot must be on in your phone digital assistant settings, otherwise the normal question panel opens."), emoji = "⚙️"),
                GuideStep(t("شوفي شاشتي", "Look at my screen"), t("من الكبسولة: المسها ← شوفي شاشتي. التطبيق يتنحّى، وكاندي تاخد لقطة للشاشة اللي وراه وتفتح اللوحة والصورة مرفقة. محتاجة خدمة الوصول.", "From the capsule: touch it → Look at my screen. The app steps aside, Candy takes a shot of the screen behind it and opens the panel with the picture attached. It needs the accessibility service."), emoji = "📸"),
                GuideStep(t("كاندي العايمة", "Floating Candy"), t("بتطل من حافة الشاشة فوق أي تطبيق. دوس عليها تسألها، واسحبها تحركها، وزقها في الحافة تخبّيها، وضغطة مطوّلة تفتح التطبيق.", "She peeks from the edge of the screen over any app. Tap to ask her, drag to move her, push her into the edge to hide her, and long press to open the app."), emoji = "🧚"),
                GuideStep(t("شكلها وهي مخبّية", "Her hidden look"), t("تختار الشكل اللي يظهر على الحافة لما تخبّيها. وجهها بيتغير حسب كلامك معاها: بيزعل لو غبت 3 أيام، وبيفرح لما تتكلم.", "You pick the shape on the edge when she is hidden. Her face changes with how you talk to her: sad if you are away 3 days, happy when you talk."), emoji = "🙂"),
                GuideStep(t("اسأل واتكلم", "Ask and talk"), t("اتكلم أو اكتب عن اللي على الشاشة. اللقطة اللي بتبعتها بتفضل في المحادثة، وتقدر تمسحها من القايمة.", "Talk or type about what is on screen. The picture you send stays in the chat, and you can delete the chat from the menu."), emoji = "🗣️"),
            ),
            "phone", t("افتح كاندي على الموبايل", "Open Candy on your phone"),
        ),
        GuideChapter(
            "agent", "🤖", t("الوكيلة والتحكم بالشاشة", "The agent and screen control"), t("كاندي تفتح تطبيقات وتضغط وتكتب بدالك، بموافقتك", "Candy opens apps, taps and types for you, with your approval"),
            listOf(
                GuideStep(t("إيه هي", "What it is"), t("كاندي تقدر تشوف الشاشة وتضغط وتكتب بدالك لما تطلب منها، وبعد موافقتك. تقدر توقفها في أي وقت بزرار إيقاف.", "Candy can see the screen, tap and type for you when you ask, after your approval. You can stop her any time with the stop button."), emoji = "🤖"),
                GuideStep(t("الأمان", "Safety"), t("كل مرة بتسألك قبل ما تبدأ، وبتأكّد معاك أي خطوة حساسة (إرسال، دفع، شراء، حذف). وزرار إيقاف ظاهر طول ما هي شغّالة.", "Each time she asks before starting and confirms any sensitive step with you (send, pay, buy, delete). A stop button is visible while she works."), emoji = "🛡️"),
                GuideStep(t("التفعيل", "Turning it on"), t("من إعدادات الوصول في موبايلك. على أندرويد 13 وأحدث لو الخيار رمادي: معلومات التطبيق ← ⋮ فوق ← السماح بالإعدادات المقيّدة، وبعدها فعّله.", "From your phone accessibility settings. On Android 13 and later, if the option is grey: App info → ⋮ at the top → allow restricted settings, then turn it on."), emoji = "🔑"),
                GuideStep(t("من غير تأكيد", "Without a confirmation card"), t("تقدر تحدد أنواع من الأوامر تتنفذ على طول من غير كارت تأكيد. الخطوات الحساسة جوه التحكم في الشاشة بتسأل دايمًا.", "You can choose types of commands that run straight away without a confirmation card. Sensitive steps inside screen control always ask."), emoji = "⚡"),
                GuideStep(t("إشعار كاندي على شاشتك", "The notification"), t("أندرويد بيطلب إشعار «كاندي على شاشتك» طول ما كاندي العايمة شغّالة. تقدر تخفيه من إعدادات قناة الإشعار.", "Android requires a notification while floating Candy is on. You can hide it from the notification channel settings."), emoji = "🔔"),
            ),
            "phone", t("افتح كاندي على الموبايل", "Open Candy on your phone"),
        ),
        GuideChapter(
            "memory", "🧠", t("الذاكرة والأحداث", "Memory and events"), t("إيه اللي كاندي فاكراه عنك، وإزاي تتحكم فيه", "What Candy remembers about you, and how to control it"),
            listOf(
                GuideStep(t("كاندي بتفتكر إيه", "What she remembers"), t("بتفتكر اللي تطلب منها تفتكره، أو معلومات مفيدة واضحة زي اسمك واهتماماتك.", "She remembers what you ask her to, or clear useful facts such as your name and interests."), 4),
                GuideStep(t("ضيف وامسح", "Add and delete"), t("افتح الذاكرة، وضيف حاجة تفتكرها كاندي، أو امسح أي حاجة، أو اقفل الذاكرة كلها.", "Open memory, add something for Candy to remember, delete anything, or turn memory off entirely."), emoji = "✏️"),
                GuideStep(t("الأحداث", "Events"), t("لما تقول موعد في الشات بيتسجّل اسمه واليوم والساعة بس، ويتمسح لو مسحت الذاكرة. تقدر تشوفهم وتمسح أي حدث من شاشة الأحداث في حدود الكبسولة.", "When you mention an appointment in chat only its name, day and hour are noted, and they are deleted if you clear memory. You can see them and delete any from the events screen in the capsule limits."), emoji = "📅"),
                GuideStep(t("بلاش أفتح الموضوع ده", "Do not bring this up"), t("على بطاقة المتابعة دوس «بلاش أفتح الموضوع ده» وكاندي تمسح الحدث وما تتكلمش فيه تاني.", "On a follow-up card tap Do not bring this up and Candy deletes the event and never mentions it again."), emoji = "🚫"),
                GuideStep(t("في المساحات المشتركة", "In shared spaces"), t("الذاكرة والأحداث بتتوقف في المحادثات المشتركة، وكاندي بترد للكل ومبتستخدمش ذاكرتك الشخصية هناك.", "Memory and events stop in shared chats, and Candy answers for everyone without using your personal memory there."), emoji = "👥"),
                GuideStep(t("الخصوصية", "Privacy"), t("الإعدادات ← التطبيق ← الخصوصية بتشرح إيه اللي بيتخزّن وبيتبعت وإزاي تمسحه.", "Settings → App → Privacy explains what is stored, what is sent and how to delete it."), emoji = "🔒"),
            ),
            "memory", t("افتح الذاكرة", "Open memory"),
        ),
        GuideChapter(
            "notella", "📓", t("Notella: دفاترك ومصادرك", "Notella: your notebooks and sources"), t("خلّي كاندي تجاوب من ملفاتك أنت", "Make Candy answer from your own files"),
            listOf(
                GuideStep(t("الفكرة", "The idea"), t("اعمل دفتر وحط فيه ملفاتك، وكاندي هتجاوب من مصادرك بس.", "Make a notebook, put your files in it, and Candy answers from your sources only."), 5),
                GuideStep(t("ضيف مصادر", "Add sources"), t("ضيف ملف أو الصق نص. فيه حد أقصى لعدد المصادر في الدفتر الواحد.", "Add a file or paste text. There is a maximum number of sources in one notebook."), emoji = "📄"),
                GuideStep(t("اسأل من مصادرك", "Ask from your sources"), t("اسأل جوه الدفتر، وكاندي بتبحث في مصادرك وتجاوب منها.", "Ask inside the notebook and Candy searches your sources and answers from them."), emoji = "🔎"),
                GuideStep(t("ملفات مش بتتقرا", "Files that cannot be read"), t("لو الملف صور أو ممسوح ضوئيًا مفيش نص فيه تتقراه، فكاندي هتقولك إنها ما لقيتش نص.", "If a file is only pictures or scanned there is no text to read, and Candy tells you she found no text."), emoji = "⚠️"),
                GuideStep(t("شارك دفترك", "Share your notebook"), t("شاركه مع أصحابك بدور: مالك، أو محرر، أو مشاهد. الأعضاء بيشوفوا كل المصادر والمحادثات، وكاندي بترد للكل.", "Share it with friends in a role: owner, editor or viewer. Members see all sources and chats, and Candy answers for everyone."), emoji = "👥"),
                GuideStep(t("الحذف", "Deleting"), t("حذف الدفتر بيمسح مصادره ومحادثاته كمان.", "Deleting a notebook also deletes its sources and chats."), emoji = "🗑️"),
            ),
            "notella", t("افتح Notella", "Open Notella"),
        ),
        GuideChapter(
            "study", "🎓", t("اختبريني: اختبارات من ملفاتك", "Test me: exams from your files"), t("كاندي تعملك اختبار من دفتر في Notella وتصحّحه", "Candy makes an exam from a Notella notebook and grades it"),
            listOf(
                GuideStep(t("إيه هو", "What it is"), t("جوه أي دفتر في Notella دوس أيقونة الطاقية 🎓 فوق، وتفتح المذاكرة: اختار «اختبريني» وكاندي تعملك اختبار من ملفاتك. ومن شاشة Notella الرئيسية نفس الأيقونة بتفتح المذاكرة وقايمة اختباراتك.", "Inside any Notella notebook tap the graduation cap 🎓 at the top to open Study: choose Test me and Candy makes an exam from your files. On the main Notella screen the same icon opens Study and your exams list."), emoji = "🎓"),
                GuideStep(t("جهّز الاختبار", "Set up the exam"), t("اختار الملفات (كل ملف زي فصل)، وأنواع الأسئلة: اختيار من متعدد، صح أو خطأ، إكمال الفراغ، مصطلح، ترتيب خطوات، إكمال جدول، تعريف، مقارنة، تعليل. وبعدها الصعوبة، والوقت لو عايز، ودرجة كل نوع. وتوزيع الأسئلة على الملفات تلقائي، أو إنت تحدد كام سؤال لكل ملف (لحد 30).", "Pick the files (each file is like a chapter) and the question types: multiple choice, true or false, fill the blank, term, order the steps, complete a table, definition, compare, explain why. Then the difficulty, the time if you want one, and the points per type. Questions are spread over the files automatically, or you choose how many questions per file (up to 30)."), emoji = "⚙️"),
                GuideStep(t("كاندي بتعمل الأسئلة", "Candy makes the questions"), t("بتاخد دقيقة أو أكتر. الأسئلة بتتوزع على ملفاتك بنسبة حجمها، وكل سؤال من مقطع في ملفاتك. وفيه حد يومي لعدد الاختبارات.", "It takes a minute or more. Questions are spread over your files by their size, and each question comes from a passage in your files. There is a daily limit on exams."), emoji = "⏳"),
                GuideStep(t("الأسئلة جاهزة", "The questions are ready"), t("قبل ما تبدأ تشوف قايمة الأسئلة بأنواعها، وتغيّر درجة أي سؤال لوحده لو عايز. بعدين دوس ابدأ.", "Before you start you see the list of questions with their types, and you can change the points of any single question. Then tap Start."), emoji = "📋"),
                GuideStep(t("وإنت بتحل", "While you answer"), t("سؤال سؤال، والأرقام فوق بتورّيك اللي اتحل. التصحيح والإجابات مبتظهرش غير بعد ما تسلّم، والإجابات الصح أصلًا مبتتبعتش لموبايلك قبل كده.", "One question at a time, and the numbers on top show what is answered. Corrections and answers appear only after you hand in, and the right answers are not even sent to your phone before that."), emoji = "✍️"),
                GuideStep(t("لو الوقت خلص", "If time runs out"), t("الاختبار بيقف مش بيتسلّم لوحده. كاندي بتقترح وقت إضافي من اللي لسه ما اتحلش وسرعتك، ممكن مرتين، أو تسلّم.", "The exam pauses instead of handing in by itself. Candy proposes extra time from what is left and your pace, up to twice, or you can hand in."), emoji = "⏱️"),
                GuideStep(t("التقرير", "The report"), t("الدرجة النهائية، وعدد الصح والجزئي والخطأ والمتروك، وأداءك حسب الملف وحسب نوع السؤال. دوس أي سؤال تشوف الإجابة الصح وليه. وأسئلة التعريف بتتصحح بالمعنى وفيها درجات جزئية.", "The final score, how many were right, partial, wrong and blank, and your result by file and by question type. Tap any question to see the right answer and why. Definition questions are graded by meaning, with partial points."), emoji = "📊"),
                GuideStep(t("اختبار من أخطائك", "An exam from your mistakes"), t("من التقرير (أو من قايمة اختباراتك) دوس «اختبار من أخطائي». كاندي بتاخد الأسئلة اللي غلطت فيها أو سبتها، وتعمل أسئلة جديدة من نفس مقاطع ملفاتك وبنفس الأنواع بتقيس نفس الأفكار، من غير ما تعيد الأسئلة القديمة.", "From the report (or from your exams list) tap Exam from my mistakes. Candy takes the questions you got wrong or left, and makes new questions from the same passages of your files and of the same types, testing the same ideas without repeating the old questions."), emoji = "🎯"),
                GuideStep(t("حاول تاني", "Try again"), t("من التقرير تقدر تعيد نفس الأسئلة أو تعمل اختبار جديد. وكل اختباراتك ونتايجها محفوظة مع حسابك في قايمة اختباراتك.", "From the report you can retry the same questions or make a new exam. All your exams and results are saved with your account in your exams list."), emoji = "🔁"),
            ),
            "study", t("افتح اختبريني", "Open Test me"),
        ),
        GuideChapter(
            "review", "📚", t("مراجعة محاضرتي مع الدكتورة أو الأستاذة", "Revise my lecture with your doctor or teacher"), t("بطاقات ونقاط مهمة وجدول مراجعة بيتعلم منك", "Cards, key points and a review schedule that learns from you"),
            listOf(
                GuideStep(t("إيه هي", "What it is"), t("كاندي تقرا ملفاتك في Notella وتعمل منها نقاط مهمة وبطاقات (سؤال وإجابة)، وبعدها تراجع معاك كل يوم زي دكتورة أو أستاذة بتسألك. تفتحها من أيقونة الطاقية 🎓 ← مراجعة محاضرتي.", "Candy reads your Notella files and makes key points and cards (question and answer) from them, then reviews with you every day like a doctor or teacher asking you questions. Open it with the graduation cap 🎓 → Revise my lecture."), emoji = "📚"),
                GuideStep(t("اختار مرحلتك", "Choose your level"), t("جامعي فكاندي تبقى «الدكتورة» (دقيقة ومختصرة)، أو مدرسي فتبقى «الأستاذة» (بسيطة ومشجعة). وتقدر تكتب الكلية والسنة أو الصف. وتغيّرهم في أي وقت.", "University and Candy becomes your Doctor (precise and brief), or school and she becomes your Teacher (simple and encouraging). You can add your faculty and year or your grade, and change them any time."), emoji = "👩‍🏫"),
                GuideStep(t("ابنِ البطاقات", "Build the cards"), t("من أي دفتر دوس «ابنِ البطاقات». كاندي بتقرا الملفات وتعمل البطاقات والنقاط المهمة، وبتاخد دقيقة أو أكتر. الملف بيتبني مرة واحدة، ولما تضيف ملفات جديدة دوس «ملفات جديدة». وفيه حد يومي لعدد الملفات.", "From any notebook tap Build the cards. Candy reads the files and makes the cards and key points, which takes a minute or more. A file is built once, and when you add new files tap New files. There is a daily limit on files."), emoji = "🛠️"),
                GuideStep(t("المراجعة مع المدرسة", "Reviewing with your teacher"), t("هي بتسألك، وإنت بتكتب إجابتك أو تقول «مش عارف». بتصحّح بالمعنى مش بالحرف، وتردّ عليك بأسلوبها، وتورّيك الإجابة النموذجية والشرح. وأي بطاقة غلطت فيها بترجعلك في نفس المراجعة.", "She asks, and you type your answer or say I don't know. She grades by meaning, not by words, replies in her own style, and shows you the model answer and the explanation. Any card you miss comes back in the same review."), emoji = "🗣️"),
                GuideStep(t("الجدول بيتعلم منك", "A schedule that learns"), t("اللي بتجاوبه صح بيتأجل (بكره، وبعده بكام يوم، ويزيد). والغلط بيرجع بعد شوية. والبطاقة اللي بتنساها كتير بتتراجع أقرب، وبتظهرلك كـ «بتنساها كتير».", "What you answer right is postponed (tomorrow, then a few days, and growing). A miss comes back soon. A card you forget often is reviewed sooner and shows as you keep forgetting it."), emoji = "🧠"),
                GuideStep(t("مراجعة اليوم", "Today's review"), t("في أول شاشة المراجعة بتشوف كام بطاقة مستحقة النهارده وكام جديدة، وتبدأ المراجعة بدوسة. بتبدأ بالمستحقة، وبعدها الجديدة.", "On the first review screen you see how many cards are due today and how many are new, and start with one tap. Due cards come first, then new ones."), emoji = "📆"),
                GuideStep(t("تقدمك", "Your progress"), t("افتح الدفتر تشوف شريط الإتقان (متقنة، بتراجعها، بتتعلمها، جديدة)، وعدد مراجعاتك في آخر 7 أيام، والبطاقات اللي بتنساها كتير.", "Open a notebook to see the mastery bar (mastered, reviewing, learning, new), your reviews in the last 7 days and the cards you keep forgetting."), emoji = "📈"),
                GuideStep(t("النقاط المهمة والبطاقات", "Key points and cards"), t("من الدفتر تقدر تقرا النقاط المهمة لكل ملف، وتتصفح كل البطاقات وتقلبها تشوف الإجابة، وكل بطاقة عليها مستواها.", "From a notebook you can read the key points of each file and browse all the cards, flipping them to see the answer, each with its level."), emoji = "🗂️"),
            ),
            "study", t("افتح المذاكرة", "Open Study"),
        ),
        GuideChapter(
            "planner", "🗓️", t("مخطط المذاكرة", "Study planner"), t("موادك وامتحاناتك وخطة لكل يوم", "Your subjects, exams and a plan for every day"),
            listOf(
                GuideStep(t("ويدجت الشاشة الرئيسية", "Home-screen widget"), t("ضيف ويدجت «مخطط المذاكرة» من ويدجتات الشاشة الرئيسية: بيوريك أقرب امتحانين وكام باقي عليك النهارده، وعدّاد الأيام بيتحسب على جوالك. دوس عليه يفتح المخطط. بيتحدّث تقريبًا كل نص ساعة ولما تفتح المخطط.", "Add the Study planner widget from the home-screen widgets: it shows your two nearest exams and what is left today, with the day count worked out on your phone. Tap it to open the planner. It updates about every half hour and when you open the planner."), emoji = "🧩"),
                GuideStep(t("إيه هو", "What it is"), t("من المذاكرة ← «مخطط المذاكرة». بتكتب موادك وميعاد كل امتحان، وكاندي تعملك خطة لكل يوم وتعيد ترتيبها لو فاتك يوم. الحساب عادي في السيرفر، من غير موديل.", "From Study → Study planner. You add your subjects and the date of each exam, and Candy builds a plan for every day and re-plans if you miss one. It is plain arithmetic on the server, with no model."), emoji = "🗓️"),
                GuideStep(t("ضيف مادة", "Add a subject"), t("اكتب اسمها، واختار ميعاد الامتحان بأزرار (±يوم و±أسبوع)، وحدد محتاجة كام ساعة مذاكرة (خفيفة 4 أو متوسطة 8 أو تقيلة 14، أو بالزراير). الميعاد لازم يكون بعد النهارده، وتقدر تضيف لحد 12 مادة. دوس على أي مادة تعدّلها أو تحذفها.", "Type its name, pick the exam date with the buttons (±1 day and ±1 week), and set how many study hours it needs (light 4, medium 8, heavy 14, or with the buttons). The date must be after today, and you can add up to 12 subjects. Tap a subject to edit or delete it."), emoji = "➕"),
                GuideStep(t("وقتك", "Your time"), t("حدد كام ساعة بتذاكر كل يوم، واختار أيام الراحة اللي مفيهاش مذاكرة. أي تغيير هنا بيعيد حساب النهارده والأيام الجاية.", "Set how many hours you study a day and pick the rest days with no study. Any change here recalculates today and the coming days."), emoji = "⏱️"),
                GuideStep(t("خطة النهارده", "Today's plan"), t("بتشوف مهام النهارده بالمادة والدقايق. علّم على كل مهمة لما تخلّصها، والدقايق دي بتتحسب من ساعات المادة وبتظهر في شريط تقدمها.", "You see today's tasks by subject and minutes. Tick each task when you finish it; those minutes count against the subject's hours and show in its progress bar."), emoji = "✅"),
                GuideStep(t("اللي بيفوتك", "What you miss"), t("أي مذاكرة ما علّمتش عليها بتتوزّع على الأيام الجاية، وبتظهر لك رسالة بالكمية. وتحت النهارده بتشوف الـ 7 أيام الجاية.", "Any study you did not tick is spread over the coming days, and a message tells you how much. Under today you see the next 7 days."), emoji = "🔁"),
                GuideStep(t("تحذير «مش هتلحق»", "The \"not enough time\" warning"), t("لو الوقت مش كفاية قبل امتحان مادة، بيظهر الناقص بالظبط. زوّد ساعات اليوم، أو قلّل ساعات المادة، أو شيل يوم راحة.", "If there is not enough time before a subject's exam, the missing amount is shown. Add daily hours, lower the subject's hours or drop a rest day."), emoji = "⚠️"),
                GuideStep(t("اربطها بدفتر", "Link a notebook"), t("لو ربطت المادة بدفتر عليه بطاقات مراجعة وبتنسى كتير منها، كاندي بتزوّد وقت المادة حوالي 15%. والكبسولة بتعدّ لك الأيام للامتحان لما يبقى أسبوع أو أقل.", "If you link a subject to a notebook with review cards and you keep forgetting many of them, Candy gives the subject about 15% more time. The capsule counts the days down when an exam is a week away or less."), emoji = "🔗"),
            ),
            "plan", t("افتح المخطط", "Open the planner"),
        ),
        GuideChapter(
            "tools", "🧰", t("شوقر نوت وكود جار والأعمال والمفضلة", "SugarNote, Code Jar, Artifacts and Favorites"), t("الأدوات اللي جنب المحادثات", "The tools next to your chats"),
            listOf(
                GuideStep(t("شوقر نوت", "SugarNote"), t("ملاحظات سريعة: دوس + أو قول لكاندي سجّلي ملاحظة. تقدر تحط تذكير، ولو الملاحظة فيها ميعاد كاندي بتسألك تفكّرك إمتى. وفيه ودجت للشاشة الرئيسية.", "Quick notes: tap + or tell Candy to note something. You can add a reminder, and if a note mentions a time Candy asks when to remind you. There is also a home screen widget."), 5),
                GuideStep(t("كود جار", "Code Jar"), t("اطلب من كاندي مشروع كود بأكتر من ملف (بوت، API، موقع بملفات) وتلاقيه في برطمان، بنسخه والفروق بين كل نسخة والتانية.", "Ask Candy for a code project with several files (a bot, an API, a website) and find it in a jar, with its versions and the differences between them."), emoji = "🫙"),
                GuideStep(t("الأعمال", "Artifacts"), t("اطلب صفحة أو لعبة أو أداة أو رسمة أو كود وتلاقيها في الأعمال، بكل نسخها.", "Ask for a page, a game, a tool, a drawing or code and find it in Artifacts with all its versions."), emoji = "🌿"),
                GuideStep(t("المفضلة", "Favorites"), t("الردود اللي حفظتها بعلامة الحفظ بتتجمع هنا، وحذفها من هنا ما بيمسحش المحادثة.", "Replies you saved with the save mark are collected here, and removing one does not delete the chat."), emoji = "🔖"),
            ),
            "sugar", t("افتح شوقر نوت", "Open SugarNote"),
        ),
        GuideChapter(
            "projects", "📁", t("المشاريع", "Projects"), t("لمّ محادثاتك وادّيها تعليمات واحدة", "Group your chats and give them one set of instructions"),
            listOf(
                GuideStep(t("اعمل مشروع", "Make a project"), t("اعمل مشروع وحط فيه محادثاتك.", "Make a project and put your chats in it."), emoji = "📁"),
                GuideStep(t("انقل محادثة لمشروع", "Move a chat to a project"), t("في قايمة المحادثات: ضغطة مطوّلة على محادثة ← نقل لمشروع. وفي نفس القايمة: تثبيت، تصدير، مشاركة نسخة، إعادة تسمية، حذف.", "In the chat list: long press a chat → Move to project. The same menu has pin, export, share a copy, rename and delete."), emoji = "↪️"),
                GuideStep(t("تعليمات المشروع", "Project instructions"), t("اكتب تعليمات تتطبق على كل محادثات المشروع، مثلًا: ردّي دايمًا بالإنجليزي، أو أنا بذاكر لامتحان.", "Write instructions that apply to all chats in the project, for example: always answer in English, or I am studying for an exam."), emoji = "📝"),
                GuideStep(t("شارك المشروع", "Share the project"), t("الأعضاء بيشوفوا كل محادثات المشروع القديمة والجديدة، وكاندي بترد للكل ومبتستخدمش ذاكرتك الشخصية هناك.", "Members see all the project chats, old and new, and Candy answers for everyone without using your personal memory."), emoji = "👥"),
                GuideStep(t("الحذف", "Deleting"), t("المشروع بيتحذف، لكن محادثاته بتفضل موجودة.", "A project is deleted, but its chats stay."), emoji = "🗑️"),
            ),
            "projects", t("افتح المشاريع", "Open Projects"),
        ),
        GuideChapter(
            "friends", "🧑‍🤝‍🧑", t("الأصدقاء والحالة والمساحات المشتركة", "Friends, status and shared spaces"), t("شوف أصحابك وشاركهم مشاريعك ودفاترك", "See your friends and share projects and notebooks"),
            listOf(
                GuideStep(t("كاندي في المساحة المشتركة", "Candy in a shared space"), t("في المحادثات المشتركة كاندي بتسمع كلام الكل وبترد لما تناديها (@كاندي) أو حد يسأل سؤال واضح أو يطلب منها حاجة. دوس «لخّصي النقاش» أو «وزّعي المهام» فوق خانة الكتابة. صاحب المساحة بيختار الوضع من الأعضاء: هادية (لما تتنادي بس)، متوسطة (الافتراضي)، أو نشطة (ممكن تدخل من نفسها). والرسايل اللي كاندي سكتت عليها مش بتتحسب على حد الرسايل اليومي. مفيش ذاكرتك الشخصية هناك.", "In shared chats Candy listens to everyone and answers when she is called (@Candy), asked a clear question or asked for something. Tap Summarize or Split the tasks above the message box. The owner picks the mode from the members: Quiet (only when called), Medium (the default) or Active (she may step in on her own). Messages Candy stayed quiet on do not count against the daily message limit. Your personal memory is not used there."), emoji = "👥"),
                GuideStep(t("الأصدقاء", "Friends"), t("الأصدقاء والحالة بتشتغل مع حساب Google بس، عشان يبقى ليك هوية ثابتة. اربط حسابك الأول لو لسه.", "Friends and status work with a Google account only, so you have a stable identity. Link your account first if you have not."), 6),
                GuideStep(t("ضيف صاحب", "Add a friend"), t("ضيف حد باسم المستخدم، أو بكود QR. أي حد يمسح الكود بتاعك بيبقى صديقك فورًا، فلو اتسرّب غيّره.", "Add someone by username or by QR code. Anyone who scans your code becomes your friend at once, so change it if it leaks."), emoji = "➕"),
                GuideStep(t("الحالة", "Status"), t("اختار لكل تطبيق إيه اللي يظهر لأصحابك. الحالة التلقائية بتشوف التطبيق المفتوح بخدمة الوصول وبتبعت التسمية بس، واسم أي تطبيق مخبّيه عمره ما بيطلع من موبايلك.", "Choose per app what your friends see. Automatic status sees the open app through the accessibility service and sends only the label; the name of any app you hide never leaves your phone."), emoji = "🟢"),
                GuideStep(t("مين يشوف حالتك", "Who sees your status"), t("اختار الأصدقاء من قايمة الأصدقاء: ⋮ ← يشوف حالتي. وتقدر تقفل ظهورك في البحث بالـ username.", "Choose friends from the friends list: ⋮ → can see my status. You can also stay out of username search."), emoji = "👁️"),
                GuideStep(t("المساحات المشتركة", "Shared spaces"), t("شارك مشروع أو دفتر مع أصحابك بأدوار: مالك، ومحرر (بيدردش مع كاندي ويضيف مصادر ومحادثات)، ومشاهد (بيقرا بس).", "Share a project or notebook with friends in roles: owner, editor (chats with Candy and adds sources and chats) and viewer (reads only)."), emoji = "👥"),
                GuideStep(t("الحظر", "Blocking"), t("لو حاظر حد لازم تفك الحظر الأول قبل ما تتعامل معاه تاني.", "If you blocked someone you must unblock them before dealing with them again."), emoji = "⛔"),
            ),
            "friends", t("افتح الأصدقاء", "Open friends"),
        ),
        GuideChapter(
            "share", "📤", t("المشاركة والتصدير", "Sharing and export"), t("ابعت نسخة من محادثة لصاحبك أو صدّرها", "Send a copy of a chat to a friend, or export it"),
            listOf(
                GuideStep(t("شارك محادثة بكود", "Share a chat with a code"), t("بتتاخد نسخة من المحادثة دلوقتي. اللي يفتح الكود بيحفظها في حسابه ويكمّل عليها لوحده، ومحادثتك ما بتتأثرش.", "A copy of the chat is taken now. Whoever opens the code saves it in their account and continues on their own, and your chat is not affected."), 7),
                GuideStep(t("لحد رسالة معينة", "Up to a message"), t("تقدر تشارك المحادثة لحد رسالة معينة بس، وباقيها يفضل خاص بيك.", "You can share the chat only up to a certain message, and the rest stays private."), emoji = "✂️"),
                GuideStep(t("استقبال محادثة", "Receiving a chat"), t("من القايمة الجانبية دوس زرار استقبال محادثة، والصق الكود اللي وصلك.", "From the side menu tap receive a chat and paste the code you got."), emoji = "📥"),
                GuideStep(t("حدود", "Limits"), t("عندك 20 كود شغّالين بحد أقصى، والكود ممكن يتلغى أو تنتهي صلاحيته. المرفقات الكبيرة جدًا ما بتتشاركش.", "You can have at most 20 live codes, and a code can be cancelled or expire. Very large attachments cannot be shared."), emoji = "📏"),
                GuideStep(t("التصدير", "Export"), t("في قايمة المحادثات: ضغطة مطوّلة ← تصدير، وتختار ملف PDF أو ملف نصي.", "In the chat list: long press a chat → Export, then pick a PDF or a text file."), emoji = "💾"),
            ),
            null, null,
        ),
        GuideChapter(
            "look", "🎨", t("المظهر والملابس والستايلات", "Appearance, outfits and styles"), t("خلّي كاندي على ذوقك", "Make Candy yours"),
            listOf(
                GuideStep(t("أيقونة التطبيق", "App icon"), t("من الإعدادات ← المظهر ← «أيقونة التطبيق» اختار شكل الأيقونة على الشاشة الرئيسية من 9 صور. بتتغيّر بعد ثواني، وممكن التطبيق يتقفل مرة على بعض الأجهزة. لو الشاشة الرئيسية ما اتغيّرتش اقفل التطبيق وافتحه تاني.", "In Settings → Appearance → App icon pick how the icon looks on the home screen from 9 pictures. It changes after a few seconds, and on some phones the app closes once. If the home screen does not change, close the app and open it again."), emoji = "🖼️"),
                GuideStep(t("الثيم", "Theme"), t("تلقائي أو فاتح أو غامق، وبيتغير فورًا من غير ما التطبيق يتقفل.", "Auto, light or dark, and it changes at once without closing the app."), 8),
                GuideStep(t("الألوان", "Colours"), t("كاندي أو ماتشا أو سكاي. كل ثيم له نسخة فاتحة وغامقة.", "Candy, Matcha or Sky. Each theme has a light and a dark side."), emoji = "🌈"),
                GuideStep(t("شكل الواجهة", "Interface look"), t("سادة (الافتراضي) أو زجاجي بأشكال: Frosted وLiquid وTinted وSmoked وAurora. بيتطبق على التطبيق كله. الزجاج أثقل على الموبايل، فلو حسيت بتقطيع ارجع لسادة.", "Solid (the default) or glass in several looks: Frosted, Liquid, Tinted, Smoked and Aurora. It applies to the whole app. Glass is heavier on the phone, so go back to Solid if it feels slow."), emoji = "🪟"),
                GuideStep(t("الخط والحجم", "Font and size"), t("غيّر الخط وحجم الكلام، وبيتغير فورًا في التطبيق كله.", "Change the font and text size; it changes at once across the whole app."), emoji = "🔤"),
                GuideStep(t("ملابس كاندي", "Candy's outfits"), t("شوفها كاملة وغيّر لبسها من الإعدادات ← كاندي.", "See her in full and change her outfit from Settings → Candy."), emoji = "👗"),
                GuideStep(t("حركتها", "Her movement"), t("بعد وقت من غير لمس بتنعس وتنام في الشات. ولو الحركة بتشتتك فيه «كاندي الهادية» من غير رمش وتثاؤب وحركة وهي ساكتة.", "After a while without touch she gets sleepy and dozes in the chat. If movement distracts you there is calm Candy with no blinking, yawning or idle motion."), emoji = "😴"),
                GuideStep(t("اللغة", "Language"), t("لغة التطبيق من الإعدادات ← المظهر، وكاندي بترد بنفس اللغة اللي بتكتب بيها.", "The app language is in Settings → Appearance, and Candy answers in the language you write in."), emoji = "🌐"),
            ),
            "look", t("افتح المظهر", "Open Appearance"),
        ),
        GuideChapter(
            "settings", "⚙️", t("خريطة الإعدادات", "The settings map"), t("إيه في كل صفحة", "What is on each page"),
            listOf(
                GuideStep(t("اهتماماتك", "Your interests"), t("أول ما تفتح كاندي بتسألك بتستخدمها في إيه (دراسة، شغل، دردشة). الإجابة بتظبط الاقتراحات في الشات الفاضي وترتيب الدليل (فصولك الأول)، وبتقفل عدّ الامتحانات في الكبسولة لو مش بتذاكر. تغيّرها من الإعدادات ← التطبيق ← «اهتماماتك».", "When you first open Candy she asks what you use her for (study, work, chat). The answer tunes the suggestions on an empty chat and the order of the guide (your chapters first), and turns off the exam countdown on the capsule if you do not study. Change it in Settings → App → Your interests."), emoji = "🎯"),
                GuideStep(t("بياناتك وحذف حسابك", "Your data and deleting your account"), t("من الإعدادات ← حسابي ← «تصدير بياناتك» بتنزّل ملف واحد فيه اللي السيرفر مخزّنه عنك: محادثاتك وذاكرتك ومذاكرتك وملاحظاتك. من غير مفاتيح الدخول ولا رسايل غيرك في المساحات المشتركة، والصور والملفات بأسمائها وأحجامها بس. ومن نفس الصفحة تقدر تحذف حسابك وكل بياناتك.", "In Settings → Account → Export your data you download one file with what the server keeps about you: your chats, memory, study and notes. No sign-in keys and no other members' messages in shared spaces, and pictures and files only by name and size. From the same page you can delete your account and all your data."), emoji = "📦"),
                GuideStep(t("8 صفحات", "8 pages"), t("الإعدادات قايمة قصيرة، وكل بند يفتح صفحته: حسابي، المظهر، كاندي، المحادثة، الصوت، الكبسولة، كاندي على الموبايل، التطبيق.", "Settings is a short list and each line opens its page: My account, Appearance, Candy, Chat, Voice, Capsule, Candy on your phone, App."), emoji = "⚙️"),
                GuideStep(t("حسابي وكاندي", "Account and Candy"), t("حسابي فيه الحساب والأصدقاء والحالة. كاندي فيها الشخصية والذاكرة والملابس ونومها.", "My account has the account, friends and status. Candy has her character, memory, outfits and sleep."), emoji = "👤"),
                GuideStep(t("المحادثة والصوت والكبسولة", "Chat, voice and capsule"), t("المحادثة: الردود السريعة والصور ومكان القايمة وزرار الإرسال. الصوت: القراءة والكلمات اللحظية وكلمة التنبيه. الكبسولة: شكلها ومكانها وحدودها ومبادرتها.", "Chat: quick replies, images, menu side and send button side. Voice: reading, live words and the wake word. Capsule: its look, side, limits and initiative."), emoji = "🧩"),
                GuideStep(t("كاندي على الموبايل", "Candy on your phone"), t("كاندي العايمة، وCircle to Search، والوكيلة.", "Floating Candy, Circle to Search and the agent."), emoji = "📱"),
                GuideStep(t("التطبيق", "App"), t("التحديثات، وتقارير الأعطال (اسألني أو ابعت لوحدك أو لأ)، والخصوصية، والجولة التعريفية، وهذا الدليل.", "Updates, crash reports (ask me, send by itself or no), privacy, the welcome tour and this guide."), emoji = "ℹ️"),
            ),
            "app", t("افتح صفحة التطبيق", "Open the App page"),
        ),
    )

    fun byId(id: String?): GuideChapter? = chapters.firstOrNull { it.id == id }
}
