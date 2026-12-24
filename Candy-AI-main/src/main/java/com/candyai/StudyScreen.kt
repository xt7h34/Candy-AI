package com.candyai

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.max

private enum class Stage { Home, Pick, Setup, Making, Preview, Exam, Report }

private fun tr(ar: Boolean, a: String, e: String) = if (ar) a else e
private fun clock(sec: Int): String = "%d:%02d".format(sec / 60, sec % 60)
private fun num(d: Double): String = if (d % 1.0 == 0.0) d.toInt().toString() else d.toString()

private val OkColor = Color(0xFF3DDC84)
private val PartColor = Color(0xFFFFC107)
private val BadColor = Color(0xFFFF6B6B)

/**
 * "اختبريني": an exam made from a Notella notebook. Home (the exams I made) → pick a notebook → set the exam → Candy makes the
 * questions → the exam (timer, no answers shown) → the report. The answers stay on the server until the exam is handed in.
 */
@Composable
fun StudyScreen(onBack: () -> Unit, startNotebookId: String? = null) {
    val ctx = LocalContext.current
    val ar = Lang.code(ctx) == "ar"
    val scope = rememberCoroutineScope()
    var stage by remember { mutableStateOf(if (startNotebookId != null) Stage.Setup else Stage.Home) }
    var notebookId by remember { mutableStateOf(startNotebookId) }
    var quiz by remember { mutableStateOf<StudyQuiz?>(null) }
    var result by remember { mutableStateOf<StudyResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var homeKey by remember { mutableIntStateOf(0) }
    var examKey by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var reportQuizId by remember { mutableStateOf<String?>(null) }
    var challengeNote by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = stage != Stage.Exam) {
        when (stage) {
            Stage.Home -> onBack()
            Stage.Pick -> stage = Stage.Home
            Stage.Setup -> if (startNotebookId != null) onBack() else stage = Stage.Pick
            Stage.Making -> { job?.cancel(); stage = Stage.Setup }
            Stage.Preview -> { stage = Stage.Home; homeKey++ }
            Stage.Report -> { homeKey++; stage = Stage.Home }
            else -> {}
        }
    }

    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        when (stage) {
            Stage.Home -> StudyHome(
                ar, homeKey, loading, error,
                onBack = onBack,
                onNew = { error = null; stage = Stage.Pick },
                onTake = { m ->
                    scope.launch {
                        loading = true; error = null
                        try { quiz = Api.studyQuiz(m.id); examKey++; stage = Stage.Exam } catch (e: Exception) { error = errorMessage(ctx, e) }
                        loading = false
                    }
                },
                onReport = { m ->
                    val id = m.lastAttemptId
                    if (id != null) scope.launch {
                        loading = true; error = null
                        try { result = Api.studyAttempt(id); reportQuizId = m.id; stage = Stage.Report } catch (e: Exception) { error = errorMessage(ctx, e) }
                        loading = false
                    }
                },
                onMistakes = { m ->
                    error = null
                    stage = Stage.Making
                    job = scope.launch {
                        try { quiz = Api.studyMistakes(m.id); examKey++; stage = Stage.Preview }
                        catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (e: Exception) { error = errorMessage(ctx, e); stage = Stage.Home }
                    }
                },
            )
            Stage.Pick -> StudyPick(ar, onBack = { stage = Stage.Home }) { notebookId = it; error = null; stage = Stage.Setup }
            Stage.Setup -> StudySetup(
                ar, notebookId ?: "", error,
                onBack = { if (startNotebookId != null) onBack() else stage = Stage.Pick },
            ) { sources, types, diff, count, minutes, points, distribution ->
                error = null
                stage = Stage.Making
                job = scope.launch {
                    try {
                        quiz = Api.studyCreate(notebookId ?: "", sources, types, diff, count, minutes, points, distribution)
                        examKey++
                        stage = Stage.Preview
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = errorMessage(ctx, e)
                        stage = Stage.Setup
                    }
                }
            }
            Stage.Making -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val c = LocalCandy.current
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(32.dp)) {
                    CircularProgressIndicator(color = c.accent)
                    Text(tr(ar, "كاندي بتعمل الأسئلة من ملفاتك…", "Candy is making questions from your files…"), color = c.text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    Text(tr(ar, "ممكن تاخد دقيقة أو أكتر حسب عدد الأسئلة.", "It can take a minute or more depending on the number of questions."), color = c.subtext, textAlign = TextAlign.Center)
                }
            }
            Stage.Preview -> {
                val q = quiz
                if (q != null) StudyPreview(q, ar, onBack = { homeKey++; stage = Stage.Home }) { newPoints ->
                    scope.launch {
                        try {
                            val changed = newPoints.filter { (id, v) -> q.questions.firstOrNull { it.id == id }?.points != v }
                            if (changed.isNotEmpty()) Api.studyPoints(q.id, changed)
                            quiz = StudyQuiz(q.id, q.title, q.notebookId, q.minutes, q.questions.map { StudyQuestion(it.id, it.type, it.q, it.options, newPoints[it.id] ?: it.points, it.source, it.table) }, q.short)
                            error = null
                            stage = Stage.Exam
                        } catch (e: Exception) { error = errorMessage(ctx, e) }
                    }
                }
            }
            Stage.Exam -> {
                val q = quiz
                if (q != null) key(examKey) {
                    StudyExam(
                        q, ar,
                        onSubmit = { answers, seconds ->
                            scope.launch {
                                loading = true
                                try {
                                    result = Api.studySubmit(q.id, answers, seconds)
                                    reportQuizId = q.id
                                    stage = Stage.Report
                                } catch (e: Exception) {
                                    error = errorMessage(ctx, e)
                                }
                                loading = false
                            }
                        },
                        onExit = { homeKey++; stage = Stage.Home },
                        busy = loading, error = error,
                    )
                }
            }
            Stage.Report -> {
                val r = result
                if (r != null) StudyReport(
                    r, ar,
                    onBack = { homeKey++; stage = Stage.Home },
                    onRetake = if (quiz != null && quiz?.id == reportQuizId) ({ examKey++; stage = Stage.Exam }) else null,
                    onNewOne = { error = null; stage = if (notebookId != null) Stage.Setup else Stage.Pick },
                    onMistakes = if (r.wrong + r.partial + r.blank > 0 && reportQuizId != null) ({
                        val qid = reportQuizId ?: ""
                        error = null
                        stage = Stage.Making
                        job = scope.launch {
                            try { quiz = Api.studyMistakes(qid, r.attemptId); examKey++; stage = Stage.Preview }
                            catch (e: kotlinx.coroutines.CancellationException) { throw e }
                            catch (e: Exception) { error = errorMessage(ctx, e); stage = Stage.Report }
                        }
                    }) else null,
                    error = error,
                    onChallenge = if (reportQuizId != null) ({
                        val qid = reportQuizId ?: ""
                        scope.launch {
                            try { Api.challengeCreate(qid); challengeNote = tr(ar, "اتعمل تحدّي! أصحاب الدفتر هيلاقوه في المذاكرة ← تحديات الأصحاب.", "Challenge made! Friends of the notebook find it in Study → Friends' challenges.") }
                            catch (e: Exception) {
                                challengeNote = if (e is ApiException && e.code == "not_shared") tr(ar, "الدفتر ده مش مشترك مع أصحابك. شاركه من Notella الأول.", "This notebook is not shared with friends. Share it in Notella first.") else errorMessage(ctx, e)
                            }
                        }
                    }) else null,
                    note = challengeNote,
                )
            }
        }
    }
}

// ───────────────────────── home ─────────────────────────

@Composable
private fun StudyHome(
    ar: Boolean, reload: Int, loading: Boolean, error: String?,
    onBack: () -> Unit, onNew: () -> Unit, onTake: (StudyMeta) -> Unit, onReport: (StudyMeta) -> Unit, onMistakes: (StudyMeta) -> Unit,
) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<StudyMeta>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var bump by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf<StudyMeta?>(null) }
    LaunchedEffect(reload, bump) {
        try { list = Api.studyList(); err = null } catch (e: Exception) { err = errorMessage(ctx, e) }
    }
    ScreenHeader(title = tr(ar, "اختبريني", "Test me"), onBack = onBack) { AddAction(tr(ar, "اختبار جديد", "New exam")) { onNew() } }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        (err ?: error)?.let { Text(it, color = c.userBubble, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp)) }
        val l = list
        when {
            l == null && err == null -> Box(Modifier.fillMaxSize()) { CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp), color = c.accent, strokeWidth = 3.dp) }
            l.isNullOrEmpty() -> Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("📝", fontSize = 48.sp)
                Spacer(Modifier.height(10.dp))
                Text(tr(ar, "لسه معملتش اختبارات. اختار دفتر من Notella وكاندي تعملك اختبار من ملفاتك.", "No exams yet. Pick a Notella notebook and Candy makes an exam from your files."), color = c.subtext, textAlign = TextAlign.Center)
                Spacer(Modifier.height(14.dp))
                GlassButton(onClick = onNew, colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta), modifier = Modifier.height(52.dp)) {
                    Text(tr(ar, "اختبار جديد", "New exam"))
                }
            }
            else -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(l.orEmpty(), key = { it.id }) { m ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(18.dp))
                            .clickable { menu = m }.padding(16.dp),
                    ) {
                        Text(m.title, color = c.text, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        val time = if (m.minutes > 0) tr(ar, "${m.minutes} دقيقة", "${m.minutes} min") else tr(ar, "من غير وقت", "no time limit")
                        Text(tr(ar, "${m.count} سؤال · $time", "${m.count} questions · $time"), color = c.subtext, fontSize = 12.sp)
                        if (m.lastMax > 0) {
                            val pct = (m.lastScore / m.lastMax * 100).toInt()
                            Text(
                                tr(ar, "آخر نتيجة: ${num(m.lastScore)} / ${num(m.lastMax)} ($pct%)", "Last score: ${num(m.lastScore)} / ${num(m.lastMax)} ($pct%)"),
                                color = if (pct >= 75) OkColor else if (pct >= 50) PartColor else BadColor, fontSize = 13.sp,
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
    menu?.let { m ->
        AlertDialog(
            onDismissRequest = { menu = null },
            title = { Text(m.title) },
            text = {
                Column {
                    TextButton(onClick = { menu = null; onTake(m) }) { Text(tr(ar, if (m.attempts == 0) "ابدأ الاختبار" else "حاول تاني", if (m.attempts == 0) "Start the exam" else "Try again")) }
                    if (m.lastAttemptId != null) TextButton(onClick = { menu = null; onReport(m) }) { Text(tr(ar, "آخر تقرير", "Last report")) }
                    if (m.lastAttemptId != null) TextButton(onClick = { menu = null; onMistakes(m) }) { Text(tr(ar, "اختبار من أخطائي", "Exam from my mistakes")) }
                    TextButton(onClick = {
                        menu = null
                        scope.launch { try { Api.studyDelete(m.id) } catch (_: Exception) { }; bump++ }
                    }) { Text(tr(ar, "احذف الاختبار", "Delete the exam"), color = BadColor) }
                }
            },
            confirmButton = { TextButton(onClick = { menu = null }) { Text(tr(ar, "إغلاق", "Close")) } },
        )
    }
    if (loading) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.accent) }
}

// ───────────────────────── pick a notebook ─────────────────────────

@Composable
private fun StudyPick(ar: Boolean, onBack: () -> Unit, onPick: (String) -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    var list by remember { mutableStateOf<List<Notebook>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { try { list = Api.notebooks() } catch (e: Exception) { err = errorMessage(ctx, e) } }
    ScreenHeader(title = tr(ar, "اختار الدفتر", "Pick a notebook"), onBack = onBack)
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        err?.let { Text(it, color = c.userBubble) }
        val l = list
        if (l == null && err == null) Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.accent) }
        if (l != null && l.isEmpty()) Text(tr(ar, "مفيش دفاتر. اعمل دفتر في Notella وحط فيه ملفاتك الأول.", "No notebooks. Make one in Notella and add your files first."), color = c.subtext)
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
                    Text(tr(ar, "${nb.sources} مصدر", "${nb.sources} sources"), color = c.subtext, fontSize = 12.sp)
                }
            }
        }
    }
}

// ───────────────────────── set up the exam ─────────────────────────

private val AllTypes = listOf("mcq", "tf", "fill", "term", "order", "table", "def", "compare", "why")
private fun typeName(ar: Boolean, t: String) = when (t) {
    "mcq" -> tr(ar, "اختيار من متعدد", "Multiple choice")
    "tf" -> tr(ar, "صح أو خطأ", "True or false")
    "fill" -> tr(ar, "إكمال الفراغ", "Fill the blank")
    "term" -> tr(ar, "مصطلح", "Term")
    "order" -> tr(ar, "ترتيب خطوات", "Order the steps")
    "table" -> tr(ar, "إكمال جدول", "Complete a table")
    "compare" -> tr(ar, "مقارنة", "Compare")
    "why" -> tr(ar, "تعليل", "Explain why")
    else -> tr(ar, "تعريف", "Definition")
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun StudySetup(
    ar: Boolean, notebookId: String, error: String?, onBack: () -> Unit,
    onMake: (List<String>, List<String>, String, Int, Int, Map<String, Double>, Map<String, Int>) -> Unit,
) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    var sources by remember { mutableStateOf<List<Source>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    val picked = remember { mutableStateListOf<String>() }
    val types = remember { mutableStateListOf("mcq", "tf", "fill", "def") }
    var diff by remember { mutableStateOf("mixed") }
    var count by remember { mutableIntStateOf(10) }
    var minutes by remember { mutableIntStateOf(0) }
    val points = remember { mutableStateMapOf("mcq" to 1.0, "tf" to 1.0, "fill" to 1.0, "term" to 1.0, "order" to 2.0, "table" to 2.0, "def" to 2.0, "compare" to 2.0, "why" to 2.0) }
    var manual by remember { mutableStateOf(false) }
    val perFile = remember { mutableStateMapOf<String, Int>() }
    LaunchedEffect(notebookId) {
        try {
            val l = Api.sources(notebookId)
            sources = l
            picked.clear(); picked.addAll(l.filter { it.chars > 200 }.map { it.id })
        } catch (e: Exception) { err = errorMessage(ctx, e) }
    }
    ScreenHeader(title = tr(ar, "جهّز الاختبار", "Set up the exam"), onBack = onBack)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        (error ?: err)?.let { Text(it, color = c.userBubble, fontSize = 13.sp) }
        StudyLabel(tr(ar, "من أي ملفات؟", "From which files?"))
        val l = sources
        if (l == null && err == null) CircularProgressIndicator(color = c.accent, modifier = Modifier.size(24.dp))
        l?.forEach { s ->
            val ok = s.chars > 200
            val on = s.id in picked
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surface).border(1.dp, if (on) c.cta else c.border, RoundedCornerShape(14.dp))
                    .clickable(enabled = ok) { if (on) picked.remove(s.id) else picked.add(s.id) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (on) "☑" else "☐", color = if (ok) c.text else c.subtext, fontSize = 18.sp)
                Spacer(Modifier.width(10.dp))
                Text(s.name, color = if (ok) c.text else c.subtext, modifier = Modifier.weight(1f), maxLines = 1, style = TextStyle(textDirection = TextDirection.Content))
                if (!ok) Text(tr(ar, "قصير", "too short"), color = c.subtext, fontSize = 11.sp)
            }
        }
        StudyLabel(tr(ar, "أنواع الأسئلة", "Question types"))
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (t in AllTypes) {
                val on = t in types
                Box(
                    Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) c.cta else c.surface).border(1.dp, if (on) c.cta else c.border, RoundedCornerShape(16.dp))
                        .clickable { if (on) { if (types.size > 1) types.remove(t) } else types.add(t) }.padding(horizontal = 14.dp, vertical = 9.dp),
                ) { Text(typeName(ar, t), color = if (on) c.onCta else c.text, fontSize = 14.sp) }
            }
        }
        StudyLabel(tr(ar, "الصعوبة", "Difficulty"))
        Segmented {
            Choice(tr(ar, "سهل", "Easy"), diff == "easy") { diff = "easy" }
            Choice(tr(ar, "متوسط", "Medium"), diff == "medium") { diff = "medium" }
            Choice(tr(ar, "صعب", "Hard"), diff == "hard") { diff = "hard" }
            Choice(tr(ar, "متنوع", "Mixed"), diff == "mixed") { diff = "mixed" }
        }
        StudyLabel(tr(ar, "توزيع الأسئلة على الملفات", "Spreading questions over the files"))
        Segmented {
            Choice(tr(ar, "تلقائي", "Automatic"), !manual) { manual = false }
            Choice(tr(ar, "أنا أحدد", "I choose"), manual) { manual = true }
        }
        val chosen = sources.orEmpty().filter { it.id in picked }
        val manualTotal = chosen.sumOf { perFile[it.id] ?: 0 }
        if (manual) {
            chosen.forEach { s ->
                val n = perFile[s.id] ?: 0
                Stepper(s.name, n.toString(), { perFile[s.id] = (n - 1).coerceAtLeast(0) }, { if (manualTotal < 30) perFile[s.id] = n + 1 })
            }
            Text(tr(ar, "المجموع: $manualTotal سؤال (الحد الأقصى 30)", "Total: $manualTotal questions (max 30)"), color = c.subtext, fontSize = 12.sp)
        } else {
            Stepper(tr(ar, "عدد الأسئلة", "Number of questions"), count.toString(), { count = (count - 5).coerceAtLeast(5) }, { count = (count + 5).coerceAtMost(30) })
        }
        Stepper(
            tr(ar, "الوقت", "Time"), if (minutes == 0) tr(ar, "من غير وقت", "no limit") else tr(ar, "$minutes دقيقة", "$minutes min"),
            { minutes = if (minutes <= 5) 0 else minutes - 5 }, { minutes = if (minutes == 0) 10 else (minutes + 5).coerceAtMost(180) },
        )
        StudyLabel(tr(ar, "درجة السؤال حسب نوعه", "Points per question by type"))
        for (t in AllTypes) if (t in types) {
            val v = points[t] ?: 1.0
            Stepper(typeName(ar, t), num(v), { points[t] = (v - 0.5).coerceAtLeast(0.5) }, { points[t] = (v + 0.5).coerceAtMost(10.0) })
        }
        Text(
            tr(ar, "الإجابات والتصحيح بيظهروا بعد التسليم بس. أسئلة التعريف بتتصحح بالمعنى وفيها درجات جزئية.", "Answers and corrections appear only after you hand in. Definition questions are graded by meaning, with partial points."),
            color = c.subtext, fontSize = 12.sp,
        )
        GlassButton(
            onClick = {
                val dist = if (manual) chosen.associate { it.id to (perFile[it.id] ?: 0) }.filterValues { it > 0 } else emptyMap()
                onMake(picked.toList(), types.toList(), diff, count, minutes, points.toMap(), dist)
            },
            enabled = picked.isNotEmpty() && types.isNotEmpty() && (!manual || manualTotal > 0),
            colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta),
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) { Text(tr(ar, "اعمل الاختبار", "Make the exam"), style = MaterialTheme.typography.titleMedium) }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun StudyLabel(text: String) {
    val c = LocalCandy.current
    Text(text, color = c.subtext, style = MaterialTheme.typography.labelLarge)
}

@Composable
private fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    val c = LocalCandy.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = c.text, modifier = Modifier.weight(1f))
        AppIconButton(Icons.Rounded.Remove, "−", onMinus, tint = c.text)
        Text(value, color = c.text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(96.dp), textAlign = TextAlign.Center)
        AppIconButton(Icons.Rounded.Add, "+", onPlus, tint = c.text)
    }
}

// ───────────────────────── look at the questions, set each one's points ─────────────────────────

@Composable
private fun StudyPreview(quiz: StudyQuiz, ar: Boolean, onBack: () -> Unit, onStart: (Map<String, Double>) -> Unit) {
    val c = LocalCandy.current
    val pts = remember { mutableStateMapOf<String, Double>().also { m -> quiz.questions.forEach { m[it.id] = it.points } } }
    ScreenHeader(title = tr(ar, "الاختبار جاهز", "The exam is ready"), onBack = onBack)
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        if (quiz.short) Text(tr(ar, "كاندي قدرت تعمل عدد أسئلة أقل من المطلوب.", "Candy could make fewer questions than asked."), color = c.userBubble, fontSize = 13.sp)
        Text(
            tr(ar, "${quiz.questions.size} سؤال · ${if (quiz.minutes > 0) "${quiz.minutes} دقيقة" else "من غير وقت"} · المجموع ${num(pts.values.sum())} درجة. تقدر تغيّر درجة أي سؤال قبل ما تبدأ.",
                "${quiz.questions.size} questions · ${if (quiz.minutes > 0) "${quiz.minutes} min" else "no time limit"} · total ${num(pts.values.sum())} points. You can change the points of any question before you start."),
            color = c.subtext, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp),
        )
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(quiz.questions) { i, q ->
                val v = pts[q.id] ?: q.points
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(14.dp)).padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                        Text("${i + 1}. ${typeName(ar, q.type)}", color = c.text, fontSize = 14.sp)
                        Text(q.source, color = c.subtext, fontSize = 11.sp, maxLines = 1)
                    }
                    AppIconButton(Icons.Rounded.Remove, "−", { pts[q.id] = (v - 0.5).coerceAtLeast(0.5) }, tint = c.text)
                    Text(num(v), color = c.text, modifier = Modifier.width(36.dp), textAlign = TextAlign.Center)
                    AppIconButton(Icons.Rounded.Add, "+", { pts[q.id] = (v + 0.5).coerceAtMost(20.0) }, tint = c.text)
                }
            }
        }
        GlassButton(
            onClick = { onStart(pts.toMap()) },
            colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta),
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).height(56.dp),
        ) { Text(tr(ar, "ابدأ الاختبار", "Start the exam"), style = MaterialTheme.typography.titleMedium) }
    }
}

// ───────────────────────── the exam ─────────────────────────

@Composable
internal fun StudyExam(quiz: StudyQuiz, ar: Boolean, onSubmit: (Map<String, Any>, Int) -> Unit, onExit: () -> Unit, busy: Boolean, error: String?) {
    val c = LocalCandy.current
    val answers = remember { mutableStateMapOf<String, Any>() }
    var idx by remember { mutableIntStateOf(0) }
    var elapsed by remember { mutableIntStateOf(0) }
    var remaining by remember { mutableIntStateOf(quiz.minutes * 60) }
    var paused by remember { mutableStateOf(false) }
    var extensions by remember { mutableIntStateOf(0) }
    var confirmSubmit by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    val timed = quiz.minutes > 0
    val total = quiz.questions.size
    fun isAnswered(id: String): Boolean {
        val a = answers[id]
        val q0 = quiz.questions.firstOrNull { it.id == id }
        return when {
            a == null -> false
            a is String -> a.isNotBlank()
            a is List<*> && q0?.type == "order" -> a.size == q0.options.size
            a is List<*> -> a.any { it is String && it.isNotBlank() }
            else -> true
        }
    }
    val answered = quiz.questions.count { isAnswered(it.id) }

    LaunchedEffect(paused) {
        while (!paused) {
            delay(1000)
            elapsed++
            if (timed) { remaining--; if (remaining <= 0) { remaining = 0; paused = true } }
        }
    }
    BackHandler { confirmExit = true }
    val q = quiz.questions[idx]

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(quiz.title, color = c.text, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text(tr(ar, "اتحل $answered من $total", "$answered of $total answered"), color = c.subtext, fontSize = 12.sp)
            }
            if (timed) Text(
                clock(remaining), style = MaterialTheme.typography.titleLarge,
                color = if (remaining <= 60) BadColor else c.text,
            )
            TextButton(onClick = { confirmSubmit = true }) { Text(tr(ar, "تسليم", "Hand in"), color = c.userBubble) }
        }
        LazyRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(quiz.questions) { i, qq ->
                val here = i == idx
                val done = isAnswered(qq.id)
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(if (done) c.cta else c.surface)
                        .border(if (here) 2.dp else 1.dp, if (here) c.text else c.border, CircleShape).clickable { idx = i },
                    contentAlignment = Alignment.Center,
                ) { Text("${i + 1}", color = if (done) c.onCta else c.text, fontSize = 13.sp) }
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                tr(ar, "${idx + 1}. (${num(q.points)} درجة) · ${typeName(ar, q.type)}", "${idx + 1}. (${num(q.points)} pts) · ${typeName(ar, q.type)}"),
                color = c.subtext, fontSize = 12.sp,
            )
            Text(q.q, color = c.text, style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content))
            when (q.type) {
                "mcq" -> q.options.forEachIndexed { i, opt ->
                    val on = answers[q.id] == i
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) c.cta.copy(alpha = 0.18f) else c.surface)
                            .border(if (on) 2.dp else 1.dp, if (on) c.cta else c.border, RoundedCornerShape(14.dp))
                            .clickable { answers[q.id] = i }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (on) "◉" else "○", color = if (on) c.cta else c.subtext, fontSize = 18.sp)
                        Spacer(Modifier.width(10.dp))
                        Text(opt, color = c.text, style = TextStyle(textDirection = TextDirection.Content), modifier = Modifier.weight(1f))
                    }
                }
                "tf" -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for ((v, label) in listOf(true to tr(ar, "صح", "True"), false to tr(ar, "خطأ", "False"))) {
                        val on = answers[q.id] == v
                        Box(
                            Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(14.dp)).background(if (on) c.cta else c.surface)
                                .border(1.dp, if (on) c.cta else c.border, RoundedCornerShape(14.dp)).clickable { answers[q.id] = v },
                            contentAlignment = Alignment.Center,
                        ) { Text(label, color = if (on) c.onCta else c.text, style = MaterialTheme.typography.titleMedium) }
                    }
                }
                "fill", "term" -> OutlinedTextField(
                    value = (answers[q.id] as? String) ?: "", onValueChange = { answers[q.id] = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(tr(ar, if (q.type == "term") "المصطلح" else "الكلمة الناقصة", if (q.type == "term") "The term" else "The missing word")) },
                    textStyle = TextStyle(textDirection = TextDirection.Content, color = c.text, fontSize = 16.sp),
                )
                "order" -> OrderInput(q, ar, (answers[q.id] as? List<*>)?.filterIsInstance<Int>() ?: emptyList()) { answers[q.id] = it }
                "table" -> q.table?.let { t -> TableInput(t, (answers[q.id] as? List<*>)?.filterIsInstance<String>() ?: emptyList()) { answers[q.id] = it } }
                else -> OutlinedTextField(
                    value = (answers[q.id] as? String) ?: "", onValueChange = { answers[q.id] = it },
                    modifier = Modifier.fillMaxWidth(), minLines = 5,
                    label = { Text(tr(ar, "إجابتك", "Your answer")) },
                    textStyle = TextStyle(textDirection = TextDirection.Content, color = c.text, fontSize = 16.sp),
                )
            }
            error?.let { Text(it, color = c.userBubble, fontSize = 13.sp) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (idx > 0) idx-- }, enabled = idx > 0, modifier = Modifier.height(52.dp)) { Text(tr(ar, "السابق", "Previous"), color = c.subtext) }
            GlassButton(
                onClick = { if (idx < total - 1) idx++ else confirmSubmit = true },
                colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta),
                modifier = Modifier.weight(1f).height(52.dp),
            ) { Text(tr(ar, if (idx < total - 1) "التالي" else "تسليم", if (idx < total - 1) "Next" else "Hand in"), style = MaterialTheme.typography.titleMedium) }
        }
    }

    if (confirmSubmit && !paused) AlertDialog(
        onDismissRequest = { confirmSubmit = false },
        title = { Text(tr(ar, "تسليم الاختبار؟", "Hand in the exam?")) },
        text = { Text(if (answered < total) tr(ar, "فيه ${total - answered} سؤال من غير إجابة.", "${total - answered} question(s) have no answer.") else tr(ar, "كل الأسئلة اتحلّت.", "All questions are answered.")) },
        confirmButton = { TextButton(onClick = { confirmSubmit = false; onSubmit(answers.toMap(), elapsed) }) { Text(tr(ar, "سلّم", "Hand in")) } },
        dismissButton = { TextButton(onClick = { confirmSubmit = false }) { Text(tr(ar, "كمّل", "Keep going")) } },
    )
    if (confirmExit) AlertDialog(
        onDismissRequest = { confirmExit = false },
        title = { Text(tr(ar, "تطلع من الاختبار؟", "Leave the exam?")) },
        text = { Text(tr(ar, "إجاباتك الحالية هتضيع.", "Your current answers will be lost.")) },
        confirmButton = { TextButton(onClick = { confirmExit = false; onExit() }) { Text(tr(ar, "اطلع", "Leave"), color = BadColor) } },
        dismissButton = { TextButton(onClick = { confirmExit = false }) { Text(tr(ar, "كمّل الاختبار", "Stay")) } },
    )
    if (paused) {
        // time is over: the exam waits; she proposes extra time from what is left (unanswered × your pace), at most twice
        val unanswered = total - answered
        val pace = if (answered > 0) elapsed.toFloat() / answered else 60f
        val extra = ceil(unanswered * pace / 60f).toInt().coerceIn(2, max(2, quiz.minutes / 2))
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { Text(tr(ar, "الوقت خلص", "Time is up")) },
            text = {
                Text(
                    if (extensions < 2 && unanswered > 0) tr(ar, "اتحل $answered من $total. تحب وقت إضافي $extra دقيقة؟", "$answered of $total answered. Want $extra extra minutes?")
                    else tr(ar, "اتحل $answered من $total.", "$answered of $total answered."),
                )
            },
            confirmButton = { TextButton(onClick = { paused = false; onSubmit(answers.toMap(), elapsed) }) { Text(tr(ar, "سلّم", "Hand in")) } },
            dismissButton = if (extensions < 2 && unanswered > 0) ({
                TextButton(onClick = { extensions++; remaining = extra * 60; paused = false }) { Text(tr(ar, "وقت إضافي", "Extra time")) }
            }) else null,
        )
    }
    if (busy) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CircularProgressIndicator(color = c.accent)
            Text(tr(ar, "كاندي بتصحّح…", "Candy is grading…"), color = Color.White)
        }
    }
}

@Composable
private fun OrderInput(q: StudyQuestion, ar: Boolean, value: List<Int>, onChange: (List<Int>) -> Unit) {
    val c = LocalCandy.current
    Text(tr(ar, "اضغط الخطوات بالترتيب الصح. اضغط خطوة مختارة لتشيلها.", "Tap the steps in the right order. Tap a chosen step to remove it."), color = c.subtext, fontSize = 12.sp)
    q.options.forEachIndexed { i, opt ->
        val pos = value.indexOf(i)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (pos >= 0) c.cta.copy(alpha = 0.18f) else c.surface)
                .border(if (pos >= 0) 2.dp else 1.dp, if (pos >= 0) c.cta else c.border, RoundedCornerShape(14.dp))
                .clickable { onChange(if (pos >= 0) value.filter { it != i } else value + i) }.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(if (pos >= 0) c.cta else c.border), contentAlignment = Alignment.Center) {
                Text(if (pos >= 0) "${pos + 1}" else "", color = c.onCta, fontSize = 13.sp)
            }
            Spacer(Modifier.width(10.dp))
            Text(opt, color = c.text, style = TextStyle(textDirection = TextDirection.Content), modifier = Modifier.weight(1f))
        }
    }
    if (value.isNotEmpty()) TextButton(onClick = { onChange(emptyList()) }) { Text(tr(ar, "ابدأ الترتيب من جديد", "Start the order again"), color = c.subtext) }
}

@Composable
private fun TableInput(t: StudyTable, value: List<String>, onChange: (List<String>) -> Unit) {
    val c = LocalCandy.current
    val blanks = t.rows.sumOf { r -> r.count { it == "____" } }
    val cur = List(blanks) { value.getOrNull(it) ?: "" }
    var b = 0
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            t.headers.forEach { h ->
                Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(c.border).padding(8.dp)) { Text(h, color = c.text, fontSize = 13.sp, style = TextStyle(textDirection = TextDirection.Content)) }
            }
        }
        t.rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                row.forEach { cell ->
                    if (cell == "____") {
                        val my = b++
                        OutlinedTextField(
                            value = cur[my], onValueChange = { v -> onChange(cur.toMutableList().also { it[my] = v }) },
                            modifier = Modifier.weight(1f), singleLine = true,
                            textStyle = TextStyle(textDirection = TextDirection.Content, color = c.text, fontSize = 14.sp),
                        )
                    } else {
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(10.dp)).padding(8.dp)) {
                            Text(cell, color = c.text, fontSize = 13.sp, style = TextStyle(textDirection = TextDirection.Content))
                        }
                    }
                }
            }
        }
    }
}

// ───────────────────────── the report ─────────────────────────

private fun statusColor(s: String, c: CandyColors) = when (s) { "correct" -> OkColor; "partial" -> PartColor; "wrong" -> BadColor; else -> c.subtext }
private fun statusMark(s: String) = when (s) { "correct" -> "✓"; "partial" -> "◐"; "wrong" -> "✗"; else -> "—" }

@Composable
internal fun StudyReport(r: StudyResult, ar: Boolean, onBack: () -> Unit, onRetake: (() -> Unit)?, onNewOne: () -> Unit, onMistakes: (() -> Unit)?, error: String?, onChallenge: (() -> Unit)? = null, note: String? = null) {
    val c = LocalCandy.current
    val open = remember { mutableStateMapOf<String, Boolean>() }
    ScreenHeader(title = tr(ar, "تقرير الاختبار", "Exam report"), onBack = onBack)
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (error != null) item { Text(error, color = c.userBubble, fontSize = 13.sp) }
        item {
            val color = if (r.percent >= 75) OkColor else if (r.percent >= 50) PartColor else BadColor
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(22.dp)).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("${num(r.score)} / ${num(r.max)}", color = color, fontSize = 40.sp, style = MaterialTheme.typography.displaySmall)
                Text("${r.percent}%", color = color, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text(
                    tr(ar, "صح ${r.correct} · جزئي ${r.partial} · خطأ ${r.wrong} · من غير إجابة ${r.blank}", "Right ${r.correct} · Partial ${r.partial} · Wrong ${r.wrong} · Blank ${r.blank}"),
                    color = c.subtext, fontSize = 13.sp, textAlign = TextAlign.Center,
                )
                Text(tr(ar, "الوقت: ${clock(r.seconds)}", "Time: ${clock(r.seconds)}"), color = c.subtext, fontSize = 13.sp)
            }
        }
        if (r.items.any { it.type == "def" && it.yours != null } && !r.aiGraded) item {
            Text(tr(ar, "تصحيح أسئلة التعريف هنا تقدير آلي بسيط لأن كاندي ما قدرتش تصحّحها دلوقتي.", "Definition grading here is a simple estimate because Candy could not grade them right now."), color = c.subtext, fontSize = 12.sp)
        }
        if (r.bySource.size > 1) item {
            StudyLabel(tr(ar, "حسب الملف", "By file"))
            Spacer(Modifier.height(6.dp))
            r.bySource.forEach { StatBar(it) }
        }
        item {
            StudyLabel(tr(ar, "حسب نوع السؤال", "By question type"))
            Spacer(Modifier.height(6.dp))
            r.byType.forEach { StatBar(StudyStat(typeName(ar, it.name), it.earned, it.max)) }
        }
        item { StudyLabel(tr(ar, "الأسئلة", "Questions")) }
        itemsIndexed(r.items) { i, it ->
            val col = statusColor(it.status, c)
            val isOpen = open[it.id] == true
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(16.dp))
                    .clickable { open[it.id] = !isOpen }.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(statusMark(it.status), color = col, fontSize = 18.sp)
                    Spacer(Modifier.width(10.dp))
                    Text("${i + 1}. ${it.q}", color = c.text, modifier = Modifier.weight(1f), maxLines = if (isOpen) 20 else 2, style = TextStyle(textDirection = TextDirection.Content))
                    Text("${num(it.earned)}/${num(it.points)}", color = col, fontSize = 12.sp)
                }
                if (isOpen) {
                    Text(tr(ar, "إجابتك: ", "Your answer: ") + showValue(ar, it, it.yours, blank = true), color = c.subtext, fontSize = 13.sp, style = TextStyle(textDirection = TextDirection.Content))
                    Text(tr(ar, "الإجابة الصح: ", "Correct answer: ") + showValue(ar, it, it.answer, blank = false), color = OkColor, fontSize = 13.sp, style = TextStyle(textDirection = TextDirection.Content))
                    if (it.feedback.isNotBlank()) Text(it.feedback, color = c.text, fontSize = 13.sp)
                    if (it.explanation.isNotBlank()) Text(tr(ar, "ليه: ", "Why: ") + it.explanation, color = c.subtext, fontSize = 13.sp)
                    if (it.source.isNotBlank()) Text(tr(ar, "من: ", "From: ") + it.source, color = c.subtext, fontSize = 11.sp)
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                if (onMistakes != null) GlassButton(
                    onClick = onMistakes, colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta), modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(tr(ar, "اعمل اختبار من أخطائي", "Make an exam from my mistakes")) }
                if (onChallenge != null) GlassButton(
                    onClick = onChallenge, colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta), modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(tr(ar, "تحدّى أصحابك بالاختبار ده", "Challenge your friends with this exam")) }
                if (note != null) Text(note, color = c.subtext, fontSize = 13.sp)
                if (onRetake != null) GlassButton(
                    onClick = onRetake, colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta), modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(tr(ar, "حاول تاني بنفس الأسئلة", "Try the same questions again")) }
                TextButton(onClick = onNewOne, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text(tr(ar, "اختبار جديد", "A new exam"), color = c.userBubble) }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

private fun showValue(ar: Boolean, it: StudyItem, v: Any?, blank: Boolean): String = when {
    v == null -> if (blank) tr(ar, "(سبتها فاضية)", "(left blank)") else ""
    it.type == "mcq" -> (v as? Int)?.let { i -> it.options.getOrNull(i) } ?: ""
    it.type == "tf" -> if (v == true) tr(ar, "صح", "True") else tr(ar, "خطأ", "False")
    v is List<*> -> v.joinToString(when (it.type) { "order" -> " ← "; "table" -> " | "; else -> " / " })
    else -> v.toString()
}

@Composable
private fun StatBar(s: StudyStat) {
    val c = LocalCandy.current
    val frac = if (s.max > 0) (s.earned / s.max).toFloat().coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Row {
            Text(s.name, color = c.text, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1)
            Text("${num(s.earned)}/${num(s.max)}", color = c.subtext, fontSize = 12.sp)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.border)) {
            Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(if (frac >= 0.75f) OkColor else if (frac >= 0.5f) PartColor else BadColor))
        }
    }
}
