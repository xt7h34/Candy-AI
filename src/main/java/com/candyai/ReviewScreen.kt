package com.candyai

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private enum class RStage { Home, Pick, Building, Session, Summary, Deck, Points }

private fun rt(ar: Boolean, a: String, e: String) = if (ar) a else e
private val Good = Color(0xFF3DDC84)
private val Half = Color(0xFFFFC107)
private val Bad = Color(0xFFFF6B6B)

private fun teacherName(ar: Boolean, p: StudyProfile?) =
    if (p?.stage == "school") rt(ar, "الأستاذة كاندي", "Teacher Candy") else rt(ar, "الدكتورة كاندي", "Dr. Candy")

private fun levelName(ar: Boolean, l: String) = when (l) {
    "new" -> rt(ar, "جديدة", "new")
    "learning" -> rt(ar, "بتتعلمها", "learning")
    "reviewing" -> rt(ar, "بتراجعها", "reviewing")
    else -> rt(ar, "متقنة", "mastered")
}

/**
 * "مراجعة محاضرتي": cards made from a notebook's files, a daily review with the teacher (Doctor Candy for university, Teacher Candy for school),
 * a schedule that learns from your answers, and your progress. The schedule lives on the server with the account.
 */
@Composable
fun ReviewScreen(onBack: () -> Unit, startNotebookId: String? = null, smart: Boolean = false) {
    val ctx = LocalContext.current
    val ar = Lang.code(ctx) == "ar"
    val scope = rememberCoroutineScope()
    var stage by remember { mutableStateOf(RStage.Home) }
    var today by remember { mutableStateOf<ReviewToday?>(null) }
    var profile by remember { mutableStateOf<StudyProfile?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var cards by remember { mutableStateOf<List<ReviewCard>>(emptyList()) }
    var tally by remember { mutableStateOf(IntArray(3)) }
    var focus by remember { mutableStateOf(startNotebookId) }
    var job by remember { mutableStateOf<Job?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(reload) {
        try { today = Api.reviewToday(); profile = Api.reviewProfile() } catch (e: Exception) { error = errorMessage(ctx, e) }
    }
    BackHandler {
        when (stage) {
            RStage.Home -> onBack()
            RStage.Building -> { job?.cancel(); stage = RStage.Home }
            RStage.Summary -> { reload++; stage = RStage.Home }
            else -> { reload++; stage = RStage.Home }
        }
    }
    fun begin(nb: String?) {
        scope.launch {
            busy = true; error = null
            try {
                val (list, pr) = Api.reviewStart(nb, 10)
                profile = pr
                if (list.isEmpty()) { notice = rt(ar, "مفيش بطاقات للمراجعة دلوقتي. جرّب بكره أو ابنِ بطاقات من ملفات جديدة.", "No cards to review right now. Try tomorrow or build cards from new files.") }
                else { cards = list; tally = IntArray(3); stage = RStage.Session }
            } catch (e: Exception) { error = errorMessage(ctx, e) }
            busy = false
        }
    }
    // the smart session: your test mistakes first, then what is due, then your weakest files
    fun beginSmart(nb: String?) {
        scope.launch {
            busy = true; error = null
            try {
                val (list, pr) = Api.studySmart(12, nb)
                profile = pr
                if (list.isEmpty()) { notice = rt(ar, "مفيش حاجة للمراجعة دلوقتي. ابنِ بطاقات أو اعمل اختبار الأول.", "Nothing to review right now. Build cards or take a test first.") }
                else { cards = list; tally = IntArray(3); stage = RStage.Session }
            } catch (e: Exception) { error = errorMessage(ctx, e) }
            busy = false
        }
    }
    LaunchedEffect(smart) { if (smart) beginSmart(startNotebookId) }
    fun build(nb: String) {
        stage = RStage.Building; error = null; notice = null
        job = scope.launch {
            try {
                val r = Api.reviewBuild(nb)
                notice = if (r.built > 0) rt(ar, "كاندي عملت ${r.cards} بطاقة من ${r.built} ملف.", "Candy made ${r.cards} cards from ${r.built} file(s).")
                         else rt(ar, "كل ملفات الدفتر ده اتعملها بطاقات قبل كده.", "All files of this notebook already have cards.")
                focus = nb
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { error = errorMessage(ctx, e) }
            reload++
            stage = RStage.Home
        }
    }

    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        when (stage) {
            RStage.Home -> ReviewHome(
                ar, today, profile, error, notice, focus, busy,
                onBack = onBack,
                onProfile = { stageName, grade ->
                    scope.launch { try { profile = Api.reviewSetProfile(stageName, grade) } catch (e: Exception) { error = errorMessage(ctx, e) } }
                },
                onStart = { nb -> begin(nb) },
                onBuild = { nb -> build(nb) },
                onPickNew = { stage = RStage.Pick },
                onDeck = { nb -> focus = nb; stage = RStage.Deck },
                onPoints = { nb -> focus = nb; stage = RStage.Points },
            )
            RStage.Pick -> ReviewPick(ar, onBack = { stage = RStage.Home }) { build(it) }
            RStage.Building -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val c = LocalCandy.current
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(32.dp)) {
                    CircularProgressIndicator(color = c.accent)
                    Text(rt(ar, "كاندي بتقرا ملفاتك وتعمل البطاقات والنقاط المهمة…", "Candy is reading your files and making cards and key points…"), color = c.text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    Text(rt(ar, "ممكن تاخد دقيقة أو أكتر حسب حجم الملفات.", "It can take a minute or more depending on file size."), color = c.subtext, textAlign = TextAlign.Center)
                }
            }
            RStage.Session -> ReviewSession(
                cards, profile, ar,
                onFinish = { t -> tally = t; stage = RStage.Summary },
                onExit = { reload++; stage = RStage.Home },
            )
            RStage.Summary -> ReviewSummary(ar, profile, tally, cards.size) { reload++; stage = RStage.Home }
            RStage.Deck -> ReviewDeck(ar, focus ?: "") { reload++; stage = RStage.Home }
            RStage.Points -> ReviewPoints(ar, focus ?: "") { reload++; stage = RStage.Home }
        }
    }
}

// ───────────────────────── home ─────────────────────────

@Composable
private fun ReviewHome(
    ar: Boolean, today: ReviewToday?, profile: StudyProfile?, error: String?, notice: String?, focus: String?, busy: Boolean,
    onBack: () -> Unit, onProfile: (String, String) -> Unit, onStart: (String?) -> Unit, onBuild: (String) -> Unit,
    onPickNew: () -> Unit, onDeck: (String) -> Unit, onPoints: (String) -> Unit,
) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    var editProfile by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(focus) }
    ScreenHeader(title = rt(ar, "مراجعة محاضرتي", "Revise my lecture"), onBack = onBack)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        error?.let { Text(it, color = c.userBubble, fontSize = 13.sp) }
        notice?.let { Text(it, color = c.userBubble, fontSize = 13.sp) }
        // the teacher
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(20.dp))
                .clickable { editProfile = true }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(c.border), contentAlignment = Alignment.Center) { Text("👩‍🏫", fontSize = 24.sp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                if (profile == null) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = c.accent)
                else if (profile.stage == null) {
                    Text(rt(ar, "اختار مرحلتك الأول", "Choose your level first"), color = c.text, style = MaterialTheme.typography.titleMedium)
                    Text(rt(ar, "جامعي ولا مدرسي؟ كاندي هتبقى الدكتورة أو الأستاذة.", "University or school? Candy becomes your doctor or your teacher."), color = c.subtext, fontSize = 12.sp)
                } else {
                    Text(teacherName(ar, profile), color = c.text, style = MaterialTheme.typography.titleMedium)
                    Text(
                        rt(ar, if (profile.stage == "school") "مرحلة مدرسية" else "مرحلة جامعية", if (profile.stage == "school") "School" else "University") +
                            if (profile.grade.isNotBlank()) " · ${profile.grade}" else "",
                        color = c.subtext, fontSize = 12.sp,
                    )
                }
            }
            Text(rt(ar, "غيّر", "Change"), color = c.userBubble, fontSize = 13.sp)
        }
        // today
        val t = today
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(20.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(rt(ar, "مراجعة النهارده", "Today's review"), color = c.subtext, style = MaterialTheme.typography.labelLarge)
            if (t == null) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = c.accent)
            else {
                Text(rt(ar, "${t.due} بطاقة مستحقة · ${t.fresh} جديدة", "${t.due} due · ${t.fresh} new"), color = c.text, style = MaterialTheme.typography.titleLarge)
                GlassButton(
                    onClick = { onStart(null) }, enabled = !busy && profile?.stage != null && (t.due + t.fresh) > 0,
                    colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta), modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(rt(ar, "ابدأ مراجعة اليوم", "Start today's review")) }
                if (profile?.stage == null) Text(rt(ar, "اختار مرحلتك الأول من فوق.", "Choose your level above first."), color = c.subtext, fontSize = 12.sp)
            }
        }
        // notebooks
        Text(rt(ar, "دفاترك", "Your notebooks"), color = c.subtext, style = MaterialTheme.typography.labelLarge)
        val list = t?.notebooks.orEmpty()
        if (t != null && list.isEmpty() && focus == null) Text(rt(ar, "لسه معملتش بطاقات. اختار دفتر من Notella وكاندي تعملك بطاقات ونقاط مهمة من ملفاتك.", "No cards yet. Pick a Notella notebook and Candy makes cards and key points from your files."), color = c.subtext)
        list.forEach { nb ->
            val open = expanded == nb.id
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface).border(if (open) 2.dp else 1.dp, if (open) c.cta else c.border, RoundedCornerShape(18.dp))
                    .clickable { expanded = if (open) null else nb.id }.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(nb.name, color = c.text, style = MaterialTheme.typography.titleMedium)
                Text(rt(ar, "${nb.cards} بطاقة · ${nb.due} مستحقة · ${nb.fresh} جديدة", "${nb.cards} cards · ${nb.due} due · ${nb.fresh} new"), color = c.subtext, fontSize = 12.sp)
                if (open) NotebookDetails(ar, nb, busy, profile?.stage != null, onStart, onBuild, onDeck, onPoints)
            }
        }
        if (focus != null && list.none { it.id == focus } && t != null) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(18.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(rt(ar, "الدفتر اللي فتحته لسه من غير بطاقات.", "The notebook you opened has no cards yet."), color = c.text)
                GlassButton(
                    onClick = { onBuild(focus) }, enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta), modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text(rt(ar, "ابنِ البطاقات من ملفاته", "Build cards from its files")) }
            }
        }
        TextButton(onClick = onPickNew, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text(rt(ar, "ابنِ بطاقات من دفتر تاني", "Build cards from another notebook"), color = c.userBubble) }
        Spacer(Modifier.height(16.dp))
    }
    if (editProfile) ProfileDialog(ar, profile, onDismiss = { editProfile = false }) { st, g -> editProfile = false; onProfile(st, g) }
}

@Composable
private fun NotebookDetails(
    ar: Boolean, nb: ReviewNb, busy: Boolean, ready: Boolean,
    onStart: (String?) -> Unit, onBuild: (String) -> Unit, onDeck: (String) -> Unit, onPoints: (String) -> Unit,
) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    var p by remember { mutableStateOf<ReviewProgress?>(null) }
    LaunchedEffect(nb.id) { try { p = Api.reviewProgress(nb.id) } catch (_: Exception) { } }
    p?.let { r ->
        val total = r.total.coerceAtLeast(1).toFloat()
        Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.border)) {
            if (r.mastered > 0) Box(Modifier.weight(r.mastered / total).fillMaxHeight().background(Good))
            if (r.reviewing > 0) Box(Modifier.weight(r.reviewing / total).fillMaxHeight().background(Color(0xFF7FD6A8)))
            if (r.learning > 0) Box(Modifier.weight(r.learning / total).fillMaxHeight().background(Half))
            if (r.fresh > 0) Box(Modifier.weight(r.fresh / total).fillMaxHeight().background(c.border))
        }
        Text(
            rt(ar, "متقنة ${r.mastered} · بتراجعها ${r.reviewing} · بتتعلمها ${r.learning} · جديدة ${r.fresh}", "Mastered ${r.mastered} · reviewing ${r.reviewing} · learning ${r.learning} · new ${r.fresh}"),
            color = c.subtext, fontSize = 12.sp,
        )
        // the last 7 days
        val mx = (r.last7.maxOrNull() ?: 0).coerceAtLeast(1)
        Row(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
            r.last7.forEach { n -> Box(Modifier.weight(1f).height((4 + 36f * n / mx).dp).clip(RoundedCornerShape(3.dp)).background(if (n > 0) c.cta else c.border)) }
        }
        Text(rt(ar, "آخر 7 أيام: ${r.last7.sum()} مراجعة (الإجمالي ${r.reviewsTotal})", "Last 7 days: ${r.last7.sum()} reviews (total ${r.reviewsTotal})"), color = c.subtext, fontSize = 11.sp)
        if (r.forgetting.isNotEmpty()) {
            Text(rt(ar, "بتنساها كتير:", "You keep forgetting:"), color = Bad, fontSize = 13.sp)
            r.forgetting.forEach { f -> Text("• ${f.q}", color = c.text, fontSize = 12.sp, style = TextStyle(textDirection = TextDirection.Content)) }
        }
    }
    GlassButton(
        onClick = { onStart(nb.id) }, enabled = !busy && ready && (nb.due + nb.fresh) > 0,
        colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta), modifier = Modifier.fillMaxWidth().height(48.dp),
    ) { Text(rt(ar, "راجع الدفتر ده", "Review this notebook")) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { onPoints(nb.id) }, modifier = Modifier.weight(1f)) { Text(rt(ar, "النقاط المهمة", "Key points"), color = c.userBubble) }
        TextButton(onClick = { onDeck(nb.id) }, modifier = Modifier.weight(1f)) { Text(rt(ar, "البطاقات", "Cards"), color = c.userBubble) }
        TextButton(onClick = { onBuild(nb.id) }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(rt(ar, "ملفات جديدة", "New files"), color = c.userBubble) }
    }
}

@Composable
private fun ProfileDialog(ar: Boolean, current: StudyProfile?, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var st by remember { mutableStateOf(current?.stage ?: "uni") }
    var grade by remember { mutableStateOf(current?.grade ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(rt(ar, "إنت في أنهي مرحلة؟", "Which level are you at?")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Segmented {
                    Choice(rt(ar, "جامعي", "University"), st == "uni") { st = "uni" }
                    Choice(rt(ar, "مدرسي", "School"), st == "school") { st = "school" }
                }
                Text(rt(ar, if (st == "school") "كاندي هتبقى «الأستاذة» وتشرحلك ببساطة وتشجعك." else "كاندي هتبقى «الدكتورة» وتراجع معاك بدقة واختصار.", if (st == "school") "Candy becomes your teacher: simple and encouraging." else "Candy becomes your doctor: precise and brief."))
                OutlinedTextField(
                    value = grade, onValueChange = { grade = it.take(40) }, singleLine = true,
                    label = { Text(rt(ar, if (st == "school") "الصف (اختياري)" else "الكلية والسنة (اختياري)", if (st == "school") "Grade (optional)" else "Faculty and year (optional)")) },
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(st, grade.trim()) }) { Text(rt(ar, "حفظ", "Save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(rt(ar, "إلغاء", "Cancel")) } },
    )
}

// ───────────────────────── pick a notebook to build from ─────────────────────────

@Composable
private fun ReviewPick(ar: Boolean, onBack: () -> Unit, onPick: (String) -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    var list by remember { mutableStateOf<List<Notebook>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { try { list = Api.notebooks() } catch (e: Exception) { err = errorMessage(ctx, e) } }
    ScreenHeader(title = rt(ar, "اختار الدفتر", "Pick a notebook"), onBack = onBack)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        err?.let { Text(it, color = c.userBubble) }
        val l = list
        if (l == null && err == null) CircularProgressIndicator(color = c.accent, modifier = Modifier.size(24.dp))
        if (l != null && l.isEmpty()) Text(rt(ar, "مفيش دفاتر. اعمل دفتر في Notella وحط فيه ملفاتك الأول.", "No notebooks. Make one in Notella and add your files first."), color = c.subtext)
        l?.forEach { nb ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(18.dp))
                    .clickable(enabled = nb.sources > 0) { onPick(nb.id) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(projectColor(nb.color)))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(nb.name, color = if (nb.sources > 0) c.text else c.subtext, style = MaterialTheme.typography.titleMedium)
                    Text(rt(ar, "${nb.sources} مصدر", "${nb.sources} sources"), color = c.subtext, fontSize = 12.sp)
                }
            }
        }
    }
}

// ───────────────────────── the review with the teacher ─────────────────────────

@Composable
private fun ReviewSession(cards: List<ReviewCard>, profile: StudyProfile?, ar: Boolean, onFinish: (IntArray) -> Unit, onExit: () -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val queue = remember { mutableStateListOf<ReviewCard>().also { it.addAll(cards) } }
    val again = remember { mutableSetOf<String>() }
    val tally = remember { IntArray(3) }       // right, partial, wrong
    var i by remember { mutableIntStateOf(0) }
    var text by remember { mutableStateOf("") }
    var phase by remember { mutableIntStateOf(0) }    // 0 ask, 1 grading, 2 reveal
    var res by remember { mutableStateOf<ReviewAnswer?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    val card = queue[i]
    // review by voice: the teacher reads the question, you answer out loud, she grades and reads her reply, then the next card
    val reader = remember { VoiceReader(ctx) }
    val live = remember { LiveSpeech(ctx) }
    var voice by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { live.cancel(); reader.shutdown() } }
    val school = profile?.stage == "school"
    val leads = if (school) listOf("يلا نجرّب السؤال ده:", "السؤال اللي بعده:", "نشوف دي:") else listOf("نبدأ بالسؤال ده:", "سؤال جديد:", "طيب، السؤال ده:")
    val lead = leads[(card.id.hashCode() and 0x7fffffff) % leads.size]

    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) voice = true }
    fun toggleVoice() {
        if (voice) { voice = false; live.cancel(); reader.stop(); listening = false }
        else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) voice = true
        else micPerm.launch(Manifest.permission.RECORD_AUDIO)
    }
    fun next() {
        if (i + 1 >= queue.size) onFinish(tally.copyOf()) else { i++; text = ""; res = null; phase = 0 }
    }
    fun submit(dontKnow: Boolean) {
        scope.launch {
            phase = 1; err = null
            try {
                val r = Api.reviewAnswer(card.id, text, dontKnow)
                res = r
                val k = if (r.score >= 1.0) 0 else if (r.score > 0.0) 1 else 2
                tally[k]++
                if (r.score < 0.5 && card.id !in again) { again += card.id; queue.add(card) }
                phase = 2
            } catch (e: Exception) { err = errorMessage(ctx, e); phase = 0 }
        }
    }

    // voice mode: read the question, then listen; after the grade, read the reply and go on
    LaunchedEffect(voice, i, phase) {
        if (!voice) return@LaunchedEffect
        if (phase == 0) {
            reader.speak(card.q, ar)
            if (voice && phase == 0) {
                listening = live.start { listening = false }
                if (!listening) {
                    voice = false
                    err = rt(ar, "التعرف على الصوت مش شغّال. فعّل «الكلمات وإنت بتتكلم» من إعدادات الصوت، واكتب إجابتك.", "Speech recognition is off. Turn on live words in the voice settings, and type your answer.")
                }
            }
        } else if (phase == 2) {
            val r = res ?: return@LaunchedEffect
            val verdict = if (r.score >= 1.0) rt(ar, "إجابة صح.", "Right.") else if (r.score > 0.0) rt(ar, "صح جزئيًا.", "Partly right.") else rt(ar, "مش دي.", "Not quite.")
            reader.speak(verdict + " " + (r.teacher ?: "") + (if (r.score < 1.0) rt(ar, " الإجابة الصح: ", " The right answer: ") + r.answer else ""), ar)
            delay(500)
            if (voice && phase == 2) next()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(teacherName(ar, profile), color = c.text, style = MaterialTheme.typography.titleMedium)
                Text("${i + 1} / ${queue.size}", color = c.subtext, fontSize = 12.sp)
            }
            TextButton(onClick = { toggleVoice() }) { Text(if (voice) rt(ar, "🔊 صوت: شغّال", "🔊 Voice: on") else rt(ar, "🎙️ راجع بالصوت", "🎙️ Voice review"), color = c.cta) }
            TextButton(onClick = onExit) { Text(rt(ar, "كفاية كده", "Stop here"), color = c.userBubble) }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.border)) {
            Box(Modifier.fillMaxWidth(((i + 1f) / queue.size).coerceIn(0f, 1f)).fillMaxHeight().background(c.cta))
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // the teacher asks
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(c.border), contentAlignment = Alignment.Center) { Text("👩‍🏫", fontSize = 20.sp) }
                Spacer(Modifier.width(10.dp))
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(18.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(lead, color = c.subtext, fontSize = 12.sp)
                    Text(card.q, color = c.text, style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content))
                    Text(
                        when (card.reason) {
                            "mistake" -> rt(ar, "📝 من أخطائك في الاختبار · ", "📝 From your test mistakes · ")
                            "weak" -> rt(ar, "🎯 من نقاط ضعفك · ", "🎯 From your weak points · ")
                            else -> ""
                        } + (if (card.isNew) rt(ar, "جديدة", "new") else rt(ar, "مراجعة", "review")) + " · " + card.source +
                            if (card.lapses >= 2) rt(ar, " · بتنساها كتير", " · you forget it often") else "",
                        color = c.subtext, fontSize = 11.sp,
                    )
                }
            }
            if (phase != 2 && voice) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(16.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(if (phase == 1) rt(ar, "بتتصحّح…", "Grading…") else if (listening) rt(ar, "🎙️ بسمعك… قول إجابتك وبعدين دوس «خلصت».", "🎙️ Listening… say your answer, then tap Done.") else rt(ar, "كاندي بتقرا السؤال…", "Candy is reading the question…"), color = c.subtext, fontSize = 12.sp)
                    Text(live.text.ifBlank { "…" }, color = c.text, style = TextStyle(textDirection = TextDirection.Content, fontSize = 16.sp))
                }
                err?.let { Text(it, color = c.userBubble, fontSize = 13.sp) }
            }
            if (phase != 2 && !voice) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, enabled = phase == 0,
                    modifier = Modifier.fillMaxWidth(), minLines = 3,
                    label = { Text(rt(ar, "إجابتك", "Your answer")) },
                    textStyle = TextStyle(textDirection = TextDirection.Content, color = c.text, fontSize = 16.sp),
                )
                err?.let { Text(it, color = c.userBubble, fontSize = 13.sp) }
                if (phase == 1) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = c.accent)
                    Text(rt(ar, "${teacherName(ar, profile)} بتصحّح…", "${teacherName(ar, profile)} is checking…"), color = c.subtext)
                }
            }
            val r = res
            if (phase == 2 && r != null) {
                val col = if (r.score >= 1.0) Good else if (r.score > 0.0) Half else Bad
                // her reply
                Row(verticalAlignment = Alignment.Top) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(col.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) { Text(if (r.score >= 1.0) "✓" else if (r.score > 0.0) "◐" else "✗", color = col, fontSize = 20.sp) }
                    Spacer(Modifier.width(10.dp))
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(col.copy(alpha = 0.12f)).border(1.dp, col, RoundedCornerShape(18.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(rt(ar, if (r.score >= 1.0) "إجابة صح" else if (r.score > 0.0) "صح جزئيًا" else "مش دي", if (r.score >= 1.0) "Right" else if (r.score > 0.0) "Partly right" else "Not quite"), color = col, style = MaterialTheme.typography.labelLarge)
                        Text(r.teacher ?: rt(ar, "الإجابة الصح تحت.", "The right answer is below."), color = c.text, style = TextStyle(textDirection = TextDirection.Content))
                    }
                }
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(16.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(rt(ar, "الإجابة النموذجية", "Model answer"), color = c.subtext, fontSize = 12.sp)
                    Text(r.answer, color = c.text, style = TextStyle(textDirection = TextDirection.Content))
                    if (r.explain.isNotBlank()) Text(r.explain, color = c.subtext, fontSize = 13.sp, style = TextStyle(textDirection = TextDirection.Content))
                }
                val when_ = if (r.score < 0.5) rt(ar, "هترجعلك في نفس المراجعة وبعدها كمان.", "It comes back in this review and again soon.")
                            else if (r.dueDays < 1.5) rt(ar, "هتتراجع تاني بكره.", "It comes back tomorrow.") else rt(ar, "هتتراجع تاني بعد ${r.dueDays.toInt()} يوم.", "It comes back in ${r.dueDays.toInt()} days.")
                Text(when_ + if (r.forgetting) rt(ar, " (بتنساها كتير فهنقرّب المراجعة)", " (you forget it often, so reviews come sooner)") else "", color = c.subtext, fontSize = 12.sp)
                if (r.aiFailed) Text(rt(ar, "التصحيح هنا تقدير بسيط لأن كاندي ما قدرتش تصحّح دلوقتي.", "This grade is a simple estimate because Candy could not grade right now."), color = c.subtext, fontSize = 11.sp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (phase == 0 && voice) {
                TextButton(onClick = { live.cancel(); listening = false; submit(true) }, modifier = Modifier.height(52.dp)) { Text(rt(ar, "مش عارف", "I don't know"), color = c.subtext) }
                GlassButton(
                    onClick = {
                        scope.launch {
                            val said = if (listening) live.finish() else ""
                            listening = false
                            if (said.isNotBlank()) { text = said; submit(false) } else listening = live.start { listening = false }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta), modifier = Modifier.weight(1f).height(52.dp),
                ) { Text(rt(ar, "خلصت", "Done"), style = MaterialTheme.typography.titleMedium) }
            } else if (phase == 0) {
                TextButton(onClick = { submit(true) }, modifier = Modifier.height(52.dp)) { Text(rt(ar, "مش عارف", "I don't know"), color = c.subtext) }
                GlassButton(
                    onClick = { submit(false) }, enabled = text.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta), modifier = Modifier.weight(1f).height(52.dp),
                ) { Text(rt(ar, "إجابة", "Answer"), style = MaterialTheme.typography.titleMedium) }
            } else if (phase == 2) {
                GlassButton(
                    onClick = { reader.stop(); next() },
                    colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta), modifier = Modifier.weight(1f).height(52.dp),
                ) { Text(rt(ar, if (i + 1 >= queue.size) "خلصنا" else "التالي", if (i + 1 >= queue.size) "Finish" else "Next"), style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}

@Composable
private fun ReviewSummary(ar: Boolean, profile: StudyProfile?, t: IntArray, total: Int, onDone: () -> Unit) {
    val c = LocalCandy.current
    val answered = t.sum().coerceAtLeast(1)
    val pct = (t[0] * 100 + t[1] * 50) / answered
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(if (pct >= 70) "🎉" else if (pct >= 40) "👍" else "💪", fontSize = 56.sp)
        Spacer(Modifier.height(10.dp))
        Text(rt(ar, "خلصت مراجعة اليوم", "Today's review is done"), color = c.text, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(rt(ar, "صح ${t[0]} · جزئي ${t[1]} · غلط ${t[2]}", "Right ${t[0]} · partial ${t[1]} · wrong ${t[2]}"), color = c.subtext)
        Text(rt(ar, "${teacherName(true, profile)}: " + (if (pct >= 70) "شغل ممتاز، كمّل كده." else if (pct >= 40) "كويس، والغلطات هتتراجع معاك." else "ولا يهمك، التكرار هيثبّتها."),
                "${teacherName(false, profile)}: " + (if (pct >= 70) "Great work, keep going." else if (pct >= 40) "Good, and the misses will come back." else "No worries, repetition will lock it in.")), color = c.text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        GlassButton(onClick = onDone, colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta), modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(rt(ar, "تمام", "Done")) }
    }
}

// ───────────────────────── the cards and the key points ─────────────────────────

@Composable
private fun ReviewDeck(ar: Boolean, notebookId: String, onBack: () -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    var list by remember { mutableStateOf<List<DeckCard>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    val shown = remember { mutableStateListOf<String>() }
    LaunchedEffect(notebookId) { try { list = Api.reviewDeck(notebookId) } catch (e: Exception) { err = errorMessage(ctx, e) } }
    ScreenHeader(title = rt(ar, "البطاقات", "Cards"), onBack = onBack)
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        err?.let { Text(it, color = c.userBubble) }
        val l = list
        if (l == null && err == null) CircularProgressIndicator(color = c.accent, modifier = Modifier.size(24.dp))
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(l.orEmpty(), key = { it.id }) { d ->
                val open = d.id in shown
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(16.dp))
                        .clickable { if (open) shown.remove(d.id) else shown.add(d.id) }.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(d.q, color = c.text, style = TextStyle(textDirection = TextDirection.Content))
                    if (open) {
                        Text(d.a, color = Good, style = TextStyle(textDirection = TextDirection.Content))
                        if (d.explain.isNotBlank()) Text(d.explain, color = c.subtext, fontSize = 13.sp, style = TextStyle(textDirection = TextDirection.Content))
                    }
                    Text(levelName(ar, d.level) + " · " + d.source, color = c.subtext, fontSize = 11.sp)
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ReviewPoints(ar: Boolean, notebookId: String, onBack: () -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    var list by remember { mutableStateOf<List<SourcePoints>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(notebookId) { try { list = Api.reviewKeyPoints(notebookId) } catch (e: Exception) { err = errorMessage(ctx, e) } }
    ScreenHeader(title = rt(ar, "النقاط المهمة", "Key points"), onBack = onBack)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        err?.let { Text(it, color = c.userBubble) }
        val l = list
        if (l == null && err == null) CircularProgressIndicator(color = c.accent, modifier = Modifier.size(24.dp))
        if (l != null && l.isEmpty()) Text(rt(ar, "لسه مفيش نقاط. ابنِ البطاقات من الدفتر الأول.", "No points yet. Build the cards of the notebook first."), color = c.subtext)
        l?.forEach { s ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(18.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(s.name, color = c.text, style = MaterialTheme.typography.titleMedium)
                s.points.forEach { Text("• $it", color = c.text, fontSize = 14.sp, style = TextStyle(textDirection = TextDirection.Content)) }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

// ───────────────────────── the study hub: revise, or be tested ─────────────────────────

/** The way in: three cards, "revise my lecture", "test me" and the planner. [startNotebookId] comes from inside a Notella notebook. */
@Composable
fun StudyHub(onBack: () -> Unit, startNotebookId: String? = null, startModule: String? = null) {
    val ctx = LocalContext.current
    val ar = Lang.code(ctx) == "ar"
    var module by remember { mutableStateOf<String?>(startModule) }
    var smartNb by remember { mutableStateOf<String?>(null) }
    var examNb by remember { mutableStateOf(startNotebookId) }
    when (module) {
        "exam" -> StudyScreen(onBack = { module = null }, startNotebookId = examNb)
        "profile" -> ProfileScreen(onBack = { module = null }, onSmart = { nb -> smartNb = nb; module = "smart" })
        "smart" -> ReviewScreen(onBack = { module = null }, startNotebookId = smartNb, smart = true)
        "night" -> NightScreen(onBack = { module = null }, onSmart = { nb -> smartNb = nb; module = "smart" })
        "challenge" -> ChallengesScreen(onBack = { module = null })
        "scan" -> PageScanScreen(onBack = { module = null }, onTest = { nb -> examNb = nb; module = "exam" })
        "review" -> ReviewScreen(onBack = { module = null }, startNotebookId = startNotebookId)
        "plan" -> PlannerScreen(onBack = { module = null })
        else -> {
            val c = LocalCandy.current
            var due by remember { mutableStateOf<Int?>(null) }
            var planLeft by remember { mutableStateOf<Int?>(null) }
            LaunchedEffect(module) {
                try { due = Api.reviewToday().due } catch (_: Exception) { }
                try { planLeft = Api.planGet().todayTasks.filter { !it.done }.sumOf { it.minutes } } catch (_: Exception) { }
            }
            BackHandler { onBack() }
            Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
                ScreenHeader(title = rt(ar, "المذاكرة", "Study"), onBack = onBack)
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(rt(ar, "كل حاجة هنا بتتعمل من دفاترك في Notella.", "Everything here is made from your notebooks in Notella."), color = c.subtext, fontSize = 13.sp)
                    HubCard("📚", rt(ar, "مراجعة محاضرتي", "Revise my lecture"), rt(ar, "كاندي تبقى الدكتورة أو الأستاذة وتراجع معاك بجدول بيتعلم منك.", "Candy becomes your doctor or teacher and reviews with a schedule that learns from you."),
                        due?.takeIf { it > 0 }?.let { rt(ar, "$it مستحقة النهارده", "$it due today") }) { module = "review" }
                    HubCard("📝", rt(ar, "اختبريني", "Test me"), rt(ar, "اختبار من ملفاتك بأنواع أسئلة ووقت ودرجات، وتقرير بعده.", "An exam from your files with question types, time and points, and a report after."), null) { module = "exam" }
                    HubCard("🗓️", rt(ar, "مخطط المذاكرة", "Study planner"), rt(ar, "موادك ومواعيد امتحاناتك، وخطة لكل يوم بتتعاد لو فاتك يوم.", "Your subjects and exam dates, with a plan for every day that re-plans if you miss one."),
                        planLeft?.takeIf { it > 0 }?.let { rt(ar, "باقي النهارده: ${it / 60} س و${it % 60} د", "Left today: ${it / 60} h ${it % 60} min") }, key = "plan") { module = "plan" }
                    HubCard("📊", rt(ar, "ملفي الدراسي", "My study profile"), rt(ar, "إتقانك لكل دفتر وملف، نقاط ضعفك، ونشاطك، وجلسة ذكية تبدأ منها.", "Your mastery per notebook and file, your weak points and activity, and a smart session that starts from them."), null, key = "profile") { module = "profile" }
                    HubCard("🌙", rt(ar, "ليلة الامتحان", "Exam night"), rt(ar, "النقاط المهمة وأضعف بطاقاتك، وهدوء لحد الصبح.", "Key points, your weakest cards, and quiet until morning."), null, key = "night") { module = "night" }
                    HubCard("🏆", rt(ar, "تحديات الأصحاب", "Friends' challenges"), rt(ar, "اختبارات من دفاتر مشتركة، كل واحد يحلها مرة والترتيب بيبان.", "Exams from shared notebooks, one try each, with a ranking."), null, key = "challenge") { module = "challenge" }
                    HubCard("📷", rt(ar, "صوّر صفحة كتاب", "Scan a book page"), rt(ar, "كاندي تقرا الصفحة وتضيفها كمصدر في دفترك.", "Candy reads the page and adds it as a source in your notebook."), null, key = "scan") { module = "scan" }
                }
            }
        }
    }
}

@Composable
private fun HubCard(emoji: String, title: String, sub: String, badge: String?, key: String? = null, onClick: () -> Unit) {
    val c = LocalCandy.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(22.dp)).clickable { key?.let { Seen.mark(it) }; onClick() }.padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(c.border), contentAlignment = Alignment.Center) { Text(emoji, fontSize = 28.sp) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = c.text, style = MaterialTheme.typography.titleMedium)
                if (key != null) NewTag(key)
            }
            Text(sub, color = c.subtext, fontSize = 13.sp)
            if (badge != null) Text(badge, color = c.userBubble, fontSize = 12.sp)
        }
    }
}
