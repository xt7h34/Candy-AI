package com.candyai

import android.app.Activity
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.rounded.Phonelink
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * "Connections": apps Candy can work with through YOUR own account: she reads your private Google Docs, Sheets and Slides and,
 * when you ask, edits them or makes new ones (each change waits for your OK on a card). The phone asks Google for a short-lived
 * token each time it needs one, and the app itself opens the file: the server never gets the token and never sees your account.
 */
internal object Integrations {
    // read AND edit: Candy reads your file, and edits or creates files only after you press "do it" on her card
    const val DOCS = "https://www.googleapis.com/auth/documents"
    const val SHEETS = "https://www.googleapis.com/auth/spreadsheets"
    const val SLIDES = "https://www.googleapis.com/auth/presentations"

    fun googleScopes(): List<Scope> = listOf(Scope(DOCS), Scope(SHEETS), Scope(SLIDES))

    /**
     * A fresh Google access token without asking the person anything, or null when Google needs to ask first
     * (not connected yet, or the permission was taken away in the Google account).
     */
    suspend fun googleToken(ctx: Context): String? = suspendCancellableCoroutine { cont ->
        val req = AuthorizationRequest.builder().setRequestedScopes(googleScopes()).build()
        Identity.getAuthorizationClient(ctx.applicationContext).authorize(req)
            .addOnSuccessListener { r ->
                if (cont.isActive) cont.resume(if (r.hasResolution()) null else r.accessToken)
            }
            .addOnFailureListener { if (cont.isActive) cont.resume(null) }
    }
}

/** The "Connections" page of the settings. */
@Composable
internal fun LinksPage() {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    var google by remember { mutableStateOf(Store.linkGoogle) }
    var phoneRead by remember { mutableStateOf(Store.linkPhoneRead) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    // Google asks the person once ("let Candy read your Docs, Sheets and Slides"); the answer comes back here
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        busy = false
        if (res.resultCode == Activity.RESULT_OK) {
            try {
                val r = Identity.getAuthorizationClient(ctx).getAuthorizationResultFromIntent(res.data)
                if (r.accessToken != null) { Store.linkGoogle = true; google = true; message = "" }
            } catch (_: Exception) {
                message = ctx.getString(R.string.link_fail)
            }
        }
    }

    fun connectGoogle() {
        busy = true
        message = ""
        val req = AuthorizationRequest.builder().setRequestedScopes(Integrations.googleScopes()).build()
        Identity.getAuthorizationClient(ctx).authorize(req)
            .addOnSuccessListener { r ->
                val pi = r.pendingIntent
                if (r.hasResolution() && pi != null) {
                    consent.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                } else {
                    busy = false
                    if (r.accessToken != null) { Store.linkGoogle = true; google = true }
                }
            }
            .addOnFailureListener { busy = false; message = ctx.getString(R.string.link_fail) }
    }

    fun disconnectGoogle() {
        Store.linkGoogle = false
        google = false
        message = ctx.getString(R.string.link_disconnected)
    }

    Text(stringResource(R.string.link_intro), color = c.subtext, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 6.dp))

    SettingsSection(stringResource(R.string.link_apps)) {
        SettingsRows {
            SettingRow(
                title = stringResource(R.string.link_google),
                hint = stringResource(if (google) R.string.link_google_on else R.string.link_google_hint),
                leading = { Icon(Icons.Rounded.Description, null, tint = c.cta, modifier = Modifier.size(28.dp)) },
                trailing = {
                    if (busy) {
                        CircularProgressIndicator(Modifier.size(22.dp), color = c.cta, strokeWidth = 2.dp)
                    } else {
                        TextButton(onClick = { if (google) disconnectGoogle() else connectGoogle() }) {
                            Text(stringResource(if (google) R.string.link_disconnect else R.string.link_connect), color = c.userBubble)
                        }
                    }
                },
            )
        }
        if (message.isNotEmpty()) Text(message, color = c.subtext, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 6.dp))
        Text(stringResource(R.string.link_privacy), color = c.subtext, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 6.dp))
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
