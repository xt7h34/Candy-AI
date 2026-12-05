package com.candyai

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** Plain words about what the app keeps and sends, and how to remove it. Opened from Settings → App → Privacy. */
@Composable
fun PrivacyPage() {
    val c = LocalCandy.current
    Text(stringResource(R.string.priv_intro), color = c.subtext, style = MaterialTheme.typography.bodyMedium)
    val items = listOf(
        R.string.priv_t1 to R.string.priv_b1,
        R.string.priv_t2 to R.string.priv_b2,
        R.string.priv_t3 to R.string.priv_b3,
        R.string.priv_t4 to R.string.priv_b4,
        R.string.priv_t5 to R.string.priv_b5,
        R.string.priv_t6 to R.string.priv_b6,
        R.string.priv_t7 to R.string.priv_b7,
    )
    for ((title, body) in items) {
        SettingsRows {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(stringResource(title), color = c.text, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(body), color = c.subtext, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
