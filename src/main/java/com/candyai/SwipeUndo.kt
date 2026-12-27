package com.candyai

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup

/** A row that can be dragged sideways: toward the end of the line pins, toward its start deletes. */
@Composable
internal fun Modifier.swipeRow(onPin: () -> Unit, onDelete: (() -> Unit)?): Modifier {
    val sign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    var drag by remember { mutableFloatStateOf(0f) }
    val shown by animateFloatAsState(drag, label = "swipe")
    val pin by rememberUpdatedState(onPin)
    val delete by rememberUpdatedState(onDelete)
    return this
        .graphicsLayer { translationX = shown; alpha = 1f - (kotlin.math.abs(shown) / (size.width * 1.4f)).coerceIn(0f, 0.6f) }
        .pointerInput(sign) {
            detectHorizontalDragGestures(
                onDragEnd = {
                    val far = size.width * 0.35f
                    if (drag * sign > far) pin() else if (drag * sign < -far) delete?.invoke()
                    drag = 0f
                },
                onDragCancel = { drag = 0f },
            ) { change, amount -> change.consume(); drag += amount }
        }
}

/** "Deleted · Undo", at the bottom of the screen for a few seconds. */
@Composable
internal fun UndoBar(onUndo: () -> Unit) {
    Popup(alignment = Alignment.BottomCenter) {
        val cs = MaterialTheme.colorScheme
        Row(
            Modifier.padding(16.dp).clip(RoundedCornerShape(16.dp)).background(cs.inverseSurface).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.chat_deleted), color = cs.inverseOnSurface)
            TextButton(onClick = onUndo) { Text(stringResource(R.string.undo), color = cs.inversePrimary) }
        }
    }
}
