package com.candyai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import android.content.Context
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/** A day the person wants Candy to mention: [month]/[day], every year or only in [year]. */
internal class Occasion(val id: String, val title: String, val month: Int, val day: Int, val yearly: Boolean, val year: Int, val message: String)

/** A question the person wants Candy to ask: at a time of day, [part] "m" (morning), "l" (midday) or "e" (evening). */
internal class OwnQuestion(val id: String, val text: String, val part: String)

/**
 * The person's own cards: occasions (a birthday, an anniversary...) and questions ("did you study?"). Everything is kept on the phone.
 * Each is shown once a day at most, and only through the same limits as every other card.
 */
internal object CapsuleMine {
    fun occasions(): List<Occasion> = try {
        val arr = JSONArray(Store.capsuleOccasionsJson)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Occasion(o.getString("id"), o.getString("t"), o.getInt("m"), o.getInt("d"), o.optBoolean("y", true), o.optInt("yr", 0), o.optString("msg"))
        }
    } catch (_: Exception) {
        emptyList()
    }

    fun saveOccasions(list: List<Occasion>) {
        val arr = JSONArray()
        for (o in list) arr.put(JSONObject().put("id", o.id).put("t", o.title).put("m", o.month).put("d", o.day).put("y", o.yearly).put("yr", o.year).put("msg", o.message))
        Store.capsuleOccasionsJson = arr.toString()
    }

    fun questions(): List<OwnQuestion> = try {
        val arr = JSONArray(Store.capsuleOwnJson)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            OwnQuestion(o.getString("id"), o.getString("t"), o.optString("p", "e"))
        }
    } catch (_: Exception) {
        emptyList()
    }

    fun saveQuestions(list: List<OwnQuestion>) {
        val arr = JSONArray()
        for (q in list) arr.put(JSONObject().put("id", q.id).put("t", q.text).put("p", q.part))
        Store.capsuleOwnJson = arr.toString()
    }

    fun newId(): String = UUID.randomUUID().toString().take(8)

    private fun shownList(): List<String> = try {
        val arr = JSONArray(Store.capsuleMineShown)
        (0 until arr.length()).map { arr.getString(it) }
    } catch (_: Exception) {
        emptyList()
    }

    private fun markShown(key: String) {
        val arr = JSONArray()
        for (k in (shownList() + key).takeLast(80)) arr.put(k)
        Store.capsuleMineShown = arr.toString()
    }

    private fun pick(ctx: Context, calm: Int, playful: Int): String =
        ctx.resources.getStringArray(if (CapsuleBrain.lively()) playful else calm).random()

    /** A card for an occasion that is today and was not shown yet, or null. */
    fun pickOccasion(ctx: Context): Cap.Say? {
        val today = LocalDate.now()
        val seen = shownList()
        for (o in occasions()) {
            if (o.month != today.monthValue || o.day != today.dayOfMonth) continue
            if (!o.yearly && o.year != today.year) continue
            val key = "occ:${o.id}:$today"
            if (key in seen) continue
            markShown(key)
            return Cap.Say(
                ctx.getString(if (CapsuleBrain.lively()) R.string.capsule_occ_playful else R.string.capsule_occ_calm, o.title),
                o.message.ifBlank { null },
                listOf(CapChip(ctx.getString(R.string.capsule_occ_thanks), true, CapAction.Answer(pick(ctx, R.array.capsule_occ_thanks_calm, R.array.capsule_occ_thanks_playful)))),
                14_000,
            )
        }
        return null
    }

    /** A question of the person's own for this time of day that was not asked yet today, or null. */
    fun pickQuestion(ctx: Context, part: String): Cap.Say? {
        val today = LocalDate.now()
        val seen = shownList()
        for (q in questions()) {
            if (q.part != part) continue
            val key = "own:${q.id}:$today"
            if (key in seen) continue
            markShown(key)
            return Cap.Say(
                q.text, null,
                listOf(
                    CapChip(ctx.getString(R.string.capsule_own_yes), true, CapAction.Answer(pick(ctx, R.array.capsule_own_yes_calm, R.array.capsule_own_yes_playful))),
                    CapChip(ctx.getString(R.string.capsule_own_no), false, CapAction.Answer(pick(ctx, R.array.capsule_own_no_calm, R.array.capsule_own_no_playful))),
                ),
                14_000,
            )
        }
        return null
    }
}

@Composable
internal fun OccasionsDialog(onDismiss: () -> Unit) {
    val c = LocalCandy.current
    val now = LocalDate.now()
    var list by remember { mutableStateOf(CapsuleMine.occasions()) }
    var name by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var day by remember { mutableStateOf(now.dayOfMonth) }
    var month by remember { mutableStateOf(now.monthValue) }
    var yearly by remember { mutableStateOf(true) }
    val maxDay = YearMonth.of(2024, month).lengthOfMonth()

    AlertDialog(
        modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
        onDismissRequest = onDismiss,
        containerColor = glassContainer(c.surface), titleContentColor = c.text, textContentColor = c.subtext,
        title = { Text(stringResource(R.string.capsule_occ_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (o in list) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${o.title}  ·  ${o.day}/${o.month}", Modifier.weight(1f), color = c.text, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = {
                            list = list.filter { it.id != o.id }
                            CapsuleMine.saveOccasions(list)
                        }) { Text(stringResource(R.string.capsule_delete)) }
                    }
                }
                if (list.isNotEmpty()) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(40) }, singleLine = true,
                    label = { Text(stringResource(R.string.capsule_occ_name)) }, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = msg, onValueChange = { msg = it.take(120) }, singleLine = true,
                    label = { Text(stringResource(R.string.capsule_occ_msg)) }, modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.capsule_occ_day), style = MaterialTheme.typography.bodySmall)
                Stepper("$day", { day = if (day <= 1) maxDay else day - 1 }, { day = if (day >= maxDay) 1 else day + 1 })
                Text(stringResource(R.string.capsule_occ_month), style = MaterialTheme.typography.bodySmall)
                Stepper(
                    "$month",
                    { month = if (month <= 1) 12 else month - 1; day = day.coerceAtMost(YearMonth.of(2024, month).lengthOfMonth()) },
                    { month = if (month >= 12) 1 else month + 1; day = day.coerceAtMost(YearMonth.of(2024, month).lengthOfMonth()) },
                )
                LimitRow(stringResource(R.string.capsule_occ_yearly), yearly, { yearly = it })
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        list = list + Occasion(CapsuleMine.newId(), name.trim(), month, day.coerceAtMost(maxDay), yearly, LocalDate.now().year, msg.trim())
                        CapsuleMine.saveOccasions(list)
                        name = ""
                        msg = ""
                    },
                ) { Text(stringResource(R.string.capsule_add)) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.capsule_limits_done)) } },
    )
}

@Composable
internal fun OwnQuestionsDialog(onDismiss: () -> Unit) {
    val c = LocalCandy.current
    var list by remember { mutableStateOf(CapsuleMine.questions()) }
    var text by remember { mutableStateOf("") }
    var part by remember { mutableStateOf("m") }
    val parts = listOf("m" to R.string.capsule_part_m, "l" to R.string.capsule_part_l, "e" to R.string.capsule_part_e)

    AlertDialog(
        modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
        onDismissRequest = onDismiss,
        containerColor = glassContainer(c.surface), titleContentColor = c.text, textContentColor = c.subtext,
        title = { Text(stringResource(R.string.capsule_own_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.capsule_own_hint), style = MaterialTheme.typography.bodySmall)
                for (q in list) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(q.text, Modifier.weight(1f), color = c.text, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = {
                            list = list.filter { it.id != q.id }
                            CapsuleMine.saveQuestions(list)
                        }) { Text(stringResource(R.string.capsule_delete)) }
                    }
                }
                if (list.isNotEmpty()) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(80) }, singleLine = true,
                    label = { Text(stringResource(R.string.capsule_own_text)) }, modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.capsule_own_part), style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((key, label) in parts) {
                        if (part == key) FilledTonalButton(onClick = { part = key }) { Text(stringResource(label)) }
                        else OutlinedButton(onClick = { part = key }) { Text(stringResource(label)) }
                    }
                }
                TextButton(
                    enabled = text.isNotBlank(),
                    onClick = {
                        list = list + OwnQuestion(CapsuleMine.newId(), text.trim(), part)
                        CapsuleMine.saveQuestions(list)
                        text = ""
                    },
                ) { Text(stringResource(R.string.capsule_add)) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.capsule_limits_done)) } },
    )
}
