package com.candyai

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONObject

/** The project's knowledge files and its own memory. */
@Composable
internal fun ProjectItemsButton(projectId: String, canEdit: Boolean) {
    var show by remember { mutableStateOf(false) }
    TextButton(onClick = { show = true }) { Text(stringResource(R.string.proj_items)) }
    if (!show) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var note by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    fun run(change: suspend () -> Unit) {
        scope.launch {
            failed = false
            try { change(); items = Api.projectItems(projectId) } catch (_: Exception) { failed = true }
        }
    }
    LaunchedEffect(projectId) { run {} }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) run {
            val doc = AttachKit.fromDocument(ctx, uri) ?: throw IllegalStateException()
            Api.addProjectItem(projectId, "file", doc.name, "", doc.b64)
        }
    }
    AlertDialog(
        onDismissRequest = { show = false },
        title = { Text(stringResource(R.string.proj_items)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (failed) Text(stringResource(R.string.proj_failed))
                items.forEach { x ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EmojiText(
                            if (x.getString("kind") == "file") "📄 " + x.getString("name") else "🧠 " + x.getString("text"),
                            modifier = Modifier.weight(1f), maxLines = 3,
                        )
                        if (canEdit) TextButton(onClick = { run { Api.deleteProjectItem(projectId, x.getLong("id")) } }) { Text("✕") }
                    }
                }
                if (canEdit) {
                    OutlinedTextField(note, { note = it.take(500) }, placeholder = { Text(stringResource(R.string.proj_note_hint)) })
                    TextButton(onClick = { val t = note.trim(); if (t.isNotEmpty()) run { Api.addProjectItem(projectId, "memory", "", t); note = "" } }) {
                        Text(stringResource(R.string.proj_add_note))
                    }
                    TextButton(onClick = { pick.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.proj_add_file)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { show = false }) { Text("✓") } },
    )
}
