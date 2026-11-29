package com.candyai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** More blocks for Candy's replies: numbered steps on a line, a versus card, meters and stars, a folding section, and code colours. */

/** :::steps — numbered circles joined by a line; the last one is green. */
@Composable
internal fun MdSteps(steps: List<MdStep>, dark: Boolean, bold: SpanStyle, code: SpanStyle, link: SpanStyle) {
    val cs = MaterialTheme.colorScheme
    val purple = badgeTint("purple", dark)!!
    val green = badgeTint("green", dark)!!
    val onDot = if (dark) Color(0xFF1E0F2A) else Color.White
    Column(Modifier.fillMaxWidth()) {
        for ((i, s) in steps.withIndex()) {
            val last = i == steps.size - 1
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(if (last) green else purple), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", color = onDot, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    if (!last) Box(Modifier.padding(vertical = 4.dp).width(2.dp).weight(1f).background(purple.copy(alpha = 0.35f)))
                }
                Column(Modifier.weight(1f).padding(bottom = if (last) 0.dp else 14.dp)) {
                    Text(
                        aiRich(s.title, bold, code, link, dark),
                        color = cs.onSurface,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                    )
                    if (s.desc.isNotBlank()) {
                        Text(
                            aiRich(s.desc, bold, code, link, dark),
                            color = cs.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VsColumn(
    modifier: Modifier,
    name: String,
    items: List<String>,
    good: Boolean,
    dark: Boolean,
    bold: SpanStyle,
    code: SpanStyle,
    link: SpanStyle,
) {
    val cs = MaterialTheme.colorScheme
    val tint = badgeTint(if (good) "green" else "red", dark)!!
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(shape).background(tint.copy(alpha = 0.10f)).border(1.dp, tint.copy(alpha = 0.32f), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(if (good) Icons.Rounded.Check else Icons.Rounded.Close, null, tint = tint, modifier = Modifier.size(16.dp))
            Text(name, color = tint, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content))
        }
        for (line in items) {
            Text(
                aiRich(line, bold, code, link, dark),
                color = cs.onSurface,
                style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
            )
        }
    }
}

/** :::vs A | B — what is good about A (green, lines with +) next to what is bad about B (red, lines with -). */
@Composable
internal fun MdVersus(b: MdBlock.Versus, dark: Boolean, bold: SpanStyle, code: SpanStyle, link: SpanStyle) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VsColumn(Modifier.weight(1f).fillMaxHeight(), b.a, b.pros, true, dark, bold, code, link)
        VsColumn(Modifier.weight(1f).fillMaxHeight(), b.b, b.cons, false, dark, bold, code, link)
    }
}

/** [[bar:80|label]] and [[stars:4|label]] lines. */
@Composable
internal fun MdMeters(items: List<MdMeter>, dark: Boolean) {
    val cs = MaterialTheme.colorScheme
    val yellow = badgeTint("yellow", dark)!!
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((i, m) in items.withIndex()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (m.label.isNotBlank()) {
                    Text(
                        m.label,
                        color = cs.onSurface,
                        maxLines = 2,
                        style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                        modifier = Modifier.width(96.dp),
                    )
                }
                if (m.kind == "bar") {
                    val frac = (m.value / 100f).coerceIn(0f, 1f)
                    val tint = badgeTint(if (i % 2 == 0) "blue" else "purple", dark)!!
                    Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(cs.onSurface.copy(alpha = 0.16f))) {
                        Box(Modifier.fillMaxWidth(frac).height(8.dp).clip(CircleShape).background(tint))
                    }
                    Text("${m.value.toInt().coerceIn(0, 100)}%", color = cs.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.width(36.dp))
                } else {
                    val n = Math.round(m.value).coerceIn(0, 5)
                    Text(
                        buildAnnotatedString {
                            for (k in 0 until 5) withStyle(SpanStyle(color = yellow.copy(alpha = if (k < n) 1f else 0.3f))) { append("★") }
                        },
                        fontSize = 20.sp,
                    )
                }
            }
        }
    }
}

/** A section that is closed until you tap its title. */
@Composable
internal fun MdDetails(title: AnnotatedString, key: String, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var open by remember(key) { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, cs.primary.copy(alpha = 0.30f), shape)) {
        Row(
            Modifier.fillMaxWidth().background(cs.onSurface.copy(alpha = 0.06f)).clickable { open = !open }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                color = cs.onSurface,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                modifier = Modifier.weight(1f),
            )
            Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = cs.onSurfaceVariant)
        }
        if (open) Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) { content() }
    }
}

/** A diff: lines with + green, lines with - red, @@ blue. */
internal fun diffSpans(code: String, dark: Boolean): AnnotatedString = buildAnnotatedString {
    val green = badgeTint("green", dark)!!
    val red = badgeTint("red", dark)!!
    val blue = badgeTint("blue", dark)!!
    val lines = code.split("\n")
    for ((i, l) in lines.withIndex()) {
        val tint = when {
            l.startsWith("+++") || l.startsWith("---") -> null
            l.startsWith("+") -> green
            l.startsWith("-") -> red
            l.startsWith("@@") -> blue
            else -> null
        }
        if (tint != null) withStyle(SpanStyle(color = tint, background = tint.copy(alpha = 0.16f))) { append(l) } else append(l)
        if (i < lines.size - 1) append("\n")
    }
}

private val hashLangs = setOf("python", "py", "bash", "sh", "shell", "zsh", "yaml", "yml", "toml", "ruby", "rb", "dockerfile", "env", "properties", "ini", "makefile")
private val plainLangs = setOf("", "text", "txt", "plain", "plaintext", "xml", "html", "markdown", "md", "csv", "log")
private val keywords = setOf(
    "fun", "val", "var", "class", "object", "interface", "if", "else", "when", "for", "while", "return", "import", "package",
    "private", "public", "protected", "internal", "override", "data", "sealed", "enum", "const", "let", "function", "def", "from",
    "as", "in", "is", "new", "this", "self", "null", "nil", "None", "true", "false", "True", "False", "try", "catch", "finally",
    "throw", "throws", "static", "final", "void", "async", "await", "export", "default", "extends", "implements", "struct", "fn",
    "pub", "use", "mod", "impl", "lambda", "with", "yield", "not", "and", "or", "elif", "except", "raise", "then", "fi", "do",
    "done", "case", "switch", "break", "continue", "suspend", "companion", "init", "abstract", "open", "lateinit", "by", "where",
    "type", "echo", "select", "insert", "update", "delete", "create", "table", "join", "group", "order", "limit",
)

/** Light colouring for code: comments, strings, numbers and keywords. Languages it does not know are shown plain. */
internal fun codeSpans(code: String, lang: String, dark: Boolean): AnnotatedString {
    val l = lang.lowercase().trim()
    if (l in plainLangs || code.length > 20_000) return AnnotatedString(code)
    if (l == "diff" || l == "patch") return diffSpans(code, dark)
    val hash = l in hashLangs
    val slash = !hash && l != "json"
    val kw = badgeTint("purple", dark)!!
    val str = badgeTint("green", dark)!!
    val num = badgeTint("yellow", dark)!!
    val com = badgeTint("gray", dark)!!.copy(alpha = 0.75f)
    val n = code.length
    fun eol(from: Int): Int = code.indexOf('\n', from).let { if (it < 0) n else it }
    return buildAnnotatedString {
        var i = 0
        while (i < n) {
            val c = code[i]
            if (slash && c == '/' && i + 1 < n && code[i + 1] == '/') {
                val e = eol(i)
                withStyle(SpanStyle(color = com)) { append(code.substring(i, e)) }
                i = e
                continue
            }
            if (slash && c == '/' && i + 1 < n && code[i + 1] == '*') {
                val k = code.indexOf("*/", i + 2)
                val e = if (k < 0) n else k + 2
                withStyle(SpanStyle(color = com)) { append(code.substring(i, e)) }
                i = e
                continue
            }
            if (hash && c == '#') {
                val e = eol(i)
                withStyle(SpanStyle(color = com)) { append(code.substring(i, e)) }
                i = e
                continue
            }
            if (c == '"' || c == '\'' || c == '`') {
                var j = i + 1
                val limit = if (c == '`') n else eol(i)
                while (j < limit && code[j] != c) {
                    if (code[j] == '\\' && j + 1 < limit) j++
                    j++
                }
                val e = if (j < limit) j + 1 else limit
                withStyle(SpanStyle(color = str)) { append(code.substring(i, e)) }
                i = e
                continue
            }
            if (c.isDigit() && (i == 0 || !(code[i - 1].isLetterOrDigit() || code[i - 1] == '_'))) {
                var j = i
                while (j < n && (code[j].isLetterOrDigit() || code[j] == '.' || code[j] == '_')) j++
                withStyle(SpanStyle(color = num)) { append(code.substring(i, j)) }
                i = j
                continue
            }
            if (c.isLetter() || c == '_') {
                var j = i
                while (j < n && (code[j].isLetterOrDigit() || code[j] == '_')) j++
                val word = code.substring(i, j)
                if (word in keywords) withStyle(SpanStyle(color = kw, fontWeight = FontWeight.SemiBold)) { append(word) } else append(word)
                i = j
                continue
            }
            append(c)
            i++
        }
    }
}
