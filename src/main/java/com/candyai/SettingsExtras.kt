package com.candyai

import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp

/** One choice inside a [Segmented] pill. */
@Composable
internal fun RowScope.Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Segment(selected, onClick) { fg -> SegText(label, fg, selected) }
}

/** Text size: the whole app changes at once, so the screen itself is the preview. */
@Composable
fun FontSizeRow() {
    val step = UiScale.step
    SettingRow(stringResource(R.string.settings_font_size), stringResource(R.string.settings_font_size_hint)) {
        Segmented(shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)) {
            Choice(stringResource(R.string.size_small), step == 0) { UiScale.set(0) }
            Choice(stringResource(R.string.size_normal), step == 1) { UiScale.set(1) }
            Choice(stringResource(R.string.size_large), step == 2) { UiScale.set(2) }
            Choice(stringResource(R.string.size_xlarge), step == 3) { UiScale.set(3) }
        }
    }
}

/** Candy's character: preset, how much she talks, whether she suggests, how she writes, and free instructions. */
@Composable
fun PersonaSection() {
    val c = LocalCandy.current
    var preset by remember { mutableStateOf(Store.persona) }
    var talk by remember { mutableStateOf(Store.talkLevel) }
    var proactive by remember { mutableStateOf(Store.proactive) }
    var dialect by remember { mutableStateOf(Store.dialect) }
    var custom by remember { mutableStateOf(Store.customInstructions) }

    SettingsSection(stringResource(R.string.settings_group_persona)) {
        SettingsRows {
            SettingRow(stringResource(R.string.persona_title), stringResource(R.string.persona_hint))
            val presets = listOf(
                "default" to R.string.persona_default,
                "friend" to R.string.persona_friend,
                "teacher" to R.string.persona_teacher,
                "brief" to R.string.persona_brief,
                "formal" to R.string.persona_formal,
            )
            for ((key, label) in presets) {
                SettingRadio(stringResource(label), preset == key) { preset = key; Store.persona = key }
            }
        }
        SettingsRows {
            SettingRow(stringResource(R.string.talk_title), stringResource(R.string.talk_hint)) {
                Segmented {
                    Choice(stringResource(R.string.talk_little), talk == 0) { talk = 0; Store.talkLevel = 0 }
                    Choice(stringResource(R.string.talk_normal), talk == 1) { talk = 1; Store.talkLevel = 1 }
                    Choice(stringResource(R.string.talk_lot), talk == 2) { talk = 2; Store.talkLevel = 2 }
                }
            }
            SettingDivider()
            SettingRow(stringResource(R.string.proactive_title), stringResource(R.string.proactive_hint)) {
                Segmented {
                    Choice(stringResource(R.string.proactive_wait), proactive == 0) { proactive = 0; Store.proactive = 0 }
                    Choice(stringResource(R.string.proactive_normal), proactive == 1) { proactive = 1; Store.proactive = 1 }
                    Choice(stringResource(R.string.proactive_suggest), proactive == 2) { proactive = 2; Store.proactive = 2 }
                }
            }
            SettingDivider()
            SettingRow(stringResource(R.string.dialect_title), stringResource(R.string.dialect_hint)) {
                Segmented {
                    Choice(stringResource(R.string.dialect_auto), dialect == "auto") { dialect = "auto"; Store.dialect = "auto" }
                    Choice(stringResource(R.string.dialect_masri), dialect == "masri") { dialect = "masri"; Store.dialect = "masri" }
                    Choice(stringResource(R.string.dialect_fusha), dialect == "fusha") { dialect = "fusha"; Store.dialect = "fusha" }
                    Choice("English", dialect == "en") { dialect = "en"; Store.dialect = "en" }
                }
            }
            SettingDivider()
            var prayerOpen by remember { mutableStateOf(false) }
            SettingRow(
                stringResource(R.string.prayer_title), stringResource(R.string.prayer_hint),
                onClick = { Seen.mark("prayer"); prayerOpen = true },
                trailing = { Row(verticalAlignment = Alignment.CenterVertically) { NewTag("prayer"); Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.subtext) } },
            )
            if (prayerOpen) PrayerSettingsDialog { prayerOpen = false }
            SettingDivider()
            SettingRow(stringResource(R.string.custom_title), stringResource(R.string.custom_hint)) {
                OutlinedTextField(
                    value = custom,
                    onValueChange = { custom = it.take(3000); Store.customInstructions = custom },
                    placeholder = { Text(stringResource(R.string.custom_placeholder), color = c.subtext) },
                    minLines = 3,
                    maxLines = 6,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.text, textDirection = TextDirection.Content),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.accent,
                        unfocusedBorderColor = c.border,
                        cursorColor = c.accent,
                    ),
                    modifier = (Modifier.fillMaxWidth()).glassDialog(OutlinedTextFieldDefaults.shape),
                )
            }
        }
        Text(
            stringResource(R.string.persona_note),
            color = c.subtext,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
}

/** Candy's voice: how fast she reads, and whether every reply is read out loud. */
@Composable
fun VoiceSection() {
    var speed by remember { mutableStateOf(Store.voiceSpeed) }
    var auto by remember { mutableStateOf(Store.autoRead) }
    var live by remember { mutableStateOf(Store.voiceLive) }
    SettingsSection(stringResource(R.string.settings_group_voice)) {
        SettingsRows {
            SettingRow(stringResource(R.string.voice_speed_title), stringResource(R.string.voice_speed_hint)) {
                Segmented {
                    for (v in listOf(0.75f, 1f, 1.25f, 1.5f)) {
                        val label = when (v) { 0.75f -> "0.75×"; 1f -> "1×"; 1.25f -> "1.25×"; else -> "1.5×" }
                        Choice(label, speed == v) { speed = v; Store.voiceSpeed = v }
                    }
                }
            }
            SettingDivider()
            SettingRow(
                stringResource(R.string.auto_read_title),
                stringResource(R.string.auto_read_hint),
                onClick = { auto = !auto; Store.autoRead = auto },
                trailing = { GradientSwitch(checked = auto, onCheckedChange = null) },
            )
            SettingDivider()
            SettingRow(
                stringResource(R.string.voice_live_title),
                stringResource(R.string.voice_live_hint),
                onClick = { live = !live; Store.voiceLive = live },
                trailing = { GradientSwitch(checked = live, onCheckedChange = null) },
            )
        }
    }
}

/** The chat itself: quick replies, and saving the pictures Candy draws. */
@Composable
fun ChatSection() {
    var quick by remember { mutableStateOf(LivePrefs.quick) }
    var saveImgs by remember { mutableStateOf(Store.autoSaveImages) }
    SettingsSection(stringResource(R.string.settings_group_chat)) {
        SettingsRows {
            SettingRow(
                stringResource(R.string.quick_title),
                stringResource(R.string.quick_hint),
                onClick = { quick = !quick; LivePrefs.updateQuick(quick) },
                trailing = { GradientSwitch(checked = quick, onCheckedChange = null) },
            )
            SettingDivider()
            val homeIcons = LivePrefs.homeIcons
            SettingRow(stringResource(R.string.home_style_title), stringResource(R.string.home_style_hint)) {
                Segmented {
                    Choice(stringResource(R.string.home_style_icons), homeIcons) { LivePrefs.updateHomeIcons(true) }
                    Choice(stringResource(R.string.home_style_emoji), !homeIcons) { LivePrefs.updateHomeIcons(false) }
                }
            }
            SettingDivider()
            SettingRow(
                stringResource(R.string.save_images_title),
                stringResource(R.string.save_images_hint),
                onClick = { saveImgs = !saveImgs; Store.autoSaveImages = saveImgs },
                trailing = { GradientSwitch(checked = saveImgs, onCheckedChange = null) },
            )
        }
        CandyShowRows()
    }
}

/** Showing or hiding her character: one switch for everywhere, and one for each place. */
@Composable
private fun CandyShowRows() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    SettingsRows {
        SettingRow(
            stringResource(R.string.show_candy_title), stringResource(R.string.show_candy_hint),
            onClick = {
                LivePrefs.updateShow(all = !LivePrefs.showAll)
                CandyOverlay.ensure(ctx)
            },
            trailing = { GradientSwitch(checked = LivePrefs.showAll, onCheckedChange = null) },
        )
        if (LivePrefs.showAll) {
            SettingDivider()
            SettingRow(
                stringResource(R.string.show_candy_chat),
                onClick = { LivePrefs.updateShow(chat = !LivePrefs.showChat) },
                trailing = { GradientSwitch(checked = LivePrefs.showChat, onCheckedChange = null) },
            )
            SettingDivider()
            SettingRow(
                stringResource(R.string.show_candy_capsule),
                onClick = { LivePrefs.updateShow(capsule = !LivePrefs.showCapsule) },
                trailing = { GradientSwitch(checked = LivePrefs.showCapsule, onCheckedChange = null) },
            )
            SettingDivider()
            SettingRow(
                stringResource(R.string.show_candy_float),
                onClick = {
                    LivePrefs.updateShow(float = !LivePrefs.showFloat)
                    CandyOverlay.ensure(ctx)
                },
                trailing = { GradientSwitch(checked = LivePrefs.showFloat, onCheckedChange = null) },
            )
        }
    }
}

/** How Candy behaves on the chat screen: when she falls asleep, and a calm mode with no idle movement. */
@Composable
fun CandyMotionRows() {
    var sleep by remember { mutableStateOf(Store.sleepAfter) }
    val calm = LivePrefs.calm
    SettingRow(stringResource(R.string.sleep_title), stringResource(R.string.sleep_hint)) {
        Segmented {
            Choice(stringResource(R.string.sleep_fast), sleep == 0) { sleep = 0; Store.sleepAfter = 0 }
            Choice(stringResource(R.string.sleep_normal), sleep == 1) { sleep = 1; Store.sleepAfter = 1 }
            Choice(stringResource(R.string.sleep_slow), sleep == 2) { sleep = 2; Store.sleepAfter = 2 }
            Choice(stringResource(R.string.sleep_never), sleep == 3) { sleep = 3; Store.sleepAfter = 3 }
        }
    }
    SettingDivider()
    SettingRow(
        stringResource(R.string.calm_title),
        stringResource(R.string.calm_hint),
        onClick = { LivePrefs.updateCalm(!calm) },
        trailing = { GradientSwitch(checked = calm, onCheckedChange = null) },
    )
}

/** The capsule: may she start the conversation, how much of her is shown, where she sits, and her limits. */
@Composable
fun CapsuleRows() {
    val care = LivePrefs.capsuleCare
    val look = LivePrefs.capsuleLook
    SettingRow(
        stringResource(R.string.capsule_care_title),
        stringResource(R.string.capsule_care_hint),
        onClick = { LivePrefs.updateCapsuleCare(!care) },
        trailing = { GradientSwitch(checked = care, onCheckedChange = null) },
    )
    SettingDivider()
    SettingRow(stringResource(R.string.capsule_look_title), stringResource(R.string.capsule_look_hint)) {
        Segmented {
            Choice(stringResource(R.string.capsule_look_full), look == 0) { LivePrefs.updateCapsuleLook(0) }
            Choice(stringResource(R.string.capsule_look_dot), look == 1) { LivePrefs.updateCapsuleLook(1) }
            Choice(stringResource(R.string.capsule_look_hidden), look == 2) { LivePrefs.updateCapsuleLook(2) }
        }
    }
    SettingDivider()
    val side = LivePrefs.capsuleSide
    SettingRow(stringResource(R.string.capsule_side_title), stringResource(R.string.capsule_side_hint)) {
        Segmented {
            Choice(stringResource(R.string.capsule_side_other), side == 0) { LivePrefs.updateCapsuleSide(0) }
            Choice(stringResource(R.string.capsule_side_menu), side == 1) { LivePrefs.updateCapsuleSide(1) }
            Choice(stringResource(R.string.capsule_side_center), side == 2) { LivePrefs.updateCapsuleSide(2) }
        }
    }
    SettingDivider()
    var limitsOpen by remember { mutableStateOf(false) }
    SettingRow(
        stringResource(R.string.capsule_limits_title), stringResource(R.string.capsule_limits_hint),
        onClick = { limitsOpen = true },
        trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = LocalCandy.current.subtext) },
    )
    if (limitsOpen) CapsuleLimitsDialog { limitsOpen = false }
}
