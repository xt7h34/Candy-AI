package com.candyai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.launch

private fun xt(ar: Boolean, a: String, e: String) = if (ar) a else e
private val MGood = Color(0xFF3DDC84)
private val MHalf = Color(0xFFFFC107)
private val MBad = Color(0xFFFF6B6B)

private fun masteryColor(p: Int?, none: Color) = when {
    p == null -> none
    p >= 75 -> MGood
    p >= 50 -> MHalf
    else -> MBad
}

@Composable
private fun XCard(content: @Composable () -> Unit) {
    val c = LocalCandy.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun Bar(percent: Int?, color: Color, height: Int = 6) {
    val c = LocalCandy.current
    Box(Modifier.fillMaxWidth().height(height.dp).clip(RoundedCornerShape(3.dp)).background(c.border)) {
        Box(Modifier.fillMaxWidth(((percent ?: 0) / 100f).coerceIn(0f, 1f)).fillMaxHeight().background(color))
    }
}

@Composable
private fun XTitle(text: String) {
    Text(text, color = LocalCandy.current.text, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun CtaButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val c = LocalCandy.current
    GlassButton(
        onClick = onClick, enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta), modifier = Modifier.fillMaxWidth().height(52.dp),
    ) { Text(label, style = MaterialTheme.typography.titleMedium) }
}

// ───────────────────────── ملفي الدراسي ─────────────────────────

/** Your study profile: mastery, weak points, trend and activity, and a smart session that starts from them. */
@Composable
fun ProfileScreen(onBack: () -> Unit, onSmart: (String?) -> Unit) {
    val ctx = LocalContext.current
    val ar = Lang.code(ctx) == "ar"
    val c = LocalCandy.current
    var me by remember { mutableStateOf<StudyMe?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { try { me = Api.studyMe() } catch (e: Exception) { error = errorMessage(ctx, e) } }
    BackHandler { onBack() }

    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(title = xt(ar, "ملفي الدراسي", "My study profile"), onBack = onBack)
        val m = me
        if (m == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (error != null) Text(error ?: "", color = c.userBubble, modifier = Modifier.padding(24.dp)) else CircularProgressIndicator(color = c.accent)
            }
        } else {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                XCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(xt(ar, "إتقانك العام", "Overall mastery"), color = c.subtext, fontSize = 12.sp)
                            Text(m.mastery?.let { "$it%" } ?: "—", color = masteryColor(m.mastery, c.text), fontSize = 38.sp, style = MaterialTheme.typography.headlineMedium)
                        }
                        if (m.streak > 0) EmojiText("🔥 " + xt(ar, "${m.streak} يوم ورا بعض", "${m.streak}-day streak"), color = c.text)
                    }
                    Bar(m.mastery, masteryColor(m.mastery, c.border), 8)
                    Text(
                        xt(ar, "${m.mastered} بطاقة متقنة من ${m.cards} · ${m.due} مستحقة النهارده", "${m.mastered} of ${m.cards} cards mastered · ${m.due} due today"),
                        color = c.subtext, fontSize = 13.sp,
                    )
                    Text(
                        xt(ar, "آخر 14 يوم: ${m.reviews14} مراجعة · ${m.minutes14} دقيقة مذاكرة · ${m.quizzes} اختبار" + (m.avgPercent?.let { " (متوسط $it%)" } ?: ""),
                            "Last 14 days: ${m.reviews14} reviews · ${m.minutes14} min studied · ${m.quizzes} tests" + (m.avgPercent?.let { " (avg $it%)" } ?: "")),
                        color = c.subtext, fontSize = 13.sp,
                    )
                }
                CtaButton(xt(ar, "ابدأ جلسة مذاكرة ذكية", "Start a smart session")) { onSmart(null) }
                Text(
                    xt(ar, "الجلسة الذكية بتبدأ بأسئلة غلطت فيها في اختباراتك (بتتحول لبطاقات)، وبعدها المستحق، وبعدها أضعف ملفاتك.",
                        "A smart session starts with questions you got wrong in your tests (they become cards), then what is due, then your weakest files."),
                    color = c.subtext, fontSize = 12.sp,
                )
                if (m.activity.isNotEmpty()) XCard {
                    XTitle(xt(ar, "نشاطك آخر 14 يوم", "Your last 14 days"))
                    val max = (m.activity.maxOf { it.reviews + it.quizzes * 5 + it.minutes / 10 }).coerceAtLeast(1)
                    Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                        m.activity.forEach { d ->
                            val v = d.reviews + d.quizzes * 5 + d.minutes / 10
                            Box(Modifier.weight(1f).fillMaxHeight(if (v == 0) 0.06f else (v.toFloat() / max).coerceIn(0.12f, 1f)).clip(RoundedCornerShape(3.dp)).background(if (v == 0) c.border else c.cta))
                        }
                    }
                }
                if (m.trend.size >= 2) XCard {
                    XTitle(xt(ar, "درجات آخر اختباراتك", "Your recent test scores"))
                    Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                        m.trend.forEach { p ->
                            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("$p", color = c.subtext, fontSize = 9.sp)
                                Box(Modifier.fillMaxWidth().fillMaxHeight((p / 100f).coerceIn(0.05f, 0.8f)).clip(RoundedCornerShape(3.dp)).background(masteryColor(p, c.border)))
                            }
                        }
                    }
                }
                m.notebooks.forEach { n ->
                    XCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(n.name, color = c.text, style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content), modifier = Modifier.weight(1f))
                            Text(n.mastery?.let { "$it%" } ?: "—", color = masteryColor(n.mastery, c.subtext), style = MaterialTheme.typography.titleMedium)
                        }
                        Bar(n.mastery, masteryColor(n.mastery, c.border))
                        Text(xt(ar, "${n.mastered} متقنة من ${n.cards} · ${n.due} مستحقة", "${n.mastered} of ${n.cards} mastered · ${n.due} due"), color = c.subtext, fontSize = 12.sp)
                        n.sources.take(5).forEach { s ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(s.name, color = c.text, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, style = TextStyle13)
                                Text(s.mastery?.let { "$it%" } ?: xt(ar, "لسه", "new"), color = masteryColor(s.mastery, c.subtext), fontSize = 13.sp)
                            }
                        }
                        TextButton(onClick = { onSmart(n.id) }) { Text(xt(ar, "جلسة ذكية للدفتر ده", "Smart session for this notebook"), color = c.cta) }
                    }
                }
                if (m.weak.isNotEmpty()) XCard {
                    XTitle(xt(ar, "نقاط ضعفك", "Your weak points"))
                    m.weak.forEach { w ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            EmojiText((if (w.kind == "quiz") "📝 " else "🧠 ") + w.q, color = c.text, fontSize = 14.sp, style = TextStyle13)
                            if (w.source.isNotBlank()) Text(w.source, color = c.subtext, fontSize = 11.sp)
                        }
                    }
                }
                if (m.cards == 0 && m.quizzes == 0) Text(
                    xt(ar, "لسه مفيش بيانات. اعمل بطاقات من «مراجعة محاضرتي» أو اختبار من «اختبريني»، وملفك هيبدأ يتملي.", "No data yet. Make cards in Revise my lecture or a test in Test me and your profile fills in."),
                    color = c.subtext,
                )
            }
        }
    }
}

private val TextStyle13 = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Content)

// ───────────────────────── ليلة الامتحان ─────────────────────────

/** The night before an exam: the key points of a notebook, its weakest cards, and quiet until the morning. */
@Composable
fun NightScreen(onBack: () -> Unit, onSmart: (String?) -> Unit) {
    val ctx = LocalContext.current
    val ar = Lang.code(ctx) == "ar"
    val c = LocalCandy.current
    val scope = rememberCoroutineScope()
    var notebooks by remember { mutableStateOf<List<ReviewNb>?>(null) }
    var data by remember { mutableStateOf<NightData?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var quiet by remember { mutableStateOf(Store.quietUntil > System.currentTimeMillis()) }
    LaunchedEffect(Unit) { try { notebooks = Api.reviewToday().notebooks } catch (e: Exception) { error = errorMessage(ctx, e) } }
    BackHandler { if (data != null) data = null else onBack() }

    fun open(nb: String) {
        scope.launch {
            loading = true; error = null
            try { data = Api.studyNight(nb) } catch (e: Exception) { error = errorMessage(ctx, e) }
            loading = false
        }
    }

    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(title = xt(ar, "ليلة الامتحان", "Exam night"), onBack = { if (data != null) data = null else onBack() })
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            error?.let { Text(it, color = c.userBubble, fontSize = 13.sp) }
            // quiet until the morning: no cards from the capsule
            XCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(xt(ar, "هدوء لحد الصبح", "Quiet until morning"), color = c.text, style = MaterialTheme.typography.titleMedium)
                        Text(xt(ar, "الكبسولة ما بتظهرش كروت لحد 7 الصبح، عشان تركّز.", "The capsule shows no cards until 7 in the morning, so you can focus."), color = c.subtext, fontSize = 12.sp)
                    }
                    GradientSwitch(checked = quiet, onCheckedChange = {
                        quiet = it
                        Store.quietUntil = if (it) {
                            val now = LocalDateTime.now()
                            val seven = now.toLocalDate().atTime(7, 0)
                            (if (now.isBefore(seven)) seven else seven.plusDays(1)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        } else 0L
                    })
                }
            }
            val d = data
            if (d == null) {
                if (loading) Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.accent) }
                else {
                    Text(xt(ar, "اختار الدفتر اللي امتحانك فيه:", "Pick the notebook of your exam:"), color = c.text)
                    val list = notebooks
                    if (list == null) CircularProgressIndicator(color = c.accent)
                    else if (list.none { it.cards > 0 }) Text(xt(ar, "لسه مفيش دفاتر عليها بطاقات. ابنِ بطاقات من «مراجعة محاضرتي» الأول.", "No notebook has cards yet. Build cards in Revise my lecture first."), color = c.subtext)
                    else list.filter { it.cards > 0 }.forEach { n ->
                        XCard {
                            Row(Modifier.clickable { open(n.id) }, verticalAlignment = Alignment.CenterVertically) {
                                Text(n.name, color = c.text, style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content), modifier = Modifier.weight(1f))
                                Text(xt(ar, "${n.cards} بطاقة", "${n.cards} cards"), color = c.subtext, fontSize = 12.sp)
                            }
                        }
                    }
                }
            } else {
                Text(d.notebookName, color = c.text, style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Content))
                if (d.cards.isNotEmpty()) {
                    CtaButton(xt(ar, "راجع أضعف ${d.cards.size} بطاقة دلوقتي", "Review the weakest ${d.cards.size} cards now")) { onSmart(d.notebookId) }
                }
                if (d.points.isNotEmpty()) {
                    XTitle(xt(ar, "النقاط المهمة", "Key points"))
                    d.points.forEach { (source, pts) ->
                        XCard {
                            Text(source, color = c.subtext, fontSize = 12.sp)
                            pts.forEach { p -> Text("• $p", color = c.text, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content)) }
                        }
                    }
                } else Text(xt(ar, "مفيش نقاط مهمة محفوظة للدفتر ده. ابنِ بطاقات من «مراجعة محاضرتي» وهتتعمل.", "No key points saved for this notebook. Build cards in Revise my lecture and they are made."), color = c.subtext)
                Text(xt(ar, "نام كويس. المراجعة الأخيرة بتفيد أكتر من السهر.", "Sleep well. A last review helps more than staying up."), color = c.subtext, fontSize = 12.sp)
            }
        }
    }
}

// ───────────────────────── تحديات الأصحاب ─────────────────────────

private enum class CStage { List, Exam, Board, Report }

/** Quiz challenges from the shared notebooks you are in: one try each, ranked by score then speed. */
@Composable
fun ChallengesScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val ar = Lang.code(ctx) == "ar"
    val c = LocalCandy.current
    val scope = rememberCoroutineScope()
    var stage by remember { mutableStateOf(CStage.List) }
    var rows by remember { mutableStateOf<List<ChallengeRow>?>(null) }
    var take by remember { mutableStateOf<ChallengeTake?>(null) }
    var result by remember { mutableStateOf<StudyResult?>(null) }
    var board by remember { mutableStateOf<List<BoardRow>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) { try { rows = Api.challenges() } catch (e: Exception) { error = errorMessage(ctx, e) } }
    BackHandler(enabled = stage != CStage.Exam) {
        if (stage == CStage.List) onBack() else { reload++; stage = CStage.List }
    }

    fun open(row: ChallengeRow) {
        scope.launch {
            busy = true; error = null
            try {
                val t = Api.challengeTake(row.id)
                take = t; board = t.board
                if (t.played) stage = CStage.Board else stage = CStage.Exam
            } catch (e: Exception) { error = errorMessage(ctx, e) }
            busy = false
        }
    }

    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        when (stage) {
            CStage.List -> {
                ScreenHeader(title = xt(ar, "تحديات الأصحاب", "Friends' challenges"), onBack = onBack)
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    error?.let { Text(it, color = c.userBubble, fontSize = 13.sp) }
                    val list = rows
                    if (list == null) Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.accent) }
                    else if (list.isEmpty()) Text(
                        xt(ar, "مفيش تحديات لسه. بعد ما تخلّص اختبار من دفتر مشترك مع أصحابك، دوس «تحدّى أصحابك» في التقرير.", "No challenges yet. After an exam from a notebook shared with friends, tap Challenge your friends in the report."),
                        color = c.subtext,
                    )
                    list?.forEach { r ->
                        XCard {
                            Row(Modifier.clickable(enabled = !busy) { open(r) }, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(r.title, color = c.text, style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content))
                                    Text(r.notebookName + " · " + (if (r.mine) xt(ar, "إنت عملته", "yours") else r.owner), color = c.subtext, fontSize = 12.sp)
                                    Text(
                                        xt(ar, "${r.players} لاعب", "${r.players} players") + (r.topName?.let { " · " + xt(ar, "الأول: $it ${r.topPercent}%", "Top: $it ${r.topPercent}%") } ?: ""),
                                        color = c.subtext, fontSize = 12.sp,
                                    )
                                }
                                Text(if (r.played) "✓ ${r.myPercent ?: 0}%" else xt(ar, "ابدأ", "Start"), color = if (r.played) MGood else c.cta, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            }
            CStage.Exam -> {
                val t = take
                if (t != null) StudyExam(
                    t.quiz, ar,
                    onSubmit = { answers, secs ->
                        scope.launch {
                            busy = true; error = null
                            try {
                                val (r, b) = Api.challengeSubmit(t.id, answers, secs)
                                result = r; board = b; stage = CStage.Board
                            } catch (e: Exception) { error = errorMessage(ctx, e) }
                            busy = false
                        }
                    },
                    onExit = { reload++; stage = CStage.List },
                    busy = busy, error = error,
                )
            }
            CStage.Board -> {
                ScreenHeader(title = take?.title ?: xt(ar, "الترتيب", "Ranking"), onBack = { reload++; stage = CStage.List })
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    result?.let { r -> XCard { Text(xt(ar, "درجتك: ${r.percent}%", "Your score: ${r.percent}%"), color = c.text, style = MaterialTheme.typography.titleLarge) } }
                    XCard {
                        XTitle(xt(ar, "الترتيب", "Ranking"))
                        if (board.isEmpty()) Text(xt(ar, "لسه محدّش حل.", "Nobody has played yet."), color = c.subtext)
                        board.forEach { b ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                EmojiIcon(when (b.rank) { 1 -> "🥇"; 2 -> "🥈"; 3 -> "🥉"; else -> "${b.rank}" }, 24.dp, Modifier.width(34.dp))
                                Text(b.name, color = c.text, modifier = Modifier.weight(1f), style = TextStyle13)
                                Text("${b.percent}%", color = masteryColor(b.percent, c.subtext), style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.width(8.dp))
                                Text("${b.seconds / 60}:%02d".format(b.seconds % 60), color = c.subtext, fontSize = 12.sp)
                            }
                        }
                    }
                    if (result != null) CtaButton(xt(ar, "شوف تقريري", "See my report")) { stage = CStage.Report }
                }
            }
            CStage.Report -> {
                val r = result
                if (r != null) StudyReport(r, ar, onBack = { stage = CStage.Board }, onRetake = null, onNewOne = { reload++; stage = CStage.List }, onMistakes = null, error = null)
            }
        }
    }
}

// ───────────────────────── تصوير صفحة كتاب ─────────────────────────

private fun jpegOf(ctx: Context, uri: Uri): ByteArray? {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    var sample = 1
    while (opts.outWidth / sample > 3200 || opts.outHeight / sample > 3200) sample *= 2
    val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
    val scale = 1800f / maxOf(bmp.width, bmp.height)
    val scaled = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
    return out.toByteArray()
}

/** Photograph a book page: Candy reads its text into a source of the notebook you pick, ready for cards and tests. */
@Composable
fun PageScanScreen(onBack: () -> Unit, onTest: (String) -> Unit) {
    val ctx = LocalContext.current
    val ar = Lang.code(ctx) == "ar"
    val c = LocalCandy.current
    val scope = rememberCoroutineScope()
    var notebooks by remember { mutableStateOf<List<Notebook>?>(null) }
    var pick by remember { mutableStateOf<Notebook?>(null) }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var camUri by remember { mutableStateOf<Uri?>(null) }
    LaunchedEffect(Unit) { try { notebooks = Api.notebooks().filter { it.role != "viewer" } } catch (e: Exception) { error = errorMessage(ctx, e) } }
    BackHandler { onBack() }

    fun send(uri: Uri?) {
        val nb = pick
        if (uri == null || nb == null) return
        scope.launch {
            busy = true; error = null; done = null
            try {
                val bytes = jpegOf(ctx, uri) ?: throw IllegalStateException("decode")
                done = Api.scanPage(nb.id, bytes)
            } catch (e: Exception) { error = errorMessage(ctx, e) }
            busy = false
        }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { send(it) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) send(camUri) }
    fun shoot() {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, "page-${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".updates", f)
        camUri = uri
        camera.launch(uri)
    }

    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(title = xt(ar, "صوّر صفحة كتاب", "Scan a book page"), onBack = onBack)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                xt(ar, "صوّر صفحة من كتابك، وكاندي تقرا النص وتضيفه كمصدر في دفتر Notella. بعدها تعمل منه بطاقات واختبارات. الصورة بتتبعت لموديل بيشوف الصور وما بتتخزّنش.",
                    "Photograph a page of your book, and Candy reads the text and adds it as a source in a Notella notebook. Then make cards and tests from it. The picture goes to a vision model and is not stored."),
                color = c.subtext, fontSize = 13.sp,
            )
            error?.let { Text(it, color = c.userBubble, fontSize = 13.sp) }
            val list = notebooks
            if (list == null) CircularProgressIndicator(color = c.accent)
            else if (list.isEmpty()) Text(xt(ar, "اعمل دفتر في Notella الأول.", "Make a notebook in Notella first."), color = c.subtext)
            else {
                Text(xt(ar, "الدفتر:", "Notebook:"), color = c.text)
                list.forEach { n ->
                    val on = pick?.id == n.id
                    Text(
                        (if (on) "● " else "○ ") + n.name, color = if (on) c.cta else c.text,
                        modifier = Modifier.fillMaxWidth().clickable { pick = n; done = null }.padding(vertical = 8.dp),
                        style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                    )
                }
                if (pick != null) {
                    if (busy) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(Modifier.height(22.dp), strokeWidth = 2.dp, color = c.accent)
                        Text(xt(ar, "كاندي بتقرا الصفحة…", "Candy is reading the page…"), color = c.subtext)
                    } else {
                        CtaButton(xt(ar, "📷 صوّر الصفحة", "📷 Take a photo")) { shoot() }
                        TextButton(onClick = { gallery.launch("image/*") }, modifier = Modifier.fillMaxWidth()) { Text(xt(ar, "🖼️ اختار صورة من المعرض", "🖼️ Pick a picture from the gallery"), color = c.cta) }
                    }
                }
                done?.let { n ->
                    XCard {
                        Text(xt(ar, "اتضافت الصفحة ($n حرف) كمصدر في «${pick?.name ?: ""}».", "Page added ($n characters) as a source in \"${pick?.name ?: ""}\"."), color = c.text)
                        TextButton(onClick = { pick?.let { onTest(it.id) } }) { Text(xt(ar, "اعمل اختبار من الدفتر", "Make a test from the notebook"), color = c.cta) }
                    }
                }
            }
        }
    }
}
