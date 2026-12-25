package com.candyai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// The send button's gradient, on the controls that used to be one flat colour.

/** What is written or drawn on top of the gradient. */
@Composable
fun onGradient(): Color = if (NewLook.on) Color.White else LocalCandy.current.onCta

/** A switch whose track wears the gradient while it is on. */
@Composable
fun GradientSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    if (!checked || !enabled) {
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled)
        return
    }
    val brush = Brush.linearGradient(NewLook.colors())
    Switch(
        checked = true,
        onCheckedChange = onCheckedChange,
        modifier = modifier.drawBehind {
            // the track is 52 x 32, centred in whatever touch area the switch takes
            val track = Size(52.dp.toPx(), 32.dp.toPx())
            val at = Offset((size.width - track.width) / 2, (size.height - track.height) / 2)
            drawRoundRect(brush, at, track, CornerRadius(track.height / 2))
        },
        colors = SwitchDefaults.colors(checkedTrackColor = Color.Transparent, checkedBorderColor = Color.Transparent, checkedThumbColor = onGradient()),
    )
}

/** An outlined button filled with the gradient. One that was given colours of its own keeps them. */
@Composable
fun GradientOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    border: BorderStroke? = null,
    colors: ButtonColors? = null,
    content: @Composable RowScope.() -> Unit,
) {
    if (!enabled || colors != null) {
        OutlinedButton(
            onClick = onClick, modifier = modifier, enabled = enabled,
            border = border ?: BorderStroke(1.dp, androidx.compose.material3.MaterialTheme.colorScheme.outline),
            colors = colors ?: ButtonDefaults.outlinedButtonColors(),
            content = content,
        )
        return
    }
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.background(Brush.linearGradient(NewLook.colors()), ButtonDefaults.outlinedShape),
        border = BorderStroke(0.dp, Color.Transparent),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = onGradient()),
        content = content,
    )
}
