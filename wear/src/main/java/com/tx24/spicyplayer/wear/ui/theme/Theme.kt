package com.tx24.spicyplayer.wear.ui.theme

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Typography
import androidx.compose.ui.platform.LocalContext
import com.tx24.spicyplayer.wear.R
import com.tx24.spicyplayer.wear.settings.FontChoice
import com.tx24.spicyplayer.wear.settings.PhoneFont
import com.tx24.spicyplayer.wear.settings.WearSettings

/**
 * The app's look: black, since a watch is mostly black anyway (OLED), with the song's own colour
 * for the parts that should stand out. The lyrics keep the font the phone draws them with.
 */
internal object WearColors {
    val Background = Color(0xFF000000)
    val Surface = Color(0xFF15161A)
    val SurfaceHigh = Color(0xFF23252B)
    val Text = Color(0xFFF6F6F8)
    val TextDim = Color(0xFF8D9099)
    val TextFaint = Color(0xFF5A5D66)
    val Accent = Color(0xFF8B5CF6)
    val Unsung = Color(0x66FFFFFF)
}

/** The song's colour, for the transport and the accents. */
internal val LocalAccent = staticCompositionLocalOf { WearColors.Accent }

/** The lyrics font the phone app bundles, at the weights the renderer asks for. */
internal val LyricsFont = FontFamily(
    Font(R.font.lyrics_regular, FontWeight.Normal),
    Font(R.font.lyrics_medium, FontWeight.Medium),
    Font(R.font.lyrics_semibold, FontWeight.SemiBold),
    Font(R.font.lyrics_bold, FontWeight.Bold),
)

/** The typeface the lyrics are set in: the phone's own once it has come, else the bundled one. */
@Composable
internal fun lyricsFontFamily(settings: WearSettings): FontFamily = when (settings.font) {
    FontChoice.Bundled -> LyricsFont
    FontChoice.System -> FontFamily.Default
    FontChoice.Phone -> PhoneFont.family(LocalContext.current, settings.phoneFont) ?: LyricsFont
}

private val SpicyTypography = Typography(
    displayMedium = TextStyle(fontFamily = LyricsFont, fontWeight = FontWeight.Bold, fontSize = 34.sp),
    titleLarge = TextStyle(fontFamily = LyricsFont, fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
    titleMedium = TextStyle(fontFamily = LyricsFont, fontWeight = FontWeight.Medium, fontSize = 15.sp),
    bodyMedium = TextStyle(fontFamily = LyricsFont, fontWeight = FontWeight.Normal, fontSize = 13.sp),
    labelMedium = TextStyle(fontFamily = LyricsFont, fontWeight = FontWeight.Medium, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = LyricsFont, fontWeight = FontWeight.Medium, fontSize = 10.sp),
)

@Composable
internal fun SpicyWearTheme(accent: Color = WearColors.Accent, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAccent provides accent) {
        MaterialTheme(typography = SpicyTypography, content = content)
    }
}

/** The watch's own accent, from its theme, where Wear OS offers one. */
@Composable
internal fun watchAccent(): Color {
    val context = androidx.compose.ui.platform.LocalContext.current
    return androidx.compose.runtime.remember(context) {
        runCatching { androidx.wear.compose.material3.dynamicColorScheme(context)?.primary }
            .getOrNull() ?: WearColors.Accent
    }
}

/** The app's one bright colour: the song's, the watch's, or none of them. */
@Composable
internal fun appAccent(colors: List<Int>, style: com.tx24.spicyplayer.wear.settings.AccentStyle): Color {
    val watch = watchAccent()
    return when (style) {
        com.tx24.spicyplayer.wear.settings.AccentStyle.Song -> songAccent(colors, watch)
        com.tx24.spicyplayer.wear.settings.AccentStyle.Watch -> watch
        com.tx24.spicyplayer.wear.settings.AccentStyle.Mono -> Color(0xFFE9E9EC)
    }
}

/** The luminance that gives 4.5:1 against black, with a little to spare. */
private const val READABLE_LUMINANCE = 0.18f

/** The song's own accent, from the colours the phone read off the cover. */
internal fun songAccent(colors: List<Int>, fallback: Color = WearColors.Accent): Color {
    val argb = colors.firstOrNull() ?: return fallback
    val color = Color(argb)
    val luminance = 0.2126f * color.red + 0.7152f * color.green + 0.0722f * color.blue
    var accent = if (luminance >= 0.4f) color else lerp(color, Color.White, 0.5f)
    // And on until it reads as text on black (WCAG AA), which a mid grey or blue doesn't yet.
    while (accent.luminance() < READABLE_LUMINANCE) accent = lerp(accent, Color.White, 0.1f)
    return accent
}
