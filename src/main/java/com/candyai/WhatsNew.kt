package com.candyai

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/**
 * "What's new" window: shown once after an update, with the highlights of the version. The full list is in RELEASE_NOTES.md
 * (the build takes the version name from its first line). To show it again for the next version, change the strings and
 * the version code goes up by itself, so the window comes back once.
 */
internal object WhatsNew {
    fun due(ctx: Context): Boolean = Store.whatsNewSeen < Updater.installedCode(ctx)

    fun markSeen(ctx: Context) {
        Store.whatsNewSeen = Updater.installedCode(ctx)
    }
}

@Composable
internal fun WhatsNewDialog(onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
        onDismissRequest = onDismiss,
        containerColor = glassContainer(cs.surfaceContainerHigh),
        titleContentColor = cs.onSurface,
        textContentColor = cs.onSurfaceVariant,
        title = { Text(stringResource(R.string.whats_new_title)) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.whats_new_1), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.whats_new_2), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.whats_new_3), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.whats_new_4), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.whats_new_5), style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.whats_new_ok)) } },
    )
}
