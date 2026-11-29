package com.candyai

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

/** One item of a list: its nesting level, the marker shown before it ("•", "1.", "☐"...) and its text. */
internal class MdItem(val level: Int, val marker: String, val text: String)

/**
 * Blocks Candy's replies can contain: paragraphs, headings (#), code fences, horizontal rules (---),
 * quotes (>), lists (- / 1. / - [ ]) and tables (| a | b |).
 * Table alignments: 0 = natural, 1 = center, 2 = right, 3 = left.
 */
internal sealed class MdBlock {
    class Para(val text: String) : MdBlock()
    class Heading(val level: Int, val text: String) : MdBlock()
    class Code(val lang: String, val code: String) : MdBlock()
    object Rule : MdBlock()
    class Quote(val text: String) : MdBlock()
    class Items(val items: List<MdItem>) : MdBlock()
    class Table(val header: List<String>, val aligns: List<Int>, val rows: List<List<String>>) : MdBlock()
}

private val headingRe = Regex("^(#{1,6})\\s+(.*)$")
private val bulletRe = Regex("^(\\s*)([-*•])\\s+(.+)$")
private val orderedRe = Regex("^(\\s*)(\\d{1,3})[.)]\\s+(.+)$")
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
    val lines = text.split("\n")
    var i = 0
    while (i < lines.size) {
        val raw = lines[i].replace("\t", "    ").trimEnd('\r')
        val t = raw.trim()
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
            val q = ArrayList<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                q.add(lines[i].trim().replaceFirst(Regex("^(>\\s?)+"), ""))
                i++
            }
            out.add(MdBlock.Quote(q.joinToString("\n")))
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
                if (chk != null) {
                    marker = if (chk.groupValues[1] == " ") "☐" else "☑"
                    body = chk.groupValues[2]
                }
                items.add(MdItem(level, marker, body))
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
private fun AnnotatedString.Builder.richInto(s: String, bold: SpanStyle, code: SpanStyle, link: SpanStyle, depth: Int) {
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
                withStyle(code) { append(s.substring(i + 1, j)) }
                i = j + 1
                continue
            }
        }
        if (depth < 4) {
            if (s.startsWith("***", i)) {
                val j = s.indexOf("***", i + 3)
                if (j > i + 3) {
                    flush()
                    withStyle(bold.merge(ItalicSpan)) { richInto(s.substring(i + 3, j), bold, code, link, depth + 1) }
                    i = j + 3
                    continue
                }
            }
            if (s.startsWith("**", i)) {
                val j = s.indexOf("**", i + 2)
                if (j > i + 2) {
                    flush()
                    withStyle(bold) { richInto(s.substring(i + 2, j), bold, code, link, depth + 1) }
                    i = j + 2
                    continue
                }
            }
            if (s.startsWith("~~", i)) {
                val j = s.indexOf("~~", i + 2)
                if (j > i + 2) {
                    flush()
                    withStyle(StrikeSpan) { richInto(s.substring(i + 2, j), bold, code, link, depth + 1) }
                    i = j + 2
                    continue
                }
            }
            if (ch == '*' && i + 1 < s.length && !s[i + 1].isWhitespace() && s[i + 1] != '*') {
                var found = -1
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
                if (found > i + 1) {
                    flush()
                    withStyle(ItalicSpan) { richInto(s.substring(i + 1, found), bold, code, link, depth + 1) }
                    i = found + 1
                    continue
                }
            }
            if (ch == '_' && i + 1 < s.length && !s[i + 1].isWhitespace() && s[i + 1] != '_' && (i == 0 || !s[i - 1].isLetterOrDigit())) {
                val j = s.indexOf('_', i + 1)
                if (j > i + 1 && !s[j - 1].isWhitespace() && (j + 1 >= s.length || !s[j + 1].isLetterOrDigit())) {
                    flush()
                    withStyle(ItalicSpan) { richInto(s.substring(i + 1, j), bold, code, link, depth + 1) }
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
                            withLink(LinkAnnotation.Url(url, TextLinkStyles(link))) { richInto(s.substring(i + 1, j), bold, code, link, depth + 1) }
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
): AnnotatedString = buildAnnotatedString {
    val lines = text.split("\n")
    for ((li, raw) in lines.withIndex()) {
        val line = if (raw.startsWith("- ") || raw.startsWith("* ")) "• " + raw.substring(2) else raw
        richInto(line, bold, code, link, 0)
        if (li < lines.lastIndex) append("\n")
    }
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
    val codeSpan = SpanStyle(fontFamily = FontFamily.Monospace, background = cs.onSurface.copy(alpha = 0.14f))
    val linkSpan = SpanStyle(color = cs.primary, textDecoration = TextDecoration.Underline)
    val blocks = remember(text) { mdBlocks(text) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (b in blocks) {
            when (b) {
                is MdBlock.Para -> Text(
                    aiRich(b.text, boldSpan, codeSpan, linkSpan),
                    color = cs.onSurface,
                    style = MaterialTheme.typography.bodyLarge,
                )
                is MdBlock.Heading -> Text(
                    aiRich(b.text, boldSpan, codeSpan, linkSpan),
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
                is MdBlock.Quote -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    Box(
                        Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp))
                            .background(cs.primary.copy(alpha = 0.6f)),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        aiRich(b.text, boldSpan, codeSpan, linkSpan),
                        color = cs.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                }
                is MdBlock.Items -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (item in b.items) {
                        Row(Modifier.fillMaxWidth().padding(start = (item.level * 18).dp)) {
                            Text(
                                item.marker,
                                color = cs.onSurface,
                                style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr),
                                modifier = Modifier.widthIn(min = 22.dp).padding(end = 6.dp),
                            )
                            Text(
                                aiRich(item.text, boldSpan, codeSpan, linkSpan),
                                color = cs.onSurface,
                                style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                is MdBlock.Table -> AiTable(b, boldSpan, codeSpan, linkSpan)
            }
        }
    }
}

/** A table: a grid that scrolls sideways when it is wider than the screen. Each column is as wide as its longest cell (within limits). */
@Composable
private fun AiTable(t: MdBlock.Table, bold: SpanStyle, code: SpanStyle, link: SpanStyle) {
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
            AiTableRow(t.header, widths, t.aligns, true, cs.onSurface.copy(alpha = 0.10f), line, bold, code, link)
            for (r in t.rows) AiTableRow(r, widths, t.aligns, false, Color.Transparent, line, bold, code, link)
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
                    aiRich(cell, bold, code, link),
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
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(cs.surfaceContainerLowest),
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
                    code,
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
