package com.candyai

import android.app.Activity
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Phonelink
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * "Connections": apps Candy can work with through YOUR own account. Each service is asked for on its own, so connecting
 * Calendar does not need Docs and the other way round:
 *  - "files": Docs, Sheets and Slides: she reads them, edits them and makes new ones;
 *  - "calendar": your events: she reads them and adds, changes or deletes them;
 *  - "tasks": your task list: she reads it and adds, changes, completes or deletes tasks;
 *  - "forms": Google Forms: she makes forms and quizzes, adds questions, and reads the responses (she never deletes anything).
 * Changing or deleting something always waits for your OK on a card. The phone asks Google for a short-lived token each time
 * it needs one, and the app itself does the work: the server never gets the token and never sees your account.
 */
internal object Integrations {
    const val DOCS = "https://www.googleapis.com/auth/documents"
    const val SHEETS = "https://www.googleapis.com/auth/spreadsheets"
    const val SLIDES = "https://www.googleapis.com/auth/presentations"
    const val CALENDAR = "https://www.googleapis.com/auth/calendar.events"
    const val TASKS = "https://www.googleapis.com/auth/tasks"
    const val FORMS = "https://www.googleapis.com/auth/forms.body"
    const val FORMS_RESPONSES = "https://www.googleapis.com/auth/forms.responses.readonly"
    const val DRIVE_READ = "https://www.googleapis.com/auth/drive.readonly"
    const val DRIVE_FULL = "https://www.googleapis.com/auth/drive"
    const val MAIL_READ = "https://www.googleapis.com/auth/gmail.readonly"
    const val MAIL_FULL = "https://www.googleapis.com/auth/gmail.modify"   // read, draft, send, archive, trash; never deletes for good

    /** Drive and Gmail come in two levels: 1 = read only, 2 = read and change. The scopes follow the level. */
    fun levelOf(service: String): Int = when (service) {
        "drive" -> Store.linkDrive
        "gmail" -> Store.linkMail
        else -> 0
    }

    fun setLevel(service: String, level: Int) {
        when (service) {
            "drive" -> Store.linkDrive = level
            "gmail" -> Store.linkMail = level
        }
    }

    fun scopes(service: String, level: Int = levelOf(service)): List<Scope> = when (service) {
        "calendar" -> listOf(Scope(CALENDAR))
        "tasks" -> listOf(Scope(TASKS))
        "forms" -> listOf(Scope(FORMS), Scope(FORMS_RESPONSES))
        "drive" -> listOf(Scope(if (level >= 2) DRIVE_FULL else DRIVE_READ))
        "gmail" -> listOf(Scope(if (level >= 2) MAIL_FULL else MAIL_READ))
        else -> listOf(Scope(DOCS), Scope(SHEETS), Scope(SLIDES))
    }

    /**
     * A fresh Google access token for [service] without asking the person anything, or null when Google needs to ask first
     * (not connected yet, or the permission was taken away in the Google account).
     */
    suspend fun token(ctx: Context, service: String): String? = suspendCancellableCoroutine { cont ->
        val req = AuthorizationRequest.builder().setRequestedScopes(scopes(service)).build()
        Identity.getAuthorizationClient(ctx.applicationContext).authorize(req)
            .addOnSuccessListener { r -> if (cont.isActive) cont.resume(if (r.hasResolution()) null else r.accessToken) }
            .addOnFailureListener { if (cont.isActive) cont.resume(null) }
    }

    suspend fun googleToken(ctx: Context): String? = token(ctx, "files")

    fun isOn(service: String): Boolean = when (service) {
        "calendar" -> Store.linkCalendar
        "tasks" -> Store.linkTasks
        "forms" -> Store.linkForms
        else -> Store.linkGoogle
    }

    fun setOn(service: String, on: Boolean) {
        when (service) {
            "calendar" -> Store.linkCalendar = on
            "tasks" -> Store.linkTasks = on
            "forms" -> Store.linkForms = on
            else -> Store.linkGoogle = on
        }
    }
}

/** What the app tells the server with every message: which Google services are connected and how new files should be made. */
internal object GoogleLink {
    fun context(): JSONObject = JSONObject()
        .put("files", Store.linkGoogle)
        .put("cal", Store.linkCalendar)
        .put("tasks", Store.linkTasks)
        .put("forms", Store.linkForms)
        .put("drive", Store.linkDrive)
        .put("mail", Store.linkMail)
        .put("create", if (Store.gCreateGoogle) "google" else "artifact")
        .put("auto", Store.gAutoCreate)
}

/** One Google service on the "Connections" page: its own connect / disconnect button. */
@Composable
private fun GoogleServiceRow(
    service: String, title: Int, hintOff: Int, hintOn: Int, icon: ImageVector,
    on: Boolean, onChange: (Boolean) -> Unit, onMessage: (String) -> Unit,
) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    var busy by remember { mutableStateOf(false) }

    // Google asks the person once ("let Candy use ..."); the answer comes back here
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        busy = false
        if (res.resultCode == Activity.RESULT_OK) {
            try {
                val r = Identity.getAuthorizationClient(ctx).getAuthorizationResultFromIntent(res.data)
                if (r.accessToken != null) { Integrations.setOn(service, true); onChange(true); onMessage("") }
            } catch (_: Exception) {
                onMessage(ctx.getString(R.string.link_fail))
            }
        }
    }

    fun connect() {
        busy = true
        onMessage("")
        val req = AuthorizationRequest.builder().setRequestedScopes(Integrations.scopes(service)).build()
        Identity.getAuthorizationClient(ctx).authorize(req)
            .addOnSuccessListener { r ->
                val pi = r.pendingIntent
                if (r.hasResolution() && pi != null) {
                    consent.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                } else {
                    busy = false
                    if (r.accessToken != null) { Integrations.setOn(service, true); onChange(true) }
                }
            }
            .addOnFailureListener { busy = false; onMessage(ctx.getString(R.string.link_fail)) }
    }

    SettingRow(
        title = stringResource(title),
        hint = stringResource(if (on) hintOn else hintOff),
        leading = { Icon(icon, null, tint = c.cta, modifier = Modifier.size(28.dp)) },
        trailing = {
            if (busy) {
                CircularProgressIndicator(Modifier.size(22.dp), color = c.cta, strokeWidth = 2.dp)
            } else {
                TextButton(onClick = {
                    if (on) { Integrations.setOn(service, false); onChange(false); onMessage(ctx.getString(R.string.link_disconnected)) } else connect()
                }) {
                    Text(stringResource(if (on) R.string.link_disconnect else R.string.link_connect), color = c.userBubble)
                }
            }
        },
    )
}

/** Drive or Gmail on the "Connections" page: connect (read only), and a switch for the wider permission (change things). */
@Composable
private fun GoogleLevelRows(
    service: String, title: Int, hintOff: Int, hintRead: Int, hintManage: Int, manageTitle: Int, manageHint: Int,
    icon: ImageVector, level: Int, onLevel: (Int) -> Unit, onMessage: (String) -> Unit,
) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    var busy by remember { mutableStateOf(false) }
    var target by remember { mutableIntStateOf(1) }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        busy = false
        if (res.resultCode == Activity.RESULT_OK) {
            try {
                val r = Identity.getAuthorizationClient(ctx).getAuthorizationResultFromIntent(res.data)
                if (r.accessToken != null) { Integrations.setLevel(service, target); onLevel(target); onMessage("") }
            } catch (_: Exception) {
                onMessage(ctx.getString(R.string.link_fail))
            }
        }
    }

    fun request(wanted: Int) {
        busy = true
        target = wanted
        onMessage("")
        val req = AuthorizationRequest.builder().setRequestedScopes(Integrations.scopes(service, wanted)).build()
        Identity.getAuthorizationClient(ctx).authorize(req)
            .addOnSuccessListener { r ->
                val pi = r.pendingIntent
                if (r.hasResolution() && pi != null) {
                    consent.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                } else {
                    busy = false
                    if (r.accessToken != null) { Integrations.setLevel(service, wanted); onLevel(wanted) }
                }
            }
            .addOnFailureListener { busy = false; onMessage(ctx.getString(R.string.link_fail)) }
    }

    SettingRow(
        title = stringResource(title),
        hint = stringResource(when (level) { 0 -> hintOff; 1 -> hintRead; else -> hintManage }),
        leading = { Icon(icon, null, tint = c.cta, modifier = Modifier.size(28.dp)) },
        trailing = {
            if (busy) {
                CircularProgressIndicator(Modifier.size(22.dp), color = c.cta, strokeWidth = 2.dp)
            } else {
                TextButton(onClick = {
                    if (level >= 1) { Integrations.setLevel(service, 0); onLevel(0); onMessage(ctx.getString(R.string.link_disconnected)) } else request(1)
                }) {
                    Text(stringResource(if (level >= 1) R.string.link_disconnect else R.string.link_connect), color = c.userBubble)
                }
            }
        },
    )
    if (level >= 1) {
        SettingDivider()
        SettingRow(
            title = stringResource(manageTitle),
            hint = stringResource(manageHint),
            onClick = { if (!busy) { if (level >= 2) { Integrations.setLevel(service, 1); onLevel(1) } else request(2) } },
            trailing = { GradientSwitch(checked = level >= 2, onCheckedChange = null) },
        )
    }
}

/** The "Connections" page of the settings. */
@Composable
internal fun LinksPage() {
    val c = LocalCandy.current
    var files by remember { mutableStateOf(Store.linkGoogle) }
    var calendar by remember { mutableStateOf(Store.linkCalendar) }
    var tasks by remember { mutableStateOf(Store.linkTasks) }
    var forms by remember { mutableStateOf(Store.linkForms) }
    var drive by remember { mutableIntStateOf(Store.linkDrive) }
    var mail by remember { mutableIntStateOf(Store.linkMail) }
    var phoneRead by remember { mutableStateOf(Store.linkPhoneRead) }
    var createGoogle by remember { mutableStateOf(Store.gCreateGoogle) }
    var auto by remember { mutableStateOf(Store.gAutoCreate) }
    var openMode by remember { mutableIntStateOf(Store.gOpenMode) }
    var message by remember { mutableStateOf("") }

    Text(stringResource(R.string.link_intro), color = c.subtext, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 6.dp))

    SettingsSection(stringResource(R.string.link_apps)) {
        SettingsRows {
            GoogleServiceRow("files", R.string.link_google, R.string.link_google_hint, R.string.link_google_on, Icons.Rounded.Description, files, { files = it }, { message = it })
            SettingDivider()
            GoogleServiceRow("calendar", R.string.link_calendar, R.string.link_calendar_hint, R.string.link_calendar_on, Icons.Rounded.Event, calendar, { calendar = it }, { message = it })
            SettingDivider()
            GoogleServiceRow("tasks", R.string.link_tasks, R.string.link_tasks_hint, R.string.link_tasks_on, Icons.Rounded.Checklist, tasks, { tasks = it }, { message = it })
            SettingDivider()
            GoogleServiceRow("forms", R.string.link_forms, R.string.link_forms_hint, R.string.link_forms_on, Icons.Rounded.Checklist, forms, { forms = it }, { message = it })
            SettingDivider()
            GoogleLevelRows("drive", R.string.link_drive, R.string.link_drive_hint, R.string.link_drive_read_on, R.string.link_drive_manage_on, R.string.link_drive_manage, R.string.link_drive_manage_hint, Icons.Rounded.Folder, drive, { drive = it }, { message = it })
            SettingDivider()
            GoogleLevelRows("gmail", R.string.link_mail, R.string.link_mail_hint, R.string.link_mail_read_on, R.string.link_mail_manage_on, R.string.link_mail_manage, R.string.link_mail_manage_hint, Icons.Rounded.Email, mail, { mail = it }, { message = it })
        }
        Text(stringResource(R.string.link_private_note), color = c.subtext, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 6.dp))
        if (message.isNotEmpty()) Text(message, color = c.subtext, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 6.dp))
        Text(stringResource(R.string.link_privacy), color = c.subtext, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 6.dp))
    }

    ConnectorsSection()

    SettingsSection(stringResource(R.string.gh_section)) {
        SettingsRows { GitHubRow() }
        Text(stringResource(R.string.gh_privacy_note), color = c.subtext, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 6.dp))
    }

    if (files || calendar || tasks || forms || drive >= 2 || mail >= 2) {
        SettingsSection(stringResource(R.string.link_create_title)) {
            SettingsRows {
                if (files) {
                    SettingRow(
                        title = stringResource(R.string.link_create_google),
                        hint = stringResource(if (createGoogle) R.string.link_create_google_on else R.string.link_create_google_off),
                        onClick = { createGoogle = !createGoogle; Store.gCreateGoogle = createGoogle },
                        trailing = { GradientSwitch(checked = createGoogle, onCheckedChange = null) },
                    )
                    SettingDivider()
                }
                SettingRow(
                    title = stringResource(R.string.link_auto_create),
                    hint = stringResource(if (auto) R.string.link_auto_create_on else R.string.link_auto_create_off),
                    onClick = { auto = !auto; Store.gAutoCreate = auto },
                    trailing = { GradientSwitch(checked = auto, onCheckedChange = null) },
                )
            }
            if (files) {
                Text(stringResource(R.string.link_open_title), color = c.subtext, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 6.dp))
                SettingsRows {
                    for ((mode, label) in listOf(0 to R.string.link_open_auto, 1 to R.string.link_open_capsule, 2 to R.string.link_open_none)) {
                        SettingRow(
                            title = stringResource(label),
                            onClick = { openMode = mode; Store.gOpenMode = mode },
                            trailing = { RadioButton(selected = openMode == mode, onClick = null) },
                        )
                        if (mode != 2) SettingDivider()
                    }
                }
            }
        }
    }

    SettingsSection(stringResource(R.string.link_phone_title)) {
        SettingsRows {
            SettingRow(
                title = stringResource(R.string.link_phone_read),
                hint = stringResource(R.string.link_phone_read_hint),
                onClick = { phoneRead = !phoneRead; Store.linkPhoneRead = phoneRead },
                leading = { Icon(Icons.Rounded.Phonelink, null, tint = c.cta, modifier = Modifier.size(28.dp)) },
                trailing = { GradientSwitch(checked = phoneRead, onCheckedChange = null) },
            )
        }
    }
}
