package com.candyai

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

/** Asks the app to open a work (from a capsule card): MainActivity watches [request] and shows the work. */
internal object WorkOpen {
    var request by mutableStateOf<String?>(null)
}

/** Which tools (html works) the person opens, for the capsule card "you have not opened your tool since yesterday". */
internal object ToolUseLogic {
    class Entry(val id: String, val title: String, val last: Long, val n: Int, val cardAt: Long)

    const val DAY = 24 * 3600_000L

    /** The tool worth a card now, or null: used at least twice (or starred), idle from 20 hours up to 3 weeks, and not the subject of a card in the last 3 days. */
    fun choose(entries: List<Entry>, pinned: Set<String>, now: Long): Entry? =
        entries.filter {
            val idle = now - it.last
            (it.n >= 2 || it.id in pinned) && idle >= 20 * 3600_000L && idle <= 21 * DAY && (it.cardAt == 0L || now - it.cardAt >= 3 * DAY)
        }.sortedWith(compareByDescending<Entry> { it.id in pinned }.thenByDescending { it.n }.thenByDescending { it.last }).firstOrNull()

    /** Whole days since the last open, at least 1. */
    fun days(e: Entry, now: Long): Int = ((now - e.last) / DAY).toInt().coerceAtLeast(1)

    /** Automatic fixing: at most two tries a day for one work, so a bug Candy cannot fix does not loop. */
    fun canAutoFix(triesToday: Int): Boolean = triesToday < 2
}

internal object ToolUse {
    private const val FILE = "tool_use"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private fun read(ctx: Context): JSONObject = try { JSONObject(prefs(ctx).getString("tools", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
    private fun write(ctx: Context, o: JSONObject) {
        // keep the 40 most recent tools only
        if (o.length() > 40) {
            val keep = o.keys().asSequence().sortedByDescending { o.getJSONObject(it).optLong("last") }.take(40).toSet()
            for (k in o.keys().asSequence().toList()) if (k !in keep) o.remove(k)
        }
        prefs(ctx).edit().putString("tools", o.toString()).apply()
    }

    /** A tool was opened (opening again within 10 minutes is not counted twice). */
    fun note(ctx: Context, id: String, title: String) {
        val o = read(ctx)
        val now = System.currentTimeMillis()
        val e = o.optJSONObject(id) ?: JSONObject()
        val counted = now - e.optLong("last") >= 10 * 60_000L || e.optInt("n") == 0
        e.put("t", title.take(60)).put("last", now).put("n", e.optInt("n") + if (counted) 1 else 0)
        o.put(id, e)
        write(ctx, o)
    }

    fun forget(ctx: Context, id: String) { val o = read(ctx); o.remove(id); write(ctx, o) }

    /** One card a day at most, for the tool that fits best, or null. */
    fun pick(ctx: Context): Cap.Say? {
        val today = java.time.LocalDate.now().toString()
        if (prefs(ctx).getString("card_day", "") == today) return null
        val o = read(ctx)
        val entries = o.keys().asSequence().map { k -> o.getJSONObject(k).let { ToolUseLogic.Entry(k, it.optString("t"), it.optLong("last"), it.optInt("n"), it.optLong("card")) } }.toList()
        val now = System.currentTimeMillis()
        val e = ToolUseLogic.choose(entries, Pins.all(ctx).filter { it.startsWith("a:") }.map { it.removePrefix("a:") }.toSet(), now) ?: return null
        prefs(ctx).edit().putString("card_day", today).apply()
        o.getJSONObject(e.id).put("card", now)
        write(ctx, o)
        val days = ToolUseLogic.days(e, now)
        val title = if (days == 1) ctx.getString(R.string.capsule_tool_q_yesterday, e.title) else ctx.getString(R.string.capsule_tool_q, e.title, days)
        return Cap.Say(
            title, null,
            listOf(
                CapChip(ctx.getString(R.string.capsule_tool_open), true, CapAction.Run { WorkOpen.request = e.id }),
                CapChip(ctx.getString(R.string.capsule_tool_later), false, CapAction.Dismiss),
            ),
            10_000,
        )
    }

    // ── automatic fixing: how many times Candy was asked on its own for a work today
    fun autoTries(ctx: Context, id: String): Int {
        val p = prefs(ctx)
        val today = java.time.LocalDate.now().toString()
        return if (p.getString("fix_day", "") == today) p.getInt("fix_$id", 0) else 0
    }

    fun bumpAutoTries(ctx: Context, id: String) {
        val p = prefs(ctx)
        val today = java.time.LocalDate.now().toString()
        val e = p.edit()
        if (p.getString("fix_day", "") != today) {
            for (k in p.all.keys) if (k.startsWith("fix_") && k != "fix_day") e.remove(k)
            e.putString("fix_day", today)
        }
        e.putInt("fix_$id", (if (p.getString("fix_day", "") == today) p.getInt("fix_$id", 0) else 0) + 1).apply()
    }
}
