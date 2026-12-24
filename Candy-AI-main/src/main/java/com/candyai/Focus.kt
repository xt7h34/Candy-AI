package com.candyai

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The 25 / 5 study session: 25 minutes of focus, then a 5 minute break. It runs on the capsule's timer (the same one Candy sets for you), and when a
 * round ends the capsule cheers you on and offers the next step: the break, marking the planner task done, or another round.
 */
internal object Focus {
    private const val FOCUS_MIN = 25
    private const val BREAK_MIN = 5

    fun active(): Boolean = Store.focusPhase.isNotEmpty() && Store.capsuleTimerEnd > System.currentTimeMillis()

    fun startFocus(ctx: Context, taskId: String, subject: String) {
        Store.focusPhase = "focus"
        Store.focusTask = taskId
        Store.focusSubject = subject
        val ar = Lang.code(ctx) == "ar"
        Store.capsuleTimerLabel = (if (ar) "تركيز: " else "Focus: ") + subject
        Store.capsuleTimerEnd = System.currentTimeMillis() + FOCUS_MIN * 60_000L
    }

    private fun startBreak(ctx: Context) {
        Store.focusPhase = "break"
        Store.capsuleTimerLabel = if (Lang.code(ctx) == "ar") "راحة" else "Break"
        Store.capsuleTimerEnd = System.currentTimeMillis() + BREAK_MIN * 60_000L
    }

    private fun stop() {
        Store.focusPhase = ""
        Store.focusRounds = 0
        Store.capsuleTimerEnd = 0L
    }

    private fun markDone(taskId: String) {
        if (taskId.isBlank()) return
        CoroutineScope(Dispatchers.IO).launch {
            try { CapsuleStudy.store(Api.planDone(taskId, true)) } catch (_: Exception) { }
        }
    }

    /** The card for the end of a round or a break, or null if no focus session was running. */
    fun finished(ctx: Context): Cap.Say? {
        val phase = Store.focusPhase
        if (phase.isEmpty()) return null
        val ar = Lang.code(ctx) == "ar"
        val task = Store.focusTask
        val subject = Store.focusSubject
        return if (phase == "focus") {
            Store.focusRounds = Store.focusRounds + 1
            val n = Store.focusRounds
            val title = if (ar) listOf("برافو! خلّصت 25 دقيقة تركيز 👏", "ممتاز! جولة تركيز كاملة 🔥", "كمّلت من غير ما تقوم. فخورة بيك 🌟")[n % 3] else
                listOf("Bravo! 25 focused minutes 👏", "Great! A full focus round 🔥", "You stayed with it. Proud of you 🌟")[n % 3]
            Cap.Say(
                title, if (ar) "الجولة رقم $n النهارده في $subject." else "Round $n today on $subject.",
                listOf(
                    CapChip(if (ar) "خد راحة 5 دقايق" else "Take a 5 min break", true, CapAction.Run { startBreak(ctx) }),
                    CapChip(if (ar) "المهمة خلصت ✓" else "Task done ✓", false, CapAction.Run { markDone(task); stop() }),
                    CapChip(if (ar) "كفاية كده" else "That is enough", false, CapAction.Run { stop() }),
                ),
                20_000, 2,
            )
        } else {
            Cap.Say(
                if (ar) "الراحة خلصت ☕ تكمّل جولة تانية؟" else "Break over ☕ Another round?", null,
                listOf(
                    CapChip(if (ar) "ابدأ جولة" else "Start a round", true, CapAction.Run { startFocus(ctx, task, subject) }),
                    CapChip(if (ar) "كفاية كده" else "That is enough", false, CapAction.Run { stop() }),
                ),
                20_000, 2,
            )
        }
    }
}
