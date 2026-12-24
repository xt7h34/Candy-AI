package com.candyai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * "Share a copy" of a work or a jar: a frozen copy is made now and a code comes back. Whoever opens the code saves their own copy
 * in their account (the same way a shared chat works), so nothing is shared live and nobody sees anything else of yours.
 * [kind] is "artifact" or "jar".
 */
@Composable
fun WorkShareDialog(kind: String, id: String, title: String, onDismiss: () -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var made by remember { mutableStateOf<ShareInfo?>(null) }
    val info = made

    AlertDialog(
        modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = glassContainer(c.surface), titleContentColor = c.text, textContentColor = c.subtext,
        title = { Text(stringResource(if (kind == "jar") R.string.wshare_title_jar else R.string.wshare_title_artifact)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (info == null) {
                    Text(stringResource(R.string.wshare_body, title))
                    error?.let { ErrorText(it) }
                } else {
                    Text(stringResource(R.string.wshare_done))
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.soft).padding(12.dp)) {
                        Text(info.code, color = c.text, style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr))
                    }
                    Text(stringResource(R.string.share_expiry, java.text.DateFormat.getDateInstance().format(java.util.Date(info.expiresAt))), style = MaterialTheme.typography.bodySmall)
                    Row {
                        TextButton(onClick = {
                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("candy-share", info.code))
                            Toast.makeText(ctx, R.string.share_copied, Toast.LENGTH_SHORT).show()
                        }) { Text(stringResource(R.string.share_copy_btn), color = c.text) }
                        Spacer(Modifier.width(4.dp))
                        TextButton(onClick = {
                            scope.launch {
                                try { Api.revokeWorkShare(info.code) } catch (_: Exception) { }
                                Toast.makeText(ctx, R.string.share_revoked, Toast.LENGTH_SHORT).show()
                                onDismiss()
                            }
                        }) { Text(stringResource(R.string.share_revoke), color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        },
        confirmButton = {
            if (info == null) {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        scope.launch {
                            busy = true
                            error = null
                            try { made = Api.createWorkShare(kind, id) } catch (e: Exception) { error = errorMessage(ctx, e) } finally { busy = false }
                        }
                    },
                ) { Text(stringResource(R.string.share_create)) }
            } else {
                TextButton(onClick = {
                    val text = ctx.getString(R.string.wshare_text, title, "candyai://share/" + info.code, info.code)
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                    ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text(stringResource(R.string.share_send)) }
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(if (info == null) R.string.cancel else R.string.share_done_btn), color = c.subtext) }
        },
    )
}

/** Works that came from someone else's share: the consent card for reading the calendar or tasks warns about them. */
internal object ImportedWorks {
    private fun p(ctx: Context) = ctx.getSharedPreferences("imported_works", Context.MODE_PRIVATE)
    fun mark(ctx: Context, id: String) { p(ctx).edit().putBoolean(id, true).apply() }
    fun has(ctx: Context, id: String): Boolean = p(ctx).getBoolean(id, false)
}
