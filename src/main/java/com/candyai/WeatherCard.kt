package com.candyai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// The weather card. Candy only names the city; the numbers come from Open-Meteo, never from the model.

private class Hour(val time: String, val temp: Int, val code: Int, val day: Boolean)
private class Weather(val city: String, val temp: Int, val code: Int, val day: Boolean, val hours: List<Hour>)

private fun getJson(url: String): JSONObject {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 10000
    c.readTimeout = 10000
    try { return JSONObject(c.inputStream.bufferedReader().use { it.readText() }) } finally { c.disconnect() }
}

private fun loadWeather(name: String, lang: String): Weather {
    val q = URLEncoder.encode(name, "UTF-8")
    val place = getJson("https://geocoding-api.open-meteo.com/v1/search?count=1&language=$lang&name=$q").getJSONArray("results").getJSONObject(0)
    val f = getJson(
        "https://api.open-meteo.com/v1/forecast?latitude=${place.getDouble("latitude")}&longitude=${place.getDouble("longitude")}" +
            "&current=temperature_2m,weather_code,is_day&hourly=temperature_2m,weather_code,is_day&forecast_hours=12&timezone=auto",
    )
    val now = f.getJSONObject("current")
    val h = f.getJSONObject("hourly")
    val hours = (0 until h.getJSONArray("time").length()).map {
        Hour(
            h.getJSONArray("time").getString(it).substringAfter('T'),
            h.getJSONArray("temperature_2m").getDouble(it).roundToInt(),
            h.getJSONArray("weather_code").getInt(it),
            h.getJSONArray("is_day").getInt(it) == 1,
        )
    }
    return Weather(place.getString("name"), now.getDouble("temperature_2m").roundToInt(), now.getInt("weather_code"), now.getInt("is_day") == 1, hours)
}

private fun rainy(code: Int) = code in 51..67 || code in 80..82
private fun stormy(code: Int) = code >= 95
private fun snowy(code: Int) = code in 71..77 || code in 85..86

private fun words(code: Int, ar: Boolean) = when {
    stormy(code) -> if (ar) "عواصف رعدية" else "Thunderstorms"
    snowy(code) -> if (ar) "ثلج" else "Snow"
    rainy(code) -> if (ar) "مطر" else "Rain"
    code in 45..48 -> if (ar) "ضباب" else "Fog"
    code == 3 -> if (ar) "غيوم" else "Cloudy"
    code in 1..2 -> if (ar) "غيوم خفيفة" else "Partly cloudy"
    else -> if (ar) "صافي" else "Clear"
}

private fun summary(w: Weather, ar: Boolean): String {
    val wet = w.hours.indexOfFirst { rainy(it.code) || stormy(it.code) }
    return if (wet > 0 && !rainy(w.code) && !stormy(w.code)) {
        if (ar) "متوقع مطر الساعة ${w.hours[wet].time}" else "Rain expected at ${w.hours[wet].time}"
    } else words(w.code, ar)
}

/** Sun, moon, cloud, rain, snow and storm, drawn here so they are sharp at any size. */
@Composable
private fun Sky(code: Int, day: Boolean, size: Dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val cloudy = code >= 2
        val centre = if (cloudy) Offset(s * 0.66f, s * 0.36f) else Offset(s / 2, s / 2)
        if (code <= 2) {
            val r = s * 0.22f
            if (day) {
                drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFE066), Color(0xFFFF9F1C)), centre.y - r, centre.y + r), r, centre)
                for (i in 0 until 8) {
                    val a = i * 0.7854f
                    val d = Offset(cos(a), sin(a))
                    drawLine(Color(0xFFFFB22E), centre + d * (r * 1.3f), centre + d * (r * 1.55f), s * 0.05f, StrokeCap.Round)
                }
            } else {
                drawCircle(Color(0xFFD9D2FF), r, centre)
                drawCircle(Color(0xFF8C7FD1), r * 0.3f, centre + Offset(r * 0.25f, -r * 0.2f))
            }
        }
        if (cloudy) {
            val paint = Brush.verticalGradient(
                if (stormy(code)) listOf(Color(0xFFB9C1D9), Color(0xFF6F789B)) else listOf(Color(0xFFF2FAFF), Color(0xFF8EC5F5)),
                s * 0.28f, s * 0.72f,
            )
            drawCircle(paint, s * 0.17f, Offset(s * 0.30f, s * 0.54f))
            drawCircle(paint, s * 0.22f, Offset(s * 0.50f, s * 0.47f))
            drawCircle(paint, s * 0.15f, Offset(s * 0.70f, s * 0.57f))
            drawRoundRect(paint, Offset(s * 0.13f, s * 0.54f), Size(s * 0.72f, s * 0.18f), CornerRadius(s * 0.09f))
        }
        if (rainy(code)) for (i in 0..2) {
            val x = s * (0.34f + i * 0.16f)
            drawLine(Color(0xFF4DA3F0), Offset(x, s * 0.79f), Offset(x - s * 0.05f, s * 0.91f), s * 0.05f, StrokeCap.Round)
        }
        if (snowy(code)) for (i in 0..2) drawCircle(Color(0xFFBFE3FF), s * 0.04f, Offset(s * (0.33f + i * 0.17f), s * 0.85f))
        if (stormy(code)) drawPath(
            Path().apply {
                moveTo(s * 0.52f, s * 0.64f); lineTo(s * 0.38f, s * 0.84f); lineTo(s * 0.49f, s * 0.84f)
                lineTo(s * 0.44f, s * 0.99f); lineTo(s * 0.62f, s * 0.76f); lineTo(s * 0.51f, s * 0.76f); close()
            },
            Color(0xFFFFC531),
        )
    }
}

@Composable
internal fun WeatherCard(asked: String) {
    // the card speaks the language of the message it sits in
    val ar = LocalLayoutDirection.current == LayoutDirection.Rtl
    var city by rememberSaveable(asked) { mutableStateOf(asked) }
    var attempt by remember { mutableStateOf(0) }
    var editing by remember { mutableStateOf(false) }
    val result by produceState<Result<Weather>?>(null, city, attempt) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { loadWeather(city, if (ar) "ar" else "en") } }
    }
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    GlassSurface(shape = shape, color = cs.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().border(BorderStroke(1.dp, Brush.horizontalGradient(NewLook.colors())), shape)) {
        Column(Modifier.padding(16.dp)) {
            val w = result?.getOrNull()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (w == null) "—" else "${w.temp}°", color = cs.onSurface, fontSize = 48.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(Modifier.clickable { editing = true }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(R.drawable.ic_place_pin), contentDescription = if (ar) "غيّر المدينة" else "Change city", modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(w?.city ?: city, color = cs.onSurface, style = MaterialTheme.typography.titleSmall)
                    }
                    val line = when {
                        result == null -> if (ar) "بجيب الطقس…" else "Getting the weather…"
                        w == null -> if (ar) "ما قدرتش أجيب الطقس. اضغط هنا وجرّب تاني." else "Could not get the weather. Tap to try again."
                        else -> summary(w, ar)
                    }
                    Text(line, color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = if (result != null && w == null) Modifier.clickable { attempt++ } else Modifier)
                }
                if (w != null) Sky(w.code, w.day, 64.dp)
            }
            if (w != null) {
                Spacer(Modifier.height(10.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    for (h in w.hours) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(h.time, color = cs.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        Sky(h.code, h.day, 26.dp)
                        Text("${h.temp}°", color = cs.onSurface, style = MaterialTheme.typography.labelMedium)
                    }
                }
                Text("Open-Meteo.com", color = cs.onSurfaceVariant.copy(alpha = 0.6f), fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
    if (editing) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(if (ar) "أي مدينة؟" else "Which city?") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { if (text.isNotBlank()) city = text.trim(); editing = false }) { Text(if (ar) "تمام" else "OK") } },
        )
    }
}
