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
 * "What's new" window: shown once, with the highlights. The full list is in RELEASE_NOTES.md (the build takes the version
 * name from its first line). It comes back only when [WhatsNew.ID] goes up, so an update with no news does not show it again.
 */
internal object WhatsNew {
    /** Raise this number whenever the window's text changes, and only then does it show again. */
    const val ID = 2

    @Suppress("UNUSED_PARAMETER")
    fun due(ctx: Context): Boolean = Store.whatsNewId < ID

    @Suppress("UNUSED_PARAMETER")
    fun markSeen(ctx: Context) {
        Store.whatsNewId = ID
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
                Text(stringResource(R.string.whats_new_6), style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.whats_new_ok)) } },
    )
}
