package com.candyai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * The list that opens over the message box when it starts with "/": the person's skills, then the ready ones not yet saved.
 * Picking one writes "/name " and the server applies that skill to this message.
 */
@Composable
internal fun SlashMenu(input: String, onPick: (String) -> Unit) {
    if (!input.startsWith("/")) return
    var skills by remember { mutableStateOf<List<CandySkill>?>(null) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        try { skills = Api.skills() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { failed = true }
    }
    val names = stringArrayResource(R.array.skills_ready_names)
    val hints = stringArrayResource(R.array.skills_ready_hints)
    val bodies = stringArrayResource(R.array.skills_ready_bodies)
    val typed = input.drop(1)
    val saved = skills.orEmpty()
    // once a full name and a space are written the choice is made
    if (saved.any { typed.startsWith(it.name + " ") }) return
    val mine = saved.filter { it.name.contains(typed, ignoreCase = true) }
    val ready = if (skills == null) emptyList() else names.indices.filter { i -> saved.none { it.name == names[i] } && names[i].contains(typed, ignoreCase = true) }
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(shape).background(cs.surfaceContainerHigh)
            .border(1.dp, cs.outlineVariant, shape).heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
    ) {
        @Composable
        fun line(name: String, hint: String, onClick: () -> Unit) = Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text("/$name", color = cs.primary, style = MaterialTheme.typography.titleSmall)
            Text(hint, color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        for (s in mine) line(s.name, s.hint.ifBlank { s.body }) { onPick("/${s.name} ") }
        for (i in ready) line(names[i], hints[i]) {
            scope.launch {
                try {
                    Api.saveSkill(null, names[i], hints[i], bodies[i], true)
                    skills = Api.skills()
                    onPick("/${names[i]} ")
                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { failed = true }
            }
        }
        if (skills == null || failed || (mine.isEmpty() && ready.isEmpty())) Text(
            stringResource(if (failed) R.string.slash_failed else if (skills == null) R.string.slash_loading else R.string.slash_none),
            color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp),
        )
    }
}
