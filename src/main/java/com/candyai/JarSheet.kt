package com.candyai

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The files of a jar, over the chat: read and copy without leaving. The whole project is one tap further. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JarSheet(id: String, title: String, onOpenFull: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val result by produceState<Result<JarFull>?>(null, id) { value = runCatching { Api.jar(id) } }
    var selected by remember(id) { mutableStateOf(0) }
    ModalBottomSheet(onDismissRequest = onClose, containerColor = cs.surface) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = cs.onSurface, maxLines = 1)
            val jar = result?.getOrNull()
            if (jar == null) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    if (result == null) CircularProgressIndicator() else Text(stringResource(R.string.jar_sheet_failed), color = cs.onSurfaceVariant)
                }
            } else {
                val file = jar.files.getOrNull(selected)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    jar.files.forEachIndexed { i, f ->
                        val on = i == selected
                        Text(
                            f.path, fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = if (on) onGradient() else cs.onSurfaceVariant,
                            modifier = Modifier.clip(RoundedCornerShape(50))
                                .then(if (on) Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(NewLook.colors())) else Modifier.background(cs.surfaceContainerHigh))
                                .clickable { selected = i }.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
                // code reads left to right in every language
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(
                        Modifier.fillMaxWidth().heightIn(max = 380.dp).clip(RoundedCornerShape(14.dp)).background(cs.background)
                            .verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).padding(12.dp),
                    ) {
                        SelectionContainer { Text(file?.content.orEmpty(), fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = cs.onBackground) }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { copyAiText(ctx, "```\n" + file?.content.orEmpty() + "\n```") }) { Text(stringResource(R.string.ai_act_copy)) }
                    TextButton(onClick = { onClose(); onOpenFull() }) { Text(stringResource(R.string.jar_sheet_full)) }
                }
            }
        }
    }
}
