package com.candyai

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Pick one line of her answer; it goes into the box as a quote, so "explain this" has a "this". */
@Composable
internal fun QuoteDialog(message: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val lines = message.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("```") && !it.startsWith("[[") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reply_part)) },
        text = {
            LazyColumn {
                items(lines) { line ->
                    Text(line, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().clickable { onPick(line.take(300)) }.padding(vertical = 8.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
