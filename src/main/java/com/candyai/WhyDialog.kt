package com.candyai

import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp

/**
 * "Why did you say that?": what Candy had in front of her when she wrote this reply (your memory, the project, the notebook and its files, and your settings).
 * It is what was available to her, not proof that every item was used.
 */
@Composable
fun WhyDialog(messageId: Long, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val ar = Lang.code(ctx) == "ar"
    val c = LocalCandy.current
    var info by remember { mutableStateOf<WhyInfo?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(messageId) { try { info = Api.whyOf(messageId) } catch (e: Exception) { error = errorMessage(ctx, e) } }

    fun w(a: String, e: String) = if (ar) a else e
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(w("ليه قلتي كده؟", "Why did you say that?")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val i = info
                when {
                    error != null -> Text(error ?: "", color = c.userBubble)
                    i == null -> CircularProgressIndicator(color = c.accent)
                    !i.known -> Text(w("الرد ده اتعمل قبل ما الميزة دي تتضاف، فمفيش تفاصيل محفوظة عنه.", "This reply was made before this feature existed, so no details were kept."), color = c.subtext)
                    else -> {
                        Text(w("دي المعلومات اللي كانت قدامي وقت ما رديت. مش بالضرورة كلها اتستخدمت.", "This is what I had in front of me when I replied. Not every item was necessarily used."), color = c.subtext, style = MaterialTheme.typography.bodySmall)
                        EmojiText("🕒 " + w("التاريخ والوقت الحالي", "The current date and time"), color = c.text)
                        if (i.shared) {
                            EmojiText("👥 " + w("محادثة مشتركة: ما استخدمتش ذاكرتك الشخصية.", "Shared chat: I did not use your personal memory."), color = c.text)
                        } else if (!i.memoryOn) {
                            EmojiText("🧠 " + w("الذاكرة كانت مقفولة.", "Memory was off."), color = c.text)
                        } else if (i.memoryCount == 0) {
                            EmojiText("🧠 " + w("مفيش حاجة محفوظة في الذاكرة.", "Nothing was saved in memory."), color = c.text)
                        } else {
                            EmojiText("🧠 " + w("الذاكرة (${i.memoryCount}):", "Memory (${i.memoryCount}):"), color = c.text)
                            i.memories.forEach { Text("• $it", color = c.subtext, style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content), modifier = Modifier.padding(start = 8.dp)) }
                            if (i.memoryCount > i.memories.size) Text(w("… و${i.memoryCount - i.memories.size} كمان", "… and ${i.memoryCount - i.memories.size} more"), color = c.subtext, style = MaterialTheme.typography.bodySmall)
                        }
                        i.project?.let { EmojiText("📁 " + w("مشروع: $it (وتعليماته)", "Project: $it (and its instructions)"), color = c.text) }
                        i.notebook?.let { nb ->
                            EmojiText("📚 " + w("دفتر Notella: $nb", "Notella notebook: $nb"), color = c.text)
                            if (i.sources.isNotEmpty()) i.sources.forEach { Text("• $it", color = c.subtext, style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content), modifier = Modifier.padding(start = 8.dp)) }
                            else Text(w("ما لقيتش في ملفاته حاجة مناسبة للسؤال ده.", "I found nothing in its files that fit this question."), color = c.subtext, style = MaterialTheme.typography.bodySmall)
                        }
                        if (i.local) EmojiText("📍 " + w("حسابات من جوالك: التاريخ الهجري والمناسبات (ومواعيد الصلاة لو محفوظ مكانك).", "Worked out on your phone: the Hijri date and occasions (and prayer times if your place is saved)."), color = c.text)
                        if (i.style) EmojiText("🎨 " + w("إعدادات شخصيتي وأسلوبي اللي ظبطتها.", "The personality and style settings you set."), color = c.text)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(w("تمام", "Done"), color = c.cta) } },
    )
}
