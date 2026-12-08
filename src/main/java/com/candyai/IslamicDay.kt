package com.candyai

import android.content.Context
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.chrono.HijrahChronology
import java.time.temporal.ChronoField
import java.util.Locale
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * The Hijri date, the Islamic and Egyptian occasions and the prayer times, all worked out on the phone (no network, no model).
 *
 * - The Hijri date is the Umm al-Qura calendar of Java, so it can be a day off from the announcement of Dar al-Ifta (the moon sighting).
 * - The prayer times use a method that follows the country of the phone (its time zone), or the one you pick, at the saved home place.
 *   Without a saved home, or when the phone is in a time zone far from home, there are no prayer times. They are approximate.
 * - The Egyptian national days and the Coptic ones only show when the phone is in Egypt; everywhere else only the Islamic occasions do.
 * - Official days off are decided by each government every year, so these are occasions, not a promise of a day off.
 */
internal object IslamicDay {
    private val monthsAr = listOf("محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة")

    class Hijri(val year: Int, val month: Int, val day: Int)

    /** An occasion today: its name, and what Candy says on the capsule ([islamic] ones get a greeting). */
    class Occ(val titleAr: String, val titleEn: String, val islamic: Boolean)

    /** The Hijri date of [d], moved by the days you set (Store.hijriAdjust, from minus 2 to 2) to match your country's announcement. */
    fun hijri(d: LocalDate): Hijri {
        val h = HijrahChronology.INSTANCE.date(d.plusDays(Store.hijriAdjust.toLong()))
        return Hijri(h.get(ChronoField.YEAR), h.get(ChronoField.MONTH_OF_YEAR), h.get(ChronoField.DAY_OF_MONTH))
    }

    fun hijriText(d: LocalDate): String {
        val h = hijri(d)
        return "${h.day} ${monthsAr[(h.month - 1).coerceIn(0, 11)]} ${h.year}"
    }

    /** The Orthodox Easter of [year] on the Gregorian calendar (Meeus, Julian calendar plus 13 days, right for 1900 to 2099). */
    fun copticEaster(year: Int): LocalDate {
        val a = year % 4
        val b = year % 7
        val c = year % 19
        val d = (19 * c + 15) % 30
        val e = (2 * a + 4 * b - d + 34) % 7
        val month = (d + e + 114) / 31
        val day = (d + e + 114) % 31 + 1
        return LocalDate.of(year, month, day).plusDays(13)
    }

    /** The occasions on [d]. */
    fun occasionsOn(d: LocalDate): List<Occ> {
        val out = ArrayList<Occ>()
        val h = hijri(d)
        when (h.month to h.day) {
            1 to 1 -> out.add(Occ("رأس السنة الهجرية", "Islamic New Year", true))
            1 to 10 -> out.add(Occ("يوم عاشوراء", "Day of Ashura", true))
            3 to 12 -> out.add(Occ("المولد النبوي الشريف", "Mawlid (the Prophet's birthday)", true))
            7 to 27 -> out.add(Occ("ليلة الإسراء والمعراج", "Isra and Mi'raj", true))
            8 to 15 -> out.add(Occ("ليلة النصف من شعبان", "Mid-Sha'ban night", true))
            9 to 1 -> out.add(Occ("أول يوم رمضان", "First day of Ramadan", true))
            9 to 27 -> out.add(Occ("ليلة 27 من رمضان (من الليالي المرجّحة لليلة القدر)", "27th night of Ramadan (a likely Laylat al-Qadr)", true))
            10 to 1 -> out.add(Occ("أول أيام عيد الفطر المبارك", "First day of Eid al-Fitr", true))
            10 to 2 -> out.add(Occ("ثاني أيام عيد الفطر", "Second day of Eid al-Fitr", true))
            10 to 3 -> out.add(Occ("ثالث أيام عيد الفطر", "Third day of Eid al-Fitr", true))
            12 to 9 -> out.add(Occ("يوم عرفة", "Day of Arafah", true))
            12 to 10 -> out.add(Occ("أول أيام عيد الأضحى المبارك", "First day of Eid al-Adha", true))
            12 to 11 -> out.add(Occ("ثاني أيام عيد الأضحى", "Second day of Eid al-Adha", true))
            12 to 12 -> out.add(Occ("ثالث أيام عيد الأضحى", "Third day of Eid al-Adha", true))
        }
        if (!isEgypt()) return out   // the national days and the Coptic ones below are Egypt's; other countries get the Islamic occasions only
        when (d.monthValue to d.dayOfMonth) {
            1 to 7 -> out.add(Occ("عيد الميلاد المجيد", "Coptic Christmas", false))
            1 to 25 -> out.add(Occ("عيد الشرطة وذكرى ثورة 25 يناير", "Police Day and the 25 January revolution", false))
            4 to 25 -> out.add(Occ("عيد تحرير سيناء", "Sinai Liberation Day", false))
            5 to 1 -> out.add(Occ("عيد العمال", "Labour Day", false))
            6 to 30 -> out.add(Occ("ذكرى ثورة 30 يونيو", "The 30 June revolution", false))
            7 to 23 -> out.add(Occ("ذكرى ثورة 23 يوليو", "The 23 July revolution", false))
            10 to 6 -> out.add(Occ("عيد القوات المسلحة (6 أكتوبر)", "Armed Forces Day (6 October)", false))
        }
        val easter = copticEaster(d.year)
        if (d == easter) out.add(Occ("عيد القيامة المجيد", "Coptic Easter", false))
        if (d == easter.plusDays(1)) out.add(Occ("شم النسيم", "Sham el-Nessim", false))
        return out
    }

    // ───────── مواعيد الصلاة (الطريقة بتتحدد من بلد الجهاز أو من اختيارك) ─────────

    /** A calculation method: the angle of Fajr, and Isha either as an angle or as minutes after Maghrib. */
    class Method(val key: String, val ar: String, val en: String, val fajr: Double, val ishaAngle: Double, val ishaMinutes: Int, val ishaRamadanMinutes: Int = ishaMinutes)

    val methods = listOf(
        Method("egypt", "الهيئة المصرية العامة للمساحة", "Egyptian General Authority of Survey", 19.5, 17.5, 0),
        Method("mwl", "رابطة العالم الإسلامي", "Muslim World League", 18.0, 17.0, 0),
        Method("makkah", "أم القرى (السعودية)", "Umm al-Qura (Saudi Arabia)", 18.5, 0.0, 90, 120),
        Method("gulf", "منطقة الخليج", "Gulf region", 19.5, 0.0, 90),
        Method("kuwait", "الكويت", "Kuwait", 18.0, 17.5, 0),
        Method("qatar", "قطر", "Qatar", 18.0, 0.0, 90),
        Method("turkey", "تركيا (ديانت)", "Turkey (Diyanet)", 18.0, 17.0, 0),
        Method("morocco", "المغرب", "Morocco", 19.0, 17.0, 0),
        Method("karachi", "كراتشي (باكستان وشبه القارة)", "Karachi (Pakistan, South Asia)", 18.0, 18.0, 0),
        Method("isna", "أمريكا الشمالية (ISNA)", "North America (ISNA)", 15.0, 15.0, 0),
        Method("sea", "جنوب شرق آسيا", "South-East Asia", 20.0, 18.0, 0),
    )

    /** The country of the phone, from its time zone (falls back to the language region). */
    fun region(): String {
        val r = try { android.icu.util.TimeZone.getRegion(ZoneId.systemDefault().id) } catch (_: Exception) { "" }
        return if (r.length == 2) r else Locale.getDefault().country
    }

    private fun isEgypt() = region() == "EG"

    private fun autoMethod(region: String): String = when (region) {
        "EG" -> "egypt"
        "SA", "YE" -> "makkah"
        "AE", "BH", "OM" -> "gulf"
        "KW" -> "kuwait"
        "QA" -> "qatar"
        "TR" -> "turkey"
        "MA" -> "morocco"
        "PK", "IN", "BD", "AF", "TN" -> "karachi"
        "ID", "MY", "SG", "BN" -> "sea"
        "US", "CA" -> "isna"
        else -> "mwl"
    }

    /** The method in use: the one you picked, or the one for the country of the phone. */
    fun method(): Method {
        val key = Store.prayerMethod.takeIf { k -> methods.any { it.key == k } } ?: autoMethod(region())
        return methods.first { it.key == key }
    }

    /** The Asr shadow: 1 (most schools) or 2 (Hanafi). On auto, Hanafi where that is the usual (Pakistan, India, Bangladesh, Afghanistan). */
    fun asrFactor(): Int = when (Store.prayerAsr) {
        1 -> 1
        2 -> 2
        else -> if (region() in setOf("PK", "IN", "BD", "AF")) 2 else 1
    }

    class Prayers(val fajr: Double, val sunrise: Double, val dhuhr: Double, val asr: Double, val maghrib: Double, val isha: Double)

    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)
    private fun fixAngle(a: Double): Double { val r = a % 360.0; return if (r < 0) r + 360.0 else r }
    private fun fixHour(h: Double): Double { val r = h % 24.0; return if (r < 0) r + 24.0 else r }

    private fun julian(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    /** The declination of the sun and the equation of time (hours) at the Julian day [j]. */
    private fun sunPos(j: Double): Pair<Double, Double> {
        val dd = j - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * dd)
        val q = fixAngle(280.459 + 0.98564736 * dd)
        val l = fixAngle(q + 1.915 * sin(rad(g)) + 0.020 * sin(rad(2 * g)))
        val e = 23.439 - 0.00000036 * dd
        val ra = fixHour(deg(atan2(cos(rad(e)) * sin(rad(l)), cos(rad(l)))) / 15.0)
        return deg(asin(sin(rad(e)) * sin(rad(l)))) to (q / 15.0 - ra)
    }

    private fun midDay(j: Double, t: Double) = fixHour(12 - sunPos(j + t).second)

    /** The time the sun is at [angle] below the horizon, or NaN where it never gets there (far north or south). */
    private fun angleTime(j: Double, lat: Double, angle: Double, t: Double, ccw: Boolean): Double {
        val decl = sunPos(j + t).first
        val v = (-sin(rad(angle)) - sin(rad(decl)) * sin(rad(lat))) / (cos(rad(decl)) * cos(rad(lat)))
        if (v.isNaN() || v > 1.0 || v < -1.0) return Double.NaN
        return midDay(j, t) + (if (ccw) -1 else 1) * deg(acos(v)) / 15.0
    }

    private fun asrTime(j: Double, lat: Double, factor: Int, t: Double): Double {
        val decl = sunPos(j + t).first
        val angle = -deg(atan(1.0 / (factor + tan(rad(abs(lat - decl))))))
        return angleTime(j, lat, angle, t, false)
    }

    /**
     * The prayer times of [d] in hours of the day (local clock), for a place and the zone offset [tz] in hours, by [m] and the Asr shadow [asrF].
     * Far north, where the twilight does not end, Fajr and Isha are held inside a share of the night (the angle method). Null where the sun does not rise or set.
     */
    fun prayers(d: LocalDate, lat: Double, lon: Double, tz: Double, m: Method, asrF: Int, ramadan: Boolean = false): Prayers? {
        val j = julian(d.year, d.monthValue, d.dayOfMonth) - lon / (15.0 * 24.0)
        var fajr = 5 / 24.0; var sunrise = 6 / 24.0; var dhuhr = 12 / 24.0; var asr = 13 / 24.0; var maghrib = 18 / 24.0; var isha = 18 / 24.0
        repeat(2) {
            fajr = angleTime(j, lat, m.fajr, fajr, true) / 24.0
            sunrise = angleTime(j, lat, 0.833, sunrise, true) / 24.0
            dhuhr = midDay(j, dhuhr) / 24.0
            asr = asrTime(j, lat, asrF, asr) / 24.0
            maghrib = angleTime(j, lat, 0.833, maghrib, false) / 24.0
            isha = if (m.ishaAngle > 0) angleTime(j, lat, m.ishaAngle, isha, false) / 24.0 else isha
            if (sunrise.isNaN() || maghrib.isNaN()) return null
        }
        var fa = fajr * 24.0; val sr = sunrise * 24.0; val dh = dhuhr * 24.0; val ar = asr * 24.0; val mg = maghrib * 24.0; var ia = isha * 24.0
        if (ar.isNaN()) return null
        if (m.ishaAngle <= 0) ia = mg + (if (ramadan) m.ishaRamadanMinutes else m.ishaMinutes) / 60.0
        val night = fixHour(sr + 24.0 - mg)
        val fajrShare = m.fajr / 60.0 * night
        if (fa.isNaN() || fixHour(sr - fa) > fajrShare) fa = sr - fajrShare
        if (m.ishaAngle > 0) {
            val ishaShare = m.ishaAngle / 60.0 * night
            if (ia.isNaN() || fixHour(ia - mg) > ishaShare) ia = mg + ishaShare
        }
        val adj = tz - lon / 15.0
        fun fin(x: Double) = fixHour(x + adj)
        return Prayers(fin(fa), fin(sr), fin(dh), fin(ar), fin(mg), fin(ia))
    }

    fun hm(h: Double): String {
        val m = ((Math.round(h * 60.0).toInt() % 1440) + 1440) % 1440
        return String.format(Locale.US, "%02d:%02d", m / 60, m % 60)
    }

    private fun zoneHours(d: LocalDate): Double =
        ZoneId.systemDefault().rules.getOffset(d.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()).totalSeconds / 3600.0

    /**
     * The prayer times of [d] at the saved home, or null: no saved home, or the phone is now in a time zone far from home (travelling),
     * where times for the home place would be wrong for where you are.
     */
    private fun prayersAt(ctx: Context, d: LocalDate): Prayers? {
        val home = HomeGeo.home(ctx) ?: return null
        val zone = zoneHours(d)
        if (abs(zone - home.lon / 15.0) > 3.5) return null
        return prayers(d, home.lat, home.lon, zone, method(), asrFactor(), hijri(d).month == 9)
    }

    /** True if there is a saved home but the phone is far from it in time zone (so no prayer times are given). */
    fun awayFromHome(ctx: Context): Boolean {
        val home = HomeGeo.home(ctx) ?: return false
        return abs(zoneHours(LocalDate.now()) - home.lon / 15.0) > 3.5
    }

    // ───────── لكاندي: سطر محسوب على الجهاز بيتبعت مع الرسالة ─────────

    /**
     * A few plain sentences for Candy: today's Hijri date, today's occasions and, with a saved home, the prayer times and the next prayer.
     * Nothing about the place is sent, only these results. Null if there is nothing to say.
     */
    fun contextLine(ctx: Context): String? = try {
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val h = hijri(today)
        val parts = ArrayList<String>()
        parts.add("التاريخ الهجري النهارده (تقريبي): ${hijriText(today)}")
        if (h.month == 9) parts.add("النهارده يوم ${h.day} من رمضان")
        val occ = occasionsOn(today)
        if (occ.isNotEmpty()) parts.add("مناسبات النهارده: " + occ.joinToString("، ") { it.titleAr })
        val p = prayersAt(ctx, today)
        if (p != null) {
            parts.add("مواعيد الصلاة النهارده حسب موقع البيت المحفوظ وطريقة ${method().ar} (تقريبية): الفجر ${hm(p.fajr)}، الشروق ${hm(p.sunrise)}، الظهر ${hm(p.dhuhr)}، العصر ${hm(p.asr)}، المغرب ${hm(p.maghrib)}، العشاء ${hm(p.isha)}")
            val nowH = now.hour + now.minute / 60.0
            val next = listOf("الفجر" to p.fajr, "الظهر" to p.dhuhr, "العصر" to p.asr, "المغرب" to p.maghrib, "العشاء" to p.isha).firstOrNull { it.second > nowH }
            if (next != null) {
                val mins = Math.round((next.second - nowH) * 60.0).toInt().coerceAtLeast(1)
                parts.add("الصلاة الجاية: ${next.first} بعد حوالي $mins دقيقة")
            } else {
                val t = prayersAt(ctx, today.plusDays(1))
                if (t != null) parts.add("الصلاة الجاية: فجر بكره ${hm(t.fajr)}")
            }
        }
        else if (HomeGeo.home(ctx) == null) parts.add("مفيش مكان محفوظ على جهاز المستخدم، فمواعيد الصلاة مش متاحة. لو سأل قوليله يفتح الإعدادات ← كاندي ← الصلاة والتاريخ الهجري ← احفظ مكاني الحالي")
        else if (awayFromHome(ctx)) parts.add("المستخدم دلوقتي بعيد عن موقع البيت المحفوظ، فمواعيد الصلاة مش متاحة. لو سأل قوليله يفتح تطبيق أذان أو يحفظ موقع مكانه")
        parts.joinToString(". ") + "."
    } catch (_: Exception) { null }

    // ───────── كارت الكبسولة ─────────

    /** One card on the day of an occasion, once a day, or null. */
    fun capsuleCard(ctx: Context): Cap.Say? {
        val today = LocalDate.now()
        if (Store.capsuleHolidayDay == today.toString()) return null
        val occ = occasionsOn(today).firstOrNull() ?: return null
        Store.capsuleHolidayDay = today.toString()
        val ar = Lang.code(ctx) == "ar"
        val title = when {
            occ.islamic && ar -> "كل سنة وإنت طيب 🌙 النهارده ${occ.titleAr}"
            occ.islamic -> "Happy ${occ.titleEn} 🌙"
            ar -> "النهارده ${occ.titleAr}"
            else -> "Today: ${occ.titleEn}"
        }
        return Cap.Say(
            title, null,
            listOf(CapChip(if (ar) "وإنت طيب" else "Thanks", true, CapAction.Answer(if (ar) "ربنا يبارك لك 💗" else "Same to you 💗"))),
            10_000,
        )
    }
}
