package com.candyai

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

/**
 * Dialogs that are part of the screen instead of a window of their own, so the glass can look through them at the app behind
 * (the same real blur and, in Liquid, the same bent edge as the capsule).
 *
 * [AlertDialog] below has the same parameters as the Material one and takes its place in every file of the app. In a glass look
 * (Android 12+) it hands its content to the [DialogHost] at the top of the main screen; everywhere else (the Solid look, an older
 * phone, a panel that is not the main screen) it is the ordinary Material dialog, exactly as before.
 */
internal class PortalEntry {
    var onDismiss by mutableStateOf<() -> Unit>({})
    var properties by mutableStateOf(DialogProperties())
    var content by mutableStateOf<@Composable () -> Unit>({})
}

internal class DialogPortal {
    val entries = mutableStateListOf<PortalEntry>()
}

/** Where dialogs go; null outside the main screen. */
internal val LocalDialogPortal = compositionLocalOf<DialogPortal?> { null }

@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    shape: Shape = AlertDialogDefaults.shape,
    containerColor: Color = AlertDialogDefaults.containerColor,
    iconContentColor: Color = AlertDialogDefaults.iconContentColor,
    titleContentColor: Color = AlertDialogDefaults.titleContentColor,
    textContentColor: Color = AlertDialogDefaults.textContentColor,
    tonalElevation: Dp = AlertDialogDefaults.TonalElevation,
    properties: DialogProperties = DialogProperties(),
) {
    val portal = LocalDialogPortal.current
    if (portal == null || CandyGlass.current == GlassStyle.Solid || Build.VERSION.SDK_INT < 31) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            modifier = modifier,
            dismissButton = dismissButton,
            icon = icon,
            title = title,
            text = text,
            shape = shape,
            containerColor = containerColor,
            iconContentColor = iconContentColor,
            titleContentColor = titleContentColor,
            textContentColor = textContentColor,
            tonalElevation = tonalElevation,
            properties = properties,
        )
        return
    }
    val entry = remember { PortalEntry() }
    val body: @Composable () -> Unit = {
        DialogBody(icon, title, text, dismissButton, confirmButton, iconContentColor, titleContentColor, textContentColor)
    }
    SideEffect {
        entry.content = body
        entry.onDismiss = onDismissRequest
        entry.properties = properties
    }
    DisposableEffect(entry) {
        portal.entries.add(entry)
        onDispose { portal.entries.remove(entry) }
    }
}

@Composable
private fun DialogBody(
    icon: @Composable (() -> Unit)?,
    title: @Composable (() -> Unit)?,
    text: @Composable (() -> Unit)?,
    dismissButton: @Composable (() -> Unit)?,
    confirmButton: @Composable () -> Unit,
    iconColor: Color,
    titleColor: Color,
    textColor: Color,
) {
    Column(Modifier.padding(24.dp)) {
        if (icon != null) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp)) {
                CompositionLocalProvider(LocalContentColor provides iconColor, content = icon)
            }
        }
        if (title != null) {
            Box(Modifier.align(if (icon != null) Alignment.CenterHorizontally else Alignment.Start).padding(bottom = 16.dp)) {
                CompositionLocalProvider(LocalContentColor provides titleColor) {
                    ProvideTextStyle(MaterialTheme.typography.headlineSmall, title)
                }
            }
        }
        if (text != null) {
            Box(Modifier.weight(1f, fill = false).align(Alignment.Start).padding(bottom = 24.dp)) {
                CompositionLocalProvider(LocalContentColor provides textColor) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium, text)
                }
            }
        }
        Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            dismissButton?.invoke()
            confirmButton()
        }
    }
}

/**
 * Draws the open dialogs over everything, on a dim layer, as glass over [backdrop] (a recording of the whole app behind them).
 * Back and a tap outside close the top one, unless its properties say not to.
 */
@Composable
internal fun DialogHost(portal: DialogPortal, backdrop: GlassBackdrop, dir: LayoutDirection) {
    if (portal.entries.isEmpty()) return
    // registered only while something is open, so it is the first one back asks
    BackHandler {
        val top = portal.entries.lastOrNull()
        if (top != null && top.properties.dismissOnBackPress) top.onDismiss()
    }
    CompositionLocalProvider(LocalLayoutDirection provides dir, LocalGlassBackdrop provides backdrop) {
        for (e in portal.entries) key(e) { PortalDialogFrame(e) }
    }
}

@Composable
private fun PortalDialogFrame(e: PortalEntry) {
    val shape = AlertDialogDefaults.shape
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, tween(180)) }
    val outside = remember { MutableInteractionSource() }
    val inside = remember { MutableInteractionSource() }
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.86f).dp
    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.34f * pop.value))
            .clickable(interactionSource = outside, indication = null) { if (e.properties.dismissOnClickOutside) e.onDismiss() }
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.padding(horizontal = 24.dp)
                .widthIn(min = 280.dp, max = 560.dp)
                .fillMaxWidth()
                .heightIn(max = maxH)
                .graphicsLayer { alpha = pop.value }
                .glassFill(shape)
                // a little calm colour under the glass, so the words stay readable over a busy screen
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.28f), shape)
                .clickable(interactionSource = inside, indication = null) { },
        ) {
            e.content()
        }
    }
}
