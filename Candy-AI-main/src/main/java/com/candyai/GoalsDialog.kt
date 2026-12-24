package com.candyai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * "What do you use Candy for?" asked once (and again from Settings, App). The answer tunes: the capsule (the exam countdown stays on only for study),
 * the four suggestions on the empty chat, and the order of the guide (your chapters first). Nothing leaves the phone.
 */
@Composable
fun GoalsDialog(firstTime: Boolean, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val ar = Lang.code(ctx) == "ar"
    val c = LocalCandy.current
    var picked by remember { mutableStateOf(Store.goalSet()) }
    fun toggle(k: String) { picked = if (k in picked) picked - k else picked + k }
    fun finish(save: Boolean) {
        if (save) {
            Store.goalsCsv = picked.joinToString(",")
            // the first time only: the exam countdown is for people who study
            if (firstTime && picked.isNotEmpty()) Store.capsuleTypeStudy = "study" in picked
        }
        Store.goalsAsked = true
        onDone()
    }
    AlertDialog(
        onDismissRequest = { finish(false) },
        title = { Text(if (ar) "بتستخدم كاندي في إيه؟" else "What do you use Candy for?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (ar) "اختار واحد أو أكتر. كاندي هتظبط الاقتراحات والكبسولة والدليل على كده، وتقدر تغيّره بعدين من الإعدادات ← التطبيق."
                    else "Pick one or more. Candy tunes the suggestions, the capsule and the guide to it, and you can change it later in Settings → App.",
                    color = c.subtext, style = MaterialTheme.typography.bodySmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipPill(if (ar) "📚 دراسة" else "📚 Study", "study" in picked, { toggle("study") })
                    ChipPill(if (ar) "💼 شغل" else "💼 Work", "work" in picked, { toggle("work") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipPill(if (ar) "💬 دردشة وتسلية" else "💬 Chat and fun", "chat" in picked, { toggle("chat") })
                }
            }
        },
        confirmButton = { TextButton(onClick = { finish(true) }) { Text(if (ar) "تمام" else "Done", color = c.cta) } },
        dismissButton = { TextButton(onClick = { finish(false) }) { Text(if (ar) "بعدين" else "Later", color = c.subtext) } },
    )
}
