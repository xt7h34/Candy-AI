package com.candyai

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Text, links, pictures and files that another app shared with Candy, waiting for the chat screen. */
object Incoming {
    var version by mutableStateOf(0)
        private set
    private var waiting: Pair<String, List<Uri>>? = null

    @Suppress("DEPRECATION")
    fun fromIntent(i: Intent?) {
        if (i == null || (i.action != Intent.ACTION_SEND && i.action != Intent.ACTION_SEND_MULTIPLE)) return
        val text = i.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
        val many = if (i.action == Intent.ACTION_SEND_MULTIPLE) i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM) else null
        val uris = many ?: listOfNotNull(i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        // only content handed over by another app, never a path into our own files
        val safe = uris.filter { it.scheme == "content" }
        if (text.isBlank() && safe.isEmpty()) return
        waiting = text to safe
        version++
    }

    /** Hands the shared things over once. */
    fun take(): Pair<String, List<Uri>>? = waiting.also { waiting = null }
}
