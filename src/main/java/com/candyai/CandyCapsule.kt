package com.candyai

import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import com.candyai.NewLook.concise
import androidx.compose.foundation.border
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Calendar
import java.util.Date
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The living capsule at the top of the chat. It is one small shape that grows and shrinks in place (no sheet, no menu):
 * a quiet label while Candy is idle, a wave while she listens, a spinner while she thinks, and now and then a small
 * card where she says good morning, asks how you are, or warns you about a reminder that is close.
 */
internal sealed interface Cap {
    data object Idle : Cap
    data object Listening : Cap
    data object Thinking : Cap
    data object Searching : Cap
    data object Success : Cap
    data object Sorry : Cap
    data class Alert(val left: Int, val limit: Int) : Cap

    /** A greeting, a question or a reminder, with the buttons under it. Compared by identity: every one is a new card. */
    class Say(val title: String, val line: String?, val chips: List<CapChip>, val millis: Int, val buzz: Int = 1) : Cap

    /** A voice message being played: pause, progress, speed and stop, right in the capsule. */
    data class Player(val pos: Int, val dur: Int, val paused: Boolean, val speed: Float) : Cap

    /** A timer Candy set for the person, counting down in the capsule. */
    data class Timer(val left: Long, val label: String) : Cap

    /** What Candy answers after you tap one of the buttons. */
    class Reply(val text: String) : Cap
}

internal class CapChip(val label: String, val primary: Boolean, val action: CapAction)

internal sealed interface CapAction {
    data object Dismiss : CapAction
    data object OpenNotes : CapAction
    class Answer(val reply: String) : CapAction

    /** A shortcut from the card that opens when the idle capsule is tapped: 0 ask by voice, 1 notes, 2 memory, 3 new chat, 4 look at my screen. */
    class Shortcut(val kind: Int) : CapAction

    /** Moves a reminder [minutes] later. */
    class Snooze(val id: String, val minutes: Int) : CapAction

    /** Opens the study planner. */
    data object OpenPlanner : CapAction

    /** Opens the weekly summary. */
    data object OpenWeek : CapAction

    /** Runs a small action (the focus session buttons). */
    class Run(val block: () -> Unit) : CapAction

    /** An answer about an event from the chat: remember it (and tell the server), then say [reply] if there is one. */
    class Mark(val id: String, val action: String, val reply: String?) : CapAction
}

/**
 * A message Candy sends to the capsule herself when the person asks her to ("send me one on the capsule"). The chat puts it here
 * and the capsule shows it as a card at once; there is nothing to confirm, and it does not count against the automatic cards.
 */
internal object CapsuleOutbox {
    class Msg(val title: String, val line: String?, val link: String? = null)

    var pending by mutableStateOf<Msg?>(null)
        private set

    /** [link]: a Google file Candy just made; the card then has an "Open" button for it. */
    fun say(title: String, line: String, link: String? = null) {
        val t = title.trim().take(60)
        if (t.isEmpty()) return
        pending = Msg(t, line.trim().take(140).ifEmpty { null }, link)
    }

    fun take(): Msg? { val m = pending; pending = null; return m }
}

/**
 * Decides what Candy says on her own. She has no limits of her own: the person picks them (cards a day, a gap, quiet hours, kinds of cards).
 * Each reminder and event is told once, each question of the day once. Her style follows the character in the settings: playful for
 * "friend", calm for the others, and calm for the rest of the day after the person said they were tired.
 */
internal object CapsuleBrain {
    private const val SOON_MS = 60 * 60 * 1000L

    /** Playful for the "friend" character, calm for the others, and calm for everyone for the rest of the day after the person said they were tired. */
    internal fun lively(): Boolean = Store.persona == "friend" && System.currentTimeMillis() >= Store.capsuleCalmUntil

    private val TIRED = Regex(
        "(تعبان|تعبانة|تعبانه|مرهق|مرهقة|مرهقه|زهقان|زهقانة|زهقانه|زهقت|مخنوق|مخنوقة|حزين|حزينة|مضايق|مضايقة|مكتئب|منهار|قرفان|مش قادر|tired|exhausted|stressed|burned out|burnt out|overwhelmed|depressed|\\bsad\\b)",
        RegexOption.IGNORE_CASE,
    )

    /** Called with what the person sends: words like "tired" make her calmer until midnight. Only that time is kept, never the words. */
    fun noteMood(text: String) {
        if (!Store.capsuleMoodTone || text.length > 400) return
        if (TIRED.containsMatchIn(text)) {
            Store.capsuleCalmUntil = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
    }

    private fun doneReply(ctx: Context): String =
        ctx.resources.getStringArray(if (lively()) R.array.capsule_done_playful else R.array.capsule_done_calm).random()

    private fun say(ctx: Context, calm: Int, playful: Int, vararg args: Any): String =
        ctx.getString(if (lively()) playful else calm, *args)

    private fun sameDay(a: Long, b: Long): Boolean {
        val x = Calendar.getInstance().apply { timeInMillis = a }
        val y = Calendar.getInstance().apply { timeInMillis = b }
        return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
    }

    private fun ok(ctx: Context) = CapChip(ctx.getString(R.string.capsule_ok), false, CapAction.Dismiss)

    private fun answers(ctx: Context, items: List<Triple<Int, Int, Int>>): List<CapChip> =
        items.mapIndexed { i, (label, calm, playful) ->
            CapChip(ctx.getString(label), i == 0, CapAction.Answer(say(ctx, calm, playful)))
        }

    private fun firstName(): String = Store.profileName.trim().substringBefore(' ')

    private fun inQuiet(hour: Int): Boolean {
        if (!Store.capsuleQuietOn) return false
        val a = Store.capsuleQuietFrom
        val b = Store.capsuleQuietTo
        return when {
            a == b -> false
            a < b -> hour in a until b
            else -> hour >= a || hour < b
        }
    }

    /** Is she held back by a limit the person chose? [counts] false skips the daily maximum and the gap (for a reminder that is about to ring). */
    private fun held(now: Long, today: String, hour: Int, counts: Boolean): Boolean {
        if (inQuiet(hour)) return true
        if (!counts) return false
        val max = Store.capsuleMaxPerDay
        if (max > 0 && Store.capsuleCountDay == today && Store.capsuleCountToday >= max) return true
        val gap = Store.capsuleGapMin
        return gap > 0 && now - Store.capsuleLastAt < gap * 60_000L
    }

    private fun shown(card: Cap.Say, now: Long, today: String): Cap.Say {
        if (Store.capsuleCountDay != today) {
            Store.capsuleCountDay = today
            Store.capsuleCountToday = 0
        }
        Store.capsuleCountToday += 1
        Store.capsuleLastAt = now
        return card
    }

    /** A card was sent away (swipe, or "ok"). Enough of them in a row, when the person asked for it, and she goes quiet for a day. */
    fun noteDismissed() {
        val n = Store.capsuleBackoffN
        if (n <= 0) return
        val s = Store.capsuleStreak + 1
        if (s >= n) {
            Store.capsuleStreak = 0
            Store.capsuleBackoffUntil = System.currentTimeMillis() + 24 * 3600_000L
        } else {
            Store.capsuleStreak = s
        }
    }

    /** The person answered or opened something: the streak starts again. */
    fun noteEngaged() { Store.capsuleStreak = 0 }

    /**
     * What she says on her own when the chat opens. There are no limits of her own: the person picks them in the settings
     * (cards a day, a gap between cards, quiet hours, kinds of cards, going quiet after cards are sent away). What always holds is
     * that each reminder and each event is told once, and each question of the day once (morning, midday, evening).
     */
    fun next(ctx: Context): Cap.Say? {
        if (!Store.capsuleCare || LivePrefs.capsuleLook != 0) return null
        if (System.currentTimeMillis() < Store.quietUntil) return null   // exam night: quiet until morning
        val now = System.currentTimeMillis()
        val prevOpen = Store.capsuleLastOpen
        Store.capsuleLastOpen = now
        if (now < Store.capsuleBackoffUntil) return null
        val today = LocalDate.now().toString()
        val hour = LocalTime.now().hour
        val reminders = Reminders.upcoming(ctx)

        // a reminder that is about to ring: each one once
        if (Store.capsuleTypeSoon && !held(now, today, hour, counts = !Store.capsuleSoonExempt)) {
            reminders.firstOrNull { it.second - now <= SOON_MS && !Store.capsuleSoonShown(it.first) }?.let { r ->
                Store.markCapsuleSoon(r.first)
                val mins = ((r.second - now + 59_999) / 60_000).toInt().coerceAtLeast(1)
                return shown(
                    Cap.Say(
                        r.third.ifBlank { ctx.getString(R.string.capsule_a_reminder) },
                        ctx.getString(R.string.capsule_in_minutes, mins),
                        listOf(
                            CapChip(ctx.getString(R.string.capsule_open_notes), true, CapAction.OpenNotes),
                            CapChip(ctx.getString(R.string.capsule_snooze), false, CapAction.Snooze(r.first, 15)),
                            CapChip(ctx.getString(R.string.capsule_done), false, CapAction.Answer(doneReply(ctx))),
                        ),
                        10_000,
                        buzz = 2,
                    ),
                    now, today,
                )
            }
        }
        if (held(now, today, hour, counts = true)) return null

        // something said in the chat (an exam, an interview...): luck on the day, "how did it go" after
        if (Store.capsuleTypeEvents) CapsuleEvents.pick(ctx)?.let { return shown(it, now, today) }

        // an exam of the study planner within a week: how many days are left, once a day
        if (Store.capsuleTypeStudy) CapsuleStudy.pick(ctx)?.let { return shown(it, now, today) }

        // an occasion the person asked her to mention
        if (Store.capsuleTypeOccasions) CapsuleMine.pickOccasion(ctx)?.let { return shown(it, now, today) }

        // the weekly summary, on the day you picked, only if you turned it on
        if (Store.capsuleTypeWeekly) CapsuleWeek.pick(ctx)?.let { return shown(it, now, today) }

        // an Islamic or Egyptian occasion today (worked out on the phone)
        if (Store.capsuleTypeHolidays) IslamicDay.capsuleCard(ctx)?.let { return shown(it, now, today) }

        // back after some days away
        if (Store.capsuleTypeAbsence && prevOpen > 0 && now - prevOpen >= 3 * 24 * 3600_000L) return shown(absence(ctx), now, today)

        // a tool you use often that has been idle for a day or more (one card a day)
        if (Store.capsuleTypeTools) ToolUse.pick(ctx)?.let { return shown(it, now, today) }

        val part = when (hour) {
            in 5..11 -> "m"
            in 12..16 -> "l"
            else -> "e"
        }

        // a question the person wrote for this time of day
        if (Store.capsuleTypeOwn) CapsuleMine.pickQuestion(ctx, part)?.let { return shown(it, now, today) }

        // the question of the day: morning, midday and evening, each once a day
        if (Store.capsuleTypeDaily) {
            val key = "$today:$part"
            if (Store.capsuleDailyKey != key) {
                Store.capsuleDailyKey = key
                return shown(
                    when (part) {
                        "m" -> morning(ctx, now, reminders)
                        "l" -> lunch(ctx)
                        else -> evening(ctx)
                    },
                    now, today,
                )
            }
        }
        return null
    }

    private fun lunch(ctx: Context) = Cap.Say(
        say(ctx, R.string.capsule_lunch_q_calm, R.string.capsule_lunch_q_playful), null,
        answers(ctx, listOf(
            Triple(R.string.capsule_a_yes, R.string.capsule_lunch_r1_calm, R.string.capsule_lunch_r1_playful),
            Triple(R.string.capsule_a_notyet, R.string.capsule_lunch_r2_calm, R.string.capsule_lunch_r2_playful),
        )),
        12_000,
    )

    private fun evening(ctx: Context) = Cap.Say(
        say(ctx, R.string.capsule_eve_q_calm, R.string.capsule_eve_q_playful), null,
        answers(ctx, listOf(
            Triple(R.string.capsule_a_nice, R.string.capsule_eve_r1_calm, R.string.capsule_eve_r1_playful),
            Triple(R.string.capsule_a_so, R.string.capsule_eve_r2_calm, R.string.capsule_eve_r2_playful),
            Triple(R.string.capsule_a_bad, R.string.capsule_eve_r3_calm, R.string.capsule_eve_r3_playful),
        )),
        12_000,
    )

    private fun absence(ctx: Context): Cap.Say {
        val name = firstName()
        val title = if (name.isNotEmpty()) say(ctx, R.string.capsule_back_name_calm, R.string.capsule_back_name_playful, name)
        else say(ctx, R.string.capsule_back_calm, R.string.capsule_back_playful)
        return Cap.Say(
            title,
            say(ctx, R.string.capsule_back_line_calm, R.string.capsule_back_line_playful),
            answers(ctx, listOf(
                Triple(R.string.capsule_back_a1, R.string.capsule_back_r1_calm, R.string.capsule_back_r1_playful),
                Triple(R.string.capsule_back_a2, R.string.capsule_back_r2_calm, R.string.capsule_back_r2_playful),
            )),
            12_000,
        )
    }

    private fun morning(ctx: Context, now: Long, reminders: List<Triple<String, Long, String>>): Cap.Say {
        val name = firstName()
        val hi = if (name.isNotEmpty()) say(ctx, R.string.capsule_hi_name_calm, R.string.capsule_hi_name_playful, name)
        else say(ctx, R.string.capsule_hi_calm, R.string.capsule_hi_playful)
        val today = reminders.firstOrNull { sameDay(it.second, now) }
        if (today != null) {
            val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(today.second))
            val what = today.third.ifBlank { ctx.getString(R.string.capsule_a_reminder) }
            return Cap.Say(
                hi,
                say(ctx, R.string.capsule_today_calm, R.string.capsule_today_playful, what, time),
                listOf(CapChip(ctx.getString(R.string.capsule_open_notes), true, CapAction.OpenNotes), ok(ctx)),
                10_000,
            )
        }
        // nothing planned for today: a light question instead
        return Cap.Say(
            hi,
            say(ctx, R.string.capsule_sleep_q_calm, R.string.capsule_sleep_q_playful),
            answers(ctx, listOf(
                Triple(R.string.capsule_a_good, R.string.capsule_sleep_r1_calm, R.string.capsule_sleep_r1_playful),
                Triple(R.string.capsule_a_notgreat, R.string.capsule_sleep_r2_calm, R.string.capsule_sleep_r2_playful),
                Triple(R.string.capsule_a_tired, R.string.capsule_sleep_r3_calm, R.string.capsule_sleep_r3_playful),
            )),
            12_000,
        )
    }
}

@Composable
internal fun CandyCapsule(
    pose: StagePose,
    voiceLeft: Int?,
    voiceLimit: Int,
    busy: Boolean,
    onOpenNotes: () -> Unit,
    onVoice: () -> Unit = {},
    onOpenMemory: () -> Unit = {},
    onNewChat: (() -> Unit)? = null,
    onSeeScreen: (() -> Unit)? = null,
    onOpenPlanner: () -> Unit = {},
    onOpenWeek: () -> Unit = {},
    modifier: Modifier = Modifier,
    options: List<CapOption> = emptyList(), // what is switched on for the next message, the weightiest first
) {
    var optionsOpen by remember { mutableStateOf(false) }
    val look = LivePrefs.capsuleLook
    if (look == 2) return
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var card by remember { mutableStateOf<Cap?>(null) } // a greeting / question / reminder, or the answer to it
    val scope = rememberCoroutineScope()
    var timerLeft by remember { mutableStateOf<Long?>(null) } // a timer Candy set, counting down
    val busyNow by rememberUpdatedState(busy)
    val poseNow by rememberUpdatedState(pose)

    // one chance each time the chat opens: after a moment, and only when nothing else is going on
    LaunchedEffect(look) {
        if (look != 0) return@LaunchedEffect
        delay(1500)
        if (Store.capsuleCare) {
            CapsuleEvents.refresh() // the server may have noticed something new in the chat
            if (Store.capsuleTypeStudy) CapsuleStudy.refresh()
        }
        if (!busyNow && poseNow == StagePose.Idle && card == null) card = CapsuleBrain.next(ctx)
    }
    // typing, recording or sending: the card steps aside
    LaunchedEffect(busy) { if (busy) card = null }
    // Candy sent something to the capsule herself (the person asked her to): show it at once, with a way to put it away
    LaunchedEffect(CapsuleOutbox.pending) {
        val m = CapsuleOutbox.take() ?: return@LaunchedEffect
        val ok = CapChip(ctx.getString(R.string.capsule_ok), false, CapAction.Dismiss)
        val link = m.link
        val chips = if (link == null) listOf(ok) else listOf(
            CapChip(ctx.getString(R.string.gedit_open), true, CapAction.Run {
                try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { }
            }),
            ok,
        )
        card = Cap.Say(m.title, m.line, chips, if (link == null) 12_000 else 30_000, 1)
    }
    LaunchedEffect(Unit) {
        while (true) {
            val end = Store.capsuleTimerEnd
            val left = end - System.currentTimeMillis()
            timerLeft = if (end > 0L && left > 0L) left else null
            if (end > 0L && left <= 0L) { Store.capsuleTimerEnd = 0L; Focus.finished(ctx)?.let { card = it } }
            delay(1000)
        }
    }
    // while a voice message plays, keep the progress moving
    LaunchedEffect(VoicePlayer.playingKey != null) {
        while (VoicePlayer.playingKey != null) {
            VoicePlayer.tick()
            delay(250)
        }
    }
    LaunchedEffect(card) {
        val c = card
        if (c is Cap.Say && c.buzz > 0 && Store.capsuleVibrate) buzz(ctx, c.buzz)
        val ms = when (c) {
            is Cap.Say -> c.millis.toLong()
            is Cap.Reply -> 3800L
            else -> return@LaunchedEffect
        }
        delay(ms)
        if (card === c) card = null
    }

    // what to show, most important first
    val cap: Cap = when {
        pose == StagePose.Sorry -> Cap.Sorry
        pose == StagePose.Listening -> Cap.Listening
        pose == StagePose.Thinking -> Cap.Thinking
        pose == StagePose.Searching -> Cap.Searching
        pose == StagePose.Success -> Cap.Success
        card != null -> card!!
        VoicePlayer.playingKey != null -> Cap.Player(VoicePlayer.positionMs, VoicePlayer.durationMs, VoicePlayer.paused, Store.voiceSpeed)
        voiceLeft != null -> Cap.Alert(voiceLeft, voiceLimit)
        timerLeft != null -> Cap.Timer(timerLeft!!, Store.capsuleTimerLabel)
        else -> Cap.Idle
    }

    val shake = remember { Animatable(0f) }
    LaunchedEffect(cap is Cap.Sorry) {
        if (cap is Cap.Sorry) for (x in listOf(-10f, 10f, -6f, 6f, 0f)) shake.animateTo(x, tween(70))
    }

    if (look == 1) {
        CapDot(cap, modifier)
        return
    }

    val amber = if (cs.background.luminance() < 0.5f) Color(0xFF4A3A10) else Color(0xFFFFF1D6)
    val container by animateColorAsState(if (cap is Cap.Alert) amber else cs.background.copy(alpha = 0.9f), label = "capsuleColor")
    DropdownMenu(expanded = optionsOpen && options.isNotEmpty(), onDismissRequest = { optionsOpen = false }) {
        for (o in options) DropdownMenuItem(
            text = { Text(o.full) },
            trailingIcon = { Text("✕") },
            onClick = { o.off(); if (options.size == 1) optionsOpen = false },
        )
        if (look == 0) DropdownMenuItem(
            text = { Text(stringResource(R.string.capsule_shortcuts_label)) },
            onClick = { optionsOpen = false; card = shortcutsCard(ctx, onNewChat != null, onSeeScreen != null) },
        )
    }
    GlassSurface(
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        modifier = modifier
            .offset { IntOffset(shake.value.roundToInt(), 0) }
            .background(container, RoundedCornerShape(24.dp))
            .concise(RoundedCornerShape(24.dp))
            .semantics { liveRegion = LiveRegionMode.Polite }
            .then(
                // a tap on the quiet capsule opens a few shortcuts
                if (cap is Cap.Idle && options.isNotEmpty()) Modifier.clickable { optionsOpen = true }
                else if (cap is Cap.Idle && look == 0) Modifier.clickable(onClickLabel = stringResource(R.string.capsule_shortcuts_label)) { card = shortcutsCard(ctx, onNewChat != null, onSeeScreen != null) }
                else Modifier,
            )
            .then(
                if (cap is Cap.Timer) Modifier.clickable(onClickLabel = stringResource(R.string.capsule_timer_hide)) { Store.capsuleTimerEnd = 0L; timerLeft = null }
                else Modifier,
            )
            .pointerInput(cap) {
                // a card can be sent away with a sideways swipe
                if (cap is Cap.Say || cap is Cap.Reply) {
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = { if (abs(total) > 120f) { card = null; CapsuleBrain.noteDismissed() } },
                    ) { _, dx -> total += dx }
                }
            },
    ) {
        AnimatedContent(
            targetState = cap,
            transitionSpec = {
                (fadeIn(tween(220, delayMillis = 70)) + scaleIn(tween(220, delayMillis = 70), initialScale = 0.94f)) togetherWith
                    fadeOut(tween(110)) using
                    SizeTransform(clip = false) { _, _ -> spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow) }
            },
            contentKey = { c -> if (c is Cap.Timer) "timer" else if (c is Cap.Player) "player" else c },
            label = "capsule",
        ) { c ->
            if (c == Cap.Idle && options.isNotEmpty()) OptionsBody(options) else CapBody(c) { action ->
                when (action) {
                    CapAction.Dismiss -> { card = null; CapsuleBrain.noteDismissed() }
                    CapAction.OpenNotes -> { card = null; CapsuleBrain.noteEngaged(); onOpenNotes() }
                    is CapAction.Run -> { card = null; CapsuleBrain.noteEngaged(); action.block() }
                    CapAction.OpenPlanner -> { card = null; CapsuleBrain.noteEngaged(); onOpenPlanner() }
                    CapAction.OpenWeek -> { card = null; CapsuleBrain.noteEngaged(); onOpenWeek() }
                    is CapAction.Answer -> { CapsuleBrain.noteEngaged(); card = Cap.Reply(action.reply) }
                    is CapAction.Shortcut -> {
                        card = null
                        when (action.kind) {
                            0 -> onVoice()
                            1 -> onOpenNotes()
                            3 -> onNewChat?.invoke()
                            4 -> onSeeScreen?.invoke()
                            else -> onOpenMemory()
                        }
                    }
                    is CapAction.Snooze -> {
                        CapsuleBrain.noteEngaged()
                        card = null
                        scope.launch {
                            val done = Reminders.snooze(ctx, action.id, action.minutes)
                            card = Cap.Reply(ctx.getString(if (done) R.string.capsule_snoozed else R.string.capsule_snooze_fail, action.minutes))
                        }
                    }
                    is CapAction.Mark -> {
                        if (action.action == "dismiss") CapsuleBrain.noteDismissed() else CapsuleBrain.noteEngaged()
                        CapsuleEvents.mark(action.id, action.action)
                        card = action.reply?.let { Cap.Reply(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun dotColor(cap: Cap): Color = when (cap) {
    Cap.Idle -> if (Store.capsuleDotByTime) timeTint() else Color(0xFF2E9E5B)
    Cap.Success -> Color(0xFF2E9E5B)
    Cap.Sorry -> MaterialTheme.colorScheme.error
    is Cap.Alert -> Color(0xFFC77700)
    is Cap.Timer -> Color(0xFFC77700)
    is Cap.Player -> LocalCandy.current.cta
    else -> LocalCandy.current.cta
}

private fun shortcutsCard(ctx: Context, withNewChat: Boolean, withSeeScreen: Boolean) = Cap.Say(
    ctx.getString(R.string.capsule_shortcuts_title), null,
    buildList {
        add(CapChip(ctx.getString(R.string.capsule_sc_voice), true, CapAction.Shortcut(0)))
        if (withSeeScreen) add(CapChip(ctx.getString(R.string.capsule_sc_screen), false, CapAction.Shortcut(4)))
        if (withNewChat) add(CapChip(ctx.getString(R.string.capsule_sc_new), false, CapAction.Shortcut(3)))
        add(CapChip(ctx.getString(R.string.capsule_sc_notes), false, CapAction.Shortcut(1)))
        add(CapChip(ctx.getString(R.string.capsule_sc_memory), false, CapAction.Shortcut(2)))
    },
    9_000, buzz = 0,
)

private fun clock(ms: Int): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

/** The player: pause or play, a thin progress line, the time, the speed (tap to change it) and stop. */
@Composable
private fun PlayerBody(c: Cap.Player) {
    val candy = LocalCandy.current
    val cs = MaterialTheme.colorScheme
    val fraction = if (c.dur > 0) (c.pos.toFloat() / c.dur).coerceIn(0f, 1f) else 0f
    val speedText = (if (c.speed % 1f == 0f) c.speed.toInt().toString() else c.speed.toString()) + "x"
    Row(
        Modifier.height(44.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IconButton(onClick = { if (c.paused) VoicePlayer.resume() else VoicePlayer.pause() }, modifier = Modifier.size(36.dp)) {
            Icon(
                if (c.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                stringResource(if (c.paused) R.string.capsule_player_play else R.string.capsule_player_pause),
                tint = candy.cta,
            )
        }
        Box(Modifier.width(84.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(cs.onBackground.copy(alpha = 0.15f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(candy.cta))
        }
        Text(clock(c.pos) + " / " + clock(c.dur), color = cs.onBackground, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Text(
            speedText, color = candy.cta, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable {
                    val next = when {
                        c.speed < 1.1f -> 1.25f
                        c.speed < 1.4f -> 1.5f
                        c.speed < 1.9f -> 2f
                        else -> 1f
                    }
                    VoicePlayer.setSpeed(next)
                }
                .padding(horizontal = 6.dp, vertical = 6.dp),
        )
        IconButton(onClick = { VoicePlayer.stop() }, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Rounded.Close, stringResource(R.string.stop), tint = cs.onBackground)
        }
    }
}

/** Warm in the morning, green at midday, orange in the evening, a calm blue at night. */
private fun timeTint(): Color = when (LocalTime.now().hour) {
    in 5..11 -> Color(0xFFE8A93A)
    in 12..16 -> Color(0xFF2E9E5B)
    in 17..20 -> Color(0xFFE8794A)
    else -> Color(0xFF6C7FD8)
}

private fun timerText(c: Cap.Timer): String {
    val s = (c.left / 1000).coerceAtLeast(0)
    val t = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    return if (c.label.isBlank()) t else t + "  ·  " + c.label.take(24)
}

/** A light buzz: one for an ordinary card, two for a reminder. */
private fun buzz(ctx: Context, times: Int) {
    try {
        val v = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator else ctx.getSystemService(Vibrator::class.java)
        val pattern = if (times >= 2) longArrayOf(0, 40, 90, 40) else longArrayOf(0, 40)
        v?.vibrate(VibrationEffect.createWaveform(pattern, -1))
    } catch (_: Exception) {
    }
}

/** One thing switched on: the short name for the capsule, the full one for the list. */
internal class CapOption(val short: String, val full: String, val off: () -> Unit)

/** "Candy · Deep +2": the first one by name, the rest as a number. */
@Composable
private fun OptionsBody(options: List<CapOption>) {
    val more = if (options.size > 1) " +${options.size - 1}" else ""
    Row(
        Modifier.height(40.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PulseDot(LocalCandy.current.cta)
        Text(
            stringResource(R.string.cap_options, options.first().short) + more,
            color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.labelMedium, maxLines = 1,
        )
    }
}

/** The "dot" look: just a small light that shows how Candy is doing. */
@Composable
private fun CapDot(cap: Cap, modifier: Modifier) {
    GlassSurface(shape = CircleShape, color = MaterialTheme.colorScheme.background.copy(alpha = 0.9f), modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        Box(Modifier.padding(14.dp).size(10.dp).clip(CircleShape).background(dotColor(cap)))
    }
}

@Composable
private fun CapBody(c: Cap, onAction: (CapAction) -> Unit) {
    when (c) {
        is Cap.Say -> SayBody(c, onAction)
        is Cap.Player -> PlayerBody(c)
        is Cap.Reply -> Text(
            c.text,
            color = LocalCandy.current.text,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(min = 200.dp, max = 330.dp).padding(horizontal = 16.dp, vertical = 14.dp),
        )
        else -> CompactBody(c)
    }
}

/** The small shapes: avatar, a mark that says what is going on, and a few words. */
@Composable
private fun CompactBody(c: Cap) {
    val candy = LocalCandy.current
    val cs = MaterialTheme.colorScheme
    val text = when (c) {
        Cap.Idle -> stringResource(R.string.ai_status_idle)
        Cap.Listening -> stringResource(R.string.ai_status_listen)
        Cap.Thinking -> stringResource(R.string.ai_status_think)
        Cap.Searching -> stringResource(R.string.ai_status_search)
        Cap.Success -> stringResource(R.string.ai_status_done)
        Cap.Sorry -> stringResource(R.string.ai_status_sorry)
        is Cap.Alert -> stringResource(R.string.ai_voice_left, c.left, c.limit)
        is Cap.Timer -> timerText(c)
        else -> ""
    }
    Row(
        Modifier.height(40.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (c) {
            Cap.Idle -> PulseDot(dotColor(c))
            Cap.Listening -> WaveBars(candy.cta)
            Cap.Thinking, Cap.Searching -> CircularProgressIndicator(Modifier.size(18.dp), color = candy.cta, strokeWidth = 2.5.dp)
            Cap.Success -> PopCheck()
            else -> Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor(c)))
        }
        Text(
            text,
            color = if (c == Cap.Sorry) cs.error else cs.onBackground,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The grown shape: a greeting, a question or a reminder, the buttons, and a thin line that runs out when it will close itself. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SayBody(c: Cap.Say, onAction: (CapAction) -> Unit) {
    val candy = LocalCandy.current
    val progress = remember(c) { Animatable(1f) }
    LaunchedEffect(c) { progress.animateTo(0f, tween(c.millis, easing = LinearEasing)) }
    Column(Modifier.widthIn(min = 240.dp, max = 340.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(c.title, color = candy.text, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (c.line != null) Text(c.line, color = candy.subtext, style = MaterialTheme.typography.bodyMedium)
            }
            // many buttons wrap onto the next line instead of running off the capsule
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (ch in c.chips) ChipPill(ch.label, ch.primary, { onAction(ch.action) })
            }
        }
        Box(Modifier.fillMaxWidth().height(3.dp).background(candy.border)) {
            Box(Modifier.fillMaxWidth(progress.value).fillMaxHeight().background(candy.cta))
        }
    }
}

/** A small light that breathes slowly while she waits. Still in calm mode or when the phone has animations off. */
@Composable
private fun PulseDot(color: Color) {
    val animatorsOn = remember { android.animation.ValueAnimator.areAnimatorsEnabled() }
    val animate = !LivePrefs.calm && animatorsOn
    val t = rememberInfiniteTransition(label = "pulse")
    val s by t.animateFloat(
        initialValue = 1f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulseScale",
    )
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(14.dp)) {
        Box(Modifier.size(8.dp).graphicsLayer { if (animate) { scaleX = s; scaleY = s; alpha = 1.9f - s } }.clip(CircleShape).background(color))
    }
}

@Composable
private fun WaveBars(color: Color) {
    val animate = remember { android.animation.ValueAnimator.areAnimatorsEnabled() }
    val t = rememberInfiniteTransition(label = "wave")
    Row(Modifier.height(20.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(8, 16, 11, 18, 9).forEachIndexed { i, h ->
            val s by t.animateFloat(
                initialValue = 1f,
                targetValue = 0.35f,
                animationSpec = infiniteRepeatable(tween(520 + i * 70, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "bar$i",
            )
            Box(Modifier.width(4.dp).height(h.dp).graphicsLayer { scaleY = if (animate) s else 1f }.clip(RoundedCornerShape(2.dp)).background(color))
        }
    }
}

/** A green tick that pops in. */
@Composable
private fun PopCheck() {
    val s = remember { Animatable(0f) }
    LaunchedEffect(Unit) { s.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 300f)) }
    Box(
        Modifier.size(22.dp).graphicsLayer { scaleX = s.value; scaleY = s.value }.clip(CircleShape).background(Color(0xFF2E9E5B)),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp)) }
}
