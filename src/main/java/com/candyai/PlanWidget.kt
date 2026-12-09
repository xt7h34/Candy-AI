package com.candyai

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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

        private fun render(ctx: Context, m: AppWidgetManager, ids: IntArray) {
            val ar = Lang.code(ctx) == "ar"
            val data = CapsuleStudy.widgetData()
            val today = LocalDate.now()
            val upcoming = data?.first?.filter { !it.second.isBefore(today) }?.sortedBy { it.second }?.take(2) ?: emptyList()
            val left = data?.second ?: 0
            val v = RemoteViews(ctx.packageName, R.layout.plan_widget)
            v.setTextViewText(R.id.plan_title, if (ar) "🗓️ مخطط المذاكرة" else "🗓️ Study planner")
            fun line(e: Pair<String, LocalDate>): String {
                val d = ChronoUnit.DAYS.between(today, e.second).toInt()
                val when_ = when (d) {
                    0 -> if (ar) "النهارده" else "today"
                    1 -> if (ar) "بكره" else "tomorrow"
                    else -> if (ar) "بعد $d يوم" else "in $d days"
                }
                return e.first + " · " + when_
            }
            if (upcoming.isEmpty()) {
                v.setTextViewText(R.id.plan_l1, if (ar) "مفيش امتحانات مضافة" else "No exams added")
                v.setTextViewText(R.id.plan_l2, if (ar) "افتح المخطط وضيف موادك" else "Open the planner and add your subjects")
                v.setTextViewText(R.id.plan_left, "")
            } else {
                v.setTextViewText(R.id.plan_l1, line(upcoming[0]))
                v.setTextViewText(R.id.plan_l2, if (upcoming.size > 1) line(upcoming[1]) else "")
                v.setTextViewText(R.id.plan_left, if (left > 0) (if (ar) "باقي النهارده: " else "Left today: ") + span(ar, left) else "")
            }
            val open = Intent(ctx, MainActivity::class.java).apply {
                putExtra("open_target", "plan")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val pi = PendingIntent.getActivity(ctx, 7201, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.plan_root, pi)
            for (id in ids) m.updateAppWidget(id, v)
        }
    }
}
