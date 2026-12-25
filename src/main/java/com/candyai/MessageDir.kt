package com.candyai

import androidx.compose.ui.unit.LayoutDirection

/** A message reads in the direction of its own language (by most of its letters), whatever the language of the app. */
fun messageDirection(text: String, fallback: LayoutDirection): LayoutDirection {
    var rtl = 0
    var ltr = 0
    for (ch in text) when (Character.getDirectionality(ch)) {
        Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> rtl++
        Character.DIRECTIONALITY_LEFT_TO_RIGHT -> ltr++
    }
    return if (rtl == 0 && ltr == 0) fallback else if (rtl >= ltr) LayoutDirection.Rtl else LayoutDirection.Ltr
}
