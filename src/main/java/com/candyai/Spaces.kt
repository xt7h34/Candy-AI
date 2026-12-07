package com.candyai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private fun roleLabel(role: String): Int = if (role == "editor") R.string.sp_role_editor else R.string.sp_role_viewer

@Composable
private fun PersonLine(card: PersonCard, sub: String?, trailing: @Composable () -> Unit = {}) {
    val c = LocalCandy.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        AvatarCircle(card.avatar, 38.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                card.name.ifBlank { "@" + card.username }, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
            )
            if (sub != null) Text(sub, color = c.subtext, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

/**
 * The people in a shared project or notebook. [kind] is "projects" or "notebooks".
 * The owner invites friends (as an editor or a viewer), changes roles and removes people; everyone else can leave.
 */
@Composable
fun SpaceMembersDialog(kind: String, id: String, onDismiss: () -> Unit, onChanged: () -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<SpaceInfo?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var key by remember { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf(false) }
    var friends by remember { mutableStateOf<List<Friend>?>(null) }
    var pickRole by remember { mutableStateOf("editor") }

    LaunchedEffect(key) {
        try { info = Api.spaceInfo(kind, id) } catch (e: Exception) { error = errorMessage(ctx, e) }
    }
    LaunchedEffect(picking) {
        if (picking && friends == null) {
            try { friends = Api.friends().friends } catch (e: Exception) { error = errorMessage(ctx, e); friends = emptyList() }
        }
    }

    fun go(block: suspend () -> Unit) {
        scope.launch {
            busy = true
            error = null
            try { block() } catch (e: Exception) { error = errorMessage(ctx, e) } finally { busy = false }
        }
    }

    val i = info
    val isOwner = i?.myRole == "owner"

    AlertDialog(
        modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = glassContainer(c.surface), titleContentColor = c.text, textContentColor = c.subtext,
        title = { Text(stringResource(if (picking) R.string.sp_pick_title else R.string.sp_members)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (picking && i != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChipPill(stringResource(R.string.sp_role_editor), pickRole == "editor", { pickRole = "editor" })
                        ChipPill(stringResource(R.string.sp_role_viewer), pickRole == "viewer", { pickRole = "viewer" })
                    }
                    Text(
                        stringResource(if (pickRole == "editor") R.string.sp_role_editor_hint else R.string.sp_role_viewer_hint),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    val taken = (i.members.map { it.card.id } + i.invites.map { it.card.id } + i.owner.id).toSet()
                    val list = friends?.filter { it.card.id !in taken }
                    when {
                        list == null -> CircularProgressIndicator(color = c.cta)
                        list.isEmpty() -> Text(stringResource(R.string.sp_pick_none))
                        else -> list.forEach { f ->
                            Box(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = !busy) {
                                    go {
                                        Api.inviteToSpace(kind, id, f.card.id, pickRole)
                                        picking = false
                                        key++
                                        onChanged()
                                    }
                                },
                                contentAlignment = Alignment.CenterStart,
                            ) { PersonLine(f.card, "@" + f.card.username) }
                        }
                    }
                } else if (i == null) {
                    if (error == null) CircularProgressIndicator(color = c.cta)
                } else {
                    if (isOwner) {
                        Text(
                            stringResource(if (kind == "projects") R.string.sp_share_note_project else R.string.sp_share_note_notebook),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    PersonLine(i.owner, stringResource(R.string.sp_owner))
                    i.members.forEach { m ->
                        PersonLine(m.card, "@" + m.card.username) {
                            if (isOwner) {
                                TextButton(
                                    enabled = !busy,
                                    onClick = { go { Api.setSpaceRole(kind, id, m.card.id, if (m.role == "editor") "viewer" else "editor"); key++; onChanged() } },
                                ) { Text(stringResource(roleLabel(m.role)), color = c.cta) }
                                IconButton(
                                    enabled = !busy,
                                    onClick = { go { Api.removeSpaceMember(kind, id, m.card.id); key++; onChanged() } },
                                    modifier = Modifier.size(36.dp),
                                ) { Icon(Icons.Rounded.Close, stringResource(R.string.sp_remove), tint = c.subtext, modifier = Modifier.size(18.dp)) }
                            } else {
                                Text(stringResource(roleLabel(m.role)), color = c.subtext, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    i.invites.forEach { inv ->
                        PersonLine(inv.card, stringResource(R.string.sp_pending) + " • " + stringResource(roleLabel(inv.role))) {
                            IconButton(
                                enabled = !busy,
                                onClick = { go { Api.cancelSpaceInvite(kind, id, inv.id); key++; onChanged() } },
                                modifier = Modifier.size(36.dp),
                            ) { Icon(Icons.Rounded.Close, stringResource(R.string.sp_cancel_invite), tint = c.subtext, modifier = Modifier.size(18.dp)) }
                        }
                    }
                }
                if (!picking && i != null) CandyModeSection(i.candyMode, isOwner, busy) { mode -> go { Api.spaceSetCandyMode(kind, id, mode); key++ } }
                error?.let { ErrorText(it) }
            }
        },
        confirmButton = {
            if (picking) {
                TextButton(onClick = { picking = false }) { Text(stringResource(R.string.cancel), color = c.subtext) }
            } else if (isOwner) {
                TextButton(enabled = !busy, onClick = { picking = true }) { Text(stringResource(R.string.sp_invite)) }
            } else if (i != null) {
                TextButton(
                    enabled = !busy,
                    onClick = { go { Api.removeSpaceMember(kind, id, i.me); onChanged(); onDismiss() } },
                ) { Text(stringResource(R.string.sp_leave), color = MaterialTheme.colorScheme.error) }
            }
        },
        dismissButton = {
            if (!picking) TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.share_done_btn), color = c.subtext) }
        },
    )
}

/** Invitations to someone's project or notebook, with accept and decline. */
@Composable
fun SpaceInvitesSection(invites: List<IncomingInvite>, onAnswer: (IncomingInvite, Boolean) -> Unit) {
    if (invites.isEmpty()) return
    val c = LocalCandy.current
    SettingsSection(stringResource(R.string.sp_invites_title)) {
        SettingsRows {
            invites.forEachIndexed { idx, inv ->
                if (idx > 0) SettingDivider()
                SettingRow(
                    title = inv.name,
                    hint = stringResource(
                        R.string.sp_invite_from,
                        inv.from.name.ifBlank { "@" + inv.from.username },
                        stringResource(if (inv.kind == "notebook") R.string.sp_kind_notebook else R.string.sp_kind_project),
                        stringResource(roleLabel(inv.role)),
                    ),
                    leading = { AvatarCircle(inv.from.avatar, 40.dp) },
                    trailing = {
                        Row {
                            TextButton(onClick = { onAnswer(inv, true) }) { Text(stringResource(R.string.fr_accept), color = c.cta) }
                            TextButton(onClick = { onAnswer(inv, false) }) { Text(stringResource(R.string.fr_decline), color = c.subtext) }
                        }
                    },
                )
            }
        }
    }
}
