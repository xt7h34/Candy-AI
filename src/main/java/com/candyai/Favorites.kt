package com.candyai

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

/** One saved reply of Candy. [msg] is the server id of the message and [conv] its conversation (null if unknown). */
class Fav(val id: Long, val text: String, val conv: String?, val msg: Long)

/** The replies the person marked as important. They live on the phone only (a small preference file). */
object Favs {
    private const val MAX = 500

    var items by mutableStateOf<List<Fav>>(emptyList())
        private set

    private fun prefs() = Store.context().getSharedPreferences("candy_favs", Context.MODE_PRIVATE)

    /** Reads the saved list; called once when the app starts. */
    fun load() {
        items = try {
            val arr = JSONArray(prefs().getString("items", "[]") ?: "[]")
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val text = o.optString("text")
                if (text.isBlank()) null else Fav(o.optLong("id"), text, if (o.isNull("conv")) null else o.optString("conv"), o.optLong("msg"))
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun write(list: List<Fav>) {
        items = list
        val arr = JSONArray()
        for (f in list) arr.put(JSONObject().put("id", f.id).put("text", f.text).put("conv", f.conv ?: JSONObject.NULL).put("msg", f.msg))
        prefs().edit().putString("items", arr.toString()).apply()
    }

    fun isSaved(msg: Long): Boolean = msg > 0 && items.any { it.msg == msg }

    fun add(text: String, conv: String?, msg: Long) {
        if (text.isBlank() || isSaved(msg)) return
        write((listOf(Fav(System.currentTimeMillis(), text.take(20_000), conv, msg)) + items).take(MAX))
    }

    fun removeMsg(msg: Long) { write(items.filter { it.msg != msg }) }

    fun remove(id: Long) { write(items.filter { it.id != id }) }
}

private fun favTime(at: Long): String =
    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(at))

/** The saved replies: search, read, copy, share, go to the conversation, delete. */
@Composable
fun FavoritesScreen(onBack: () -> Unit, onOpenChat: (String) -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    BackHandler { onBack() }
    var query by remember { mutableStateOf("") }
    var openId by remember { mutableStateOf<Long?>(null) }
    var deleting by remember { mutableStateOf<Fav?>(null) }
    val all = Favs.items
    val q = query.trim()
    val shown = if (q.isEmpty()) all else all.filter { it.text.contains(q, ignoreCase = true) }

    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(stringResource(R.string.fav_title), onBack)
        if (all.isEmpty()) {
            EmptyState(
                icon = { Icon(Icons.Rounded.Bookmark, null, tint = c.cta, modifier = Modifier.size(44.dp)) },
                message = stringResource(R.string.fav_empty),
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            SearchField(query, { query = it }, stringResource(R.string.fav_search), Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            if (shown.isEmpty()) {
                Text(
                    stringResource(R.string.search_none),
                    color = c.subtext, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(24.dp),
                )
            }
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(shown, key = { it.id }) { f ->
                    val open = openId == f.id
                    val shape = RoundedCornerShape(CandyDims.cardRadius)
                    GlassSurface(shape = shape, color = c.surface, border = BorderStroke(1.dp, c.border), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                    .clickable(role = Role.Button) { openId = if (open) null else f.id },
                            ) {
                                if (open) {
                                    SelectionContainer { AiMarkdown(f.text) }
                                } else {
                                    Text(
                                        aiPlain(f.text),
                                        color = c.text,
                                        style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(favTime(f.id), color = c.subtext, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                AppIconButton(Icons.Rounded.ContentCopy, stringResource(R.string.ai_act_copy), { copyAiText(ctx, f.text) }, tint = c.subtext)
                                AppIconButton(
                                    Icons.Rounded.Share, stringResource(R.string.ai_act_share),
                                    {
                                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, aiPlain(f.text))
                                        ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    },
                                    tint = c.subtext,
                                )
                                if (f.conv != null) {
                                    AppIconButton(Icons.Rounded.ChatBubbleOutline, stringResource(R.string.fav_open_chat), { onOpenChat(f.conv) }, tint = c.subtext)
                                }
                                AppIconButton(Icons.Rounded.Delete, stringResource(R.string.delete), { deleting = f }, tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
                item { Spacer(Modifier.size(12.dp)) }
            }
        }
    }

    deleting?.let { f ->
        AlertDialog(
            modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
            onDismissRequest = { deleting = null },
            containerColor = glassContainer(c.surface),
            titleContentColor = c.text,
            textContentColor = c.subtext,
            title = { Text(stringResource(R.string.fav_delete_title)) },
            text = { Text(stringResource(R.string.fav_delete_body)) },
            confirmButton = {
                TextButton(onClick = { deleting = null; Favs.remove(f.id) }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel), color = c.subtext) } },
        )
    }
}
