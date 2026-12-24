package com.candyai

import android.content.Context
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The login of this phone ended (signed out, the account was deleted, or the server ended the session):
 * MainActivity watches [ended] and goes back to the login screen.
 */
object Session {
    var ended by mutableStateOf(false)

    fun expire() {
        wipeLocal()
        Store.clearSession()
        ended = true
    }

    /** What this phone keeps about the person's data: alarms, the geofence, the home widget, favourites and the saved alternatives. */
    private fun wipeLocal() {
        val app = Store.context()
        try { Reminders.sync(app, emptyList()) } catch (_: Exception) { }
        try { HomeGeo.sync(app, emptyList()) } catch (_: Exception) { }
        try { SugarWidget.save(app, emptyList()) } catch (_: Exception) { }
        for (f in listOf("candy_favs", "candy_alts")) {
            try { app.getSharedPreferences(f, Context.MODE_PRIVATE).edit().clear().apply() } catch (_: Exception) { }
        }
        try { Favs.load() } catch (_: Exception) { }
        try { StatusPrefs.clearAll() } catch (_: Exception) { }
    }
}

/** The pictures to pick from. The server stores only the number (0 to 11), so keep this list at twelve. */
private val AVATARS = listOf("🍬", "🍭", "🧁", "🍩", "🍪", "🍓", "🍒", "🍉", "🌸", "🦋", "🐻", "🐱")

@Composable
internal fun AvatarCircle(avatar: Int, size: Dp, modifier: Modifier = Modifier) {
    val c = LocalCandy.current
    Box(
        modifier.size(size).clip(CircleShape).background(c.soft).border(1.dp, c.border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(AVATARS[avatar.coerceIn(0, AVATARS.lastIndex)], fontSize = (size.value * 0.5f).sp)
    }
}

private enum class UserCheck { Idle, Checking, Free, Taken, Invalid }

private val NAME_OK = Regex("^[\\p{L}\\p{N}][\\p{L}\\p{N}\\p{M} .'_-]{0,39}$")
private val USER_OK = Regex("^[a-z][a-z0-9_.]{2,19}$")

/** What the person is typing in the profile form, before it is saved. */
private class ProfileDraft(p: Profile) {
    var name by mutableStateOf(p.name)
    var gender by mutableStateOf(p.gender)
    var avatar by mutableStateOf(p.avatar)
    var username by mutableStateOf(p.username)
    var check by mutableStateOf(UserCheck.Idle)

    fun nameValid() = name.isBlank() || NAME_OK.matches(name.trim())
    fun usernameClean() = username.trim().removePrefix("@").lowercase()

    fun changed(p: Profile, canUsername: Boolean) =
        name.trim() != p.name || gender != p.gender || avatar != p.avatar || (canUsername && usernameClean() != p.username)

    fun canSave(p: Profile, canUsername: Boolean): Boolean {
        if (!nameValid() || !changed(p, canUsername)) return false
        if (canUsername) {
            val u = usernameClean()
            if (u != p.username && (u.isEmpty() || check == UserCheck.Checking || check == UserCheck.Taken || check == UserCheck.Invalid)) return false
        }
        return true
    }
}

private suspend fun saveDraft(d: ProfileDraft, p: Profile, canUsername: Boolean): Profile {
    val name = d.name.trim()
    val user = d.usernameClean()
    return Api.updateMe(
        name = if (name != p.name) name else null,
        gender = if (d.gender != p.gender) d.gender else null,
        avatar = if (d.avatar != p.avatar) d.avatar else null,
        username = if (canUsername && user.isNotEmpty() && user != p.username) user else null,
    )
}

private fun relTime(ts: Long): String =
    DateUtils.getRelativeTimeSpanString(ts, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()

/** The fields: picture, name, gender and (for a Google account) the username with a live "is it free" check. */
@Composable
private fun ProfileForm(draft: ProfileDraft, original: Profile, canUsername: Boolean) {
    val c = LocalCandy.current
    val fieldColors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.cta, unfocusedBorderColor = c.border, cursorColor = c.cta)
    val fieldStyle = TextStyle(textDirection = TextDirection.Content, color = c.text, fontSize = 15.sp)

    // asks the server whether the username is free, a moment after the person stops typing
    LaunchedEffect(draft.username) {
        val u = draft.usernameClean()
        if (!canUsername || u.isEmpty() || u == original.username) {
            draft.check = UserCheck.Idle
            return@LaunchedEffect
        }
        if (!USER_OK.matches(u) || u.endsWith(".") || u.endsWith("_")) {
            draft.check = UserCheck.Invalid
            return@LaunchedEffect
        }
        draft.check = UserCheck.Checking
        delay(450)
        draft.check = try {
            when (Api.usernameFree(u)) {
                null -> UserCheck.Free
                "taken" -> UserCheck.Taken
                else -> UserCheck.Invalid
            }
        } catch (_: Exception) {
            UserCheck.Idle
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.acc_avatar), color = c.subtext, style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (i in AVATARS.indices) {
                val sel = draft.avatar == i
                Box(
                    Modifier.size(52.dp).clip(CircleShape)
                        .border(if (sel) 2.5.dp else 1.dp, if (sel) c.cta else c.border, CircleShape)
                        .clickable { draft.avatar = i },
                    contentAlignment = Alignment.Center,
                ) { AvatarCircle(i, 40.dp) }
            }
        }

        OutlinedTextField(
            value = draft.name, onValueChange = { draft.name = it.take(40) }, singleLine = true,
            isError = !draft.nameValid(),
            label = { Text(stringResource(R.string.acc_name), color = c.subtext) },
            textStyle = fieldStyle, colors = fieldColors, shape = RoundedCornerShape(14.dp), modifier = (Modifier.fillMaxWidth()).glassDialog(RoundedCornerShape(14.dp)),
        )
        if (!draft.nameValid()) {
            Text(stringResource(R.string.acc_err_name), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Text(stringResource(R.string.acc_gender), color = c.subtext, style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChipPill(stringResource(R.string.acc_gender_m), draft.gender == "m", { draft.gender = "m" })
            ChipPill(stringResource(R.string.acc_gender_f), draft.gender == "f", { draft.gender = "f" })
            ChipPill(stringResource(R.string.acc_gender_n), draft.gender == "n", { draft.gender = "n" })
        }
        Text(stringResource(R.string.acc_gender_hint), color = c.subtext, style = MaterialTheme.typography.bodySmall)

        if (canUsername) {
            val locked = original.usernameNextChangeAt > System.currentTimeMillis()
            OutlinedTextField(
                value = draft.username,
                onValueChange = { v ->
                    draft.username = v.lowercase().filter { ch -> ch in 'a'..'z' || ch in '0'..'9' || ch == '_' || ch == '.' }.take(20)
                },
                singleLine = true, enabled = !locked,
                prefix = { Text("@", color = c.subtext) },
                label = { Text(stringResource(R.string.acc_username), color = c.subtext) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Ascii),
                textStyle = fieldStyle.copy(textDirection = TextDirection.Ltr),
                colors = fieldColors, shape = RoundedCornerShape(14.dp), modifier = (Modifier.fillMaxWidth()).glassDialog(RoundedCornerShape(14.dp)),
            )
            val status: Pair<String, Boolean>? = when {
                locked -> stringResource(
                    R.string.acc_user_cooldown,
                    java.text.DateFormat.getDateInstance().format(java.util.Date(original.usernameNextChangeAt)),
                ) to false
                draft.check == UserCheck.Checking -> stringResource(R.string.acc_user_checking) to false
                draft.check == UserCheck.Free -> stringResource(R.string.acc_user_free) to false
                draft.check == UserCheck.Taken -> stringResource(R.string.acc_user_taken) to true
                draft.check == UserCheck.Invalid -> stringResource(R.string.acc_user_invalid) to true
                else -> null
            }
            Text(
                status?.first ?: stringResource(R.string.acc_username_hint),
                color = if (status?.second == true) MaterialTheme.colorScheme.error else c.subtext,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** "My account": who is signed in, the profile, linking Google (guests), the devices, signing out and deleting the account. */
@Composable
fun AccountScreen(onBack: () -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    var me by remember { mutableStateOf<Profile?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    var tries by remember { mutableIntStateOf(0) }
    LaunchedEffect(tries) {
        failed = null
        try { me = Api.me() } catch (e: Exception) { failed = errorMessage(ctx, e) }
    }

    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(stringResource(R.string.acc_title), onBack)
        val p = me
        val f = failed
        when {
            p != null -> AccountBody(p, onProfile = { me = it })
            f != null -> Box(Modifier.padding(16.dp)) { ErrorText(f, onRetry = { tries++ }) }
            else -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.cta) }
        }
    }
}

@Composable
private fun AccountBody(p: Profile, onProfile: (Profile) -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val google = p.kind == "google"
    val draft = remember(p) { ProfileDraft(p) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(false) }
    var linkBusy by remember { mutableStateOf(false) }
    var linkError by remember { mutableStateOf<String?>(null) }
    var devices by remember { mutableStateOf<List<DeviceItem>?>(null) }
    var devicesKey by remember { mutableIntStateOf(0) }
    var confirmLogout by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(google, devicesKey) {
        if (google) devices = try { Api.devices() } catch (_: Exception) { emptyList() }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()
            .padding(horizontal = CandyDims.screenPad, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // who is signed in
        SettingsRows {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                AvatarCircle(draft.avatar, 64.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        p.name.ifBlank { stringResource(R.string.acc_no_name) },
                        color = c.text,
                        style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Content),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (p.username.isNotBlank()) {
                        Text("@" + p.username, color = c.subtext, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr))
                    }
                    Text(
                        if (google) stringResource(R.string.acc_kind_google) + (if (p.email.isNotBlank()) "  •  " + p.email else "")
                        else stringResource(R.string.acc_kind_guest),
                        color = c.subtext, style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // name, gender, picture, username
        SettingsSection(stringResource(R.string.acc_profile)) {
            SettingsRows {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    ProfileForm(draft, p, google)
                    saveError?.let { ErrorText(it) }
                    GlassButton(
                        enabled = !saving && draft.canSave(p, google),
                        onClick = {
                            scope.launch {
                                saving = true
                                saveError = null
                                saved = false
                                try {
                                    val np = saveDraft(draft, p, google)
                                    saved = true
                                    onProfile(np)
                                } catch (e: Exception) {
                                    saveError = errorMessage(ctx, e)
                                } finally {
                                    saving = false
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(if (saved && !draft.changed(p, google)) R.string.acc_saved else R.string.acc_save))
                    }
                }
            }
        }

        // a guest: keep the chats on a Google account
        if (!google) {
            SettingsSection(stringResource(R.string.acc_link_title)) {
                SettingsRows {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.acc_link_body), color = c.subtext, style = MaterialTheme.typography.bodyMedium)
                        linkError?.let { ErrorText(it) }
                        GlassButton(
                            enabled = !linkBusy,
                            onClick = {
                                scope.launch {
                                    linkBusy = true
                                    linkError = null
                                    try {
                                        Api.googleLogin(GoogleAuth.idToken(ctx))
                                        onProfile(Api.me())
                                    } catch (e: GoogleCancelled) {
                                        // closed the Google sheet: nothing to say
                                    } catch (e: Exception) {
                                        linkError = if (e is ApiException || e is IOException) errorMessage(ctx, e)
                                        else ctx.getString(R.string.login_google_fail)
                                    } finally {
                                        linkBusy = false
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.acc_link_btn)) }
                    }
                }
            }
        }

        // the phones signed in to this account
        if (google) {
            SettingsSection(stringResource(R.string.acc_devices)) {
                SettingsRows {
                    val list = devices
                    if (list == null) {
                        Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.cta) }
                    } else {
                        list.forEachIndexed { i, d ->
                            if (i > 0) SettingDivider()
                            SettingRow(
                                title = d.label.ifBlank { stringResource(R.string.acc_device_unknown) } +
                                    (if (d.current) "  •  " + stringResource(R.string.acc_device_this) else ""),
                                hint = stringResource(R.string.acc_device_seen, relTime(d.lastSeenAt)),
                                trailing = if (d.current) null else ({
                                    TextButton(onClick = {
                                        scope.launch {
                                            try { Api.revokeDevice(d.id) } catch (_: Exception) { }
                                            devicesKey++
                                        }
                                    }) { Text(stringResource(R.string.acc_device_remove), color = MaterialTheme.colorScheme.error) }
                                }),
                            )
                        }
                        if (list.size > 1) {
                            SettingDivider()
                            SettingRow(
                                stringResource(R.string.acc_device_others),
                                onClick = {
                                    scope.launch {
                                        try { Api.revokeOtherDevices() } catch (_: Exception) { }
                                        devicesKey++
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        // your data, as a file
        var exporting by remember { mutableStateOf(false) }
        var exportError by remember { mutableStateOf<String?>(null) }
        SettingsRows {
            SettingRow(
                stringResource(R.string.acc_export), stringResource(R.string.acc_export_hint),
                onClick = {
                    Seen.mark("export")
                    if (!exporting) scope.launch {
                        exporting = true; exportError = null
                        try { DataExport.share(ctx, Api.exportData()) } catch (e: Exception) { exportError = errorMessage(ctx, e) }
                        exporting = false
                    }
                },
                trailing = { Row(verticalAlignment = Alignment.CenterVertically) { NewTag("export"); if (exporting) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) } },
            )
        }
        exportError?.let { ErrorText(it) }

        // signing out and deleting
        SettingsRows {
            if (google) {
                SettingRow(stringResource(R.string.acc_logout), onClick = { confirmLogout = true })
                SettingDivider()
            }
            SettingRow(stringResource(R.string.acc_delete), stringResource(R.string.acc_delete_hint), onClick = { confirmDelete = true })
        }
        Spacer(Modifier.size(24.dp))
    }

    if (confirmLogout) {
        AlertDialog(
            modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
            onDismissRequest = { confirmLogout = false },
            containerColor = glassContainer(c.surface), titleContentColor = c.text, textContentColor = c.subtext,
            title = { Text(stringResource(R.string.acc_logout_title)) },
            text = { Text(stringResource(R.string.acc_logout_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    scope.launch {
                        Api.logout()
                        Session.expire()
                    }
                }) { Text(stringResource(R.string.acc_logout), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text(stringResource(R.string.cancel), color = c.subtext) } },
        )
    }

    if (confirmDelete) {
        val word = stringResource(R.string.acc_delete_word)
        AlertDialog(
            modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
            onDismissRequest = { if (!deleting) { confirmDelete = false; typed = ""; deleteError = null } },
            containerColor = glassContainer(c.surface), titleContentColor = c.text, textContentColor = c.subtext,
            title = { Text(stringResource(R.string.acc_delete_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.acc_delete_body))
                    OutlinedTextField(
                        value = typed, onValueChange = { typed = it.take(20) }, singleLine = true,
                        placeholder = { Text(word, color = c.subtext) },
                        textStyle = TextStyle(textDirection = TextDirection.Content, color = c.text, fontSize = 15.sp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.cta, unfocusedBorderColor = c.border, cursorColor = c.cta),
                        shape = RoundedCornerShape(14.dp), modifier = (Modifier.fillMaxWidth()).glassDialog(RoundedCornerShape(14.dp)),
                    )
                    deleteError?.let { ErrorText(it) }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !deleting && typed.trim().equals(word, ignoreCase = true),
                    onClick = {
                        scope.launch {
                            deleting = true
                            deleteError = null
                            try {
                                Api.deleteAccount()
                                Session.expire()
                            } catch (e: Exception) {
                                deleteError = errorMessage(ctx, e)
                                deleting = false
                            }
                        }
                    },
                ) { Text(stringResource(R.string.acc_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(enabled = !deleting, onClick = { confirmDelete = false; typed = ""; deleteError = null }) {
                    Text(stringResource(R.string.cancel), color = c.subtext)
                }
            },
        )
    }
}

/**
 * Sits next to the app once someone is signed in: syncs who it is with the server (so Google or guest is right even
 * after an update), and the first time asks for a name and gender so Candy can talk to the person properly.
 */
@Composable
fun ProfileGate() {
    var setup by remember { mutableStateOf<Profile?>(null) }
    LaunchedEffect(Unit) {
        try {
            val p = Api.me()
            if (!Store.profileAsked) {
                if (p.needsProfile) setup = p else Store.profileAsked = true
            }
        } catch (_: Exception) {
            // no network now: it is tried again the next time the app opens
        }
    }
    val p = setup
    if (p != null) {
        Box(Modifier.fillMaxSize().screenBg()) { ProfileSetupScreen(p) { setup = null } }
    }
}

@Composable
private fun ProfileSetupScreen(p: Profile, onDone: () -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val google = p.kind == "google"
    val draft = remember { ProfileDraft(p) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun later() {
        Store.profileAsked = true
        onDone()
    }
    BackHandler { later() }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(stringResource(R.string.acc_setup_title), color = c.text, style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.acc_setup_body), color = c.subtext, style = MaterialTheme.typography.bodyMedium)
        SettingsRows {
            Column(Modifier.padding(16.dp)) { ProfileForm(draft, p, google) }
        }
        error?.let { ErrorText(it) }
        GlassButton(
            enabled = !saving && draft.name.isNotBlank() && draft.gender.isNotEmpty() && draft.canSave(p, google),
            onClick = {
                scope.launch {
                    saving = true
                    error = null
                    try {
                        saveDraft(draft, p, google)
                        Store.profileAsked = true
                        onDone()
                    } catch (e: Exception) {
                        error = errorMessage(ctx, e)
                    } finally {
                        saving = false
                    }
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) { Text(stringResource(R.string.acc_setup_go), style = MaterialTheme.typography.titleMedium) }
        TextButton(onClick = { later() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.acc_setup_later), color = c.subtext)
        }
    }
}
