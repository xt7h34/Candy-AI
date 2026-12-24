package com.candyai

/**
 * A message that a work's screen (an artifact or a code jar) hands to the chat: "fix this error", or the changes asked for in the bar at the bottom.
 * The screen sets it and opens the conversation; the chat takes it once, when it is ready, and sends it like any message the person typed.
 */
internal object ChatHandoff {
    private class Item(val conversationId: String?, val text: String)

    @Volatile private var item: Item? = null

    /** [conversationId] is the chat the work came from, or null when that chat is gone (a new one starts). */
    fun set(conversationId: String?, text: String) { item = Item(conversationId, text) }

    /** The waiting text for this chat (and forgets it), or null. */
    fun take(conversationId: String?): String? {
        val i = item ?: return null
        if (i.conversationId != conversationId) return null
        item = null
        return i.text
    }
}

/** The messages a work's screen sends to Candy. Each one ends with the work's id, so the server finds the work even if its chat was deleted. */
internal object AskKit {
    private fun marker(kind: String, id: String) = "\n[العمل: $kind:$id]"

    /** The output of a run that failed, cut to what Candy needs (the end of it is usually the error). */
    private fun tail(lines: List<String>): String = lines.joinToString("\n").takeLast(1800)

    fun fixJar(ctx: android.content.Context, title: String, id: String, path: String, output: List<String>): String =
        ctx.getString(R.string.ask_fix_run, path, title, tail(output)) + marker("jar", id)

    fun fixPage(ctx: android.content.Context, title: String, id: String, errors: List<String>, kind: String = "artifact"): String =
        ctx.getString(R.string.ask_fix_page, title, tail(errors)) + marker(kind, id)

    /** One request as it is, or several as a numbered list that Candy does together. */
    fun request(ctx: android.content.Context, title: String, id: String, kind: String, requests: List<String>): String {
        val body = if (requests.size == 1) requests[0]
        else ctx.getString(R.string.ask_batch_head, title) + "\n" + requests.mapIndexed { i, r -> "${i + 1}) $r" }.joinToString("\n")
        return body + marker(kind, id)
    }
}
