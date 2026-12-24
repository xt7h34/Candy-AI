package com.candyai

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.launch

private fun pt(ar: Boolean, a: String, e: String) = if (ar) a else e
private val PlanGood = Color(0xFF3DDC84)
private val PlanWarn = Color(0xFFFFC107)

private fun minutesText(ar: Boolean, m: Int): String {
    val h = m / 60
    val r = m % 60
    return when {
        h == 0 -> pt(ar, "$r د", "$r min")
        r == 0 -> pt(ar, "$h س", "$h h")
        else -> pt(ar, "$h س و$r د", "$h h $r min")
    }
}

private fun dayLabel(ar: Boolean, day: String, long: Boolean = true): String = try {
    val d = LocalDate.parse(day)
    val loc = Locale(if (ar) "ar" else "en")
    d.dayOfWeek.getDisplayName(if (long) java.time.format.TextStyle.FULL else java.time.format.TextStyle.SHORT, loc) + " " + d.dayOfMonth + "/" + d.monthValue
} catch (_: Exception) { day }

/** 0 = Sunday ... 6 = Saturday, the same as the server. */
private fun weekdayName(ar: Boolean, idx: Int): String =
    DayOfWeek.of(if (idx == 0) 7 else idx).getDisplayName(java.time.format.TextStyle.SHORT, Locale(if (ar) "ar" else "en"))

/**
 * The study planner: your subjects with exam dates and the hours you need, a plan for today, the coming days and a countdown.
 * The plan is plain arithmetic on the server: what you did not finish is spread over the coming days, and a subject you cannot fit before its exam is flagged.
 */
@Composable
fun PlannerScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val ar = Lang.code(ctx) == "ar"
    val c = LocalCandy.current
    val scope = rememberCoroutineScope()
    var plan by remember { mutableStateOf<PlanState?>(null) }
    var notebooks by remember { mutableStateOf<List<ReviewNb>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<PlanSubject?>(null) }
    var adding by remember { mutableStateOf(false) }
    var focusMsg by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        try { plan = Api.planGet().also { CapsuleStudy.store(it) } } catch (e: Exception) { error = errorMessage(ctx, e) }
        try { notebooks = Api.reviewToday().notebooks } catch (_: Exception) { }
    }
    BackHandler { onBack() }

    fun go(block: suspend () -> PlanState) {
        scope.launch {
            error = null
            try { plan = block().also { CapsuleStudy.store(it) } } catch (e: Exception) { error = errorMessage(ctx, e) }
        }
    }

    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(title = pt(ar, "مخطط المذاكرة", "Study planner"), onBack = onBack)
        val p = plan
        if (p == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (error != null) Text(error ?: "", color = c.userBubble, modifier = Modifier.padding(24.dp)) else CircularProgressIndicator(color = c.accent)
            }
        } else {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                error?.let { Text(it, color = c.userBubble, fontSize = 13.sp) }
                if (p.subjects.isEmpty()) {
                    PlanCard {
                        Text(pt(ar, "ضيف موادك وميعاد كل امتحان", "Add your subjects and exam dates"), color = c.text, style = MaterialTheme.typography.titleMedium)
                        Text(
                            pt(ar, "قولي كل مادة محتاجة كام ساعة وامتحانها إمتى، وكاندي تعمل لك خطة كل يوم وتعيد ترتيبها لو فاتك يوم.",
                                "Tell me how many hours each subject needs and when its exam is, and Candy builds a plan for every day and re-plans if you miss one."),
                            color = c.subtext, fontSize = 13.sp,
                        )
                    }
                } else {
                    TodaySection(ar, p, onFocus = { t -> Seen.mark("focus"); Focus.startFocus(ctx, t.id, t.name); focusMsg = true }, onToggle = { t -> go { Api.planDone(t.id, !t.done) } })
                    if (focusMsg) Text(pt(ar, "بدأت جلسة تركيز 25 دقيقة. المؤقت في الكبسولة، وبعدها راحة 5 دقايق.", "A 25 minute focus session started. The timer is in the capsule, then a 5 minute break."), color = c.subtext, fontSize = 12.sp)
                    SubjectsSection(ar, p) { editing = it }
                    if (p.upcoming.isNotEmpty()) UpcomingSection(ar, p)
                }
                GlassButton(
                    onClick = { adding = true },
                    colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text(pt(ar, "ضيف مادة", "Add a subject")) }
                SettingsSection(ar, p) { m, rest -> go { Api.planSettings(m, rest) } }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (adding || editing != null) {
        val ed = editing
        SubjectDialog(
            ar = ar, initial = ed, notebooks = notebooks,
            onSave = { name, day, hours, nb ->
                val id = ed?.id
                adding = false; editing = null
                go { Api.planSaveSubject(id, name, day, hours, nb) }
            },
            onDelete = if (ed != null) ({ editing = null; go { Api.planRemoveSubject(ed.id) } }) else null,
            onDismiss = { adding = false; editing = null },
        )
    }
}

@Composable
private fun PlanCard(content: @Composable () -> Unit) {
    val c = LocalCandy.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun TodaySection(ar: Boolean, p: PlanState, onFocus: (PlanTask) -> Unit, onToggle: (PlanTask) -> Unit) {
    val c = LocalCandy.current
    val total = p.todayTasks.sumOf { it.minutes }
    val done = p.todayTasks.filter { it.done }.sumOf { it.minutes }
    PlanCard {
        Text(pt(ar, "النهارده", "Today"), color = c.text, style = MaterialTheme.typography.titleMedium)
        if (p.missedMinutes > 0) {
            Text(
                pt(ar, "فاتك ${minutesText(ar, p.missedMinutes)} الأسبوع ده، واتوزّعت على الأيام الجاية.", "You missed ${minutesText(ar, p.missedMinutes)} this week; it was spread over the coming days."),
                color = PlanWarn, fontSize = 12.sp,
            )
        }
        if (p.restToday && p.todayTasks.isEmpty()) {
            Text(pt(ar, "النهارده يوم راحة. استمتع بيه.", "Today is a rest day. Enjoy it."), color = c.subtext, fontSize = 13.sp)
        } else if (p.todayTasks.isEmpty()) {
            Text(pt(ar, "مفيش مذاكرة مطلوبة النهارده.", "No study planned for today."), color = c.subtext, fontSize = 13.sp)
        } else {
            Text(pt(ar, "خلصت ${minutesText(ar, done)} من ${minutesText(ar, total)}", "Done ${minutesText(ar, done)} of ${minutesText(ar, total)}"), color = c.subtext, fontSize = 12.sp)
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.border)) {
                Box(Modifier.fillMaxWidth((done.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f)).height(6.dp).background(c.cta))
            }
            p.todayTasks.forEach { t ->
                Row(Modifier.fillMaxWidth().clickable { onToggle(t) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(if (t.done) PlanGood else Color.Transparent).border(2.dp, if (t.done) PlanGood else c.border, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { if (t.done) Text("✓", color = Color.Black, fontSize = 15.sp) }
                    Spacer(Modifier.width(12.dp))
                    Text(t.name, color = if (t.done) c.subtext else c.text, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content))
                    Text(minutesText(ar, t.minutes), color = c.subtext, fontSize = 13.sp)
                    if (!t.done) TextButton(onClick = { onFocus(t) }) { Text("▶ 25", color = c.cta, fontSize = 12.sp) }
                }
            }
        }
    }
}

@Composable
private fun SubjectsSection(ar: Boolean, p: PlanState, onEdit: (PlanSubject) -> Unit) {
    val c = LocalCandy.current
    PlanCard {
        Text(pt(ar, "موادك", "Your subjects"), color = c.text, style = MaterialTheme.typography.titleMedium)
        p.subjects.forEach { s ->
            val past = s.daysLeft <= 0
            val need = (s.hours * 60).toInt().coerceAtLeast(1)
            Column(Modifier.fillMaxWidth().clickable(enabled = true) { onEdit(s) }.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.name, color = c.text, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content))
                    Text(
                        if (past) pt(ar, "خلص", "done") else if (s.daysLeft == 1) pt(ar, "بكره", "tomorrow") else pt(ar, "باقي ${s.daysLeft} يوم", "${s.daysLeft} days left"),
                        color = if (!past && s.daysLeft <= 3) PlanWarn else c.subtext, fontSize = 13.sp,
                    )
                }
                Text(dayLabel(ar, s.examDay) + " · " + pt(ar, "عملت ${minutesText(ar, s.loggedMinutes)} من ${minutesText(ar, need)}", "done ${minutesText(ar, s.loggedMinutes)} of ${minutesText(ar, need)}"), color = c.subtext, fontSize = 12.sp)
                Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(c.border)) {
                    Box(Modifier.fillMaxWidth((s.loggedMinutes.toFloat() / need).coerceIn(0f, 1f)).height(5.dp).background(c.cta))
                }
                if (s.shortMinutes > 0) {
                    Text(
                        pt(ar, "مش هتلحق قبل الامتحان: ناقص حوالي ${minutesText(ar, s.shortMinutes)}. زوّد ساعات اليوم أو قلّل ساعات المادة.",
                            "Not enough time before the exam: about ${minutesText(ar, s.shortMinutes)} short. Add daily hours or lower this subject's hours."),
                        color = PlanWarn, fontSize = 12.sp,
                    )
                }
                if (s.weak) Text(pt(ar, "فيه بطاقات بتنساها في دفترها، فزوّدنا وقتها شوية.", "You keep forgetting some of its cards, so it gets a bit more time."), color = c.subtext, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun UpcomingSection(ar: Boolean, p: PlanState) {
    val c = LocalCandy.current
    PlanCard {
        Text(pt(ar, "الأيام الجاية", "Coming days"), color = c.text, style = MaterialTheme.typography.titleMedium)
        p.upcoming.forEach { d ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                Text(dayLabel(ar, d.day, long = false), color = c.subtext, fontSize = 12.sp, modifier = Modifier.width(84.dp))
                Text(d.items.joinToString("، ") { it.name + " " + minutesText(ar, it.minutes) }, color = c.text, fontSize = 13.sp, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content))
            }
        }
    }
}

@Composable
private fun SettingsSection(ar: Boolean, p: PlanState, onChange: (Int, List<Int>) -> Unit) {
    val c = LocalCandy.current
    PlanCard {
        Text(pt(ar, "وقتك", "Your time"), color = c.text, style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(pt(ar, "مذاكرة كل يوم", "Study per day"), color = c.subtext, modifier = Modifier.weight(1f), fontSize = 13.sp)
            TextButton(onClick = { if (p.minutesPerDay > 30) onChange(p.minutesPerDay - 30, p.restDays) }) { Text("−", color = c.userBubble, fontSize = 20.sp) }
            Text(minutesText(ar, p.minutesPerDay), color = c.text)
            TextButton(onClick = { if (p.minutesPerDay < 720) onChange(p.minutesPerDay + 30, p.restDays) }) { Text("+", color = c.userBubble, fontSize = 20.sp) }
        }
        Text(pt(ar, "أيام الراحة (مفيش مذاكرة فيها):", "Rest days (no study):"), color = c.subtext, fontSize = 13.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(6, 0, 1, 2, 3, 4, 5).forEach { idx ->
                val off = idx in p.restDays
                Box(
                    Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (off) c.cta else Color.Transparent).border(1.dp, if (off) c.cta else c.border, RoundedCornerShape(12.dp))
                        .clickable {
                            val next = if (off) p.restDays - idx else p.restDays + idx
                            if (next.size < 7) onChange(p.minutesPerDay, next)
                        },
                    contentAlignment = Alignment.Center,
                ) { Text(weekdayName(ar, idx), color = if (off) c.onCta else c.text, fontSize = 11.sp, maxLines = 1) }
            }
        }
    }
}

@Composable
private fun SubjectDialog(
    ar: Boolean, initial: PlanSubject?, notebooks: List<ReviewNb>,
    onSave: (String, String, Double, String?) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit,
) {
    val c = LocalCandy.current
    val minDay = LocalDate.now().plusDays(1)
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var date by remember { mutableStateOf(initial?.examDay?.let { try { LocalDate.parse(it) } catch (_: Exception) { null } }?.takeIf { !it.isBefore(minDay) } ?: LocalDate.now().plusDays(14)) }
    var hours by remember { mutableStateOf(initial?.hours ?: 8.0) }
    var nb by remember { mutableStateOf(initial?.notebookId) }
    fun bump(n: Long) { val d = date.plusDays(n); if (!d.isBefore(minDay)) date = d }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) pt(ar, "مادة جديدة", "New subject") else pt(ar, "تعديل المادة", "Edit subject")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(40) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text(pt(ar, "اسم المادة", "Subject name")) },
                )
                Text(pt(ar, "ميعاد الامتحان", "Exam date"), color = c.subtext, fontSize = 12.sp)
                Text(dayLabel(ar, date.toString()), color = c.text, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(onClick = { bump(-7) }) { Text(pt(ar, "−أسبوع", "−1 wk"), color = c.userBubble) }
                    TextButton(onClick = { bump(-1) }) { Text(pt(ar, "−يوم", "−1 d"), color = c.userBubble) }
                    TextButton(onClick = { bump(1) }) { Text(pt(ar, "+يوم", "+1 d"), color = c.userBubble) }
                    TextButton(onClick = { bump(7) }) { Text(pt(ar, "+أسبوع", "+1 wk"), color = c.userBubble) }
                }
                Text(pt(ar, "محتاج كام ساعة مذاكرة للمادة دي؟", "How many study hours does it need?"), color = c.subtext, fontSize = 12.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { if (hours > 1.0) hours -= 1.0 }) { Text("−", color = c.userBubble, fontSize = 20.sp) }
                    Text(minutesText(ar, (hours * 60).toInt()), color = c.text, style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { if (hours < 200.0) hours += 1.0 }) { Text("+", color = c.userBubble, fontSize = 20.sp) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    listOf(4.0 to pt(ar, "خفيفة", "light"), 8.0 to pt(ar, "متوسطة", "medium"), 14.0 to pt(ar, "تقيلة", "heavy")).forEach { (h, label) ->
                        TextButton(onClick = { hours = h }) { Text(label, color = if (hours == h) c.cta else c.subtext) }
                    }
                }
                val linked = notebooks.filter { it.cards > 0 }
                if (linked.isNotEmpty()) {
                    Text(pt(ar, "اربطها بدفتر (اختياري): لو بتنسى بطاقاته كاندي بتزوّد وقتها.", "Link a notebook (optional): if you forget its cards, Candy gives it more time."), color = c.subtext, fontSize = 12.sp)
                    linked.forEach { n ->
                        val on = nb == n.id
                        Text(
                            (if (on) "● " else "○ ") + n.name, color = if (on) c.cta else c.text,
                            modifier = Modifier.fillMaxWidth().clickable { nb = if (on) null else n.id }.padding(vertical = 6.dp),
                            style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim(), date.toString(), hours, nb) }, enabled = name.isNotBlank()) { Text(pt(ar, "حفظ", "Save"), color = c.cta) }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text(pt(ar, "حذف", "Delete"), color = c.userBubble) }
                TextButton(onClick = onDismiss) { Text(pt(ar, "إلغاء", "Cancel"), color = c.subtext) }
            }
        },
    )
}
