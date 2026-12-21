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
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * A shared chat that is waiting to be opened: it comes from a link (candyai://share/CODE) or from the code pasted in
 * "Receive a shared chat". [ShareReceiver] shows it once the person is signed in.
 */
object ShareInbox {
    var code by mutableStateOf<String?>(null)

    private val CODE = Regex("[A-Za-z0-9_-]{22}")

    /** The code inside a pasted link or message, or null. */
    fun parse(raw: String): String? = CODE.findAll(raw.trim()).lastOrNull()?.value

    fun fromIntent(i: Intent?) {
        val d = i?.data ?: return
        if (d.scheme == "candyai" && d.host == "share") {
            val c = d.lastPathSegment?.let { parse(it) }
            if (c != null) code = c
        }
    }
}

/** "Share a copy": makes a frozen copy of the chat (all of it, or up to [upto]) and shows the code to send. */
@Composable
fun ShareCopyDialog(convId: String, upto: Long?, onDismiss: () -> Unit) {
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
        title = { Text(stringResource(R.string.share_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (info == null) {
                    Text(stringResource(if (upto == null) R.string.share_body_all else R.string.share_body_upto))
                    error?.let { ErrorText(it) }
                } else {
                    Text(stringResource(R.string.share_done, info.count))
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.soft).padding(12.dp)) {
                        Text(
                            info.code, color = c.text,
                            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr),
                        )
                    }
                    Text(
                        stringResource(R.string.share_expiry, java.text.DateFormat.getDateInstance().format(java.util.Date(info.expiresAt))),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row {
                        TextButton(onClick = {
                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("candy-share", info.code))
                            Toast.makeText(ctx, R.string.share_copied, Toast.LENGTH_SHORT).show()
                        }) { Text(stringResource(R.string.share_copy_btn), color = c.text) }
                        Spacer(Modifier.width(4.dp))
                        TextButton(onClick = {
                            scope.launch {
                                try { Api.revokeShare(info.code) } catch (_: Exception) { }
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
                            try {
                                made = Api.createShare(convId, upto)
                            } catch (e: Exception) {
                                error = errorMessage(ctx, e)
                            } finally {
                                busy = false
                            }
                        }
                    },
                ) { Text(stringResource(R.string.share_create)) }
            } else {
                TextButton(onClick = {
                    val text = ctx.getString(R.string.share_text, "candyai://share/" + info.code, info.code)
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                    ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text(stringResource(R.string.share_send)) }
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) {
                Text(stringResource(if (info == null) R.string.cancel else R.string.share_done_btn), color = c.subtext)
            }
        },
    )
}

/** "Receive a shared chat": paste the code (or the whole link) that a friend sent. */
@Composable
fun OpenSharedDialog(onDismiss: () -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    var text by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }

    AlertDialog(
        modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
        onDismissRequest = onDismiss,
        containerColor = glassContainer(c.surface), titleContentColor = c.text, textContentColor = c.subtext,
        title = { Text(stringResource(R.string.share_open_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(300); bad = false }, singleLine = true,
                    placeholder = { Text(stringResource(R.string.share_open_hint), color = c.subtext, fontSize = 13.sp) },
                    textStyle = TextStyle(textDirection = TextDirection.Ltr, color = c.text, fontSize = 15.sp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.cta, unfocusedBorderColor = c.border, cursorColor = c.cta),
                    shape = RoundedCornerShape(14.dp), modifier = (Modifier.fillMaxWidth()).glassDialog(RoundedCornerShape(14.dp)),
                )
                if (bad) ErrorText(stringResource(R.string.share_open_bad))
                TextButton(onClick = {
                    // read only when the person taps: the phone shows its own "pasted" notice
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val clip = cm?.primaryClip
                    if (clip != null && clip.itemCount > 0) text = clip.getItemAt(0).coerceToText(ctx).toString().take(300)
                    bad = false
                }) { Text(stringResource(R.string.share_open_paste), color = c.text) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank(),
                onClick = {
                    val code = ShareInbox.parse(text)
                    if (code == null) bad = true else { ShareInbox.code = code; onDismiss() }
                },
            ) { Text(stringResource(R.string.share_open_go)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = c.subtext) } },
    )
}

/** Sits next to the app: when a shared chat is waiting in [ShareInbox], asks whether to save a copy and opens it. */
@Composable
fun ShareReceiver(onOpenChat: (String) -> Unit, onOpenWork: (kind: String, id: String) -> Unit = { _, _ -> }) {
    val code = ShareInbox.code
    if (code != null) androidx.compose.runtime.key(code) { ShareImportDialog(code, onOpenChat, onOpenWork) }
}

@Composable
private fun ShareImportDialog(code: String, onOpenChat: (String) -> Unit, onOpenWork: (String, String) -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var preview by remember { mutableStateOf<SharePreview?>(null) }
    var work by remember { mutableStateOf<WorkPreview?>(null) }   // the code may be a shared work or jar instead of a chat
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(code) {
        try { preview = Api.sharePreview(code) }
        catch (e: ApiException) {
            if (e.status == 404) { try { work = Api.workSharePreview(code) } catch (e2: Exception) { error = errorMessage(ctx, e2) } }
            else error = errorMessage(ctx, e)
        } catch (e: Exception) { error = errorMessage(ctx, e) }
    }
    val p = preview
    val w = work

    AlertDialog(
        modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
        onDismissRequest = { if (!busy) ShareInbox.code = null },
        containerColor = glassContainer(c.surface), titleContentColor = c.text, textContentColor = c.subtext,
        title = { Text(stringResource(if (w != null) (if (w.kind == "jar") R.string.wshare_in_title_jar else R.string.wshare_in_title_artifact) else R.string.share_in_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (w != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvatarCircle(w.fromAvatar, 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(w.title, color = c.text, maxLines = 2, style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content))
                            Text(
                                stringResource(R.string.share_in_from, w.fromName.ifBlank { w.fromUsername.ifBlank { stringResource(R.string.share_in_someone) } }),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    Text(if (w.kind == "jar") stringResource(R.string.wshare_in_body_jar, w.files) else stringResource(R.string.wshare_in_body_artifact))
                } else if (p != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvatarCircle(p.fromAvatar, 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                p.title, color = c.text, maxLines = 2,
                                style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                            )
                            Text(
                                stringResource(
                                    R.string.share_in_from,
                                    p.fromName.ifBlank { p.fromUsername.ifBlank { stringResource(R.string.share_in_someone) } },
                                ),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    Text(stringResource(R.string.share_in_body, p.count))
                } else if (error == null) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.cta) }
                }
                error?.let { ErrorText(it) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = (p != null || w != null) && !busy,
                onClick = {
                    scope.launch {
                        busy = true
                        error = null
                        try {
                            if (w != null) {
                                val got = Api.importWorkShare(code)
                                if (got.kind == "artifact") ImportedWorks.mark(ctx, got.id)
                                ShareInbox.code = null
                                Toast.makeText(ctx, R.string.wshare_saved, Toast.LENGTH_SHORT).show()
                                onOpenWork(got.kind, got.id)
                                return@launch
                            }
                            val id = Api.importShare(code)
                            ShareInbox.code = null
                            onOpenChat(id)
                        } catch (e: Exception) {
                            error = errorMessage(ctx, e)
                            busy = false
                        }
                    }
                },
            ) { Text(stringResource(R.string.share_in_save)) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = { ShareInbox.code = null }) { Text(stringResource(R.string.cancel), color = c.subtext) }
        },
    )
}
