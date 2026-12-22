package com.candyai

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** A Python program that needs libraries which are not on the phone yet, and what to do once they are. */
internal class PyAsk(val names: List<String>, val run: () -> Unit)

internal fun megabytes(bytes: Long): String = String.format(java.util.Locale.US, "%.1f MB", bytes / 1_048_576.0)

/** "This needs numpy, pandas (x MB). Download?" Then the download with its progress, then the program runs. */
@Composable
internal fun PyInstallDialog(ask: PyAsk, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var size by remember { mutableStateOf(0L) }
    var progress by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(ask) { size = PyPackages.size(ctx, ask.names) }

    AlertDialog(
        modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
        onDismissRequest = { if (!busy) onClose() },
        title = { Text(stringResource(R.string.py_pkgs_title)) },
        text = {
            Column {
                val names = ask.names.joinToString("، ")
                Text(stringResource(R.string.py_pkgs_body, names))
                if (size > 0) Text(stringResource(R.string.py_pkgs_size, megabytes(size)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                if (progress.isNotEmpty()) Text(progress, modifier = Modifier.padding(top = 8.dp))
                if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                error = ""
                scope.launch {
                    try {
                        PyPackages.download(ctx, ask.names) { i, n -> progress = ctx.getString(R.string.py_pkgs_downloading, n, i, ask.names.size) }
                        onClose()
                        ask.run()
                    } catch (e: Exception) {
                        error = ctx.getString(R.string.py_pkgs_failed, e.message.orEmpty())
                        progress = ""
                    }
                    busy = false
                }
            }) { Text(stringResource(R.string.py_pkgs_get)) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
