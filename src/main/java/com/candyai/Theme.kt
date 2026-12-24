package com.candyai

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Simple colors used by the list screens. Light: Eggshell / Cornsilk / Bright pink. Dark: Dark purple / Wisteria / Sunglow. */
class CandyColors(
    val bg: Color,
    val surface: Color,
    val text: Color,
    val subtext: Color,
    val accent: Color,
    val onAccent: Color,
    val userBubble: Color,
    val onUserBubble: Color,
    val border: Color,
    /** Fill of the main buttons (send, new chat, continue). Always readable with [onCta] on top. */
    val cta: Color,
    val onCta: Color,
    /** Raised cards, dialogs and pickers; the track of sliders; a soft fill for small shapes. */
    val card: Color = surface,
    val track: Color = border,
    val soft: Color = surface,
)

val LightCandy = CandyColors(
    bg = Color(0xFFFCFCFC),          // Eggshell
    surface = Color(0xFFFFFAE3),     // Cornsilk
    text = Color(0xFF2B1B20),
    subtext = Color(0xFF6B5B5F),   // darker than before: 4.5:1 on the cream cards
    accent = Color(0xFFF7567C),      // Bright pink
    onAccent = Color.White,
    userBubble = Color(0xFFC93A5E),  // darker pink: readable text at small sizes
    onUserBubble = Color.White,
    border = Color(0xFFEFE6C8),
    cta = Color(0xFFC93A5E),         // white on this pink passes 4.5:1 (white on the bright pink did not)
    onCta = Color.White,
    card = Color.White, track = Color(0xFFE6E1E4), soft = Color(0xFFF4F0F2),
)

val DarkCandy = CandyColors(
    bg = Color(0xFF210B2C),          // Dark purple
    surface = Color(0xFF301640),
    text = Color(0xFFF3EAFB),
    subtext = Color(0xFFC9B6DB),
    accent = Color(0xFFFFD166),      // Sunglow
    onAccent = Color(0xFF210B2C),
    userBubble = Color(0xFFBC96E6),  // Wisteria
    onUserBubble = Color(0xFF210B2C),
    border = Color(0xFF5A3573),
    cta = Color(0xFFFFD166),
    onCta = Color(0xFF210B2C),
    card = Color(0xFF3A1F4D), track = Color(0xFF5A3573), soft = Color(0xFF5A3573),
)

val LocalCandy = compositionLocalOf { LightCandy }

private val LightScheme = lightColorScheme(
    primary = Color(0xFFF7567C), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E1), onPrimaryContainer = Color(0xFF5C0F26),
    secondary = Color(0xFFC93A5E), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFEFB8), onSecondaryContainer = Color(0xFF3D2F00),
    tertiary = Color(0xFFC93A5E), onTertiary = Color.White,
    background = Color(0xFFFCFCFC), onBackground = Color(0xFF2B1B20),
    surface = Color(0xFFFCFCFC), onSurface = Color(0xFF2B1B20),
    surfaceVariant = Color(0xFFFFF3C7), onSurfaceVariant = Color(0xFF6B5B5F),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFFCEF),
    surfaceContainer = Color(0xFFFFF8DA), surfaceContainerHigh = Color(0xFFFFF3C7), surfaceContainerHighest = Color(0xFFFFEDB0),
    outline = Color(0xFF9C8A8E), outlineVariant = Color(0xFFEFE6C8),
    error = Color(0xFFB3261E),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFBC96E6), onPrimary = Color(0xFF210B2C),
    primaryContainer = Color(0xFF4A2A6B), onPrimaryContainer = Color(0xFFEBDCFF),
    secondary = Color(0xFFFFD166), onSecondary = Color(0xFF210B2C),
    secondaryContainer = Color(0xFF45265A), onSecondaryContainer = Color(0xFFF3EAFB),
    tertiary = Color(0xFFFFD166), onTertiary = Color(0xFF210B2C),
    background = Color(0xFF210B2C), onBackground = Color(0xFFF3EAFB),
    surface = Color(0xFF210B2C), onSurface = Color(0xFFF3EAFB),
    surfaceVariant = Color(0xFF301640), onSurfaceVariant = Color(0xFFC9B6DB),
    surfaceContainerLowest = Color(0xFF1A0824), surfaceContainerLow = Color(0xFF260F33),
    surfaceContainer = Color(0xFF2A1237), surfaceContainerHigh = Color(0xFF3A1F4D), surfaceContainerHighest = Color(0xFF45265A),
    outline = Color(0xFF8F7BA6), outlineVariant = Color(0xFF5A3573),
    error = Color(0xFFFFB4AB),
)


// ---- Extra palettes: Matcha and Sky. Each one has a light and a dark side, like the default Candy. ----
private val MatchaLight = CandyColors(
    bg = Color(0xFFF3EAD5), surface = Color(0xFFE4E4C4), text = Color(0xFF2F1F18), subtext = Color(0xFF5E5240),
    accent = Color(0xFF567228), onAccent = Color(0xFFF3EAD5), userBubble = Color(0xFF3F4624), onUserBubble = Color(0xFFF3EAD5),
    border = Color(0xFFC5CBA3), cta = Color(0xFF3F4624), onCta = Color(0xFFF3EAD5),
    card = Color(0xFFFBF6E8), track = Color(0xFFDDD9BC), soft = Color(0xFFE9E7D0),
)
private val MatchaDark = CandyColors(
    bg = Color(0xFF2F1F18), surface = Color(0xFF3F4624), text = Color(0xFFF3EAD5), subtext = Color(0xFFC5CBA3),
    accent = Color(0xFFC5CBA3), onAccent = Color(0xFF2F1F18), userBubble = Color(0xFFC5CBA3), onUserBubble = Color(0xFF2F1F18),
    border = Color(0xFF5A6338), cta = Color(0xFFC5CBA3), onCta = Color(0xFF2F1F18),
    card = Color(0xFF4A5229), track = Color(0xFF5A6338), soft = Color(0xFF566030),
)
private val SkyLight = CandyColors(
    bg = Color(0xFFF7F5FD), surface = Color(0xFFFBF1C4), text = Color(0xFF1E2A3A), subtext = Color(0xFF55627A),
    accent = Color(0xFF2F6F9C), onAccent = Color.White, userBubble = Color(0xFF2F6F9C), onUserBubble = Color.White,
    border = Color(0xFFDCD6F0), cta = Color(0xFF2F6F9C), onCta = Color.White,
    card = Color.White, track = Color(0xFFE3DFF2), soft = Color(0xFFEFECF8),
)
private val SkyDark = CandyColors(
    bg = Color(0xFF0F1B2E), surface = Color(0xFF182A44), text = Color(0xFFEAF2FA), subtext = Color(0xFFA9BCD6),
    accent = Color(0xFF7FB8D9), onAccent = Color(0xFF0F1B2E), userBubble = Color(0xFFB9AEDD), onUserBubble = Color(0xFF0F1B2E),
    border = Color(0xFF2C4468), cta = Color(0xFF7FB8D9), onCta = Color(0xFF0F1B2E),
    card = Color(0xFF22385A), track = Color(0xFF2C4468), soft = Color(0xFF2C4468),
)

/** Builds a full Material scheme out of the simple colours, so a new palette needs only one [CandyColors] per side. */
private fun CandyColors.toScheme(dark: Boolean): ColorScheme {
    val lowest = lerp(bg, surface, 0.0f)
    val low = lerp(bg, surface, 0.4f)
    val mid = lerp(bg, surface, 0.7f)
    val high = surface
    val highest = lerp(surface, border, 0.5f)
    return if (dark) darkColorScheme(
        primary = cta, onPrimary = onCta, primaryContainer = border, onPrimaryContainer = text,
        secondary = accent, onSecondary = onAccent, secondaryContainer = border, onSecondaryContainer = text,
        tertiary = accent, onTertiary = onAccent,
        background = bg, onBackground = text, surface = bg, onSurface = text,
        surfaceVariant = surface, onSurfaceVariant = subtext,
        surfaceContainerLowest = lowest, surfaceContainerLow = low, surfaceContainer = mid,
        surfaceContainerHigh = high, surfaceContainerHighest = highest,
        outline = subtext, outlineVariant = border, error = Color(0xFFFFB4AB),
    ) else lightColorScheme(
        primary = cta, onPrimary = onCta, primaryContainer = border, onPrimaryContainer = text,
        secondary = accent, onSecondary = onAccent, secondaryContainer = border, onSecondaryContainer = text,
        tertiary = accent, onTertiary = onAccent,
        background = bg, onBackground = text, surface = bg, onSurface = text,
        surfaceVariant = surface, onSurfaceVariant = subtext,
        surfaceContainerLowest = Color.White, surfaceContainerLow = low, surfaceContainer = mid,
        surfaceContainerHigh = high, surfaceContainerHighest = highest,
        outline = subtext, outlineVariant = border, error = Color(0xFFB3261E),
    )
}

private val MatchaLightScheme by lazy { MatchaLight.toScheme(false) }
private val MatchaDarkScheme by lazy { MatchaDark.toScheme(true) }
private val SkyLightScheme by lazy { SkyLight.toScheme(false) }
private val SkyDarkScheme by lazy { SkyDark.toScheme(true) }

/** The palette ids the user can pick in the settings. "candy" is the default. */
val PALETTE_IDS = listOf("candy", "matcha", "sky", "sunset", "pearl")

internal fun paletteColors(id: String, dark: Boolean): CandyColors = when (id) {
    "matcha" -> if (dark) MatchaDark else MatchaLight
    "sunset" -> if (dark) SunsetDark else SunsetLight
    "pearl" -> if (dark) PearlDark else PearlLight
    "sky" -> if (dark) SkyDark else SkyLight
    else -> if (dark) DarkCandy else LightCandy
}

private fun paletteScheme(id: String, dark: Boolean): ColorScheme = when (id) {
    "sunset", "pearl" -> paletteColors(id, dark).toScheme(dark)
    "matcha" -> if (dark) MatchaDarkScheme else MatchaLightScheme
    "sky" -> if (dark) SkyDarkScheme else SkyLightScheme
    else -> if (dark) DarkScheme else LightScheme
}

/** The three dots shown on a palette chip in the settings: background, card, accent. */
internal fun paletteSwatch(id: String, dark: Boolean): List<Color> = paletteColors(id, dark).let { listOf(it.bg, it.surface, it.accent) }

private val CandyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Amman: Light for text you read, Bold for headings, names and buttons. It only has two files, so every weight is mapped to one of them on purpose. */
private val AmmanFamily = FontFamily(
    Font(R.font.amman_light, FontWeight.Light),
    Font(R.font.amman_light, FontWeight.Normal),
    Font(R.font.amman_light, FontWeight.Medium),
    Font(R.font.amman_bold, FontWeight.SemiBold),
    Font(R.font.amman_bold, FontWeight.Bold),
)

/** Cairo is looked up by name at run time, so the app still builds and runs when its files are not in res/font yet. */
private fun cairoFamily(ctx: Context): FontFamily? {
    fun id(name: String) = ctx.resources.getIdentifier(name, "font", ctx.packageName)
    val light = id("cairo_light")
    val bold = id("cairo_bold")
    if (light == 0 || bold == 0) return null
    return FontFamily(
        Font(light, FontWeight.Light), Font(light, FontWeight.Normal), Font(light, FontWeight.Medium),
        Font(bold, FontWeight.SemiBold), Font(bold, FontWeight.Bold),
    )
}

fun cairoAvailable(ctx: Context): Boolean = cairoFamily(ctx) != null

/** The family for a saved choice ("amman" or "cairo"); Amman when Cairo is not there. */
internal fun fontFamilyFor(ctx: Context, choice: String): FontFamily =
    if (choice == "cairo") cairoFamily(ctx) ?: AmmanFamily else AmmanFamily

/** Sizes shared by every screen, so touch targets and spacing stop being decided one screen at a time. */
object CandyDims {
    /** Smallest touch target for any icon button (Android's own minimum is 48dp; 44dp is the smallest we allow inside dense rows). */
    val tap = 44.dp
    val tapLarge = 48.dp
    val screenPad = 16.dp
    val cardRadius = 18.dp
    val rowMin = 56.dp
    /** A chat bubble may take this share of the screen width. */
    const val bubbleFraction = 0.82f
}

// No letterSpacing anywhere: it breaks the joined letters of Arabic.
private fun candyTypography(f: FontFamily) = Typography(
    displaySmall = TextStyle(fontFamily = f, fontSize = 34.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold),
    headlineLarge = TextStyle(fontFamily = f, fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontFamily = f, fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontFamily = f, fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontFamily = f, fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontFamily = f, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
    titleSmall = TextStyle(fontFamily = f, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold),
    bodyLarge = TextStyle(fontFamily = f, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Light),
    bodyMedium = TextStyle(fontFamily = f, fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.Light),
    bodySmall = TextStyle(fontFamily = f, fontSize = 12.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Light),
    labelLarge = TextStyle(fontFamily = f, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold),
    labelMedium = TextStyle(fontFamily = f, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold),
    labelSmall = TextStyle(fontFamily = f, fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold),
)

/** Text size picked in the settings: one multiplier on top of the phone's own font size, applied to every screen of the app at once. */
object UiScale {
    private val factors = floatArrayOf(0.88f, 1f, 1.18f, 1.38f)

    var step by mutableStateOf(1)
        private set

    val factor: Float get() = factors[step.coerceIn(0, factors.lastIndex)]

    fun load() { step = Store.fontStep }

    fun set(s: Int) {
        Store.fontStep = s
        step = Store.fontStep
    }
}

/** Light, dark, or follow the phone. One state for the whole process, so changing it redraws every screen at once, without restarting anything. */
object ThemeMode {
    var mode by mutableStateOf("system")
        private set

    /** "candy" (default), "matcha" or "sky". Colours only; light/dark is still [mode]. */
    var palette by mutableStateOf("candy")
        private set

    /** "amman" or "cairo". Lives here too so every window (chat, overlay, Circle to Search...) reads it through the same ThemeMode.load(). */
    var font by mutableStateOf("amman")
        private set

    fun load() {
        mode = Store.themeMode
        font = Store.fontChoice
        palette = Store.paletteChoice
        UiScale.load()
        LivePrefs.load()
        CandyOutfits.load()
        CandyGlass.load()
    }

    fun chooseFont(f: String) {
        Store.fontChoice = f
        font = Store.fontChoice
    }

    fun choosePalette(p: String) {
        Store.paletteChoice = p
        palette = Store.paletteChoice
    }

    fun set(m: String) {
        Store.themeMode = m
        mode = m
    }
}

@Composable
fun rememberDark(): Boolean {
    val system = isSystemInDarkTheme()
    return when (ThemeMode.mode) {
        "dark" -> true
        "light" -> false
        else -> system
    }
}

// every colour glides to its new value, so switching theme is a soft fade instead of a jump
@Composable
private fun Color.glide(): Color = animateColorAsState(this, tween(450), label = "theme").value

@Composable
private fun CandyColors.glide() = CandyColors(
    bg = bg.glide(), surface = surface.glide(), text = text.glide(), subtext = subtext.glide(),
    accent = accent.glide(), onAccent = onAccent.glide(), userBubble = userBubble.glide(),
    onUserBubble = onUserBubble.glide(), border = border.glide(),
    cta = cta.glide(), onCta = onCta.glide(),
    card = card.glide(), track = track.glide(), soft = soft.glide(),
)

@Composable
private fun ColorScheme.glide() = copy(
    primary = primary.glide(), onPrimary = onPrimary.glide(),
    primaryContainer = primaryContainer.glide(), onPrimaryContainer = onPrimaryContainer.glide(),
    secondary = secondary.glide(), onSecondary = onSecondary.glide(),
    secondaryContainer = secondaryContainer.glide(), onSecondaryContainer = onSecondaryContainer.glide(),
    tertiary = tertiary.glide(), onTertiary = onTertiary.glide(),
    background = background.glide(), onBackground = onBackground.glide(),
    surface = surface.glide(), onSurface = onSurface.glide(),
    surfaceVariant = surfaceVariant.glide(), onSurfaceVariant = onSurfaceVariant.glide(),
    surfaceContainerLowest = surfaceContainerLowest.glide(), surfaceContainerLow = surfaceContainerLow.glide(),
    surfaceContainer = surfaceContainer.glide(), surfaceContainerHigh = surfaceContainerHigh.glide(),
    surfaceContainerHighest = surfaceContainerHighest.glide(),
    outline = outline.glide(), outlineVariant = outlineVariant.glide(), error = error.glide(),
)

@Composable
fun CandyTheme(dark: Boolean = rememberDark(), content: @Composable () -> Unit) {
    val candy = paletteColors(ThemeMode.palette, dark).glide()
    val scheme = paletteScheme(ThemeMode.palette, dark).glide()
    val ctx = LocalContext.current
    val family = remember(ThemeMode.font) { fontFamilyFor(ctx, ThemeMode.font) }
    val typography = remember(family) { candyTypography(family) }
    val base = LocalDensity.current
    val scaled = remember(base.density, base.fontScale, UiScale.step) { Density(base.density, base.fontScale * UiScale.factor) }
    CompositionLocalProvider(LocalCandy provides (if (CandyGlass.current == GlassStyle.Solid) candy else candy.forGlass()), LocalDensity provides scaled) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = CandyShapes,
            typography = typography,
            content = content,
        )
    }
}
