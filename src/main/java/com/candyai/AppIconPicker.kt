package com.candyai

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

/** Pick the app icon from a grid. The picture is shown the way the launcher shows it: the middle of the adaptive icon in a rounded square. */
@Composable
fun AppIconDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val ar = Lang.code(ctx) == "ar"
    val c = LocalCandy.current
    var chosen by remember { mutableStateOf(IconSwitcher.current(ctx)) }
    var failed by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (ar) "أيقونة التطبيق" else "App icon") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                IconSwitcher.options.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { o ->
                            val on = chosen == o.alias
                            Box(
                                Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(22.dp)).background(Color(o.bg))
                                    .border(if (on) 3.dp else 1.dp, if (on) c.cta else c.border, RoundedCornerShape(22.dp))
                                    .clickable {
                                        if (IconSwitcher.apply(ctx, o.alias)) { chosen = o.alias; failed = false } else failed = true
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                // the adaptive layer is 108dp and the launcher shows the middle 72dp of it: enlarge by 1.5 and let the box crop it
                                Image(painterResource(o.fg), null, Modifier.fillMaxSize().graphicsLayer(scaleX = 1.5f, scaleY = 1.5f), contentScale = ContentScale.Fit)
                            }
                        }
                        repeat(3 - row.size) { Box(Modifier.weight(1f)) }
                    }
                }
                Text(
                    if (failed) (if (ar) "ما قدرتش أغيّر الأيقونة على جوالك." else "Could not change the icon on this phone.")
                    else if (ar) "الأيقونة بتتغيّر في الشاشة الرئيسية بعد ثواني، وممكن التطبيق يتقفل مرة على بعض الأجهزة."
                    else "The home screen shows the new icon after a few seconds, and on some phones the app closes once.",
                    color = if (failed) MaterialTheme.colorScheme.error else c.subtext, style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(if (ar) "تمام" else "Done", color = c.cta) } },
    )
}
