package com.candyai

/**
 * Candy's character, as the person set it in the settings: a preset (friend, teacher...), how much she talks,
 * whether she suggests things, how she writes, and free instructions.
 *
 * [compile] turns them into a few plain sentences. The app sends them in a `style` field beside every message (and
 * beside "send again"); the server puts them into Candy's instructions, so they never show up in the chat or the title.
 */
object Persona {
    // Messages saved by an early test build carried the instructions inside the text; this hides them if any are left.
    private val oldBlock = Regex("\\s*\\[\\[candy-style\\]\\].*?\\[\\[/candy-style\\]\\]", RegexOption.DOT_MATCHES_ALL)

    /** The text of a message without any old hidden instructions. */
    private val workMarker = Regex("\\s*\\[العمل:\\s*(?:artifact|jar):[a-z0-9]+\\]")

    fun strip(text: String): String {
        var t = text
        if (t.contains("[[candy-style]]")) t = oldBlock.replace(t, "").trim()
        // the line that tells the server which work or jar a message is about (added by the work's screen) is not shown
        if (t.contains("[العمل:")) t = workMarker.replace(t, "").trim()
        return t
    }

    /** The instructions as plain sentences, or "" when everything is at its default. */
    fun compile(): String {
        val parts = ArrayList<String>()
        when (Store.persona) {
            "friend" -> parts.add("اتكلمي معايا كصديقة قريبة: بدفا وبساطة وخفة دم من غير تكلّف.")
            "teacher" -> parts.add("اشرحيلي كمدرّسة صبورة: خطوة خطوة ومعاها مثال، وتأكدي إن الفكرة وصلت.")
            "brief" -> parts.add("ردّي بأقصر شكل مفيد من غير مقدمات ولا تكرار.")
            "formal" -> parts.add("استخدمي أسلوب رسمي ومهذّب ولغة سليمة.")
        }
        when (Store.talkLevel) {
            0 -> parts.add("خلّي ردودك قصيرة ومركّزة.")
            2 -> parts.add("خلّي ردودك مفصّلة وشاملة.")
        }
        when (Store.proactive) {
            0 -> parts.add("ماتقترحيش حاجات زيادة غير اللي أطلبها.")
            2 -> parts.add("في آخر الرد اقترحي خطوة تالية أو فكرة مفيدة.")
        }
        when (Store.dialect) {
            "masri" -> parts.add("ردّي بالعامية المصرية.")
            "fusha" -> parts.add("ردّي بالفصحى المبسّطة.")
            "en" -> parts.add("Reply in English.")
        }
        val custom = Store.customInstructions.trim()
        if (custom.isNotEmpty()) parts.add(custom)
        return parts.joinToString(" ")
    }
}
