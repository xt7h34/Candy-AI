package com.candyai

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal const val CITED_MARK = "**المقاطع المستشهد بيها:**"

/** One button per cited passage (lines of the form "> ¶3 (name): text"); tapping shows the passage. */
@Composable
internal fun CitedPassages(block: String) {
    val items = remember(block) {
        block.lines().filter { it.startsWith("> ¶") }.map { it.removePrefix("> ").substringBefore("): ") + ")" to it.substringAfter("): ") }
    }
    var open by remember { mutableStateOf<Pair<String, String>?>(null) }
    Column {
        items.forEach { p -> TextButton(onClick = { open = p }) { Text("📄 " + p.first) } }
    }
    open?.let { p ->
        AlertDialog(
            onDismissRequest = { open = null },
            title = { Text(p.first) },
            text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) { Text(p.second) } },
            confirmButton = { TextButton(onClick = { open = null }) { Text("✓") } },
        )
    }
}
