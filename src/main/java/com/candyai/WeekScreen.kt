package com.candyai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.ByteArrayOutputStream
import java.time.LocalDate

private fun wt(ar: Boolean, a: String, e: String) = if (ar) a else e

private fun spanText(ar: Boolean, minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> wt(ar, "$m د", "$m min")
        m == 0 -> wt(ar, "$h س", "$h h")
        else -> wt(ar, "$h س و$m د", "$h h $m min")
    }
}

/** What the weekly summary says, as (label, value) lines. The same lines go on the screen and on the picture. */
internal object WeekCard {
    fun rows(s: WeekStats, ar: Boolean): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        out.add(wt(ar, "رسايلك لكاندي", "Messages to Candy") to "${s.messages}")
        out.add(wt(ar, "أيام نشطة", "Active days") to wt(ar, "${s.activeDays} من 7", "${s.activeDays} of 7"))
        if (s.studyMinutes > 0) out.add(wt(ar, "مذاكرة", "Study time") to spanText(ar, s.studyMinutes))
        if (s.cards > 0) out.add(wt(ar, "بطاقات اتراجعت", "Cards reviewed") to "${s.cards}")
        if (s.quizzes > 0) out.add(wt(ar, "اختبارات", "Tests taken") to "${s.quizzes}" + (s.avgPercent?.let { wt(ar, " (متوسط $it%)", " (avg $it%)") } ?: ""))
        if (s.eventsTotal > 0) out.add(wt(ar, "مواعيد اتعملت", "Plans done") to wt(ar, "${s.eventsDone} من ${s.eventsTotal}", "${s.eventsDone} of ${s.eventsTotal}"))
        if (s.notes > 0) out.add(wt(ar, "ملاحظات جديدة", "New notes") to "${s.notes}")
        return out
    }

    fun isQuiet(s: WeekStats) = s.messages == 0 && s.studyMinutes == 0 && s.cards == 0 && s.quizzes == 0 && s.eventsTotal == 0 && s.notes == 0

    private fun ints(c: Long) = c.toInt()

    /** The shareable picture (PNG), drawn by hand so it looks the same on every phone. */
    fun render(s: WeekStats, ar: Boolean): ByteArray {
        val w = 1080
        val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val bg = Paint().apply { shader = LinearGradient(0f, 0f, 0f, h.toFloat(), ints(0xFFFDBCD5), ints(0xFFFD75AD), Shader.TileMode.CLAMP) }
        cv.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
        val card = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ints(0xF5FFFFFF) }
        cv.drawRoundRect(RectF(60f, 60f, w - 60f, h - 60f), 56f, 56f, card)

        val dir = if (ar) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR
        val left = 130f
        val width = (w - 260)
        var y = 130f

        fun layout(text: String, size: Float, color: Int, bold: Boolean, align: Layout.Alignment): StaticLayout {
            val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color; textSize = size; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
            return StaticLayout.Builder.obtain(text, 0, text.length, p, width).setAlignment(align).setTextDirection(dir).setIncludePad(false).build()
        }
        fun draw(l: StaticLayout, atY: Float) { cv.save(); cv.translate(left, atY); l.draw(cv); cv.restore() }

        val ink = ints(0xFF3A2230)
        val soft = ints(0xFF8A6577)
        val title = layout(wt(ar, "ملخص أسبوعك 🍬", "Your week 🍬"), 74f, ink, true, Layout.Alignment.ALIGN_NORMAL)
        draw(title, y); y += title.height + 14f
        val range = layout("${s.from}  →  ${s.to}", 36f, soft, false, Layout.Alignment.ALIGN_NORMAL)
        draw(range, y); y += range.height + 56f

        if (isQuiet(s)) {
            val q = layout(wt(ar, "الأسبوع ده كان هادي. هنبدأ الأسبوع الجاي سوا.", "A quiet week. Let us start the next one together."), 48f, ink, false, Layout.Alignment.ALIGN_NORMAL)
            draw(q, y); y += q.height + 40f
        } else {
            for ((label, value) in rows(s, ar)) {
                val a = layout(label, 46f, soft, false, Layout.Alignment.ALIGN_NORMAL)
                val b = layout(value, 54f, ink, true, Layout.Alignment.ALIGN_OPPOSITE)
                draw(a, y + (b.height - a.height) / 2f); draw(b, y)
                y += b.height + 34f
            }
        }
        if (s.topChats.isNotEmpty()) {
            y += 20f
            val t = layout(wt(ar, "أكتر محادثاتك", "Your busiest chats"), 44f, soft, true, Layout.Alignment.ALIGN_NORMAL)
            draw(t, y); y += t.height + 18f
            for (chat in s.topChats) {
                val name = chat.title.ifBlank { wt(ar, "محادثة", "Chat") }
                val l = layout("• $name", 44f, ink, false, Layout.Alignment.ALIGN_NORMAL)
                if (y + l.height > h - 180f) break
                draw(l, y); y += l.height + 14f
            }
        }
        val foot = layout(wt(ar, "كاندي · صاحبك الذكي", "Candy · your smart friend"), 36f, soft, false, Layout.Alignment.ALIGN_NORMAL)
        draw(foot, h - 60f - 40f - foot.height)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }
}

/** The weekly summary: the numbers of the last 7 days, and a button to share them as a picture. */
@Composable
fun WeekScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val ar = Lang.code(ctx) == "ar"
    val c = LocalCandy.current
    var stats by remember { mutableStateOf<WeekStats?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try { stats = Api.weekSummary() } catch (e: Exception) { error = errorMessage(ctx, e) }
    }
    BackHandler { onBack() }

    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(title = wt(ar, "ملخص أسبوعك", "Your week"), onBack = onBack)
        val s = stats
        if (s == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (error != null) Text(error ?: "", color = c.userBubble, modifier = Modifier.padding(24.dp)) else CircularProgressIndicator(color = c.accent)
            }
        } else {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(20.dp)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("${s.from}  →  ${s.to}", color = c.subtext, fontSize = 12.sp)
                    if (WeekCard.isQuiet(s)) {
                        Text(wt(ar, "الأسبوع ده كان هادي. هنبدأ الأسبوع الجاي سوا.", "A quiet week. Let us start the next one together."), color = c.text)
                    } else {
                        WeekCard.rows(s, ar).forEach { (label, value) ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(label, color = c.subtext, modifier = Modifier.weight(1f))
                                Text(value, color = c.text, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
                if (s.topChats.isNotEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(20.dp)).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(wt(ar, "أكتر محادثاتك", "Your busiest chats"), color = c.text, style = MaterialTheme.typography.titleMedium)
                        s.topChats.forEach { chat ->
                            Text("• " + chat.title.ifBlank { wt(ar, "محادثة", "Chat") }, color = c.subtext, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content))
                        }
                    }
                }
                GlassButton(
                    onClick = { try { ImageKit.share(ctx, WeekCard.render(s, ar)) } catch (_: Exception) { } },
                    colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text(wt(ar, "شارك كصورة", "Share as a picture")) }
                Text(
                    wt(ar, "الأرقام بتتحسب من نشاطك على السيرفر، ومفيش نص رسايل فيها. الصورة بتتعمل على جوالك وانت اللي بتقرر تشاركها.",
                        "The numbers come from your activity on the server and hold no message text. The picture is made on your phone and you decide whether to share it."),
                    color = c.subtext, fontSize = 12.sp,
                )
            }
        }
    }
}

/** A card on the capsule once a week, on the day you pick, only if you turned it on. */
internal object CapsuleWeek {
    fun pick(ctx: Context): Cap.Say? {
        if (!Store.capsuleTypeWeekly) return null
        val today = LocalDate.now()
        if (today.dayOfWeek.value != Store.weekDay || Store.capsuleWeekDone == today.toString()) return null
        Store.capsuleWeekDone = today.toString()
        return Cap.Say(
            ctx.getString(R.string.capsule_week_title), null,
            listOf(
                CapChip(ctx.getString(R.string.capsule_week_open), true, CapAction.OpenWeek),
                CapChip(ctx.getString(R.string.capsule_week_later), false, CapAction.Answer(ctx.getString(R.string.capsule_week_later_r))),
            ),
            12_000,
        )
    }
}
