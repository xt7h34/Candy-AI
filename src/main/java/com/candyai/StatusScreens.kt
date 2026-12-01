package com.candyai

import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** "My status": a manual status, the automatic one (and its rules), and who is allowed to see it. */
@Composable
fun StatusScreen(onBack: () -> Unit, onRules: () -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val gender = Store.profileGender
    var my by remember { mutableStateOf<MyStatus?>(null) }
    var social by remember { mutableStateOf<SocialSettings?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var dur by remember { mutableIntStateOf(60) }               // minutes; 0 = until cleared
    var custom by remember { mutableStateOf("") }
    var autoOn by remember { mutableStateOf(StatusPrefs.autoOn) }
    var defMode by remember { mutableStateOf(StatusPrefs.defaultMode) }
    var svcOn by remember { mutableStateOf(CandyAgentService.enabled(ctx)) }

    LaunchedEffect(Unit) {
        try {
            my = Api.myStatus()
            social = Api.social()
        } catch (e: Exception) {
            error = errorMessage(ctx, e)
        }
    }
    // coming back from the accessibility settings
    LaunchedEffect(Unit) {
        while (true) {
            svcOn = CandyAgentService.enabled(ctx)
            delay(1500)
        }
    }

    fun go(block: suspend () -> Unit) {
        scope.launch {
            busy = true
            error = null
            try { block() } catch (e: Exception) { error = errorMessage(ctx, e) } finally { busy = false }
        }
    }

    fun nowText(): String {
        val e = my?.effective ?: return ctx.getString(R.string.st_none)
        return StatusText.label(ctx, e.kind, e.text, gender)
    }

    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(stringResource(R.string.st_title), onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()
                .padding(horizontal = CandyDims.screenPad, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            error?.let { ErrorText(it) }

            // ── right now ──
            SettingsSection(stringResource(R.string.st_now)) {
                SettingsRows {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (my == null && error == null) CircularProgressIndicator(color = c.cta)
                        else Text(nowText(), color = c.text, style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content))

                        Text(stringResource(R.string.st_manual), color = c.subtext, style = MaterialTheme.typography.labelLarge)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (k in listOf("busy", "study", "sleep", "work", "free")) {
                                val sel = my?.manual?.kind == k
                                ChipPill(StatusText.label(ctx, k, "", gender), sel, { go { my = Api.setStatus(k, "", "manual", dur) } })
                            }
                        }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChipPill(stringResource(R.string.st_dur_1h), dur == 60, { dur = 60 })
                            ChipPill(stringResource(R.string.st_dur_4h), dur == 240, { dur = 240 })
                            ChipPill(stringResource(R.string.st_dur_never), dur == 0, { dur = 0 })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = custom, onValueChange = { custom = it.take(60) }, singleLine = true,
                                placeholder = { Text(stringResource(R.string.st_custom_hint), color = c.subtext, fontSize = 13.sp) },
                                textStyle = TextStyle(textDirection = TextDirection.Content, color = c.text, fontSize = 15.sp),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.cta, unfocusedBorderColor = c.border, cursorColor = c.cta),
                                shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                enabled = !busy && custom.isNotBlank(),
                                onClick = { go { my = Api.setStatus("custom", custom.trim(), "manual", dur); custom = "" } },
                            ) { Text(stringResource(R.string.st_custom_set), color = c.cta) }
                        }
                        if (my?.manual != null) {
                            TextButton(enabled = !busy, onClick = { go { my = Api.clearStatus("manual") } }) {
                                Text(stringResource(R.string.st_clear), color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            // ── automatic ──
            SettingsSection(stringResource(R.string.st_auto)) {
                SettingsRows {
                    SettingRow(
                        title = stringResource(R.string.st_auto_switch),
                        hint = stringResource(R.string.st_auto_body),
                        onClick = {
                            autoOn = !autoOn
                            StatusPrefs.autoOn = autoOn
                            if (!autoOn) StatusTracker.stop()
                        },
                        trailing = { Switch(checked = autoOn, onCheckedChange = null) },
                    )
                    if (autoOn && !svcOn) {
                        SettingDivider()
                        SettingRow(
                            title = stringResource(R.string.st_auto_need),
                            trailing = {
                                TextButton(onClick = {
                                    ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }) { Text(stringResource(R.string.st_auto_open), color = c.cta) }
                            },
                        )
                    }
                    if (autoOn) {
                        SettingDivider()
                        SettingRow(
                            title = stringResource(R.string.st_default),
                            below = {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    ChipPill(stringResource(R.string.st_default_hide), defMode == "hide", { defMode = "hide"; StatusPrefs.defaultMode = "hide" })
                                    ChipPill(stringResource(R.string.st_default_cat), defMode == "cat", { defMode = "cat"; StatusPrefs.defaultMode = "cat" })
                                }
                            },
                        )
                        SettingDivider()
                        SettingRow(stringResource(R.string.st_rules), stringResource(R.string.st_rules_hint), onClick = onRules)
                    }
                }
            }

            // ── who sees it ──
            SettingsSection(stringResource(R.string.st_who)) {
                SettingsRows {
                    val s = social
                    SettingRow(
                        title = stringResource(R.string.st_who),
                        below = {
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                for ((k, label) in listOf(
                                    "all" to R.string.st_who_all, "selected" to R.string.st_who_selected, "none" to R.string.st_who_none,
                                )) {
                                    ChipPill(stringResource(label), s?.statusShare == k, { go { social = Api.updateSocial(statusShare = k) } })
                                }
                            }
                            if (s?.statusShare == "selected") {
                                Text(
                                    stringResource(R.string.st_who_selected_hint), color = c.subtext, style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp),
                                )
                            }
                        },
                    )
                    SettingDivider()
                    SettingRow(
                        title = stringResource(R.string.st_discover),
                        onClick = { if (s != null) go { social = Api.updateSocial(discoverable = !s.discoverable) } },
                        trailing = { Switch(checked = s?.discoverable ?: true, onCheckedChange = null) },
                    )
                }
            }
            Spacer(Modifier.size(24.dp))
        }
    }
}

private class AppEntry(val pkg: String, val label: String)

private fun loadApps(pm: PackageManager, own: String): List<AppEntry> {
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(i, 0)
        .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
        .filter { it.pkg != own }
        .distinctBy { it.pkg }
        .sortedBy { it.label.lowercase() }
}

/** "App rules": for each installed app, what friends see when it is in front (its name, its category, your own words, or nothing). */
@Composable
fun AppRulesScreen(onBack: () -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val pm = ctx.packageManager
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<AppEntry?>(null) }
    var version by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) { apps = withContext(Dispatchers.Default) { loadApps(pm, ctx.packageName) } }

    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(stringResource(R.string.st_rules_title), onBack)
        OutlinedTextField(
            value = query, onValueChange = { query = it.take(40) }, singleLine = true,
            placeholder = { Text(stringResource(R.string.st_rules_search), color = c.subtext, fontSize = 13.sp) },
            textStyle = TextStyle(textDirection = TextDirection.Content, color = c.text, fontSize = 15.sp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.cta, unfocusedBorderColor = c.border, cursorColor = c.cta),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = CandyDims.screenPad, vertical = 8.dp),
        )
        val all = apps
        if (all == null) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.cta) }
        } else {
            val shown = remember(all, query) { if (query.isBlank()) all else all.filter { it.label.contains(query.trim(), ignoreCase = true) } }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = CandyDims.screenPad, vertical = 4.dp)) {
                items(shown, key = { it.pkg }) { app ->
                    val icon = remember(app.pkg) {
                        try { pm.getApplicationIcon(app.pkg).toBitmap(96, 96).asImageBitmap() } catch (_: Exception) { null }
                    }
                    val preview = remember(app.pkg, version) {
                        val r = StatusPrefs.rule(app.pkg)
                        val res = StatusText.resolve(pm, app.pkg, r)
                        if (res == null) ctx.getString(R.string.st_rule_hide) else StatusText.label(ctx, res.first, res.second, Store.profileGender)
                    }
                    val hasRule = remember(app.pkg, version) { StatusPrefs.rule(app.pkg) != null }
                    Row(
                        Modifier.fillMaxWidth().clickable { editing = app }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (icon != null) Image(icon, null, Modifier.size(38.dp)) else Spacer(Modifier.size(38.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(app.label, color = c.text, maxLines = 1, style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content))
                            Text(
                                preview, maxLines = 1,
                                color = if (hasRule) c.cta else c.subtext,
                                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                            )
                        }
                    }
                }
            }
        }
    }

    editing?.let { app ->
        RuleDialog(app, onDismiss = { editing = null }, onSaved = { version++; editing = null })
    }
}

@Composable
private fun RuleDialog(app: AppEntry, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val c = LocalCandy.current
    val cur = remember(app.pkg) { StatusPrefs.rule(app.pkg) }
    var mode by remember { mutableStateOf(cur?.mode ?: "default") }
    var text by remember { mutableStateOf(cur?.text ?: "") }

    AlertDialog(
        modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
        onDismissRequest = onDismiss,
        containerColor = glassContainer(c.surface), titleContentColor = c.text, textContentColor = c.subtext,
        title = { Text(app.label, maxLines = 1) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((k, label) in listOf(
                    "default" to R.string.st_rule_default, "name" to R.string.st_rule_name, "cat" to R.string.st_rule_cat,
                    "custom" to R.string.st_rule_custom, "hide" to R.string.st_rule_hide,
                )) {
                    Row(
                        Modifier.fillMaxWidth().clickable { mode = k }.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.RadioButton(
                            selected = mode == k, onClick = { mode = k },
                            colors = androidx.compose.material3.RadioButtonDefaults.colors(selectedColor = c.cta, unselectedColor = c.subtext),
                        )
                        Text(stringResource(label), color = c.text)
                    }
                }
                if (mode == "custom") {
                    OutlinedTextField(
                        value = text, onValueChange = { text = it.take(60) }, singleLine = true,
                        placeholder = { Text(stringResource(R.string.st_rule_custom_hint), color = c.subtext, fontSize = 13.sp) },
                        textStyle = TextStyle(textDirection = TextDirection.Content, color = c.text, fontSize = 15.sp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.cta, unfocusedBorderColor = c.border, cursorColor = c.cta),
                        shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = mode != "custom" || text.isNotBlank(),
                onClick = {
                    StatusPrefs.setRule(app.pkg, if (mode == "default") null else AppRule(mode, if (mode == "custom") text.trim() else ""))
                    onSaved()
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = c.subtext) } },
    )
}
