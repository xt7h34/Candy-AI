package com.candyai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp

// Our own icons where lists used emoji. Each is one picture in two strengths, so a single tint colours it with the theme.

private val art = mapOf(
    "✏" to R.drawable.em_pencil,
    "📄" to R.drawable.em_doc,
    "📊" to R.drawable.em_chart,
    "🖼" to R.drawable.em_image,
    "📅" to R.drawable.em_calendar,
    "🗑" to R.drawable.em_trash,
    "✅" to R.drawable.em_check,
    "✔" to R.drawable.em_check,
    "🔎" to R.drawable.em_search,
    "⚠" to R.drawable.em_warning,
    "📁" to R.drawable.em_folder,
    "📂" to R.drawable.em_folder_open,
    "📦" to R.drawable.em_box,
    "📑" to R.drawable.em_lines,
    "✉" to R.drawable.em_mail,
    "📝" to R.drawable.em_edit,
    "📤" to R.drawable.em_upload,
    "🗄" to R.drawable.em_archive,
    "🧮" to R.drawable.em_calc,
    "⏱" to R.drawable.em_timer,
    "🗂" to R.drawable.em_files,
    "💸" to R.drawable.em_money,
    "🎯" to R.drawable.em_target,
    "📒" to R.drawable.em_notepad,
    "🤖" to R.drawable.em_robot,
    "🌐" to R.drawable.em_globe,
    "🖥" to R.drawable.em_monitor,
    "🐍" to R.drawable.em_snake,
    "🃏" to R.drawable.em_cards,
    "🎬" to R.drawable.em_clapper,
    "🕒" to R.drawable.em_clock,
    "👥" to R.drawable.em_people,
    "🧠" to R.drawable.em_brain,
    "📚" to R.drawable.em_books,
    "📍" to R.drawable.em_pin,
    "🎨" to R.drawable.em_palette,
    "🍬" to R.drawable.em_candy,
    "⚙" to R.drawable.em_gear,
    "🎤" to R.drawable.em_mic,
    "📓" to R.drawable.em_notebook,
    "🫙" to R.drawable.em_jar,
    "🌿" to R.drawable.em_leaf,
    "🔖" to R.drawable.em_bookmark,
    "👩‍🏫" to R.drawable.em_teacher,
    "🗓" to R.drawable.em_calendar2,
    "🌙" to R.drawable.em_moon,
    "🏆" to R.drawable.em_trophy,
    "📷" to R.drawable.em_camera,
    "🔥" to R.drawable.em_fire,
    "🥇" to R.drawable.em_medal1,
    "🥈" to R.drawable.em_medal2,
    "🥉" to R.drawable.em_medal3,
)

/** The icon for [emoji]; one we have no picture for stays an emoji. */
@Composable
internal fun EmojiIcon(emoji: String, size: Dp, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.primary) {
    val res = art[emoji.replace("\uFE0F", "")]
    if (res == null) Text(emoji, modifier = modifier) else Icon(painterResource(res), contentDescription = null, tint = tint, modifier = modifier.size(size))
}

/** A line that starts with an emoji ("📁 name"): the icon, then the words. Other text is drawn as it is. */
@Composable
internal fun EmojiText(
    text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null, style: TextStyle = MaterialTheme.typography.bodyMedium, maxLines: Int = Int.MAX_VALUE,
) {
    val first = text.substringBefore(' ')
    if (art[first.replace("\uFE0F", "")] == null) {
        Text(text, modifier = modifier, color = color, fontSize = fontSize, fontWeight = fontWeight, style = style, maxLines = maxLines)
        return
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        EmojiIcon(first, 20.dp)
        Text(text.substringAfter(' '), color = color, fontSize = fontSize, fontWeight = fontWeight, style = style, maxLines = maxLines)
    }
}
