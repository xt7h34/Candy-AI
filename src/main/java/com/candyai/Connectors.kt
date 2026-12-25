package com.candyai

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Runs a connector tool after the person approved its card. Lives on past the card. */
fun runConnectorTool(ctx: android.content.Context, conversationId: String, a: AgentAction, onRan: () -> Unit) {
    val app = ctx.applicationContext
    CoroutineScope(Dispatchers.Main).launch {
        try {
            Api.callConnector(conversationId, a.arg(0), a.arg(1), a.arg(2))
            onRan()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Toast.makeText(app, errorMessage(app, e), Toast.LENGTH_LONG).show()
        }
    }
}

/** MCP connectors, on the Connections page. */
@Composable
internal fun ConnectorsSection() {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<CandyConnector>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }

    OAuthInbox.done.intValue.let { n -> LaunchedEffect(n) { if (n > 0) reload++ } }

    LaunchedEffect(reload) {
        try {
            items = Api.connectors()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            error = errorMessage(ctx, e)
        }
    }

    fun act(block: suspend () -> Unit) {
        scope.launch {
            busy = true
            error = ""
            try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = errorMessage(ctx, e)
            }
            busy = false
            reload++
        }
    }

    SettingsSection(stringResource(R.string.mcp_title)) {
        Column(Modifier.padding(horizontal = 6.dp)) {
            Text(stringResource(R.string.mcp_hint), color = c.subtext, style = MaterialTheme.typography.bodySmall)
            items.forEach { x ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(x.name, color = c.text, fontSize = 15.sp)
                        Text(x.tools.joinToString(", "), color = c.subtext, fontSize = 11.sp, maxLines = 2)
                    }
                    GradientSwitch(checked = x.enabled, onCheckedChange = { on -> act { Api.enableConnector(x.id, on) } })
                    TextButton(onClick = { act { Api.deleteConnector(x.id) } }) { Text(stringResource(R.string.delete), color = c.subtext) }
                }
            }
            if (error.isNotEmpty()) Text(error, color = c.userBubble, fontSize = 13.sp)
            TextButton(enabled = !busy, onClick = { adding = true }) {
                Text(stringResource(if (busy) R.string.mcp_connecting else R.string.mcp_add), color = c.accent)
            }
        }
    }

    if (adding) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        var token by remember { mutableStateOf("") }
        var clientId by remember { mutableStateOf("") }
        var clientSecret by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(stringResource(R.string.mcp_add), color = c.text) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.mcp_warning), color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    OutlinedTextField(name, { name = it.take(30) }, label = { Text(stringResource(R.string.skills_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(url, { url = it }, label = { Text("https://…/mcp") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(token, { token = it }, label = { Text(stringResource(R.string.mcp_token)) }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.mcp_client_hint), color = c.subtext, fontSize = 12.sp)
                    OutlinedTextField(clientId, { clientId = it }, label = { Text("Client ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(clientSecret, { clientSecret = it }, label = { Text("Client Secret") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && url.startsWith("https://"), onClick = {
                    adding = false
                    act { Api.addConnector(name.trim(), url.trim(), token.trim(), clientId.trim(), clientSecret.trim())?.let { openSignIn(ctx, it) } }
                }) { Text(stringResource(R.string.tasks_save), color = c.accent) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text(stringResource(R.string.cancel), color = c.subtext) } },
        )
    }
}

private fun toastError(app: android.content.Context, text: String) = Toast.makeText(app, text, Toast.LENGTH_LONG).show()

/** Downloads a file into the chat after the person approved its card. */
fun runDownload(ctx: android.content.Context, conversationId: String, url: String, onRan: () -> Unit) {
    val app = ctx.applicationContext
    CoroutineScope(Dispatchers.Main).launch {
        try {
            Api.downloadIntoChat(conversationId, url)
            onRan()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            toastError(app, errorMessage(app, e))
        }
    }
}

/** Brings a repository's text files into a jar, with the person's own GitHub connection. */
fun runRepoImport(ctx: android.content.Context, url: String) {
    val app = ctx.applicationContext
    val repo = GitHubLogic.parseRepo(url)
    val token = GitHubStore.token(app)
    if (repo == null) return
    if (token == null) {
        toastError(app, app.getString(R.string.gh_not_connected))
        return
    }
    CoroutineScope(Dispatchers.Main).launch {
        try {
            val got = try {
                GitHubApi.pull(token, repo.first, repo.second, "main", "")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                GitHubApi.pull(token, repo.first, repo.second, "master", "")
            }
            if (got.files.isEmpty()) toastError(app, app.getString(R.string.gh_import_none))
            else {
                Api.importJar(repo.second.take(60), got.files)
                toastError(app, app.getString(R.string.gh_imported, got.files.size, got.skipped))
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            toastError(app, ghErrorText(app, e))
        }
    }
}

/** The card for linking a connector Candy was asked for: the whole address is shown, and a token is typed here, never in the chat. */
@Composable
fun ConnectCard(url: String, name: String, onDone: () -> Unit) {
    val c = LocalCandy.current
    val app = LocalContext.current.applicationContext
    var token by remember(url) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.mcp_add) + ": " + name, color = c.text) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(url, color = c.text, fontSize = 14.sp)
                Text(stringResource(R.string.mcp_warning), color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                OutlinedTextField(token, { token = it }, label = { Text(stringResource(R.string.mcp_token)) }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val typed = token.trim()
                CoroutineScope(Dispatchers.Main).launch {
                    try {
                        val signIn = Api.addConnector(name, url, typed)
                        if (signIn != null) openSignIn(app, signIn) else toastError(app, app.getString(R.string.mcp_added))
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        toastError(app, errorMessage(app, e))
                    }
                }
                onDone()
            }) { Text(stringResource(R.string.agent_do), color = c.accent) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.agent_skip), color = c.subtext) } },
    )
}

/** The service's sign-in page, in the browser. It comes back to the app on candyai://oauth. */
private fun openSignIn(ctx: android.content.Context, url: String) {
    if (!url.startsWith("https://")) return
    try {
        ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: android.content.ActivityNotFoundException) {
        toastError(ctx.applicationContext, ctx.getString(R.string.file_open_fail))
    }
}

/** The way back from a service's sign-in page: hands the code to the server, which gets the token. */
object OAuthInbox {
    val done = mutableIntStateOf(0)

    fun fromIntent(ctx: android.content.Context, intent: android.content.Intent?) {
        val u = intent?.data ?: return
        if (u.scheme != "candyai" || u.host != "oauth") return
        intent.data = null   // used once
        val app = ctx.applicationContext
        val state = u.getQueryParameter("state") ?: return
        val code = u.getQueryParameter("code")
        if (code == null) {
            toastError(app, app.getString(R.string.mcp_cancelled))
            return
        }
        CoroutineScope(Dispatchers.Main).launch {
            try {
                Api.finishConnectorAuth(state, code, u.getQueryParameter("iss") ?: "")
                done.intValue++
                toastError(app, app.getString(R.string.mcp_added))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                toastError(app, errorMessage(app, e))
            }
        }
    }
}
