package com.candyai

/**
 * Running a work in the sandbox (no network, no files): turning a JavaScript file or a small multi-file page into one page,
 * and reading what the page printed or broke on. Pure text work, kept apart from the screens so it can be tested on its own.
 */
internal object RunKit {
    /** One line the page wrote to its console, or an error it threw. */
    class RunLine(val level: String, val text: String, val line: Int = 0) {
        val isError: Boolean get() = level == "ERROR"
    }

    const val MAX_LINES = 200

    private fun norm(p: String) = p.trim().removePrefix("./").removePrefix("/").lowercase()

    private fun file(files: List<JarFile>, href: String): JarFile? {
        val h = norm(href.substringBefore('?').substringBefore('#'))
        if (h.startsWith("http:") || h.startsWith("https:") || h.startsWith("//") || h.startsWith("data:")) return null
        return files.firstOrNull { norm(it.path) == h } ?: files.firstOrNull { norm(it.path).substringAfterLast('/') == h.substringAfterLast('/') && h.isNotEmpty() }
    }

    /** The page to open for a jar: index.html, or the first .html file. Null when the jar has no page. */
    fun entryOf(files: List<JarFile>): JarFile? =
        files.firstOrNull { norm(it.path) == "index.html" } ?: files.firstOrNull { it.path.lowercase().endsWith(".html") || it.path.lowercase().endsWith(".htm") }

    private val LINK = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val HREF = Regex("href\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val SCRIPT = Regex("<script\\b([^>]*)>\\s*</script>", RegexOption.IGNORE_CASE)
    private val SRC = Regex("src\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)

    /** The entry page with its own CSS and script files put inside it, because the sandbox loads nothing from outside. */
    fun inlineAssets(files: List<JarFile>, entry: JarFile): String {
        var html = LINK.replace(entry.content) { m ->
            val tag = m.value
            if (!tag.contains("stylesheet", ignoreCase = true)) return@replace tag
            val f = HREF.find(tag)?.let { file(files, it.groupValues[1]) } ?: return@replace tag
            "<style>\n" + f.content.replace("</style", "<\\/style", ignoreCase = true) + "\n</style>"
        }
        html = SCRIPT.replace(html) { m ->
            val f = SRC.find(m.groupValues[1])?.let { file(files, it.groupValues[1]) } ?: return@replace m.value
            val type = Regex("type\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(m.groupValues[1])?.groupValues?.get(1)
            "<script" + (if (type != null) " type=\"$type\"" else "") + ">\n" + f.content.replace("</script", "<\\/script", ignoreCase = true) + "\n</script>"
        }
        return html
    }

    /** What to show the person under a run: the errors first, each with its line. */
    fun errorText(lines: List<RunLine>, max: Int = 4): String =
        lines.filter { it.isError }.distinctBy { it.text }.take(max).joinToString("\n") { it.text.take(240) + if (it.line > 0) " (سطر ${it.line})" else "" }.take(800)

    /** The error texts (with their lines), for the message that asks Candy to fix them. */
    fun errorLines(lines: List<RunLine>, max: Int = 6): List<String> =
        lines.filter { it.isError }.distinctBy { it.text }.take(max).map { it.text.take(400) + if (it.line > 0) " (سطر ${it.line})" else "" }

    /** Adds a console line; the list keeps only the last [MAX_LINES]. */
    fun push(into: MutableList<RunLine>, line: RunLine) {
        if (line.text.isBlank()) return
        into.add(line)
        while (into.size > MAX_LINES) into.removeAt(0)
    }
}
