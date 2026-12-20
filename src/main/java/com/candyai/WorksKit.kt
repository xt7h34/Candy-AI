package com.candyai

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** The works and jars the person starred (kept on this phone). Starred ones come first in the lists. */
internal object Pins {
    private const val FILE = "works_pins"
    fun key(kind: String, id: String) = "$kind:$id"
    fun all(ctx: Context): Set<String> = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getStringSet("pins", emptySet())?.toSet() ?: emptySet()

    /** Adds or removes the star and returns the new set. */
    fun toggle(ctx: Context, kind: String, id: String): Set<String> {
        val now = all(ctx).toMutableSet()
        val k = key(kind, id)
        if (!now.remove(k)) now.add(k)
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putStringSet("pins", now).apply()
        return now
    }

    /** The same list with the starred items first (each group keeps its order). */
    fun <T> pinnedFirst(items: List<T>, pins: Set<String>, keyOf: (T) -> String): List<T> =
        items.filter { keyOf(it) in pins } + items.filter { keyOf(it) !in pins }
}

/** A ready-made request that starts a chat which builds a work or a jar (the "start from a template" cards). */
internal class WorkTemplate(val glyph: String, val titleRes: Int, val promptRes: Int)

internal object WorkTemplates {
    val works = listOf(
        WorkTemplate("🃏", R.string.tpl_memory_t, R.string.tpl_memory_p),
        WorkTemplate("🧮", R.string.tpl_calc_t, R.string.tpl_calc_p),
        WorkTemplate("⏱️", R.string.tpl_timer_t, R.string.tpl_timer_p),
        WorkTemplate("🗂️", R.string.tpl_cards_t, R.string.tpl_cards_p),
        WorkTemplate("💸", R.string.tpl_expenses_t, R.string.tpl_expenses_p),
        WorkTemplate("✅", R.string.tpl_habits_t, R.string.tpl_habits_p),
        WorkTemplate("🎯", R.string.tpl_quiz_t, R.string.tpl_quiz_p),
        WorkTemplate("📝", R.string.tpl_summary_t, R.string.tpl_summary_p),
        WorkTemplate("📒", R.string.tpl_notes_t, R.string.tpl_notes_p),
        WorkTemplate("📅", R.string.tpl_today_t, R.string.tpl_today_p),
    )
    val jars = listOf(
        WorkTemplate("🤖", R.string.tpl_tgbot_t, R.string.tpl_tgbot_p),
        WorkTemplate("🌐", R.string.tpl_api_t, R.string.tpl_api_p),
        WorkTemplate("🖥️", R.string.tpl_site_t, R.string.tpl_site_p),
        WorkTemplate("🐍", R.string.tpl_py_t, R.string.tpl_py_p),
    )
}

/** A row of template cards; tapping one gives its request text to [onPick]. */
@Composable
internal fun TemplatesRow(templates: List<WorkTemplate>, onPick: (String) -> Unit) {
    val c = LocalCandy.current
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Text(stringResource(R.string.works_templates), color = c.subtext, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(bottom = 6.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (t in templates) {
                val prompt = stringResource(t.promptRes)
                val shape = RoundedCornerShape(14.dp)
                Column(
                    Modifier.width(112.dp).heightIn(min = 84.dp).clip(shape).glassBg(shape, c.surface).clickable { onPick(prompt) }.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(t.glyph, style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(t.titleRes), color = c.text, style = MaterialTheme.typography.labelMedium, maxLines = 2)
                }
            }
        }
    }
}

/** The search box above the lists (the server looks in titles and in the content itself). */
@Composable
internal fun WorkSearchField(query: String, onChange: (String) -> Unit, hint: String) {
    val c = LocalCandy.current
    OutlinedTextField(
        value = query, onValueChange = { onChange(it.take(80)) }, singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).glassDialog(androidx.compose.material3.OutlinedTextFieldDefaults.shape),
        placeholder = { Text(hint, color = c.subtext) },
        trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Rounded.Close, stringResource(R.string.run_clear), tint = c.subtext) } },
    )
}

/** The filter chips under the search box: (id, label) pairs. */
@Composable
internal fun WorkFilters(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((id, label) in options) ChipPill(label, selected == id, { onSelect(id) })
    }
}

@Composable
internal fun PinButton(pinned: Boolean, onToggle: () -> Unit) {
    val c = LocalCandy.current
    IconButton(onClick = onToggle) {
        Icon(if (pinned) Icons.Rounded.Star else Icons.Rounded.StarBorder, stringResource(R.string.works_pin), tint = if (pinned) c.cta else c.subtext)
    }
}

/** Searching inside the files of a jar: names and lines of text. */
internal object JarSearch {
    class Hit(val path: String, val line: Int, val text: String)

    fun find(files: List<JarFile>, query: String, max: Int = 60): List<Hit> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        val out = ArrayList<Hit>()
        for (f in files) {
            if (f.path.contains(q, ignoreCase = true)) out.add(Hit(f.path, 0, ""))
            var n = 0
            for (ln in f.content.lineSequence()) {
                n++
                if (ln.contains(q, ignoreCase = true)) out.add(Hit(f.path, n, ln.trim().take(140)))
                if (out.size >= max) return out
            }
        }
        return out
    }
}
