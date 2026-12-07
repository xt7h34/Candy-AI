package com.candyai

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp

/**
 * Candy in a shared space. She listens to everything and answers when she is called (@Candy), asked a clear question or asked for something;
 * the owner of the space picks how much she talks (quiet, medium or active).
 */

private fun modeHint(mode: String?): Int = when (mode) {
    "quiet" -> R.string.grp_hint_quiet
    "active" -> R.string.grp_hint_active
    else -> R.string.grp_hint_medium
}

/** A hint and three quick buttons above the message box of a shared chat: call Candy, ask for a summary, ask her to split the tasks. */
@Composable
fun GroupCandyStrip(mode: String?, onCall: () -> Unit, onSend: (String) -> Unit) {
    val c = LocalCandy.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(modeHint(mode)), color = c.subtext, style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content))
        val sum = stringResource(R.string.grp_sum_msg)
        val tasks = stringResource(R.string.grp_tasks_msg)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChipPill(stringResource(R.string.grp_call), false, onCall)
            ChipPill(stringResource(R.string.grp_sum), false, { onSend(sum) })
            ChipPill(stringResource(R.string.grp_tasks), false, { onSend(tasks) })
        }
    }
}

/** In the members dialog: how much Candy talks here. Everyone sees it; only the owner changes it. */
@Composable
fun CandyModeSection(mode: String, isOwner: Boolean, busy: Boolean, onPick: (String) -> Unit) {
    val c = LocalCandy.current
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(R.string.grp_title), color = c.text, style = MaterialTheme.typography.titleSmall)
        listOf(
            Triple("quiet", R.string.grp_quiet, R.string.grp_quiet_d),
            Triple("medium", R.string.grp_medium, R.string.grp_medium_d),
            Triple("active", R.string.grp_active, R.string.grp_active_d),
        ).forEach { (key, label, desc) ->
            val on = mode == key
            Column(
                Modifier.fillMaxWidth().clickable(enabled = isOwner && !busy && !on) { onPick(key) }.padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text((if (on) "● " else "○ ") + stringResource(label), color = if (on) c.cta else c.text)
                Text(stringResource(desc), color = c.subtext, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (!isOwner) Text(stringResource(R.string.grp_owner_only), color = c.subtext, style = MaterialTheme.typography.bodySmall)
    }
}
