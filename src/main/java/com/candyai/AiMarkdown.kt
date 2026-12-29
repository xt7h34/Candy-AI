package com.candyai

import androidx.compose.ui.unit.em
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.BaselineShift
import java.text.SimpleDateFormat
import java.util.Locale
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.text.LinkInteractionListener

/** One item of a list: its nesting level, the marker shown before it ("•", "1.", "☐"...) and its text. [check]: 0 = no box, 1 = empty box, 2 = ticked box. */
internal class MdItem(val level: Int, val marker: String, val text: String, val check: Int = 0)

/** One run of quoted lines at one depth ("> a" is level 1, "> > a" is level 2). */
internal class MdQuoteLine(val level: Int, val text: String)

/** A badge: [[green|text]]. */
internal class MdBadge(val color: String, val text: String)

/** One step of :::steps: a title and a short explanation. */
internal class MdStep(val title: String, val desc: String)

/** One meter line: [[bar:80|label]] (kind "bar", 0-100) or [[stars:4|label]] (kind "stars", 0-5). */
internal class MdMeter(val kind: String, val value: Float, val label: String)

/** Set by the reply view so a tap on small inline code can copy it. */
internal var mdCopy: (String) -> Unit = {}

/**
 * Blocks Candy's replies can contain: paragraphs, headings (#), code fences, horizontal rules (---),
 * quotes (>), lists (- / 1. / - [ ]) and tables (| a | b |).
 * Table alignments: 0 = natural, 1 = center, 2 = right, 3 = left.
 */
internal sealed class MdBlock {
    class Para(val text: String) : MdBlock()
    class Heading(val level: Int, val text: String) : MdBlock()
    class Weather(val city: String) : MdBlock()
    class Math(val latex: String) : MdBlock()
    class Code(val lang: String, val code: String) : MdBlock()
    object Rule : MdBlock()
    class Quote(val lines: List<MdQuoteLine>) : MdBlock()
    class Callout(val kind: String, val text: String) : MdBlock()
    class Badges(val items: List<MdBadge>) : MdBlock()
    class Remind(val at: Long, val title: String) : MdBlock()
    class Image(val alt: String, val url: String) : MdBlock()
    class Steps(val steps: List<MdStep>) : MdBlock()
    class Versus(val a: String, val b: String, val pros: List<String>, val cons: List<String>) : MdBlock()
    class Meters(val items: List<MdMeter>) : MdBlock()
    class Details(val title: String, val body: String) : MdBlock()
    class Items(val items: List<MdItem>) : MdBlock()
    class Table(val header: List<String>, val aligns: List<Int>, val rows: List<List<String>>) : MdBlock()
}

private val weatherRe = Regex("^\\[\\[weather:([^\\]|\\n]{1,60})]]$", RegexOption.IGNORE_CASE)
private val headingRe = Regex("^(#{1,6})\\s+(.*)$")
private val bulletRe = Regex("^(\\s*)([-*•+])\\s+(.+)$")
private val orderedRe = Regex("^(\\s*)(\\d{1,3}|[a-zA-Z](?=\\)))[.)]\\s+(.+)$")
private val imageLineRe = Regex("^!\\[([^\\]]*)]\\((https://[^)\\s]+)\\)$")
private val badgeTokenRe = Regex("\\[\\[([a-zA-Z]+)\\|([^\\]\\n]+)]]")
private val badgeLineRe = Regex("^(\\s*\\[\\[[a-zA-Z]+\\|[^\\]\\n]+]]\\s*)+$")
private val meterLineRe = Regex("^\\[\\[(bar|stars):(\\d+(?:\\.\\d+)?)(?:\\|([^\\]\\n]*))?]]$", RegexOption.IGNORE_CASE)
private val summaryRe = Regex("<summary>(.*?)</summary>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val detailsOpenRe = Regex("^\\s*<details[^>]*>", RegexOption.IGNORE_CASE)
private val detailsCloseRe = Regex("</details>", RegexOption.IGNORE_CASE)
private val remindRe = Regex("^\\[\\[remind:([^|\\]]+)\\|([^\\]\\n]+)]]$")
private val calloutRe = Regex("^\\[!([A-Za-z]+)]\\s*(.*)$")
private val quoteRe = Regex("^((?:>\\s?)+)(.*)$")
private val calloutKinds = mapOf(
    "tip" to "tip", "warn" to "warn", "warning" to "warn", "caution" to "warn", "important" to "warn",
    "note" to "note", "info" to "note", "danger" to "danger", "error" to "danger",
)

/** "2026-12-03 07:00" (or just the date, then 9:00) as a time in milliseconds; 0 when it is not a date. */
private fun parseWhen(t: String): Long {
    for (pattern in listOf("yyyy-MM-dd HH:mm", "yyyy-MM-dd'T'HH:mm", "yyyy-MM-dd")) {
        try {
            val f = SimpleDateFormat(pattern, Locale.US)
            f.isLenient = false
            val d = f.parse(t.trim()) ?: continue
            return if (pattern == "yyyy-MM-dd") d.time + 9 * 3_600_000L else d.time
        } catch (_: Exception) {
        }
    }
    return 0L
}
private val checkRe = Regex("^\\[( |x|X)\\]\\s+(.*)$")
private val tableSepCell = Regex("^:?-{1,}:?$")
private val pipeSplit = Regex("(?<!\\\\)\\|")

/** The cells of one table row; a pipe inside a cell can be written as \| */
private fun splitRow(line: String): List<String> {
    var s = line.trim()
    if (s.startsWith("|")) s = s.substring(1)
    if (s.endsWith("|") && !s.endsWith("\\|")) s = s.substring(0, s.length - 1)
    return s.split(pipeSplit).map { it.trim().replace("\\|", "|") }
}

/** The line under a table header: |---|:---:|---:| */
private fun isTableSep(line: String): Boolean {
    val t = line.trim()
    if (!t.contains('-') || !t.contains('|')) return false
    val cells = splitRow(t)
    return cells.isNotEmpty() && cells.all { tableSepCell.matches(it) }
}

/** Splits a reply into blocks. A code fence that is still open (the reply is streaming) counts as code until the end. */
internal fun mdBlocks(text: String): List<MdBlock> {
    val out = ArrayList<MdBlock>()
    val para = ArrayList<String>()
    fun flush() {
        if (para.isNotEmpty()) {
            out.add(MdBlock.Para(para.joinToString("\n")))
            para.clear()
        }
    }
    // short maths inside a sentence stays text, without its \( \) marks
    val lines = text.replace("\\(", "").replace("\\)", "").split("\n").let { all ->
        var fenced = false
        all.map { line ->
            val x = line.trim()
            if (x.startsWith("```")) fenced = !fenced
            // code and whole-line equations are left as they are
            val display = x.length > 4 && x.startsWith("$$") && x.endsWith("$$") && x.indexOf("$$", 2) == x.length - 2
            if (fenced || display) line else inlineMath(line)
        }
    }
    var i = 0
    while (i < lines.size) {
        val raw = lines[i].replace("\t", "    ").trimEnd('\r')
        val t = raw.trim()
        val city = weatherRe.find(t)
        if (city != null) {
            flush()
            out.add(MdBlock.Weather(city.groupValues[1].trim()))
            i++
            continue
        }
        // an equation: $$ ... $$ or \[ ... \], on one line or several
        val open = if (t.startsWith("$$")) "$$" else if (t.startsWith("\\[")) "\\[" else null
        if (open != null) {
            val close = if (open == "$$") "$$" else "\\]"
            var body = t.removePrefix(open)
            var j = i
            while (!body.contains(close) && j + 1 < lines.size) body += "\n" + lines[++j]
            if (body.contains(close) && body.substringAfter(close).isBlank()) {
                flush()
                out.add(MdBlock.Math(body.substringBefore(close).trim()))
                i = j + 1
                continue
            }
        }
        if (t.startsWith("```")) {
            flush()
            val lang = t.removePrefix("```").trim()
            val code = ArrayList<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                code.add(lines[i])
                i++
            }
            out.add(MdBlock.Code(lang, code.joinToString("\n")))
            i++
            continue
        }
        if (t.isEmpty()) {
            flush()
            i++
            continue
        }
        val isRule = t.length >= 3 && (t.all { it == '-' } || t.all { it == '*' } || t.all { it == '_' })
        if (isRule) {
            flush()
            out.add(MdBlock.Rule)
            i++
            continue
        }
        val h = headingRe.find(t)
        if (h != null) {
            flush()
            out.add(MdBlock.Heading(h.groupValues[1].length, h.groupValues[2]))
            i++
            continue
        }
        // :::steps and :::vs blocks
        if (t.startsWith(":::")) {
            val head = t.removePrefix(":::").trim()
            val kind = head.substringBefore(' ').lowercase()
            if (kind == "steps" || kind == "vs") {
                flush()
                val body = ArrayList<String>()
                i++
                while (i < lines.size && lines[i].trim() != ":::") {
                    body.add(lines[i].trim())
                    i++
                }
                i++
                if (kind == "steps") {
                    val steps = body.filter { it.isNotBlank() }.map { l ->
                        val bar = l.indexOf('|')
                        if (bar > 0) MdStep(l.substring(0, bar).trim(), l.substring(bar + 1).trim()) else MdStep(l, "")
                    }
                    if (steps.isNotEmpty()) out.add(MdBlock.Steps(steps))
                } else {
                    val names = head.drop(2).trim().split('|').map { it.trim() }
                    val pros = body.filter { it.startsWith("+") }.map { it.drop(1).trim() }
                    val cons = body.filter { it.startsWith("-") || it.startsWith("−") }.map { it.drop(1).trim() }
                    out.add(MdBlock.Versus(names.getOrElse(0) { "" }, names.getOrElse(1) { "" }, pros, cons))
                }
                continue
            }
        }
        // a section that folds: <details><summary>title</summary> ... </details>
        if (t.startsWith("<details", ignoreCase = true)) {
            flush()
            val buf = ArrayList<String>()
            while (i < lines.size) {
                buf.add(lines[i])
                val done = lines[i].contains("</details>", ignoreCase = true)
                i++
                if (done) break
            }
            var full = buf.joinToString("\n")
            val sm = summaryRe.find(full)
            val title = sm?.groupValues?.get(1)?.trim().orEmpty()
            if (sm != null) full = full.removeRange(sm.range)
            full = detailsCloseRe.replace(detailsOpenRe.replaceFirst(full, ""), "")
            out.add(MdBlock.Details(title, full.trim()))
            continue
        }
        // meters and stars: consecutive [[bar:80|label]] / [[stars:4|label]] lines
        if (meterLineRe.matches(t)) {
            flush()
            val ms = ArrayList<MdMeter>()
            while (i < lines.size) {
                val mm = meterLineRe.find(lines[i].trim()) ?: break
                ms.add(MdMeter(mm.groupValues[1].lowercase(), mm.groupValues[2].toFloatOrNull() ?: 0f, mm.groupValues[3].trim()))
                i++
            }
            out.add(MdBlock.Meters(ms))
            continue
        }
        // a reminder card, a line of badges, or a picture on its own line
        val rm = remindRe.find(t)
        if (rm != null) {
            val at = parseWhen(rm.groupValues[1])
            if (at > 0) {
                flush()
                out.add(MdBlock.Remind(at, rm.groupValues[2].trim()))
                i++
                continue
            }
        }
        if (badgeLineRe.matches(t)) {
            flush()
            out.add(MdBlock.Badges(badgeTokenRe.findAll(t).map { MdBadge(it.groupValues[1].lowercase(), it.groupValues[2].trim()) }.toList()))
            i++
            continue
        }
        val img = imageLineRe.find(t)
        if (img != null) {
            flush()
            out.add(MdBlock.Image(img.groupValues[1].trim(), img.groupValues[2]))
            i++
            continue
        }
        // a table: a header row, then the |---| row, then the rows
        if (t.contains('|') && i + 1 < lines.size && isTableSep(lines[i + 1])) {
            val header = splitRow(t)
            val aligns = splitRow(lines[i + 1]).map { c ->
                val l = c.startsWith(":")
                val r = c.endsWith(":")
                if (l && r) 1 else if (r) 2 else if (l) 3 else 0
            }
            val rows = ArrayList<List<String>>()
            var j = i + 2
            while (j < lines.size && lines[j].trim().isNotEmpty() && lines[j].contains('|')) {
                rows.add(splitRow(lines[j]))
                j++
            }
            flush()
            out.add(MdBlock.Table(header, aligns, rows))
            i = j
            continue
        }
        // a quote
        if (t.startsWith(">")) {
            flush()
            val q = ArrayList<MdQuoteLine>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                val qm = quoteRe.find(lines[i].trim())!!
                q.add(MdQuoteLine(qm.groupValues[1].count { it == '>' }, qm.groupValues[2]))
                i++
            }
            val co = calloutRe.find(q[0].text.trim())
            val kind = co?.let { calloutKinds[it.groupValues[1].lowercase()] }
            if (co != null && kind != null) {
                val body = ArrayList<String>()
                body.add(co.groupValues[2])
                for (k in 1 until q.size) body.add(q[k].text)
                out.add(MdBlock.Callout(kind, body.joinToString("\n").trim()))
            } else {
                // lines at the same depth read as one piece of text
                val merged = ArrayList<MdQuoteLine>()
                for (l in q) {
                    val last = merged.lastOrNull()
                    if (last != null && last.level == l.level) merged[merged.size - 1] = MdQuoteLine(l.level, last.text + "\n" + l.text)
                    else merged.add(l)
                }
                out.add(MdBlock.Quote(merged))
            }
            continue
        }
        // a list (bullets, numbers, checkboxes), with nesting by indentation
        if (bulletRe.find(raw) != null || orderedRe.find(raw) != null) {
            flush()
            val items = ArrayList<MdItem>()
            val stack = ArrayList<Int>()
            while (i < lines.size) {
                val r2 = lines[i].replace("\t", "    ").trimEnd('\r')
                val b2 = bulletRe.find(r2)
                val o2 = if (b2 == null) orderedRe.find(r2) else null
                val m = b2 ?: o2 ?: break
                val indent = m.groupValues[1].length
                while (stack.isNotEmpty() && stack[stack.size - 1] > indent) stack.removeAt(stack.size - 1)
                if (stack.isEmpty() || stack[stack.size - 1] < indent) stack.add(indent)
                val level = minOf(stack.size - 1, 3)
                var body = m.groupValues[3]
                var marker = if (b2 == null) m.groupValues[2] + "." else if (level == 0) "•" else if (level == 1) "◦" else "▪"
                val chk = checkRe.find(body)
                var check = 0
                if (chk != null) {
                    check = if (chk.groupValues[1] == " ") 1 else 2
                    marker = if (check == 1) "☐" else "☑"
                    body = chk.groupValues[2]
                }
                items.add(MdItem(level, marker, body, check))
                i++
            }
            out.add(MdBlock.Items(items))
            continue
        }
        para.add(raw)
        i++
    }
    flush()
    return out
}

private val ItalicSpan = SpanStyle(fontStyle = FontStyle.Italic)
private val StrikeSpan = SpanStyle(textDecoration = TextDecoration.LineThrough)

/** Only links that open a web page, a mail or a call are made clickable. */
private fun okUrl(u: String): Boolean {
    val l = u.lowercase()
    return l.startsWith("http://") || l.startsWith("https://") || l.startsWith("mailto:") || l.startsWith("tel:")
}

/** Inline styling of one line: **bold**, *italic* / _italic_, ***both***, ~~strike~~, `code`, [text](url) and bare links. */
private fun lineEnd(s: String, from: Int): Int = s.indexOf('\n', from).let { if (it < 0) s.length else it }

private val HtmlSpans = listOf(
    "u" to SpanStyle(textDecoration = TextDecoration.Underline),
    "sup" to SpanStyle(baselineShift = BaselineShift.Superscript, fontSize = 12.sp),
    "sub" to SpanStyle(baselineShift = BaselineShift.Subscript, fontSize = 12.sp),
)

private fun AnnotatedString.Builder.richInto(s: String, bold: SpanStyle, code: SpanStyle, link: SpanStyle, depth: Int, dark: Boolean = true) {
    val plain = StringBuilder()
    fun flush() {
        if (plain.isNotEmpty()) {
            append(plain.toString())
            plain.setLength(0)
        }
    }
    var i = 0
    while (i < s.length) {
        val ch = s[i]
        // a backslash before a symbol shows the symbol as it is
        if (ch == '\\' && i + 1 < s.length && "\\`*_~[]|".indexOf(s[i + 1]) >= 0) {
            plain.append(s[i + 1])
            i += 2
            continue
        }
        if (ch == '`') {
            val j = s.indexOf('`', i + 1)
            if (j > i + 1) {
                flush()
                val codeText = s.substring(i + 1, j)
                withLink(LinkAnnotation.Clickable("copy", TextLinkStyles(code), LinkInteractionListener { mdCopy(codeText) })) { append(codeText) }
                i = j + 1
                continue
            }
        }
        if (depth < 4) {
            // [[green|badge]]
            if (ch == '[' && s.startsWith("[[", i)) {
                val j = s.indexOf("]]", i + 2)
                if (j > i + 2 && j < lineEnd(s, i)) {
                    val inner = s.substring(i + 2, j)
                    if (inner.startsWith("key:", ignoreCase = true) && inner.length > 4) {
                        flush()
                        withStyle(code.merge(SpanStyle(fontWeight = FontWeight.SemiBold))) { append("\u00A0" + inner.substring(4).trim() + "\u00A0") }
                        i = j + 2
                        continue
                    }
                    val bar = inner.indexOf('|')
                    val tint = if (bar > 0) badgeTint(inner.substring(0, bar).trim().lowercase(), dark) else null
                    if (tint != null) {
                        flush()
                        withStyle(SpanStyle(color = tint, background = tint.copy(alpha = 0.16f), fontWeight = FontWeight.SemiBold)) {
                            append("\u00A0" + inner.substring(bar + 1).trim() + "\u00A0")
                        }
                        i = j + 2
                        continue
                    }
                }
            }
            // #FF8FB1 gets a dot of its own colour
            if (ch == '#' && i + 7 <= s.length && (i == 0 || !(s[i - 1].isLetterOrDigit() || s[i - 1] == '&')) &&
                s.substring(i + 1, i + 7).all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' } &&
                (i + 7 == s.length || !s[i + 7].isLetterOrDigit())
            ) {
                val hex = s.substring(i, i + 7)
                flush()
                withStyle(SpanStyle(color = Color(0xFF000000L or hex.substring(1).toLong(16)))) { append("●") }
                append("\u00A0" + hex)
                i += 7
                continue
            }
            // __bold__
            if (s.startsWith("__", i) && (i == 0 || !s[i - 1].isLetterOrDigit())) {
                val j = s.indexOf("__", i + 2)
                if (j > i + 2 && j - i < 400 && !s[i + 2].isWhitespace() && !s[j - 1].isWhitespace()) {
                    flush()
                    withStyle(bold) { richInto(s.substring(i + 2, j), bold, code, link, depth + 1, dark) }
                    i = j + 2
                    continue
                }
            }
            // ==highlight==
            if (s.startsWith("==", i) && !s.startsWith("===", i)) {
                val j = s.indexOf("==", i + 2)
                if (j > i + 2 && j - i < 300) {
                    flush()
                    withStyle(SpanStyle(background = if (dark) Color(0x52FFD166) else Color(0x8CFFD166))) {
                        richInto(s.substring(i + 2, j), bold, code, link, depth + 1, dark)
                    }
                    i = j + 2
                    continue
                }
            }
            // ~strike~ with one tilde (a "~5" that means "about 5" is left alone)
            if (ch == '~' && !s.startsWith("~~", i) && i + 1 < s.length && !s[i + 1].isWhitespace() && !s[i + 1].isDigit() &&
                (i == 0 || !s[i - 1].isLetterOrDigit())
            ) {
                val j = s.indexOf('~', i + 1)
                if (j > i + 1 && j < lineEnd(s, i) && j - i < 80 && !s[j - 1].isWhitespace() && (j + 1 >= s.length || s[j + 1] != '~')) {
                    flush()
                    withStyle(StrikeSpan) { richInto(s.substring(i + 1, j), bold, code, link, depth + 1, dark) }
                    i = j + 1
                    continue
                }
            }
            // <u> <sup> <sub> and <br>
            if (ch == '<') {
                var handled = false
                for ((tag, st) in HtmlSpans) {
                    if (s.startsWith("<$tag>", i, ignoreCase = true)) {
                        val j = s.indexOf("</$tag>", i + tag.length + 2, ignoreCase = true)
                        if (j > 0) {
                            flush()
                            withStyle(st) { richInto(s.substring(i + tag.length + 2, j), bold, code, link, depth + 1, dark) }
                            i = j + tag.length + 3
                            handled = true
                        }
                        break
                    }
                }
                if (handled) continue
                if (s.startsWith("<br>", i, ignoreCase = true) || s.startsWith("<br/>", i, ignoreCase = true) || s.startsWith("<br />", i, ignoreCase = true)) {
                    flush()
                    append("\n")
                    i = s.indexOf('>', i) + 1
                    continue
                }
            }
            if (s.startsWith("***", i)) {
                val j = s.indexOf("***", i + 3)
                if (j > i + 3 && j - i < 400) {
                    flush()
                    withStyle(bold.merge(ItalicSpan)) { richInto(s.substring(i + 3, j), bold, code, link, depth + 1, dark) }
                    i = j + 3
                    continue
                }
            }
            if (s.startsWith("**", i)) {
                val j = s.indexOf("**", i + 2)
                if (j > i + 2 && j - i < 400) {
                    flush()
                    withStyle(bold) { richInto(s.substring(i + 2, j), bold, code, link, depth + 1, dark) }
                    i = j + 2
                    continue
                }
            }
            if (s.startsWith("~~", i)) {
                val j = s.indexOf("~~", i + 2)
                if (j > i + 2 && j - i < 400) {
                    flush()
                    withStyle(StrikeSpan) { richInto(s.substring(i + 2, j), bold, code, link, depth + 1, dark) }
                    i = j + 2
                    continue
                }
            }
            if (ch == '*' && i + 1 < s.length && !s[i + 1].isWhitespace() && s[i + 1] != '*') {
                var found = -1
                val eol = lineEnd(s, i)
                var j = i + 1
                while (j < s.length) {
                    j = s.indexOf('*', j)
                    if (j < 0) break
                    if (!s[j - 1].isWhitespace() && s[j - 1] != '*' && (j + 1 >= s.length || s[j + 1] != '*')) {
                        found = j
                        break
                    }
                    j++
                }
                if (found > i + 1 && found < eol) {
                    flush()
                    withStyle(ItalicSpan) { richInto(s.substring(i + 1, found), bold, code, link, depth + 1, dark) }
                    i = found + 1
                    continue
                }
            }
            if (ch == '_' && i + 1 < s.length && !s[i + 1].isWhitespace() && s[i + 1] != '_' && (i == 0 || !s[i - 1].isLetterOrDigit())) {
                val j = s.indexOf('_', i + 1)
                if (j > i + 1 && j < lineEnd(s, i) && !s[j - 1].isWhitespace() && (j + 1 >= s.length || !s[j + 1].isLetterOrDigit())) {
                    flush()
                    withStyle(ItalicSpan) { richInto(s.substring(i + 1, j), bold, code, link, depth + 1, dark) }
                    i = j + 1
                    continue
                }
            }
            if (ch == '[') {
                val j = s.indexOf(']', i + 1)
                if (j > i + 1 && j + 1 < s.length && s[j + 1] == '(') {
                    val k = s.indexOf(')', j + 2)
                    if (k > j + 2) {
                        val url = s.substring(j + 2, k).trim()
                        if (okUrl(url)) {
                            flush()
                            withLink(LinkAnnotation.Url(url, TextLinkStyles(link))) { richInto(s.substring(i + 1, j), bold, code, link, depth + 1, dark) }
                            i = k + 1
                            continue
                        }
                    }
                }
            }
            if (ch == 'h' && (s.startsWith("http://", i) || s.startsWith("https://", i)) && (i == 0 || !s[i - 1].isLetterOrDigit())) {
                var e = i
                while (e < s.length && s[e].code < 128 && !s[e].isWhitespace() && s[e] != '<' && s[e] != '>') e++
                while (e > i && ".,;:!?)]}'\"".indexOf(s[e - 1]) >= 0) e--
                if (e > i + 8) {
                    flush()
                    val url = s.substring(i, e)
                    withLink(LinkAnnotation.Url(url, TextLinkStyles(link))) { append(url) }
                    i = e
                    continue
                }
            }
        }
        plain.append(ch)
        i++
    }
    flush()
}

/** Inline styling for a block of text; "- " / "* " at the start of a line still turn into a bullet. */
internal fun aiRich(
    text: String,
    bold: SpanStyle,
    code: SpanStyle = SpanStyle(fontFamily = FontFamily.Monospace),
    link: SpanStyle = SpanStyle(textDecoration = TextDecoration.Underline),
    dark: Boolean = true,
): AnnotatedString = buildAnnotatedString {
    val fixed = text.split("\n").joinToString("\n") { raw -> if (raw.startsWith("- ") || raw.startsWith("* ")) "• " + raw.substring(2) else raw }
    richInto(fixed, bold, code, link, 0, dark)
}

/** Copies text exactly as is (code must keep its ** and other symbols). */
internal fun copyRawText(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("Candy", text))
    // Android 13 and newer show their own "copied" note
    if (Build.VERSION.SDK_INT < 33) Toast.makeText(ctx, R.string.ai_copied, Toast.LENGTH_SHORT).show()
}

@Composable
internal fun AiMarkdown(text: String) {
    // Notella: the cited passages the server appends become buttons that open each one
    val at = text.indexOf(CITED_MARK)
    if (at >= 0) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AiMarkdown(text.substring(0, at).trim())
            CitedPassages(text.substring(at + CITED_MARK.length))
        }
        return
    }
    val parts = remember(text) { splitArtifacts(text) }
    if (parts.size == 1 && parts[0] is ArtPart.Text) { AiMarkdownText(text); return }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (p in parts) when (p) {
            is ArtPart.Text -> if (p.s.isNotBlank()) AiMarkdownText(p.s.trim())
            is ArtPart.Card -> ArtifactCard(p.id, p.type, p.title)
            is ArtPart.Jar -> JarCard(p.id, p.title, p.changed, p.failed)
        }
    }
}

@Composable
private fun AiMarkdownText(text: String) {
    val cs = MaterialTheme.colorScheme
    val boldSpan = SpanStyle(fontWeight = FontWeight.Bold)
    val codeSpan = SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 0.88.em, background = cs.onSurface.copy(alpha = 0.09f))
    val linkSpan = SpanStyle(color = cs.primary, textDecoration = TextDecoration.Underline)
    val dark = rememberDark()
    val appCtx = LocalContext.current.applicationContext
    SideEffect { mdCopy = { copyRawText(appCtx, it) } }
    val blocks = remember(text) { mdBlocks(text) }
    // ticks on the boxes of this reply, kept on the phone so they are still there tomorrow
    val checks = remember(text) { mutableStateMapOf<String, Boolean>().apply { putAll(Store.checkStates()) } }
    val textKey = remember(text) { text.hashCode() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((bi, b) in blocks.withIndex()) {
            when (b) {
                is MdBlock.Para -> Text(
                    aiRich(b.text, boldSpan, codeSpan, linkSpan, dark),
                    color = cs.onSurface,
                    style = MaterialTheme.typography.bodyLarge,
                )
                is MdBlock.Heading -> Text(
                    aiRich(b.text, boldSpan, codeSpan, linkSpan, dark),
                    color = cs.onSurface,
                    style = when (b.level) {
                        1 -> MaterialTheme.typography.headlineSmall
                        2 -> MaterialTheme.typography.titleLarge
                        3 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    },
                    fontWeight = FontWeight.Bold,
                )
                is MdBlock.Rule -> Box(
                    Modifier.fillMaxWidth().height(1.dp).background(cs.onSurface.copy(alpha = 0.25f)),
                )
                is MdBlock.Code -> AiCodeBlock(b.lang, b.code)
                is MdBlock.Quote -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (ql in b.lines) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        for (n in 0 until ql.level) {
                            Box(
                                Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp))
                                    .background(cs.primary.copy(alpha = (0.6f - 0.12f * n).coerceAtLeast(0.25f))),
                            )
                            Spacer(Modifier.width(if (n == ql.level - 1) 10.dp else 6.dp))
                        }
                        Text(
                            aiRich(ql.text, boldSpan, codeSpan, linkSpan, dark),
                            color = cs.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                is MdBlock.Callout -> MdCallout(b.kind, dark, aiRich(b.text, boldSpan, codeSpan, linkSpan, dark))
                is MdBlock.Badges -> MdBadges(b.items, dark)
                is MdBlock.Remind -> MdRemind(b.at, b.title, dark)
                is MdBlock.Image -> MdImage(b.alt, b.url)
                is MdBlock.Steps -> MdSteps(b.steps, dark, boldSpan, codeSpan, linkSpan)
                is MdBlock.Versus -> MdVersus(b, dark, boldSpan, codeSpan, linkSpan)
                is MdBlock.Meters -> MdMeters(b.items, dark)
                is MdBlock.Weather -> WeatherCard(b.city)
                is MdBlock.Math -> MdMath(b.latex)
                is MdBlock.Details -> MdDetails(
                    if (b.title.isBlank()) AnnotatedString(androidx.compose.ui.res.stringResource(R.string.md_details))
                    else aiRich(b.title, boldSpan, codeSpan, linkSpan, dark),
                    "$textKey:$bi",
                ) { AiMarkdownText(b.body) }
                is MdBlock.Items -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    var boxes = 0
                    var ticked = 0
                    for ((ii, item) in b.items.withIndex()) {
                        if (item.check > 0) {
                            val id = "$textKey:$bi:$ii"
                            val on = checks[id] ?: (item.check == 2)
                            boxes++
                            if (on) ticked++
                            Row(
                                Modifier.fillMaxWidth().padding(start = (item.level * 18).dp).clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Checkbox) {
                                        checks[id] = !on
                                        Store.setCheck(id, !on)
                                    }
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                MdCheckBox(on, dark)
                                Text(
                                    aiRich(item.text, boldSpan, codeSpan, linkSpan, dark),
                                    color = cs.onSurface.copy(alpha = if (on) 0.55f else 1f),
                                    textDecoration = if (on) TextDecoration.LineThrough else null,
                                    style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        } else {
                            Row(Modifier.fillMaxWidth().padding(start = (item.level * 18).dp)) {
                                Text(
                                    item.marker,
                                    color = cs.onSurface,
                                    style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr),
                                    modifier = Modifier.widthIn(min = 22.dp).padding(end = 6.dp),
                                )
                                Text(
                                    aiRich(item.text, boldSpan, codeSpan, linkSpan, dark),
                                    color = cs.onSurface,
                                    style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    if (boxes > 0) MdProgress(ticked, boxes, dark)
                }
                is MdBlock.Table -> AiTable(b, boldSpan, codeSpan, linkSpan, dark)
            }
        }
    }
}

/** A table: a grid that scrolls sideways when it is wider than the screen. Each column is as wide as its longest cell (within limits). */
@Composable
private fun AiTable(t: MdBlock.Table, bold: SpanStyle, code: SpanStyle, link: SpanStyle, dark: Boolean) {
    val cs = MaterialTheme.colorScheme
    val line = cs.onSurface.copy(alpha = 0.22f)
    val shape = RoundedCornerShape(10.dp)
    val cols = t.header.size
    val widths = remember(t) {
        List(cols) { c ->
            var mx = t.header[c].length
            for (r in t.rows) if (c < r.size && r[c].length > mx) mx = r[c].length
            (mx * 8 + 28).coerceIn(80, 260).dp
        }
    }
    Box(
        Modifier.fillMaxWidth().clip(shape).border(1.dp, line, shape).horizontalScroll(rememberScrollState()),
    ) {
        Column {
            AiTableRow(t.header, widths, t.aligns, true, cs.onSurface.copy(alpha = 0.10f), line, bold, code, link, dark)
            for (r in t.rows) AiTableRow(r, widths, t.aligns, false, Color.Transparent, line, bold, code, link, dark)
        }
    }
}

@Composable
private fun AiTableRow(
    cells: List<String>,
    widths: List<Dp>,
    aligns: List<Int>,
    header: Boolean,
    bg: Color,
    line: Color,
    bold: SpanStyle,
    code: SpanStyle,
    link: SpanStyle,
    dark: Boolean,
) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.height(IntrinsicSize.Min)) {
        for (c in widths.indices) {
            val cell = if (c < cells.size) cells[c] else ""
            val al = when (if (c < aligns.size) aligns[c] else 0) {
                1 -> TextAlign.Center
                2 -> TextAlign.Right
                3 -> TextAlign.Left
                else -> TextAlign.Start
            }
            Box(
                Modifier.width(widths[c]).fillMaxHeight().background(bg).border(0.5.dp, line)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Text(
                    aiRich(cell, bold, code, link, dark),
                    color = cs.onSurface,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        textDirection = TextDirection.Content,
                        textAlign = al,
                        fontWeight = if (header) FontWeight.Bold else FontWeight.Normal,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun AiCodeBlock(lang: String, code: String) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val dark = rememberDark()
    val shown = remember(code, lang, dark) { codeSpans(code, lang, dark) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .glassBg(RoundedCornerShape(12.dp), cs.surfaceContainerLowest),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                lang.ifBlank { "code" },
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                fontFamily = FontFamily.Monospace,
            )
            AiActionIcon(painterResource(R.drawable.ic_copy), R.string.ai_act_copy, false, size = 16.dp, onClick = { copyRawText(ctx, code) })
        }
        // Code always reads left to right and scrolls sideways instead of wrapping
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
            ) {
                Text(
                    shown,
                    color = cs.onSurface,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    softWrap = false,
                )
            }
        }
    }
}
