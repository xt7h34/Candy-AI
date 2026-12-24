package com.candyai

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking

/**
 * The study widget: the two nearest exams and what is left to study today. It draws from what the capsule already keeps (see [CapsuleStudy]),
 * counts the days itself so the countdown is right without the network, and asks the server for fresh numbers when Android updates it (about every 30 minutes).
 * A tap opens the planner.
 */
class PlanWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Store.init(context.applicationContext)
        render(context, manager, ids)
        if (Store.loginDone) {
            val pending = goAsync()
            thread {
                try { runBlocking { CapsuleStudy.refresh(force = true) }; update(context) } catch (_: Exception) { } finally { pending.finish() }
            }
        }
    }

    companion object {
        /** Draws every placed widget again from the saved numbers. */
        fun update(ctx: Context) {
            try {
                val m = AppWidgetManager.getInstance(ctx)
                val ids = m.getAppWidgetIds(ComponentName(ctx, PlanWidget::class.java))
                if (ids.isNotEmpty()) render(ctx, m, ids)
            } catch (_: Exception) { }
        }

        private fun span(ar: Boolean, minutes: Int): String {
            val h = minutes / 60
            val r = minutes % 60
            val hu = if (ar) "س" else "h"
            val mu = if (ar) "د" else "min"
            return when {
                h == 0 -> "$r $mu"
                r == 0 -> "$h $hu"
                else -> "$h $hu $r $mu"
            }
        }

        private val noteBg = intArrayOf(R.drawable.note_bg_0, R.drawable.note_bg_1, R.drawable.note_bg_2, R.drawable.note_bg_3, R.drawable.note_bg_4, R.drawable.note_bg_5)
        private val notePin = intArrayOf(R.drawable.pin_0, R.drawable.pin_1, R.drawable.pin_2, R.drawable.pin_3, R.drawable.pin_4, R.drawable.pin_5)

        private fun render(ctx: Context, m: AppWidgetManager, ids: IntArray) {
            val ar = Lang.code(ctx) == "ar"
            val data = CapsuleStudy.widgetData()
            val today = LocalDate.now()
            val upcoming = data?.first?.filter { !it.second.isBefore(today) }?.sortedBy { it.second }?.take(2) ?: emptyList()
            val left = data?.second ?: 0
            val v = RemoteViews(ctx.packageName, R.layout.plan_widget)

            // what is left to study today, on a small pill by the title
            if (upcoming.isNotEmpty() && left > 0) {
                v.setViewVisibility(R.id.pw_pill, View.VISIBLE)
                v.setTextViewText(R.id.pw_pill, (if (ar) "باقي النهارده: " else "Left today: ") + span(ar, left))
            } else {
                v.setViewVisibility(R.id.pw_pill, View.GONE)
            }

            // the two nearest exams as two note cards; close ones turn orange
            val cards = listOf(Triple(R.id.pw_c1, R.id.pw_in1, R.id.pw_p1), Triple(R.id.pw_c2, R.id.pw_in2, R.id.pw_p2))
            val days = listOf(R.id.pw_d1, R.id.pw_d2)
            val names = listOf(R.id.pw_n1, R.id.pw_n2)
            for (i in 0..1) {
                val (card, inner, pin) = cards[i]
                val e = upcoming.getOrNull(i)
                if (e == null) { v.setViewVisibility(card, View.INVISIBLE); continue }
                val d = ChronoUnit.DAYS.between(today, e.second).toInt()
                v.setViewVisibility(card, View.VISIBLE)
                v.setTextViewText(days[i], when (d) {
                    0 -> if (ar) "النهارده" else "Today"
                    1 -> if (ar) "بكره" else "Tomorrow"
                    else -> if (ar) "بعد $d يوم" else "In $d days"
                })
                v.setTextViewText(names[i], e.first)
                val tone = if (d <= 3) 4 else if (i == 0) 1 else 2
                v.setInt(inner, "setBackgroundResource", noteBg[tone])
                v.setImageViewResource(pin, notePin[tone])
            }
            if (upcoming.isEmpty()) {
                v.setViewVisibility(R.id.pw_empty, View.VISIBLE)
                v.setTextViewText(R.id.pw_empty, if (ar) "ضيف موادك وميعاد امتحاناتك في المخطط" else "Add your subjects and exam dates in the planner")
            } else {
                v.setViewVisibility(R.id.pw_empty, View.GONE)
            }

            val open = Intent(ctx, MainActivity::class.java).apply {
                putExtra("open_target", "plan")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val pi = PendingIntent.getActivity(ctx, 7201, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.pw_root, pi)
            for (id in ids) m.updateAppWidget(id, v)
        }
    }
}
