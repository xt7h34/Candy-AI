package com.candyai

import androidx.compose.foundation.lazy.itemsIndexed
import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.widget.Toast

/**
 * The conversations drawer: the list (pinned first), long press on a conversation for pin / rename / delete,
 * and at the bottom the settings icon next to the new-chat button.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConversationsDrawer(
    side: String,
    activeId: String?,
    isOpen: Boolean,
    reloadKey: Int,
    onOpen: (String) -> Unit,
    onNew: () -> Unit,
    onSettings: () -> Unit,
    onProjects: () -> Unit,
    onNotella: () -> Unit,
    onSugar: () -> Unit,
    onArtifacts: () -> Unit,
    onJars: () -> Unit,
    onDeleted: (String) -> Unit,
    onFavorites: () -> Unit = {},
    onLibrary: () -> Unit = {},
    onTasks: () -> Unit = {},
    onSkills: () -> Unit = {},
) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var convs by remember { mutableStateOf<List<Conversation>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    // a swiped-away chat waits a few seconds before it is really deleted
    var gone by remember { mutableStateOf<Conversation?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<Conversation?>(null) }
    var deleting by remember { mutableStateOf<Conversation?>(null) }
    var moving by remember { mutableStateOf<Conversation?>(null) }
    var projectColors by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var exporting by remember { mutableStateOf<Conversation?>(null) }
    var sharing by remember { mutableStateOf<Conversation?>(null) }
    var openShared by remember { mutableStateOf(false) }

    // search: titles at once, then the text of messages (a moment after the person stops typing)
    var query by remember { mutableStateOf("") }
    var deepHits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val q = query.trim()
    val titleHits = remember(convs, q) {
        val all = convs?.filterNot { ChatLock.locked(it.id) }
        if (q.isEmpty() || all == null) emptyList() else ChatSearch.titleHits(all, q).map { SearchHit(it, null) }
    }
    LaunchedEffect(q, convs) {
        deepHits = emptyList()
        progress = null
        val all = convs?.filterNot { ChatLock.locked(it.id) }
        if (q.length < 2 || all == null) return@LaunchedEffect
        delay(450)
        val skip = ChatSearch.titleHits(all, q).map { it.id }.toSet()
        val found = ArrayList<SearchHit>()
        ChatSearch.deep(all, q, skip, onHit = { found.add(it); deepHits = found.toList() }, onProgress = { d, t -> progress = if (d >= t) null else d to t })
        progress = null
    }
    LaunchedEffect(isOpen) { if (!isOpen) query = "" }
    // a keyed list keeps its old first row in view, so a newer chat lands above the screen: go back to the top
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(isOpen, convs?.firstOrNull { !it.pinned }?.id) { if (isOpen) listState.scrollToItem(0) }

    // the list is refreshed every time the drawer opens, and after every pin / rename / delete
    LaunchedEffect(isOpen, reloadKey, reload) {
        if (!isOpen) return@LaunchedEffect
        try {
            convs = Api.conversations().filter { it.notebookId == null }   // Notella chats live inside their notebook
            projectColors = try { Api.projects().associate { it.id to it.color } } catch (_: Exception) { projectColors }
            error = null
        } catch (e: Exception) {
            error = errorMessage(ctx, e)
        }
    }

    // the inner edge (the one facing the chat) is the rounded one; "start" is the right edge in Arabic and the left edge in English
    val roundStart = (side == "left") == (LocalLayoutDirection.current == LayoutDirection.Rtl)
    val shape = if (roundStart) RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
    else RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp)

    ModalDrawerSheet(
        modifier = Modifier.clip(shape),
        drawerShape = shape,
        drawerContainerColor = c.bg,
        drawerContentColor = c.text,
        drawerTonalElevation = 0.dp,
    ) {
        Text(
            stringResource(R.string.conversations),
            color = c.text,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        )

        // the five tools as tiles (two rows instead of five full rows), so the chat list gets the room
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DrawerTile(R.drawable.ic_projects, stringResource(R.string.projects), onProjects, Modifier.weight(1f))
                DrawerTile(R.drawable.ic_notella, stringResource(R.string.notella), onNotella, Modifier.weight(1f))
                DrawerTile(R.drawable.ic_sugarnote, stringResource(R.string.sugar), onSugar, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DrawerTile(R.drawable.ic_artifacts, stringResource(R.string.artifacts), onArtifacts, Modifier.weight(1f))
                DrawerTile(R.drawable.ic_jar, stringResource(R.string.jars), onJars, Modifier.weight(1f))
                DrawerTile(null, stringResource(R.string.drawer_favs), onFavorites, Modifier.weight(1f), emoji = "🔖")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DrawerTile(R.drawable.ic_lib, stringResource(R.string.library), onLibrary, Modifier.weight(1f))
                DrawerTile(R.drawable.ic_sched, stringResource(R.string.tasks), onTasks, Modifier.weight(1f))
                DrawerTile(R.drawable.ic_skills, stringResource(R.string.skills), onSkills, Modifier.weight(1f))
            }
        }

        SearchField(query, { query = it }, stringResource(R.string.search_hint), Modifier.padding(horizontal = 10.dp).padding(bottom = 6.dp))

        Box(Modifier.weight(1f).fillMaxWidth()) {
            val list = convs
            when {
                list == null && error != null -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(error ?: "", color = c.subtext, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { reload++ }) { Text(stringResource(R.string.retry), color = c.userBubble) }
                }
                list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp), color = c.accent, strokeWidth = 3.dp)
                q.isNotEmpty() -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
                    if (titleHits.isEmpty() && deepHits.isEmpty() && progress == null) {
                        item(key = "none") {
                            Text(stringResource(R.string.search_none), color = c.subtext, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
                        }
                    }
                    items(titleHits, key = { "t" + it.conv.id }) { h -> SearchResultRow(h) { onOpen(h.conv.id) } }
                    items(deepHits, key = { "c" + it.conv.id }) { h -> SearchResultRow(h) { onOpen(h.conv.id) } }
                    if (progress != null) {
                        item(key = "looking") {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(18.dp), color = c.accent, strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(stringResource(R.string.search_looking), color = c.subtext, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                list.isEmpty() -> Text(
                    stringResource(R.string.empty_list),
                    color = c.subtext,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
                else -> LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
                    itemsIndexed(list, key = { _, it -> it.id }) { index, conv ->
                        val group = dayGroup(conv)
                        if (index == 0 || dayGroup(list[index - 1]) != group) Text(
                            stringResource(group), color = c.subtext, style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(start = 8.dp, top = 10.dp, bottom = 2.dp),
                        )
                        val active = conv.id == activeId
                        val itemShape = RoundedCornerShape(14.dp)
                        if (conv.id != gone?.id) Box(
                            Modifier.padding(vertical = 2.dp).then(if (!Store.swipeChats) Modifier else Modifier.swipeRow(
                                pinLabel = if (conv.pinned) R.string.swipe_unpin else R.string.swipe_pin,
                                onPin = {
                                    scope.launch {
                                        try { Api.pinConversation(conv.id, !conv.pinned) } catch (_: Exception) { }
                                        reload++
                                    }
                                },
                                onDelete = if (ChatLock.locked(conv.id)) null else ({
                                    // a second swipe settles the first one at once
                                    val before = gone
                                    gone = conv
                                    if (before != null) scope.launch {
                                        try { Api.deleteConversation(before.id); onDeleted(before.id) } catch (_: Exception) { }
                                        reload++
                                    }
                                }),
                            )),
                        ) {
                            GlassSurface(
                                shape = itemShape,
                                glass = active, color = if (active) c.surface else Color.Transparent,
                                border = if (active) BorderStroke(1.dp, c.border) else null,
                                modifier = Modifier.fillMaxWidth().clip(itemShape).combinedClickable(
                                    onClick = { onOpen(conv.id) },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        menuFor = conv.id
                                    },
                                ),
                            ) {
                                Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (conv.pinned) {
                                        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_pin), null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    if (ChatLock.locked(conv.id)) {
                                        LockIcon(locked = true, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    val pc = conv.projectId?.let { projectColors[it] }
                                    if (pc != null) {
                                        Box(Modifier.size(9.dp).clip(CircleShape).background(projectColor(pc)))
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            conv.title,
                                            color = c.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = (if (active) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge)
                                                .copy(textDirection = TextDirection.Content),
                                        )
                                        Text(
                                            DateUtils.getRelativeTimeSpanString(conv.updatedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
                                            color = c.subtext,
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                            }
                            DropdownMenu(
                                expanded = menuFor == conv.id,
                                onDismissRequest = { menuFor = null },
                                containerColor = glassContainer(MenuDefaults.containerColor),
                                shape = glassMenuShape(),
                                modifier = Modifier.glassBg(glassMenuShape(), c.surface),
                            ) {
                                if (ChatLock.supported) DropdownMenuItem(
                                    text = { Text(stringResource(if (ChatLock.locked(conv.id)) R.string.lock_remove else R.string.lock_add), color = c.text) },
                                    leadingIcon = { LockIcon(locked = !ChatLock.locked(conv.id), modifier = Modifier.size(22.dp)) },
                                    onClick = {
                                        menuFor = null
                                        ChatLock.ask { ChatLock.set(conv.id, !ChatLock.locked(conv.id)); reload++ }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(if (conv.pinned) R.string.chat_unpin else R.string.chat_pin), color = c.text) },
                                    leadingIcon = { androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_pin), null, Modifier.size(20.dp)) },
                                    onClick = {
                                        menuFor = null
                                        scope.launch {
                                            try { Api.pinConversation(conv.id, !conv.pinned) } catch (_: Exception) { }
                                            reload++
                                        }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.project_move), color = c.text) },
                                    leadingIcon = { androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_projects), null, Modifier.size(20.dp)) },
                                    onClick = {
                                        menuFor = null
                                        moving = conv
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.chat_export), color = c.text) },
                                    leadingIcon = { Icon(Icons.Rounded.FileDownload, null, tint = c.subtext) },
                                    onClick = {
                                        menuFor = null
                                        exporting = conv
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.share_menu), color = c.text) },
                                    leadingIcon = { Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_share), null, tint = c.subtext, modifier = Modifier.size(20.dp)) },
                                    onClick = {
                                        menuFor = null
                                        sharing = conv
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.chat_rename), color = c.text) },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = c.subtext) },
                                    onClick = {
                                        menuFor = null
                                        renaming = conv
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        menuFor = null
                                        deleting = conv
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = c.border)
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IconButton(
                onClick = onSettings,
                modifier = Modifier.size(48.dp).clip(CircleShape).glassBg(CircleShape, c.surface),
            ) { Icon(Icons.Rounded.Settings, stringResource(R.string.settings), tint = c.subtext) }
            IconButton(
                onClick = { openShared = true },
                modifier = Modifier.size(48.dp).clip(CircleShape).glassBg(CircleShape, c.surface),
            ) { Icon(Icons.Rounded.FileDownload, stringResource(R.string.share_open_title), tint = c.subtext) }
            GlassButton(
                onClick = onNew,
                modifier = Modifier.weight(1f).height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta),
            ) {
                Icon(Icons.Rounded.Add, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.new_chat))
            }
        }
    }

    renaming?.let { conv ->
        var text by remember(conv.id) { mutableStateOf(conv.title) }
        AlertDialog(
            modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
            onDismissRequest = { renaming = null },
            containerColor = glassContainer(c.surface),
            titleContentColor = c.text,
            title = { Text(stringResource(R.string.chat_rename_title)) },
            text = {
                OutlinedTextField(
                    modifier = Modifier.glassDialog(OutlinedTextFieldDefaults.shape),
                    value = text,
                    onValueChange = { text = it.take(60) },
                    singleLine = true,
                    textStyle = TextStyle(textDirection = TextDirection.Content, color = c.text, fontSize = 15.sp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.accent,
                        unfocusedBorderColor = c.border,
                        cursorColor = c.accent,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = text.isNotBlank(),
                    onClick = {
                        val t = text.trim()
                        renaming = null
                        scope.launch {
                            try { Api.renameConversation(conv.id, t) } catch (_: Exception) { }
                            reload++
                        }
                    },
                ) { Text(stringResource(R.string.save), color = c.userBubble) }
            },
            dismissButton = {
                TextButton(onClick = { renaming = null }) { Text(stringResource(R.string.cancel), color = c.subtext) }
            },
        )
    }

    gone?.let { waiting ->
        LaunchedEffect(waiting.id) {
            kotlinx.coroutines.delay(5000)
            try { Api.deleteConversation(waiting.id); onDeleted(waiting.id) } catch (_: Exception) { }
            gone = null
            reload++
        }
        UndoBar { gone = null }
    }
    deleting?.let { conv ->
        AlertDialog(
            modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
            onDismissRequest = { deleting = null },
            containerColor = glassContainer(c.surface),
            titleContentColor = c.text,
            textContentColor = c.subtext,
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    scope.launch {
                        try {
                            Api.deleteConversation(conv.id)
                            onDeleted(conv.id)
                        } catch (_: Exception) { }
                        reload++
                    }
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel), color = c.subtext) }
            },
        )
    }

    exporting?.let { conv ->
        fun go(pdf: Boolean) {
            exporting = null
            scope.launch {
                val ok = try {
                    ExportKit.run(ctx, conv.title, Api.messages(conv.id), pdf)
                } catch (_: Exception) {
                    false
                }
                if (!ok) Toast.makeText(ctx, R.string.export_fail, Toast.LENGTH_SHORT).show()
            }
        }
        ExportChoiceDialog(onText = { go(false) }, onPdf = { go(true) }, onDismiss = { exporting = null })
    }

    sharing?.let { conv -> ShareCopyDialog(conv.id, null) { sharing = null } }
    if (openShared) OpenSharedDialog { openShared = false }

    moving?.let { conv ->
        MoveToProjectDialog(
            current = conv.projectId,
            onDismiss = { moving = null },
            onPick = { pid ->
                moving = null
                scope.launch {
                    try { Api.moveToProject(conv.id, pid) } catch (_: Exception) { }
                    reload++
                }
            },
        )
    }
}

/** One tool in the drawer (projects, Notella...): a picture over a short name. [icon] null means the jar emoji. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerTile(icon: Int?, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, emoji: String = "🫙") {
    val c = LocalCandy.current
    val shape = RoundedCornerShape(16.dp)
    GlassSurface(
        shape = shape,
        color = c.surface,
        border = BorderStroke(1.dp, c.border),
        modifier = modifier.clip(shape).combinedClickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 12.dp).heightIn(min = 56.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            if (icon != null) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(icon), null, Modifier.size(30.dp))
            } else {
                Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) { EmojiIcon(emoji, 28.dp) }
            }
            Text(
                label,
                color = c.text,
                style = MaterialTheme.typography.labelMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 2,
            )
        }
    }
}

/** القفل القلب: بيبدأ بعكس الحالة وبعدين يتحرك لها */
@Composable
private fun LockIcon(locked: Boolean, modifier: Modifier) {
    var shown by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(!locked) }
    androidx.compose.runtime.LaunchedEffect(locked) { kotlinx.coroutines.delay(350); shown = locked }
    androidx.compose.animation.Crossfade(shown, animationSpec = androidx.compose.animation.core.tween(300), label = "lock") {
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(if (it) R.drawable.ic_lock_closed else R.drawable.ic_lock_open), null, modifier)
    }
}

/** Which heading a chat sits under. */
private fun dayGroup(conv: Conversation): Int {
    if (conv.pinned) return R.string.group_pinned
    val at = if (conv.updatedAt < 100_000_000_000L) conv.updatedAt * 1000 else conv.updatedAt
    val midnight = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
    val day = 86_400_000L
    return when {
        at >= midnight -> R.string.group_today
        at >= midnight - day -> R.string.group_yesterday
        at >= midnight - 6 * day -> R.string.group_week
        else -> R.string.group_older
    }
}
