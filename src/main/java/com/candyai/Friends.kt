package com.candyai

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A friend's QR waiting to be confirmed: it comes from the in-app scanner or from a link (candyai://friend/CODE)
 * opened from outside. [FriendReceiver] asks the person and adds the friend. [version] goes up after an addition so
 * the friends list reloads.
 */
object FriendInbox {
    var code by mutableStateOf<String?>(null)
    var version by mutableIntStateOf(0)

    private val LINK = Regex("candyai://friend/([A-Za-z0-9_-]{12})")
    private val CODE = Regex("[A-Za-z0-9_-]{12}")

    fun parse(raw: String): String? = LINK.find(raw.trim())?.groupValues?.get(1)

    fun fromIntent(i: Intent?) {
        val d = i?.data ?: return
        if (d.scheme == "candyai" && d.host == "friend") {
            val s = d.lastPathSegment
            if (s != null && CODE.matches(s)) code = s
        }
    }
}

private fun friendLabel(ctx: Context, f: Friend): String? =
    f.status?.let { StatusText.label(ctx, it.kind, it.text, f.card.gender) }

/** "Friends": the list with their statuses, requests, adding by username or QR, my QR, and blocked people. */
@Composable
fun FriendsScreen(onBack: () -> Unit, onStatus: () -> Unit, onAccount: () -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val google = Store.googleLinked
    var data by remember { mutableStateOf<FriendsData?>(null) }
    var invites by remember { mutableStateOf<List<IncomingInvite>>(emptyList()) }
    var social by remember { mutableStateOf<SocialSettings?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var addOpen by remember { mutableStateOf(false) }
    var qrOpen by remember { mutableStateOf(false) }
    var blockedOpen by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<String?>(null) }

    // refreshed while the screen is open, so a friend's status changes show up without leaving
    LaunchedEffect(FriendInbox.version, reloadKey, google) {
        if (!google) return@LaunchedEffect
        while (true) {
            try {
                data = Api.friends()
                social = Api.social()
                invites = Api.spaceInvites()
                error = null
            } catch (e: Exception) {
                error = errorMessage(ctx, e)
            }
            delay(30_000)
        }
    }

    fun act(block: suspend () -> Unit) {
        scope.launch {
            try { block() } catch (e: Exception) { Toast.makeText(ctx, errorMessage(ctx, e), Toast.LENGTH_SHORT).show() }
            reloadKey++
        }
    }

    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(stringResource(R.string.fr_title), onBack)
        if (!google) {
            Column(Modifier.padding(horizontal = CandyDims.screenPad, vertical = 8.dp)) {
                SettingsRows {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.fr_need_title), color = c.text, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.fr_need_body), color = c.subtext, style = MaterialTheme.typography.bodyMedium)
                        Button(
                            onClick = onAccount,
                            colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.fr_need_btn)) }
                    }
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = CandyDims.screenPad, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipPill(stringResource(R.string.fr_add), false, { addOpen = true })
                    ChipPill(stringResource(R.string.fr_scan), false, {
                        scope.launch {
                            try {
                                val raw = Qr.scan(ctx)
                                if (raw != null) {
                                    val code = FriendInbox.parse(raw)
                                    if (code != null) FriendInbox.code = code
                                    else Toast.makeText(ctx, R.string.fr_scan_bad, Toast.LENGTH_SHORT).show()
                                }
                            } catch (_: Exception) {
                                Toast.makeText(ctx, R.string.fr_scan_fail, Toast.LENGTH_LONG).show()
                            }
                        }
                    })
                    ChipPill(stringResource(R.string.fr_my_qr), false, { qrOpen = true })
                    ChipPill(stringResource(R.string.fr_status), false, onStatus)
                }

                error?.let { ErrorText(it, onRetry = { reloadKey++ }) }
                val d = data
                if (d == null && error == null) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.cta) }
                }

                if (d != null && d.incoming.isNotEmpty()) {
                    SettingsSection(stringResource(R.string.fr_requests)) {
                        SettingsRows {
                            d.incoming.forEachIndexed { i, p ->
                                if (i > 0) SettingDivider()
                                PersonRow(p, null) {
                                    Row {
                                        TextButton(onClick = { act { Api.acceptFriend(p.id) } }) { Text(stringResource(R.string.fr_accept), color = c.cta) }
                                        TextButton(onClick = { act { Api.declineFriend(p.id) } }) { Text(stringResource(R.string.fr_decline), color = c.subtext) }
                                    }
                                }
                            }
                        }
                    }
                }

                SpaceInvitesSection(invites) { inv, accept ->
                    act {
                        Api.answerSpaceInvite(inv.id, accept)
                        if (accept) Toast.makeText(ctx, R.string.sp_joined, Toast.LENGTH_SHORT).show()
                    }
                }

                if (d != null) {
                    SettingsSection(stringResource(R.string.fr_friends)) {
                        SettingsRows {
                            if (d.friends.isEmpty()) {
                                Text(
                                    stringResource(R.string.fr_none), color = c.subtext, style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                            d.friends.forEachIndexed { i, f ->
                                if (i > 0) SettingDivider()
                                val label = friendLabel(ctx, f)
                                val sub = if (label != null) "@" + f.card.username + "  •  " + label else null
                                PersonRow(f.card, sub) {
                                    Box {
                                        IconButton(onClick = { menuFor = f.card.id }) { Icon(Icons.Rounded.MoreVert, null, tint = c.subtext) }
                                        DropdownMenu(
                                            expanded = menuFor == f.card.id,
                                            onDismissRequest = { menuFor = null },
                                            containerColor = glassContainer(MenuDefaults.containerColor),
                                            shape = glassMenuShape(),
                                            modifier = Modifier.glassBg(glassMenuShape(), c.surface),
                                        ) {
                                            val s = social
                                            if (s != null && s.statusShare == "selected") {
                                                val allowed = f.card.id in s.allow
                                                DropdownMenuItem(
                                                    text = { Text(stringResource(if (allowed) R.string.fr_hide_mine else R.string.fr_see_mine), color = c.text) },
                                                    onClick = { menuFor = null; act { Api.allowStatus(f.card.id, !allowed) } },
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.fr_remove), color = c.text) },
                                                onClick = { menuFor = null; act { Api.removeFriend(f.card.id) } },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.fr_block), color = MaterialTheme.colorScheme.error) },
                                                onClick = { menuFor = null; act { Api.blockUser(f.card.id) } },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (d != null && d.outgoing.isNotEmpty()) {
                    SettingsSection(stringResource(R.string.fr_sent)) {
                        SettingsRows {
                            d.outgoing.forEachIndexed { i, p ->
                                if (i > 0) SettingDivider()
                                PersonRow(p, null) {
                                    TextButton(onClick = { act { Api.removeFriend(p.id) } }) { Text(stringResource(R.string.fr_cancel), color = c.subtext) }
                                }
                            }
                        }
                    }
                }

                SettingsRows { SettingRow(stringResource(R.string.fr_blocked), onClick = { blockedOpen = true }) }
                Spacer(Modifier.size(24.dp))
            }
        }
    }

    if (addOpen) AddFriendDialog(onDismiss = { addOpen = false; reloadKey++ })
    if (qrOpen) MyQrDialog(onDismiss = { qrOpen = false })
    if (blockedOpen) BlockedDialog(onDismiss = { blockedOpen = false; reloadKey++ })
}

@Composable
private fun PersonRow(p: PersonCard, hint: String?, trailing: (@Composable () -> Unit)? = null) {
    SettingRow(
        title = p.name.ifBlank { "@" + p.username },
        hint = hint ?: if (p.name.isNotBlank() && p.username.isNotBlank()) "@" + p.username else null,
        leading = { AvatarCircle(p.avatar, 40.dp) },
        trailing = trailing,
    )
}

/** Search a username, see who it is, send the request (the other person has to accept). */
@Composable
private fun AddFriendDialog(onDismiss: () -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<Lookup?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = glassContainer(c.surface), titleContentColor = c.text, textContentColor = c.subtext,
        title = { Text(stringResource(R.string.fr_add_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { v ->
                        text = v.lowercase().filter { ch -> ch in 'a'..'z' || ch in '0'..'9' || ch == '_' || ch == '.' || ch == '@' }.take(21)
                        found = null
                        error = null
                    },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.fr_add_hint), color = c.subtext, fontSize = 13.sp) },
                    prefix = { Text("@", color = c.subtext) },
                    textStyle = TextStyle(textDirection = TextDirection.Ltr, color = c.text, fontSize = 15.sp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.cta, unfocusedBorderColor = c.border, cursorColor = c.cta),
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
                )
                val f = found
                if (f != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvatarCircle(f.user.avatar, 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(f.user.name.ifBlank { "@" + f.user.username }, color = c.text, style = MaterialTheme.typography.titleMedium)
                            Text("@" + f.user.username, style = MaterialTheme.typography.bodySmall)
                            val rel = when (f.relation) {
                                "friend" -> R.string.fr_rel_friend
                                "pending_out" -> R.string.fr_rel_pending
                                "blocked" -> R.string.fr_rel_blocked
                                else -> null
                            }
                            if (rel != null) Text(stringResource(rel), color = c.cta, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                error?.let { ErrorText(it) }
            }
        },
        confirmButton = {
            val f = found
            if (f == null) {
                TextButton(
                    enabled = !busy && text.trim().removePrefix("@").length >= 3,
                    onClick = {
                        scope.launch {
                            busy = true
                            error = null
                            try { found = Api.lookupUsername(text.trim().removePrefix("@")) } catch (e: Exception) { error = errorMessage(ctx, e) } finally { busy = false }
                        }
                    },
                ) { Text(stringResource(R.string.fr_search)) }
            } else {
                TextButton(
                    enabled = !busy && (f.relation == "none" || f.relation == "pending_in"),
                    onClick = {
                        scope.launch {
                            busy = true
                            error = null
                            try {
                                val st = Api.requestFriend(username = f.user.username)
                                Toast.makeText(ctx, if (st == "friend") R.string.fr_add_done else R.string.fr_add_sent, Toast.LENGTH_SHORT).show()
                                onDismiss()
                            } catch (e: Exception) {
                                error = errorMessage(ctx, e)
                            } finally {
                                busy = false
                            }
                        }
                    },
                ) { Text(stringResource(R.string.fr_add_send)) }
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.cancel), color = c.subtext) } },
    )
}

/** My QR (anyone who scans it becomes a friend at once), a link to share, and a button that changes it. */
@Composable
private fun MyQrDialog(onDismiss: () -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var social by remember { mutableStateOf<SocialSettings?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        try { social = Api.social() } catch (e: Exception) { error = errorMessage(ctx, e) }
    }
    val s = social
    val link = s?.let { "candyai://friend/" + it.friendCode }

    AlertDialog(
        modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
        onDismissRequest = onDismiss,
        containerColor = glassContainer(c.surface), titleContentColor = c.text, textContentColor = c.subtext,
        title = { Text(stringResource(R.string.fr_qr_title)) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                if (link != null) {
                    QrView(link, 230.dp)
                    Text(stringResource(R.string.fr_qr_body), style = MaterialTheme.typography.bodySmall)
                    TextButton(
                        enabled = !busy,
                        onClick = {
                            scope.launch {
                                busy = true
                                try {
                                    social = Api.rotateFriendCode()
                                    Toast.makeText(ctx, R.string.fr_qr_rotated, Toast.LENGTH_SHORT).show()
                                } catch (e: Exception) {
                                    error = errorMessage(ctx, e)
                                } finally {
                                    busy = false
                                }
                            }
                        },
                    ) { Text(stringResource(R.string.fr_qr_rotate), color = MaterialTheme.colorScheme.error) }
                } else if (error == null) {
                    CircularProgressIndicator(color = c.cta)
                }
                error?.let { ErrorText(it) }
            }
        },
        confirmButton = {
            if (link != null && s != null) {
                TextButton(onClick = {
                    val text = ctx.getString(R.string.fr_qr_text, s.username, link)
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                    ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text(stringResource(R.string.fr_qr_share)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.share_done_btn), color = c.subtext) } },
    )
}

@Composable
private fun BlockedDialog(onDismiss: () -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<PersonCard>?>(null) }
    var key by remember { mutableIntStateOf(0) }
    LaunchedEffect(key) { list = try { Api.blocked() } catch (_: Exception) { emptyList() } }

    AlertDialog(
        modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
        onDismissRequest = onDismiss,
        containerColor = glassContainer(c.surface), titleContentColor = c.text, textContentColor = c.subtext,
        title = { Text(stringResource(R.string.fr_blocked)) },
        text = {
            val l = list
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (l == null) CircularProgressIndicator(color = c.cta)
                else if (l.isEmpty()) Text(stringResource(R.string.fr_blocked_none))
                else l.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvatarCircle(p.avatar, 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(p.name.ifBlank { "@" + p.username }, color = c.text, modifier = Modifier.weight(1f), maxLines = 1)
                        TextButton(onClick = {
                            scope.launch {
                                try { Api.unblockUser(p.id) } catch (e: Exception) { Toast.makeText(ctx, errorMessage(ctx, e), Toast.LENGTH_SHORT).show() }
                                key++
                            }
                        }) { Text(stringResource(R.string.fr_unblock), color = c.cta) }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.share_done_btn), color = c.subtext) } },
    )
}

/** Sits next to the app: when a friend's QR waits in [FriendInbox], asks and adds the friend. */
@Composable
fun FriendReceiver() {
    val code = FriendInbox.code
    if (code != null) androidx.compose.runtime.key(code) { FriendConfirmDialog(code) }
}

@Composable
private fun FriendConfirmDialog(code: String) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var who by remember { mutableStateOf<Lookup?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(code) {
        try { who = Api.lookupCode(code) } catch (e: Exception) { error = errorMessage(ctx, e) }
    }
    val w = who

    AlertDialog(
        modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
        onDismissRequest = { if (!busy) FriendInbox.code = null },
        containerColor = glassContainer(c.surface), titleContentColor = c.text, textContentColor = c.subtext,
        title = { Text(stringResource(R.string.fr_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (w != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvatarCircle(w.user.avatar, 48.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(w.user.name.ifBlank { "@" + w.user.username }, color = c.text, style = MaterialTheme.typography.titleMedium)
                            Text("@" + w.user.username, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    when (w.relation) {
                        "friend" -> Text(stringResource(R.string.fr_rel_friend), color = c.cta)
                        "self" -> Text(stringResource(R.string.fr_err_self))
                        "blocked" -> Text(stringResource(R.string.fr_rel_blocked))
                        else -> Text(stringResource(R.string.fr_confirm_body, w.user.name.ifBlank { "@" + w.user.username }))
                    }
                } else if (error == null) {
                    CircularProgressIndicator(color = c.cta)
                }
                error?.let { ErrorText(it) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = w != null && !busy && (w.relation == "none" || w.relation == "pending_in" || w.relation == "pending_out"),
                onClick = {
                    scope.launch {
                        busy = true
                        error = null
                        try {
                            Api.requestFriend(code = code)
                            Toast.makeText(ctx, R.string.fr_add_done, Toast.LENGTH_SHORT).show()
                            FriendInbox.version++
                            FriendInbox.code = null
                        } catch (e: Exception) {
                            error = errorMessage(ctx, e)
                            busy = false
                        }
                    }
                },
            ) { Text(stringResource(R.string.fr_confirm_yes)) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = { FriendInbox.code = null }) { Text(stringResource(R.string.cancel), color = c.subtext) }
        },
    )
}
