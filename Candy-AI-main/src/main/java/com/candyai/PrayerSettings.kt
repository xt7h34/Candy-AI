package com.candyai

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/**
 * How the prayer times and the Hijri date are worked out. By default the method follows the country of the phone (its time zone),
 * so someone in Saudi Arabia, Turkey, Pakistan or the United States gets the usual method there, not Egypt's. You can pick another one,
 * the Asr shadow, and shift the Hijri day to match the announcement in your country.
 */
@Composable
fun PrayerSettingsDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val ar = Lang.code(ctx) == "ar"
    val c = LocalCandy.current
    var method by remember { mutableStateOf(Store.prayerMethod) }
    var asr by remember { mutableStateOf(Store.prayerAsr) }
    var adj by remember { mutableStateOf(Store.hijriAdjust) }
    val inUse = IslamicDay.method()
    var homeSet by remember { mutableStateOf(HomeGeo.home(ctx) != null) }
    var homeOpen by remember { mutableStateOf(false) }
    if (homeOpen) HomeSetupDialog(onDismiss = { homeOpen = false; homeSet = HomeGeo.home(ctx) != null }, onSaved = { homeOpen = false; homeSet = true })

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (ar) "الصلاة والتاريخ الهجري" else "Prayer times and Hijri date") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (ar) "بلد الجهاز: ${IslamicDay.region()} · الطريقة المستخدمة: ${inUse.ar}" else "Phone country: ${IslamicDay.region()} · method in use: ${inUse.en}",
                    color = c.subtext, style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    if (homeSet) (if (ar) "مكان الصلاة: محفوظ ✓ (هو نفسه مكان البيت لتذكير الخروج من البيت، وبيفضل على جوالك)" else "Prayer place: saved ✓ (the same as the home place for leave-home reminders; it stays on your phone)")
                    else (if (ar) "مواعيد الصلاة محتاجة تحفظ مكانك الأول (بيفضل على جوالك ومش بيتبعت)." else "Prayer times need your place first (it stays on your phone and is never sent)."),
                    color = c.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp),
                )
                TextButton(onClick = { homeOpen = true }) {
                    Text(if (homeSet) (if (ar) "حدّث مكاني الحالي" else "Update my current place") else (if (ar) "احفظ مكاني الحالي" else "Save my current place"), color = c.cta)
                }
                Text(if (ar) "طريقة حساب الصلاة" else "Calculation method", color = c.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                val rows = listOf("auto" to (if (ar) "تلقائي (حسب بلد الجهاز)" else "Automatic (by the phone's country)")) +
                    IslamicDay.methods.map { it.key to (if (ar) it.ar else it.en) }
                rows.forEach { (key, label) ->
                    val on = method == key
                    Text(
                        (if (on) "● " else "○ ") + label, color = if (on) c.cta else c.text,
                        modifier = Modifier.fillMaxWidth().clickable { method = key; Store.prayerMethod = key }.padding(vertical = 5.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                    )
                }
                Text(if (ar) "العصر" else "Asr", color = c.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipPill(if (ar) "تلقائي" else "Auto", asr == 0, { asr = 0; Store.prayerAsr = 0 })
                    ChipPill(if (ar) "الجمهور" else "Standard", asr == 1, { asr = 1; Store.prayerAsr = 1 })
                    ChipPill(if (ar) "حنفي" else "Hanafi", asr == 2, { asr = 2; Store.prayerAsr = 2 })
                }
                Text(if (ar) "التاريخ الهجري" else "Hijri date", color = c.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { adj = (adj - 1).coerceAtLeast(-2); Store.hijriAdjust = adj }) { Text("−", color = c.userBubble) }
                    Text(IslamicDay.hijriText(LocalDate.now()) + if (adj != 0) " (" + (if (adj > 0) "+" else "") + adj + ")" else "", color = c.text)
                    TextButton(onClick = { adj = (adj + 1).coerceAtMost(2); Store.hijriAdjust = adj }) { Text("+", color = c.userBubble) }
                }
                Text(
                    if (ar) "التاريخ تقريبي وممكن يختلف يوم عن إعلان بلدك، فغيّره هنا لو لقيته مختلف. مواعيد الصلاة بتحتاج موقع البيت المحفوظ، وبتقف لو الجهاز بقى في منطقة وقت بعيدة عنه. وكلها تقريبية."
                    else "The date is approximate and can be a day off from your country's announcement, so shift it here if it differs. Prayer times need the saved home place and stop when the phone is in a time zone far from it. All of it is approximate.",
                    color = c.subtext, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(if (ar) "تمام" else "Done", color = c.cta) } },
    )
}
