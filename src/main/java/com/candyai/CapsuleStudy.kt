package com.candyai

import android.content.Context
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/**
 * The countdown to your exams, from the study planner. Once a day, when an exam is a week away or less, the capsule says how many days
 * are left and how much study is left for today, with a button that opens the planner. It follows the same limits as every other card
 * (cards a day, gap, quiet hours) and has its own switch. Nothing is stored beyond the subject names and exam days the planner already has.
 */
internal object CapsuleStudy {
    private const val FRESH_MS = 30 * 60_000L

    private class Exam(val name: String, val day: LocalDate)

    private fun read(): Triple<List<Exam>, Int, String>? = try {
        val raw = Store.capsuleStudyJson
        if (raw.isBlank()) null else {
            val o = JSONObject(raw)
            val a = o.getJSONArray("exams")
            Triple(
                (0 until a.length()).map { val x = a.getJSONObject(it); Exam(x.getString("n"), LocalDate.parse(x.getString("d"))) },
                o.optInt("left"), o.optString("day"),
            )
        }
    } catch (_: Exception) { null }

    /** Asks the planner for the latest, at most every half hour, and waits only a moment. A failure keeps what is already here. */
    suspend fun refresh() {
        try {
            val saved = try { JSONObject(Store.capsuleStudyJson.ifBlank { "{}" }).optLong("at") } catch (_: Exception) { 0L }
            if (System.currentTimeMillis() - saved < FRESH_MS) return
            val p = withTimeoutOrNull(2500) { Api.planGet() } ?: return
            val exams = JSONArray()
            for (s in p.subjects) if (s.daysLeft >= 0) exams.put(JSONObject().put("n", s.name).put("d", s.examDay))
            val left = p.todayTasks.filter { !it.done }.sumOf { it.minutes }
            Store.capsuleStudyJson = JSONObject().put("exams", exams).put("left", left).put("day", LocalDate.now().toString())
                .put("at", System.currentTimeMillis()).toString()
        } catch (_: Exception) {
        }
    }

    private fun span(ctx: Context, minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h == 0 -> ctx.getString(R.string.capsule_study_m, m)
            m == 0 -> ctx.getString(R.string.capsule_study_h, h)
            else -> ctx.getString(R.string.capsule_study_hm, h, m)
        }
    }

    /** One card about the nearest exam within a week, once a day, or null. */
    fun pick(ctx: Context): Cap.Say? {
        val today = LocalDate.now()
        if (Store.capsuleStudyDay == today.toString()) return null
        val (exams, left, day) = read() ?: return null
        val near = exams.map { it to ChronoUnit.DAYS.between(today, it.day).toInt() }
            .filter { it.second in 0..7 }.minByOrNull { it.second } ?: return null
        Store.capsuleStudyDay = today.toString()
        val (exam, days) = near
        val title = when (days) {
            0 -> ctx.getString(R.string.capsule_study_today, exam.name)
            1 -> ctx.getString(R.string.capsule_study_tomorrow, exam.name)
            else -> ctx.getString(R.string.capsule_study_days, exam.name, days)
        }
        // the study time left is only worth saying if it was counted today
        val line = if (days > 0 && day == today.toString() && left > 0) ctx.getString(R.string.capsule_study_left, span(ctx, left)) else null
        return Cap.Say(
            title, line,
            listOf(
                CapChip(ctx.getString(R.string.capsule_study_open), true, CapAction.OpenPlanner),
                CapChip(ctx.getString(R.string.capsule_study_ok), false, CapAction.Answer(ctx.getString(R.string.capsule_study_ok_r))),
            ),
            12_000,
        )
    }
}
