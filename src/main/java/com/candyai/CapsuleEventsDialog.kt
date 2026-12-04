package com.candyai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/**
 * The events Candy noted from what was said in the chat (an exam, an interview...). Only a short general name and the day are kept.
 * Each can be forgotten, or all of them at once.
 */
@Composable
internal fun EventsDialog(onDismiss: () -> Unit) {
    val c = LocalCandy.current
    var list by remember { mutableStateOf(CapsuleEvents.cached()) }
    // the server may know of newer ones
    LaunchedEffect(Unit) {
        CapsuleEvents.refresh()
        list = CapsuleEvents.cached()
    }

    AlertDialog(
        modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
        onDismissRequest = onDismiss,
        containerColor = glassContainer(c.surface), titleContentColor = c.text, textContentColor = c.subtext,
        title = { Text(stringResource(R.string.capsule_events_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.capsule_events_hint), style = MaterialTheme.typography.bodySmall)
                if (list.isEmpty()) {
                    Text(stringResource(R.string.capsule_events_empty), color = c.text, style = MaterialTheme.typography.bodyMedium)
                }
                for (e in list) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            e.event + "  ·  " + e.day + (e.time?.let { "  $it" } ?: ""),
                            Modifier.weight(1f), color = c.text, style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = {
                            CapsuleEvents.forget(e.id)
                            list = list.filter { it.id != e.id }
                        }) { Text(stringResource(R.string.capsule_delete)) }
                    }
                }
                if (list.isNotEmpty()) {
                    TextButton(onClick = {
                        CapsuleEvents.forgetAll()
                        list = emptyList()
                    }) { Text(stringResource(R.string.capsule_events_clear)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.capsule_limits_done)) } },
    )
}
