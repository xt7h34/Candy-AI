package com.candyai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** A rounded search box with a magnifier and a clear button. */
@Composable
fun SearchField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    val c = LocalCandy.current
    val focus = LocalFocusManager.current
    GlassSurface(
        shape = CircleShape,
        color = c.surface,
        border = BorderStroke(1.dp, c.border),
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, null, tint = c.subtext, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            // the hint sits in the middle of the box (it used to hug the top while the typed text had 12dp of padding above it)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(hint, color = c.subtext, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                BasicTextField(
                    value = value,
                    onValueChange = { onChange(it.take(80)) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.text, textDirection = TextDirection.Content),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                )
            }
            if (value.isNotEmpty()) {
                Box(
                    Modifier.size(CandyDims.tap).clip(CircleShape).clickable(role = Role.Button) { onChange("") },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Close, stringResource(R.string.search_clear), tint = c.subtext, modifier = Modifier.size(18.dp)) }
            }
        }
    }
}

/** A conversation found by a search; [snippet] is the part of a message that matched (null when the title matched). */
class SearchHit(val conv: Conversation, val snippet: String?)

/** One row of the search results in the drawer. */
@Composable
fun SearchResultRow(hit: SearchHit, onClick: () -> Unit) {
    val c = LocalCandy.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(shape).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            hit.conv.title,
            color = c.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
        )
        if (hit.snippet != null) {
            Text(
                hit.snippet,
                color = c.subtext,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
            )
        }
    }
}

/**
 * Searching conversations. Titles are checked at once; the text of messages is checked by reading the newest
 * conversations from the server (once each: what was read is kept in memory until the conversation changes).
 * Arabic is matched loosely: no diacritics, and أ إ آ / ى ي / ة ه count as the same letter.
 */
object ChatSearch {
    private class Entry(val updatedAt: Long, val plain: String, val key: String)

    private val cache = HashMap<String, Entry>()

    private val diacritics = Regex("[\\u064B-\\u065F\\u0670\\u0640]")

    private fun stripMarks(s: String) = diacritics.replace(s, "")

    /** Same length as the input: lower case and the Arabic letter variants folded together. */
    private fun fold(s: String): String {
        val sb = StringBuilder(s.length)
        for (orig in s) {
            val ch = orig.lowercaseChar()
            sb.append(
                when (ch) {
                    'أ', 'إ', 'آ' -> 'ا'
                    'ى' -> 'ي'
                    'ة' -> 'ه'
                    '\n', '\t' -> ' '
                    else -> ch
                },
            )
        }
        return sb.toString()
    }

    private fun foldQuery(q: String) = fold(stripMarks(q.trim()))

    fun titleHits(list: List<Conversation>, q: String): List<Conversation> {
        val key = foldQuery(q)
        if (key.isEmpty()) return emptyList()
        return list.filter { fold(stripMarks(it.title)).contains(key) }
    }

    private fun snippet(e: Entry, at: Int, len: Int): String {
        val from = (at - 28).coerceAtLeast(0)
        val to = (at + len + 60).coerceAtMost(e.plain.length)
        return (if (from > 0) "…" else "") + e.plain.substring(from, to).trim() + (if (to < e.plain.length) "…" else "")
    }

    /**
     * Looks inside the messages of the newest [limit] conversations that the title search did not already find.
     * [onHit] is called for each match as soon as it is found; [onProgress] with how many were checked of how many.
     */
    suspend fun deep(
        list: List<Conversation>,
        q: String,
        skip: Set<String>,
        onHit: (SearchHit) -> Unit,
        onProgress: (Int, Int) -> Unit,
        limit: Int = 40,
    ) {
        val key = foldQuery(q)
        if (key.length < 2) return
        val todo = list.filter { it.id !in skip }.sortedByDescending { it.updatedAt }.take(limit)
        var done = 0
        for (conv in todo) {
            val have = cache[conv.id]?.takeIf { it.updatedAt == conv.updatedAt }
            val entry = have ?: try {
                val text = Api.messages(conv.id).joinToString("\n") { aiPlain(it.text) }
                val plain = stripMarks(text)
                Entry(conv.updatedAt, plain, fold(plain)).also { cache[conv.id] = it }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (entry != null) {
                val at = entry.key.indexOf(key)
                if (at >= 0) onHit(SearchHit(conv, snippet(entry, at, key.length)))
            }
            done++
            onProgress(done, todo.size)
        }
    }
}
