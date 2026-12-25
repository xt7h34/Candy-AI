package com.candyai

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val GAP_STEPS = listOf(15, 30, 60, 120, 240, 480)

private fun hourLabel(h: Int): String = LocalTime.of(h.coerceIn(0, 23), 0).format(DateTimeFormatter.ofPattern("h a", Locale.getDefault()))

/**
 * The capsule's limits. Every one is optional, and none is on until the person turns it on: a number of cards a day,
 * a gap between two cards, quiet hours, going quiet after cards are sent away, and which kinds of cards she may show.
 */
@Composable
internal fun CapsuleLimitsDialog(onDismiss: () -> Unit) {
    val c = LocalCandy.current
    var maxDay by remember { mutableStateOf(Store.capsuleMaxPerDay) }
    var gap by remember { mutableStateOf(Store.capsuleGapMin) }
    var quietOn by remember { mutableStateOf(Store.capsuleQuietOn) }
    var qFrom by remember { mutableStateOf(Store.capsuleQuietFrom) }
    var qTo by remember { mutableStateOf(Store.capsuleQuietTo) }
    var back by remember { mutableStateOf(Store.capsuleBackoffN) }
    var exempt by remember { mutableStateOf(Store.capsuleSoonExempt) }
    var tDaily by remember { mutableStateOf(Store.capsuleTypeDaily) }
    var tSoon by remember { mutableStateOf(Store.capsuleTypeSoon) }
    var tEvents by remember { mutableStateOf(Store.capsuleTypeEvents) }
    var tStudy by remember { mutableStateOf(Store.capsuleTypeStudy) }
    var tHoli by remember { mutableStateOf(Store.capsuleTypeHolidays) }
    var tWeekly by remember { mutableStateOf(Store.capsuleTypeWeekly) }
    var tTools by remember { mutableStateOf(Store.capsuleTypeTools) }
    var weekDay by remember { mutableStateOf(Store.weekDay) }
    var tAbsence by remember { mutableStateOf(Store.capsuleTypeAbsence) }
    var tOcc by remember { mutableStateOf(Store.capsuleTypeOccasions) }
    var tOwn by remember { mutableStateOf(Store.capsuleTypeOwn) }
    var vib by remember { mutableStateOf(Store.capsuleVibrate) }
    var mood by remember { mutableStateOf(Store.capsuleMoodTone) }
    var dot by remember { mutableStateOf(Store.capsuleDotByTime) }
    var occOpen by remember { mutableStateOf(false) }
    var ownOpen by remember { mutableStateOf(false) }
    var eventsOpen by remember { mutableStateOf(false) }

    AlertDialog(
        modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
        onDismissRequest = onDismiss,
        containerColor = glassContainer(c.surface), titleContentColor = c.text, textContentColor = c.subtext,
        title = { Text(stringResource(R.string.capsule_limits_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.capsule_limits_intro), style = MaterialTheme.typography.bodySmall)

                LimitRow(stringResource(R.string.capsule_lim_max), maxDay > 0, { on ->
                    maxDay = if (on) 3 else 0
                    Store.capsuleMaxPerDay = maxDay
                }) {
                    Stepper(
                        stringResource(R.string.capsule_lim_max_n, maxDay),
                        { maxDay = (maxDay - 1).coerceAtLeast(1); Store.capsuleMaxPerDay = maxDay },
                        { maxDay = (maxDay + 1).coerceAtMost(20); Store.capsuleMaxPerDay = maxDay },
                    )
                }

                LimitRow(stringResource(R.string.capsule_lim_gap), gap > 0, { on ->
                    gap = if (on) 60 else 0
                    Store.capsuleGapMin = gap
                }) {
                    val i = GAP_STEPS.indexOfFirst { it >= gap }.let { if (it < 0) GAP_STEPS.lastIndex else it }
                    Stepper(
                        stringResource(R.string.capsule_lim_gap_n, gap),
                        { gap = GAP_STEPS[(i - 1).coerceAtLeast(0)]; Store.capsuleGapMin = gap },
                        { gap = GAP_STEPS[(i + 1).coerceAtMost(GAP_STEPS.lastIndex)]; Store.capsuleGapMin = gap },
                    )
                }

                LimitRow(stringResource(R.string.capsule_lim_quiet), quietOn, { on ->
                    quietOn = on
                    Store.capsuleQuietOn = on
                }) {
                    Text(stringResource(R.string.capsule_lim_quiet_from), style = MaterialTheme.typography.bodySmall)
                    Stepper(
                        hourLabel(qFrom),
                        { qFrom = (qFrom + 23) % 24; Store.capsuleQuietFrom = qFrom },
                        { qFrom = (qFrom + 1) % 24; Store.capsuleQuietFrom = qFrom },
                    )
                    Text(stringResource(R.string.capsule_lim_quiet_to), style = MaterialTheme.typography.bodySmall)
                    Stepper(
                        hourLabel(qTo),
                        { qTo = (qTo + 23) % 24; Store.capsuleQuietTo = qTo },
                        { qTo = (qTo + 1) % 24; Store.capsuleQuietTo = qTo },
                    )
                }

                LimitRow(stringResource(R.string.capsule_lim_back), back > 0, { on ->
                    back = if (on) 3 else 0
                    Store.capsuleBackoffN = back
                }) {
                    Stepper(
                        stringResource(R.string.capsule_lim_back_n, back),
                        { back = (back - 1).coerceAtLeast(2); Store.capsuleBackoffN = back },
                        { back = (back + 1).coerceAtMost(8); Store.capsuleBackoffN = back },
                    )
                }

                LimitRow(stringResource(R.string.capsule_lim_exempt), exempt, { exempt = it; Store.capsuleSoonExempt = it })

                Text(
                    stringResource(R.string.capsule_types_title),
                    color = c.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp),
                )
                LimitRow(stringResource(R.string.capsule_type_daily), tDaily, { tDaily = it; Store.capsuleTypeDaily = it })
                LimitRow(stringResource(R.string.capsule_type_soon), tSoon, { tSoon = it; Store.capsuleTypeSoon = it })
                LimitRow(stringResource(R.string.capsule_type_events), tEvents, { tEvents = it; Store.capsuleTypeEvents = it })
                LimitRow(stringResource(R.string.capsule_type_study), tStudy, { tStudy = it; Store.capsuleTypeStudy = it })
                LimitRow(stringResource(R.string.capsule_type_holidays), tHoli, { tHoli = it; Store.capsuleTypeHolidays = it })
                LimitRow(stringResource(R.string.capsule_type_weekly), tWeekly, { tWeekly = it; Store.capsuleTypeWeekly = it })
                LimitRow(stringResource(R.string.capsule_type_tools), tTools, { tTools = it; Store.capsuleTypeTools = it })
                if (tWeekly) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(6, 7, 1, 2, 3, 4, 5).forEach { d ->
                            ChipPill(
                                DayOfWeek.of(d).getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault()), weekDay == d,
                                { weekDay = d; Store.weekDay = d },
                            )
                        }
                    }
                }
                LimitRow(stringResource(R.string.capsule_type_absence), tAbsence, { tAbsence = it; Store.capsuleTypeAbsence = it })
                LimitRow(stringResource(R.string.capsule_type_occ), tOcc, { tOcc = it; Store.capsuleTypeOccasions = it })
                LimitRow(stringResource(R.string.capsule_type_own), tOwn, { tOwn = it; Store.capsuleTypeOwn = it })

                Text(
                    stringResource(R.string.capsule_mine_title),
                    color = c.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GradientOutlinedButton(onClick = { occOpen = true }) { Text(stringResource(R.string.capsule_mine_occ)) }
                    GradientOutlinedButton(onClick = { ownOpen = true }) { Text(stringResource(R.string.capsule_mine_own)) }
                }
                GradientOutlinedButton(onClick = { eventsOpen = true }) { Text(stringResource(R.string.capsule_mine_events)) }

                Text(
                    stringResource(R.string.capsule_feel_title),
                    color = c.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp),
                )
                LimitRow(stringResource(R.string.capsule_lim_vibrate), vib, { vib = it; Store.capsuleVibrate = it })
                LimitRow(stringResource(R.string.capsule_lim_mood), mood, { mood = it; Store.capsuleMoodTone = it })
                LimitRow(stringResource(R.string.capsule_lim_dot), dot, { dot = it; Store.capsuleDotByTime = it })
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.capsule_limits_done)) } },
    )
    if (occOpen) OccasionsDialog { occOpen = false }
    if (ownOpen) OwnQuestionsDialog { ownOpen = false }
    if (eventsOpen) EventsDialog { eventsOpen = false }
}

@Composable
internal fun LimitRow(title: String, on: Boolean, onToggle: (Boolean) -> Unit, detail: (@Composable () -> Unit)? = null) {
    val c = LocalCandy.current
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable { onToggle(!on) }.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, Modifier.weight(1f), color = c.text, style = MaterialTheme.typography.bodyMedium)
            GradientSwitch(checked = on, onCheckedChange = null)
        }
        if (on && detail != null) detail()
    }
}

@Composable
internal fun Stepper(label: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    val c = LocalCandy.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        TextButton(onClick = onMinus) { Text("−") }
        Text(label, color = c.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 12.dp))
        TextButton(onClick = onPlus) { Text("+") }
    }
}
