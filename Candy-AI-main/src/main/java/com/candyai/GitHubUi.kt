package com.candyai

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** The sentence for a GitHub error (what went wrong, and what to do). */
internal fun ghErrorText(ctx: android.content.Context, e: Exception): String = when {
    e is GitHubApi.Err -> when (e.code) {
        "bad_token" -> ctx.getString(R.string.gh_err_token)
        "forbidden" -> ctx.getString(R.string.gh_err_forbidden)
        "rate_limit" -> ctx.getString(R.string.gh_err_rate)
        "not_found" -> ctx.getString(R.string.gh_err_not_found)
        "empty_repo" -> ctx.getString(R.string.gh_err_empty)
        "conflict" -> ctx.getString(R.string.gh_err_conflict, e.detail.take(120))
        "nothing" -> ctx.getString(R.string.gh_err_nothing)
        else -> ctx.getString(R.string.gh_err_http, e.code)
    }
    e is java.io.IOException -> ctx.getString(R.string.gh_err_net)
    else -> errorMessage(ctx, e)
}

/** The GitHub row of the Connections page: connect with a token (checked against GitHub), or disconnect. */
@Composable
internal fun GitHubRow() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var login by remember { mutableStateOf(GitHubStore.login(ctx).takeIf { GitHubStore.connected(ctx) }) }
    var asking by remember { mutableStateOf(false) }
    var token by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    SettingRow(
        title = stringResource(R.string.gh_title),
        hint = if (login != null) stringResource(R.string.gh_connected, login.orEmpty()) else stringResource(R.string.gh_hint),
        onClick = {
            if (login != null) { GitHubStore.disconnect(ctx); login = null; Toast.makeText(ctx, R.string.gh_disconnected, Toast.LENGTH_SHORT).show() }
            else { token = ""; error = ""; asking = true }
        },
        trailing = { Text(stringResource(if (login != null) R.string.gh_disconnect else R.string.gh_connect), style = MaterialTheme.typography.labelLarge) },
    )
    if (asking) {
        AlertDialog(
            modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
            onDismissRequest = { if (!busy) asking = false },
            title = { Text(stringResource(R.string.gh_connect_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.gh_connect_help), style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = token, onValueChange = { token = it.trim().take(200); error = "" }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        placeholder = { Text("github_pat_…") },
                    )
                    if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                }
            },
            confirmButton = {
                TextButton(enabled = token.length >= 20 && !busy, onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val who = GitHubApi.whoAmI(token)
                            GitHubStore.save(ctx, token, who)
                            login = who; asking = false; token = ""
                        } catch (e: Exception) { error = ghErrorText(ctx, e) }
                        busy = false
                    }
                }) { Text(stringResource(R.string.gh_connect)) }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { asking = false }) { Text(stringResource(R.string.cont_close)) } },
        )
    }
}

/** Push the jar's files to a repository as one commit. */
@Composable
internal fun GitHubPushDialog(jar: JarFull, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val last = remember(jar.id) { GitHubStore.last(ctx, jar.id) }
    var repo by remember { mutableStateOf(last[0]) }
    var branch by remember { mutableStateOf(last[1]) }
    var folder by remember { mutableStateOf(last[2]) }
    var message by remember { mutableStateOf(ctx.getString(R.string.gh_default_message, jar.title)) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    AlertDialog(
        modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
        onDismissRequest = { if (!busy) onClose() },
        title = { Text(stringResource(R.string.gh_push_title)) },
        text = {
            Column {
                OutlinedTextField(repo, { repo = it.take(120); error = "" }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.gh_repo)) }, placeholder = { Text("owner/name") })
                OutlinedTextField(branch, { branch = it.take(100); error = "" }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text(stringResource(R.string.gh_branch)) })
                OutlinedTextField(folder, { folder = it.take(150); error = "" }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text(stringResource(R.string.gh_folder)) })
                OutlinedTextField(message, { message = it.take(200) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text(stringResource(R.string.gh_message)) }, maxLines = 3)
                Text(stringResource(R.string.gh_push_note, jar.files.size), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && repo.isNotBlank() && message.isNotBlank(), onClick = {
                val ro = GitHubLogic.parseRepo(repo)
                val br = GitHubLogic.cleanBranch(branch)
                val fo = GitHubLogic.cleanFolder(folder)
                val token = GitHubStore.token(ctx)
                when {
                    ro == null -> error = ctx.getString(R.string.gh_bad_repo)
                    br == null -> error = ctx.getString(R.string.gh_bad_branch)
                    fo == null -> error = ctx.getString(R.string.gh_bad_folder)
                    token == null -> error = ctx.getString(R.string.gh_err_token)
                    else -> {
                        busy = true
                        scope.launch {
                            try {
                                val url = GitHubApi.push(token, ro.first, ro.second, br, fo, message.trim(), jar.files)
                                GitHubStore.setLast(ctx, jar.id, "${ro.first}/${ro.second}", br, fo)
                                Toast.makeText(ctx, ctx.getString(R.string.gh_pushed, url.substringAfterLast('/').take(7)), Toast.LENGTH_LONG).show()
                                onClose()
                            } catch (e: Exception) { error = ghErrorText(ctx, e) }
                            busy = false
                        }
                    }
                }
            }) { Text(stringResource(if (busy) R.string.gh_working else R.string.gh_push)) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onClose) { Text(stringResource(R.string.cont_close)) } },
    )
}

/** Bring a repository (or a folder of it) in as a new jar. [onImported] gets the new jar's id. */
@Composable
internal fun GitHubImportDialog(onImported: (String) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val last = remember { GitHubStore.last(ctx, "import") }
    var repo by remember { mutableStateOf(last[0]) }
    var branch by remember { mutableStateOf(last[1]) }
    var folder by remember { mutableStateOf(last[2]) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    AlertDialog(
        modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
        onDismissRequest = { if (!busy) onClose() },
        title = { Text(stringResource(R.string.gh_import_title)) },
        text = {
            Column {
                OutlinedTextField(repo, { repo = it.take(120); error = "" }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.gh_repo)) }, placeholder = { Text("owner/name") })
                OutlinedTextField(branch, { branch = it.take(100); error = "" }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text(stringResource(R.string.gh_branch)) })
                OutlinedTextField(folder, { folder = it.take(150); error = "" }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text(stringResource(R.string.gh_folder_optional)) })
                Text(stringResource(R.string.gh_import_note, GitHubLogic.MAX_FILES), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && repo.isNotBlank(), onClick = {
                val ro = GitHubLogic.parseRepo(repo)
                val br = GitHubLogic.cleanBranch(branch)
                val fo = GitHubLogic.cleanFolder(folder)
                val token = GitHubStore.token(ctx)
                when {
                    ro == null -> error = ctx.getString(R.string.gh_bad_repo)
                    br == null -> error = ctx.getString(R.string.gh_bad_branch)
                    fo == null -> error = ctx.getString(R.string.gh_bad_folder)
                    token == null -> error = ctx.getString(R.string.gh_err_token)
                    else -> {
                        busy = true
                        scope.launch {
                            try {
                                val got = GitHubApi.pull(token, ro.first, ro.second, br, fo)
                                if (got.files.isEmpty()) { error = ctx.getString(R.string.gh_import_none) }
                                else {
                                    val title = (if (fo.isEmpty()) ro.second else fo.substringAfterLast('/')).take(60)
                                    val id = Api.importJar(title, got.files)
                                    GitHubStore.setLast(ctx, "import", "${ro.first}/${ro.second}", br, fo)
                                    Toast.makeText(ctx, ctx.getString(R.string.gh_imported, got.files.size, got.skipped), Toast.LENGTH_LONG).show()
                                    onImported(id)
                                }
                            } catch (e: Exception) { error = ghErrorText(ctx, e) }
                            busy = false
                        }
                    }
                }
            }) { Text(stringResource(if (busy) R.string.gh_working else R.string.gh_import)) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onClose) { Text(stringResource(R.string.cont_close)) } },
    )
}
