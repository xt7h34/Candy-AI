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
                    Switch(checked = x.enabled, onCheckedChange = { on -> act { Api.enableConnector(x.id, on) } })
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
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(stringResource(R.string.mcp_add), color = c.text) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.mcp_warning), color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    OutlinedTextField(name, { name = it.take(30) }, label = { Text(stringResource(R.string.skills_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(url, { url = it }, label = { Text("https://…/mcp") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(token, { token = it }, label = { Text(stringResource(R.string.mcp_token)) }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && url.startsWith("https://"), onClick = {
                    adding = false
                    act { Api.addConnector(name.trim(), url.trim(), token.trim()) }
                }) { Text(stringResource(R.string.tasks_save), color = c.accent) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text(stringResource(R.string.cancel), color = c.subtext) } },
        )
    }
}
