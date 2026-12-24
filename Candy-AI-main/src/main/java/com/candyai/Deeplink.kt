package com.candyai

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Where a tap from outside the app (the study widget, say) wants to go: "plan" or "week". MainActivity sets it, the app opens it and clears it. */
object Deeplink {
    var target by mutableStateOf<String?>(null)
}
