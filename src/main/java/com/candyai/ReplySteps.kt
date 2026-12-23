package com.candyai

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.json.JSONArray

/** The steps of each reply, kept on the phone (the newest 100 replies). */
object ReplySteps {
    private fun sp() = Store.context().getSharedPreferences("candy_steps", Context.MODE_PRIVATE)

    fun save(messageId: Long, steps: List<String>) {
        if (messageId <= 0 || steps.isEmpty()) return
        val p = sp()
        val e = p.edit().putString(messageId.toString(), JSONArray(steps).toString())
        p.all.keys.mapNotNull { it.toLongOrNull() }.sortedDescending().drop(99).forEach { e.remove(it.toString()) }
        e.apply()
    }

    fun of(messageId: Long): List<String> = try {
        val a = JSONArray(sp().getString(messageId.toString(), "[]"))
        (0 until a.length()).map { a.getString(it) }
    } catch (_: Exception) { emptyList() }
}

/** "Summary · N steps" above a reply; a tap opens the timeline. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StepsSummary(steps: List<String>) {
    var open by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    Text(
        stringResource(R.string.steps_summary, steps.size) + "  ›",
        style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant,
        modifier = Modifier.clip(CircleShape).clickable { open = true }.padding(horizontal = 12.dp, vertical = 6.dp),
    )
    if (!open) return
    ModalBottomSheet(onDismissRequest = { open = false }, containerColor = cs.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.steps_title), style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
            Spacer(Modifier.size(12.dp))
            steps.forEach { s ->
                Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.Start) {
                    Box(Modifier.padding(top = 7.dp).size(8.dp).clip(CircleShape).background(cs.onSurfaceVariant))
                    Spacer(Modifier.width(14.dp))
                    Text(s, style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
                }
            }
        }
    }
}
