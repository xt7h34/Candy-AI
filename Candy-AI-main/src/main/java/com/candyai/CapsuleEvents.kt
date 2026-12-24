package com.candyai

import android.content.Context
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/**
 * Following up on what was said in the chat. When someone says "I have an interview on Thursday", the server notes the event
 * (a short general name and the day, never the message). The capsule then wishes luck on the day and asks how it went after it,
 * once each, and never again if the person says so. The list is kept here so the capsule can decide without waiting for the network.
 */
internal object CapsuleEvents {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun lively() = CapsuleBrain.lively()

    private fun str(ctx: Context, calm: Int, playful: Int, vararg args: Any): String =
        ctx.getString(if (lively()) playful else calm, *args)

    fun cached(): List<ChatEvent> = try {
        val arr = JSONArray(Store.capsuleEventsJson)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            ChatEvent(
                o.getString("id"), o.getString("event"), o.getString("day"),
                if (o.isNull("time")) null else o.optString("time"),
                o.optBoolean("m", false), o.optBoolean("a", false),
            )
        }
    } catch (e: Exception) {
        emptyList()
    }

    private fun save(list: List<ChatEvent>) {
        val arr = JSONArray()
        for (e in list) {
            arr.put(
                JSONObject().put("id", e.id).put("event", e.event).put("day", e.day)
                    .put("time", e.time ?: JSONObject.NULL).put("m", e.morningDone).put("a", e.afterDone),
            )
        }
        Store.capsuleEventsJson = arr.toString()
    }

    /** Asks the server for the latest list, and waits for it only a moment. Any failure just keeps the list that was already here. */
    suspend fun refresh() {
        try {
            val list = withTimeoutOrNull(2500) { Api.events() } ?: return
            save(list)
        } catch (_: Exception) {
        }
    }

    /** Remembers the answer here at once and tells the server in the background. "dismiss" and "after" take the event off the list. */
    fun mark(id: String, action: String) {
        val list = cached()
        save(
            when (action) {
                "morning" -> list.map { if (it.id == id) ChatEvent(it.id, it.event, it.day, it.time, true, it.afterDone) else it }
                else -> list.filter { it.id != id }
            },
        )
        scope.launch { try { Api.eventMark(id, action) } catch (_: Exception) { } }
    }

    /** The card is about to be shown: it counts as told now, so an ignored card does not come back every time the chat opens. */
    private fun consume(e: ChatEvent, action: String) {
        save(cached().map { if (it.id == e.id) ChatEvent(it.id, it.event, it.day, it.time, it.morningDone || action == "morning", it.afterDone || action == "after") else it })
        scope.launch { try { Api.eventMark(e.id, action) } catch (_: Exception) { } }
    }

    /** The person asked to forget an event: gone here at once, and on the server. */
    fun forget(id: String) {
        save(cached().filter { it.id != id })
        scope.launch { try { Api.eventRemove(id) } catch (_: Exception) { } }
    }

    fun forgetAll() {
        save(emptyList())
        scope.launch { try { Api.eventsClear() } catch (_: Exception) { } }
    }

    private fun isOver(e: ChatEvent, today: LocalDate, now: LocalTime): Boolean {
        val d = try { LocalDate.parse(e.day) } catch (_: Exception) { return false }
        if (d.isBefore(today)) return true
        if (d != today || e.time == null) return false
        val t = try { LocalTime.parse(e.time) } catch (_: Exception) { return false }
        return t.toSecondOfDay() + 2 * 3600 <= now.toSecondOfDay()   // two hours after it started
    }

    /** One card about an event, or null. Asking how it went comes before wishing luck for today. */
    fun pick(ctx: Context): Cap.Say? {
        val list = cached()
        if (list.isEmpty()) return null
        val today = LocalDate.now()
        val now = LocalTime.now()
        val stop = { id: String -> CapChip(ctx.getString(R.string.capsule_ev_stop), false, CapAction.Mark(id, "dismiss", ctx.getString(R.string.capsule_ev_stop_r))) }

        list.firstOrNull { !it.afterDone && isOver(it, today, now) }?.let { e ->
            consume(e, "after")
            return Cap.Say(
                str(ctx, R.string.capsule_ev_after_calm, R.string.capsule_ev_after_playful, e.event), null,
                listOf(
                    CapChip(ctx.getString(R.string.capsule_ev_good), true, CapAction.Mark(e.id, "after", str(ctx, R.string.capsule_ev_good_r_calm, R.string.capsule_ev_good_r_playful))),
                    CapChip(ctx.getString(R.string.capsule_ev_bad), false, CapAction.Mark(e.id, "after", str(ctx, R.string.capsule_ev_bad_r_calm, R.string.capsule_ev_bad_r_playful))),
                    stop(e.id),
                ),
                14_000,
            )
        }
        list.firstOrNull { e ->
            e.day == today.toString() && !e.morningDone && !isOver(e, today, now) &&
                (e.time == null || (try { LocalTime.parse(e.time).isAfter(now) } catch (_: Exception) { true }))
        }?.let { e ->
            consume(e, "morning")
            return Cap.Say(
                str(ctx, R.string.capsule_ev_morning_calm, R.string.capsule_ev_morning_playful, e.event), null,
                listOf(
                    CapChip(ctx.getString(R.string.capsule_ev_thanks), true, CapAction.Mark(e.id, "morning", str(ctx, R.string.capsule_ev_thanks_r_calm, R.string.capsule_ev_thanks_r_playful))),
                    stop(e.id),
                ),
                12_000,
            )
        }
        return null
    }
}
