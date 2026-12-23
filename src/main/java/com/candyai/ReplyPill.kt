package com.candyai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/** How long a reply runs before the capsule says it is still working. */
internal const val LONG_REPLY_MS = 90_000L

/** One short word for what is happening now, from the newest step or thought. */
internal fun replyWord(now: String, writing: Boolean): Int = when {
    writing -> R.string.pill_writing
    "بشغّل" in now || "تشغيل" in now || "ملف:" in now -> R.string.pill_running
    "بدوّر" in now || "بحث" in now -> R.string.pill_searching
    "رسم" in now -> R.string.pill_drawing
    "الرابط" in now || "روابط" in now || "بقرا" in now -> R.string.pill_reading
    else -> R.string.pill_thinking
}

/** The reply's status, in the capsule's place. A tap goes down to the reply. */
@Composable
internal fun ReplyPill(text: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    GlassSurface(shape = CircleShape, color = cs.surfaceContainerHigh, border = BorderStroke(1.dp, cs.outlineVariant)) {
        Row(
            Modifier.clip(CircleShape).clickable(onClick = onClick).height(44.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(LocalCandy.current.cta))
            Text(text, color = cs.onSurface, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}
