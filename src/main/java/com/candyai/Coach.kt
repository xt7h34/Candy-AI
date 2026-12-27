package com.candyai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** The first use, learned by doing: each step ends when the person has really done the thing. 0 = not running. */
object Coach {
    var step by mutableStateOf(0)
        private set

    /** A ready question tapped on the card, waiting to be put into the message box. */
    var ask by mutableStateOf("")

    fun start() { step = 1 }
    fun did(n: Int) { if (step == n) { step = if (n == 4) 5 else n + 1 } }
    fun stop() { step = 0; ask = ""; Store.tourDone = true }
}

/** The small card that says what to try now. It sits over the real app, which stays usable. */
@Composable
fun CoachCard() {
    val step = Coach.step
    if (step == 0) return
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 76.dp).fillMaxWidth()
            .clip(shape).background(cs.surfaceContainerHigh).border(1.5.dp, cs.primary, shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val titles = stringArrayResource(R.array.coach_titles)
        val texts = stringArrayResource(R.array.coach_texts)
        Text(titles[step - 1], color = cs.primary, style = MaterialTheme.typography.titleMedium)
        Text(texts[step - 1], color = cs.onSurface, style = MaterialTheme.typography.bodyMedium)
        if (step == 1) for (q in stringArrayResource(R.array.coach_asks)) Text(
            q, color = cs.onSurface, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(cs.surface).clickable { Coach.ask = q }.padding(horizontal = 14.dp, vertical = 8.dp),
        )
        // a pretend chat to swipe: nothing real is pinned or deleted
        if (step == 4) Text(
            stringResource(R.string.coach_practice), color = cs.onSurface,
            modifier = Modifier.fillMaxWidth().swipeRow(onPin = { Coach.did(4) }, onDelete = { Coach.did(4) })
                .clip(RoundedCornerShape(14.dp)).background(cs.surface).padding(14.dp),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${minOf(step, 4)} / 4", color = cs.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            TextButton(onClick = { Coach.stop() }) { Text(stringResource(if (step == 5) R.string.coach_done else R.string.coach_skip)) }
        }
    }
}
