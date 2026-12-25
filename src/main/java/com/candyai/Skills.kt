package com.candyai

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Saved instructions Candy uses when a request fits them. */
@Composable
fun SkillsScreen(onBack: () -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var skills by remember { mutableStateOf<List<CandySkill>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<CandySkill?>(null) }
    var formOpen by remember { mutableStateOf(false) }
    // ready-made examples: name, when to use, instructions
    val readyNames = stringArrayResource(R.array.skills_ready_names)
    val readyHints = stringArrayResource(R.array.skills_ready_hints)
    val readyBodies = stringArrayResource(R.array.skills_ready_bodies)

    BackHandler { onBack() }

    LaunchedEffect(reload) {
        try {
            skills = Api.skills()
            error = null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            error = errorMessage(ctx, e)
        }
    }

    fun act(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
                error = null
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = errorMessage(ctx, e)
            }
            reload++
        }
    }

    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(title = stringResource(R.string.skills), onBack = onBack)
        error?.let { Text(it, color = c.userBubble, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp)) }
        val list = skills
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
            items(list ?: emptyList(), key = { it.id }) { s ->
                GlassSurface(shape = RoundedCornerShape(14.dp), color = c.surface, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(
                        Modifier.clip(RoundedCornerShape(14.dp)).clickable { editing = s; formOpen = true }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(s.name, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(textDirection = TextDirection.Content))
                            Text(s.hint.ifBlank { s.body }, color = c.subtext, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        GradientSwitch(checked = s.enabled, onCheckedChange = { on -> act { Api.saveSkill(s.id, s.name, s.hint, s.body, on) } })
                    }
                }
            }
            if (list != null) {
                val missing = readyNames.indices.filter { i -> list.none { it.name == readyNames[i] } }
                if (missing.isNotEmpty()) {
                    item { Text(stringResource(R.string.skills_ready), color = c.subtext, fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)) }
                    items(missing, key = { "ready$it" }) { i ->
                        TextButton(onClick = { act { Api.saveSkill(null, readyNames[i], readyHints[i], readyBodies[i], true) } }) {
                            Text("＋ " + readyNames[i], color = c.accent)
                        }
                    }
                }
            }
        }
        GlassButton(
            onClick = { editing = null; formOpen = true },
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta),
        ) { Text(stringResource(R.string.skills_new)) }
    }

    if (formOpen) SkillForm(
        editing,
        onDismiss = { formOpen = false },
        onDelete = editing?.let { s -> { formOpen = false; act { Api.deleteSkill(s.id) } } },
    ) { name, hint, body ->
        formOpen = false
        val s = editing
        act { Api.saveSkill(s?.id, name, hint, body, s?.enabled ?: true) }
    }
}

@Composable
private fun SkillForm(skill: CandySkill?, onDismiss: () -> Unit, onDelete: (() -> Unit)?, onSave: (String, String, String) -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(skill?.name ?: "") }
    var hint by remember { mutableStateOf(skill?.hint ?: "") }
    var body by remember { mutableStateOf(skill?.body ?: "") }
    // instructions can come from a text file
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val text = withContext(Dispatchers.IO) {
                try {
                    ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { r ->
                        val buf = CharArray(20_000)
                        var n = 0
                        while (n < buf.size) {
                            val got = r.read(buf, n, buf.size - n)
                            if (got < 0) break
                            n += got
                        }
                        String(buf, 0, n)
                    }
                } catch (_: Exception) {
                    null
                }
            }
            if (!text.isNullOrBlank()) body = text
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.skills_new), color = c.text) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(40) }, label = { Text(stringResource(R.string.skills_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(hint, { hint = it.take(200) }, label = { Text(stringResource(R.string.skills_when)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(body, { body = it.take(20_000) }, label = { Text(stringResource(R.string.skills_body)) }, minLines = 4, maxLines = 8, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { pick.launch("text/*") }) { Text(stringResource(R.string.skills_from_file), color = c.accent) }
                if (onDelete != null) TextButton(onClick = onDelete) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && body.isNotBlank(), onClick = { onSave(name.trim(), hint.trim(), body.trim()) }) {
                Text(stringResource(R.string.tasks_save), color = c.accent)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = c.subtext) } },
    )
}
