package com.candyai

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The "new" marks: a small tag next to a feature until you open it. A fresh install sees none (everything is new to it anyway), and a feature
 * you have used for a while keeps none. [KEYS] are all the marks of this version.
 */
object Seen {
    val KEYS = listOf("plan", "profile", "night", "challenge", "scan", "focus", "week", "icon", "goals", "prayer", "export", "why", "group")

    private var version by mutableStateOf(0)
    private fun set(): MutableSet<String> = Store.seenCsv.split(',').filter { it.isNotBlank() }.toMutableSet()

    /** Call once at start: a fresh install (the welcome tour not done yet) has seen them all. */
    fun init() {
        if (Store.badgesInit) return
        if (!Store.tourDone) Store.seenCsv = KEYS.joinToString(",")
        Store.badgesInit = true
    }

    fun isNew(key: String): Boolean { version; return key !in set() }

    fun mark(key: String) {
        val s = set()
        if (s.add(key)) { Store.seenCsv = s.joinToString(","); version++ }
    }
}

/** The small "new" tag. Shows nothing once [key] is marked seen. */
@Composable
fun NewTag(key: String, modifier: Modifier = Modifier) {
    if (!Seen.isNew(key)) return
    val ar = Lang.code(LocalContext.current) == "ar"
    Text(
        if (ar) "جديد" else "New", color = Color.White, fontSize = 10.sp,
        modifier = modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFFFF4F8B)).padding(horizontal = 6.dp, vertical = 1.dp),
    )
}
