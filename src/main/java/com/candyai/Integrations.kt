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
import androidx.compose.material.icons.rounded.Event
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
 *  - "tasks": your task list: she reads it and adds, changes, completes or deletes tasks.
 * Changing or deleting something always waits for your OK on a card. The phone asks Google for a short-lived token each time
 * it needs one, and the app itself does the work: the server never gets the token and never sees your account.
 */
internal object Integrations {
    const val DOCS = "https://www.googleapis.com/auth/documents"
    const val SHEETS = "https://www.googleapis.com/auth/spreadsheets"
    const val SLIDES = "https://www.googleapis.com/auth/presentations"
    const val CALENDAR = "https://www.googleapis.com/auth/calendar.events"
    const val TASKS = "https://www.googleapis.com/auth/tasks"

    fun scopes(service: String): List<Scope> = when (service) {
        "calendar" -> listOf(Scope(CALENDAR))
        "tasks" -> listOf(Scope(TASKS))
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
        else -> Store.linkGoogle
    }

    fun setOn(service: String, on: Boolean) {
        when (service) {
            "calendar" -> Store.linkCalendar = on
            "tasks" -> Store.linkTasks = on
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

/** The "Connections" page of the settings. */
@Composable
internal fun LinksPage() {
    val c = LocalCandy.current
    var files by remember { mutableStateOf(Store.linkGoogle) }
    var calendar by remember { mutableStateOf(Store.linkCalendar) }
    var tasks by remember { mutableStateOf(Store.linkTasks) }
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
        }
        if (message.isNotEmpty()) Text(message, color = c.subtext, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 6.dp))
        Text(stringResource(R.string.link_privacy), color = c.subtext, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 6.dp))
    }

    if (files || calendar || tasks) {
        SettingsSection(stringResource(R.string.link_create_title)) {
            SettingsRows {
                if (files) {
                    SettingRow(
                        title = stringResource(R.string.link_create_google),
                        hint = stringResource(if (createGoogle) R.string.link_create_google_on else R.string.link_create_google_off),
                        onClick = { createGoogle = !createGoogle; Store.gCreateGoogle = createGoogle },
                        trailing = { Switch(checked = createGoogle, onCheckedChange = null) },
                    )
                    SettingDivider()
                }
                SettingRow(
                    title = stringResource(R.string.link_auto_create),
                    hint = stringResource(if (auto) R.string.link_auto_create_on else R.string.link_auto_create_off),
                    onClick = { auto = !auto; Store.gAutoCreate = auto },
                    trailing = { Switch(checked = auto, onCheckedChange = null) },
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
                trailing = { Switch(checked = phoneRead, onCheckedChange = null) },
            )
        }
    }
}
