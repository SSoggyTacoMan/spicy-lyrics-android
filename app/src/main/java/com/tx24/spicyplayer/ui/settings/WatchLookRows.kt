package com.tx24.spicyplayer.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Flare
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Height
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.MotionPhotosPaused
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.tx24.spicyplayer.lyrics.LyricsState
import com.tx24.spicyplayer.lyrics.TimedLine
import com.tx24.spicyplayer.lyrics.TimedWord
import com.tx24.spicyplayer.lyrics.spicy.animation.BloomMotion
import com.tx24.spicyplayer.lyrics.spicy.canvas.LyricsLayoutCalculator
import com.tx24.spicyplayer.lyrics.spicy.models.LineRole
import com.tx24.spicyplayer.playback.PlayerUiState
import com.tx24.spicyplayer.ui.background.SpicySessionBackground
import com.tx24.spicyplayer.ui.components.LocalSettingsQuery
import com.tx24.spicyplayer.ui.components.SettingRow
import com.tx24.spicyplayer.ui.components.SettingsSection
import com.tx24.spicyplayer.ui.components.SpicyBipolarSlider
import com.tx24.spicyplayer.ui.components.SpicyButton
import com.tx24.spicyplayer.ui.components.SpicySelect
import com.tx24.spicyplayer.ui.components.ToggleRow
import com.tx24.spicyplayer.ui.theme.SpicyColors
import com.tx24.spicyplayer.ui.theme.SpicySpacing
import com.tx24.spicyplayer.ui.theme.SpicyType
import com.tx24.spicyplayer.wear.WatchLooks
import com.tx24.spicyplayer.wear.WatchState
import com.tx24.spicyplayer.wear.WearBridge
import com.tx24.spicyplayer.wear.settings.Alignment as LyricAlignment
import com.tx24.spicyplayer.wear.settings.BackgroundDim
import com.tx24.spicyplayer.wear.settings.BackgroundStyle
import com.tx24.spicyplayer.wear.settings.EffectLevel
import com.tx24.spicyplayer.wear.settings.FontChoice
import com.tx24.spicyplayer.wear.settings.LineSpacing
import com.tx24.spicyplayer.wear.settings.LineWidth
import com.tx24.spicyplayer.wear.settings.LinesShown
import com.tx24.spicyplayer.wear.settings.LookMetrics
import com.tx24.spicyplayer.wear.settings.LookSetting
import com.tx24.spicyplayer.wear.settings.LookSettings
import com.tx24.spicyplayer.wear.settings.MotionStyle
import com.tx24.spicyplayer.wear.settings.RomanizationMode
import com.tx24.spicyplayer.wear.settings.TextSize
import com.tx24.spicyplayer.wear.settings.TranslationMode
import com.tx24.spicyplayer.wear.settings.WatchLook
import kotlinx.coroutines.delay

/** How the watch looks, shown and chosen here: Settings → Device → Watch → How it looks. */
@Composable
internal fun WatchLookSection(state: PlayerUiState, watch: WatchState, enabled: Boolean) {
    val looks = WearBridge.looks
    val look by looks.state.collectAsState()
    SettingsSection("How it looks") {
        WatchPreview(look, state)
        WatchStatusText.lookNote(watch, look)?.let { note ->
            if (LocalSettingsQuery.current.isBlank()) Text(note, style = SpicyType.Caption, color = SpicyColors.TextSecondary, modifier = Modifier.padding(bottom = SpicySpacing.S2))
        }
        ToggleRow(
            label = "Keep the watch in step",
            checked = look.follow,
            onCheckedChange = looks::setFollow,
            description = "Changes here, and to your phone's own lyrics settings, reach the watch by themselves. What you change on the watch stays.",
            searchDescription = "Sync settings to the watch. Follow the phone's look.",
            icon = Icons.Rounded.Sync,
            enabled = enabled,
        )
        SendRow(looks, enabled)
        Choice(looks, look, LookSettings.textSize, TextSize.entries, "Text size", "How large the words are on the watch.", Icons.Rounded.FormatSize, enabled) { it.label }
        FontRow(looks, look, enabled)
        Choice(looks, look, LookSettings.motionStyle, MotionStyle.entries, "Style", "Bloom fills each line behind one soft edge; Spring lifts word by word.", Icons.Rounded.Style, enabled) { it.label }
        Choice(looks, look, LookSettings.romanizationMode, RomanizationMode.entries, "Romanization", "Where the pronunciation goes on the watch.", Icons.Rounded.RecordVoiceOver, enabled) { it.label }
        Choice(looks, look, LookSettings.translationMode, TranslationMode.entries, "Translation", "Where the translation goes on the watch.", Icons.Rounded.Translate, enabled) { it.label }
        Choice(looks, look, LookSettings.background, BackgroundStyle.entries, "Background", "What is behind the lyrics on the watch.", Icons.Rounded.Wallpaper, enabled) { it.label }
        MoreOptions("Lines, alignment, motion, glow, dimming, delay, haptics, keeping the screen on") {
            Choice(looks, look, LookSettings.linesShown, LinesShown.entries, "Lines on screen", "The line being sung, alone or with the ones around it.", Icons.Rounded.Notes, enabled) { it.label }
            Choice(looks, look, LookSettings.lineWidth, LineWidth.entries, "Line width", "A narrower column wraps sooner.", Icons.Rounded.LinearScale, enabled) { it.label }
            Choice(looks, look, LookSettings.lineSpacing, LineSpacing.entries, "Line spacing", "The room between lines.", Icons.Rounded.Height, enabled) { it.label }
            Choice(looks, look, LookSettings.alignment, LyricAlignment.entries, "Alignment", "Which side the lines lean to.", Icons.Rounded.FormatAlignRight, enabled) { it.label }
            Choice(looks, look, LookSettings.effects, EffectLevel.entries, "Motion", "All of the words' motion, all but the halos, or none.", Icons.Rounded.Animation, enabled) { it.label }
            Switch(looks, look, LookSettings.glow, "Glow", "Words glow as they are sung.", Icons.Rounded.Flare, enabled)
            Switch(looks, look, LookSettings.fadePrevious, "Fade sung lines", "Lines already sung fade away.", Icons.Rounded.VisibilityOff, enabled)
            Switch(looks, look, LookSettings.interludeDots, "Break dots", "Three dots count down a break in the singing.", Icons.Rounded.MotionPhotosPaused, enabled)
            Switch(looks, look, LookSettings.backgroundVocals, "Background vocals", "Show them under the line they go with.", Icons.Rounded.Layers, enabled)
            Choice(looks, look, LookSettings.backgroundDim, BackgroundDim.entries, "Dim", "How far the background steps back from the words.", Icons.Rounded.BlurOn, enabled) { it.label }
            Switch(looks, look, LookSettings.motion, "Moving background", "The background flows with the music. Off saves the watch's battery.", Icons.Rounded.Waves, enabled)
            SettingRow(
                label = "Watch lyrics delay",
                description = "Shifts the lyrics on the watch only, on top of this phone's own delays. Above zero shows them later.",
                icon = Icons.Rounded.Timer,
                stacked = true,
                enabled = enabled,
            ) {
                SpicyBipolarSlider(look.look[LookSettings.delayMs], LookSettings.DELAY_RANGE, 50, { looks.set(look, LookSettings.delayMs, it) }, unit = "ms", enabled = enabled)
            }
            Switch(looks, look, LookSettings.haptics, "Watch haptics", "A soft tick with each new line, and on the crown and buttons.", Icons.Rounded.TouchApp, enabled)
            Switch(looks, look, LookSettings.keepScreenOn, "Keep the watch's screen on", "While a song plays with the watch app open.", Icons.Rounded.StayCurrentPortrait, enabled)
        }
    }
}

/** What the phone's own settings suggest isn't kept as a choice, so it goes on following them. */
private fun <T : Any> WatchLooks.set(state: WatchLooks.State, setting: LookSetting<T>, value: T) =
    pick(setting, value.takeIf { it != state.fromPhone[setting] })

@Composable
private fun <T : Any> Choice(
    looks: WatchLooks,
    state: WatchLooks.State,
    setting: LookSetting<T>,
    options: List<T>,
    label: String,
    description: String,
    icon: ImageVector,
    enabled: Boolean,
    name: (T) -> String,
) = SettingRow(label = label, description = description, icon = icon, enabled = enabled) {
    SpicySelect(
        value = setting.encode(state.look[setting]),
        options = options.map(setting::encode),
        labels = options.map(name),
        onChange = { text -> setting.decode(text)?.let { looks.set(state, setting, it) } },
        enabled = enabled,
    )
}

@Composable
private fun Switch(looks: WatchLooks, state: WatchLooks.State, setting: LookSetting<Boolean>, label: String, description: String, icon: ImageVector, enabled: Boolean) =
    ToggleRow(label, state.look[setting], { looks.set(state, setting, it) }, description = description, icon = icon, enabled = enabled)

@Composable
private fun FontRow(looks: WatchLooks, state: WatchLooks.State, enabled: Boolean) {
    val offered = FontChoice.entries.filter { it != FontChoice.Phone || state.fontName != null && !state.fontTooBig }
    Choice(
        looks, state, LookSettings.font, offered, "Font",
        if (state.fontTooBig) "${state.fontName} is over 6 MB, too big to send to the watch." else "The bundled font, the watch's own, or the one you picked for your phone's lyrics.",
        Icons.Rounded.FontDownload, enabled,
    ) { if (it == FontChoice.Phone) state.fontName ?: it.label else if (it == FontChoice.System) "Watch's own" else it.label }
}

@Composable
private fun SendRow(looks: WatchLooks, enabled: Boolean) {
    var sent by remember { mutableStateOf(false) }
    LaunchedEffect(sent) {
        if (sent) {
            delay(2_000)
            sent = false
        }
    }
    SettingRow(
        label = "Send to watch",
        description = "Makes the watch match this once, over anything changed on it. It waits for the watch if it's away.",
        icon = Icons.Rounded.Sync,
        enabled = enabled,
    ) {
        SpicyButton(if (sent) "Sent" else "Send", onClick = { looks.replace(); sent = true }, enabled = enabled && !sent)
    }
}

/** The watch's screen at its own proportions, with the song that's on (or a sample) set as it will be there. */
@Composable
private fun WatchPreview(state: WatchLooks.State, player: PlayerUiState) {
    if (LocalSettingsQuery.current.isNotBlank()) return
    val look = state.look
    val lines = remember(player.lyrics) { previewLines((player.lyrics as? LyricsState.Ready)?.lines) }
    val context = LocalContext.current
    val customFile = remember(state) { WearBridge.looks.fontFile?.name.orEmpty() }
    val font = when (look[LookSettings.font]) {
        FontChoice.Bundled -> LyricsLayoutCalculator.bundledFontFamily
        FontChoice.System -> FontFamily.Default
        FontChoice.Phone -> remember(customFile) { LyricsFontFile.family(context, customFile) } ?: LyricsLayoutCalculator.bundledFontFamily
    }
    val background = look[LookSettings.background]
    Box(Modifier.fillMaxWidth().padding(vertical = SpicySpacing.S3), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(PREVIEW_DP.dp)
                .clip(CircleShape)
                .background(Color.Black)
                .border(1.dp, SpicyColors.Hairline, CircleShape)
                .clearAndSetSemantics { contentDescription = "Preview of the lyrics on the watch" },
            contentAlignment = Alignment.Center,
        ) {
            if (background != BackgroundStyle.Black) SpicySessionBackground(
                artwork = player.artwork,
                artworkUri = player.artworkUri,
                isPlaying = player.isPlaying,
                hasSession = player.sourcePackage != null,
                modifier = Modifier.fillMaxSize(),
                type = when (background) {
                    BackgroundStyle.Kawarp -> BackgroundType.Default
                    BackgroundStyle.Cover -> BackgroundType.CoverArt
                    else -> BackgroundType.Color
                },
                animate = look[LookSettings.motion],
                blurDp = if (background == BackgroundStyle.Kawarp) DEFAULT_DYNAMIC_BLUR else 8,
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = look[LookSettings.backgroundDim].alpha)))
            Box(Modifier.fillMaxSize().background(Brush.radialGradient(0.62f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f))))
            // The watch leaves its font scale out of the lyrics unless it's told to follow it.
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1f)) {
                PreviewLines(look, lines, font)
            }
        }
    }
}

@Composable
private fun PreviewLines(look: WatchLook, lines: List<TimedLine>, font: FontFamily) {
    val beside = look[LookSettings.linesShown].beside
    val size = PREVIEW_DP * LookMetrics.textShare(look)
    val gapEm = if (look[LookSettings.motionStyle] == MotionStyle.Spring) BloomMotion.SPRING_GAP_EM else BloomMotion.GAP_EM
    val (across, textAlign) = when (look[LookSettings.alignment]) {
        LyricAlignment.Start -> Alignment.Start to TextAlign.Start
        LyricAlignment.Center -> Alignment.CenterHorizontally to TextAlign.Center
        LyricAlignment.End -> Alignment.End to TextAlign.End
    }
    val middle = lines.size / 2
    Column(
        Modifier.requiredWidth((PREVIEW_DP * minOf(LookMetrics.columnShare(look[LookSettings.linesShown], look[LookSettings.lineWidth]), MAX_COLUMN_SHARE)).dp),
        horizontalAlignment = across,
        verticalArrangement = Arrangement.spacedBy((size * gapEm * look[LookSettings.lineSpacing].scale).dp),
    ) {
        for (i in (middle - beside)..(middle + beside)) {
            val line = lines.getOrNull(i) ?: continue
            val sung = i == middle
            val scale = if (sung) 1f else LookMetrics.NEIGHBOUR_SCALE
            val style = TextStyle(
                fontFamily = font, fontWeight = FontWeight.Bold, textAlign = textAlign,
                fontSize = with(LocalDensity.current) { (size * scale).dp.toSp() },
                lineHeight = with(LocalDensity.current) { (size * scale * 1.14f).dp.toSp() },
            )
            Column(horizontalAlignment = across) {
                Text(lineText(line, look, sung), style = style, maxLines = if (sung) 2 else 1, overflow = TextOverflow.Ellipsis)
                val under = style.copy(fontSize = style.fontSize * LookMetrics.UNDER_SCALE, lineHeight = style.lineHeight * LookMetrics.UNDER_SCALE, fontWeight = FontWeight.Medium)
                underLines(line, look).forEach {
                    Text(it, style = under, color = Color.White.copy(alpha = if (sung) 0.8f else UNSUNG * LookMetrics.NEIGHBOUR_FADE), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private fun romanized(line: TimedLine): String? = line.words.takeIf { words -> words.any { !it.romanized.isNullOrBlank() } }?.let { joined(it) { word -> word.romanized ?: word.text } }

private fun joined(words: List<TimedWord>, text: (TimedWord) -> String): String = buildString {
    words.forEach { word ->
        if (isNotEmpty() && !word.attached) append(' ')
        append(text(word))
    }
}

/** The line as the watch sets it; the sung one is half way through its words. */
private fun lineText(line: TimedLine, look: WatchLook, sung: Boolean) = buildAnnotatedString {
    val translated = line.translation?.takeIf { it.isNotBlank() && look[LookSettings.translationMode] == TranslationMode.Replace }
    val text = translated
        ?: romanized(line)?.takeIf { look[LookSettings.romanizationMode] == RomanizationMode.Replace }
        ?: joined(line.words) { it.text }
    val lit = if (!sung) 0 else if (translated != null) text.length else (text.length / 2).let { half -> text.indexOf(' ', half).takeIf { it > 0 } ?: half }
    withStyle(SpanStyle(Color.White)) { append(text.take(lit)) }
    withStyle(SpanStyle(Color.White.copy(alpha = if (sung) UNSUNG else UNSUNG * LookMetrics.NEIGHBOUR_FADE))) { append(text.drop(lit)) }
}

private fun underLines(line: TimedLine, look: WatchLook): List<String> = listOfNotNull(
    romanized(line)?.takeIf { look[LookSettings.romanizationMode] == RomanizationMode.Under },
    line.translation?.takeIf { it.isNotBlank() && look[LookSettings.translationMode] == TranslationMode.Under },
)

/** Five lines from the middle of the song, or a sample with a pronunciation and a translation to place. */
private fun previewLines(lines: List<TimedLine>?): List<TimedLine> {
    val sung = lines.orEmpty().filter { it.role == LineRole.LEAD && it.words.isNotEmpty() }
    if (sung.size < 5) return SAMPLE_LINES
    return sung.drop(sung.size / 2 - 2).take(5)
}

private fun sample(text: String, romanized: String, translation: String) =
    TimedLine(0L, 0L, listOf(TimedWord(text, 0L, 0L, attached = false, romanized = romanized)), translation = translation)

private val SAMPLE_LINES = listOf(
    sample("空を見上げて", "sora wo miagete", "Looking up at the sky"),
    sample("星が見えるよ", "hoshi ga mieru yo", "I can see the stars"),
    sample("ここにいるよ", "koko ni iru yo", "I'm right here"),
    sample("また明日ね", "mata ashita ne", "See you tomorrow"),
    sample("おやすみ", "oyasumi", "Good night"),
)

/** About a 44 mm watch's size on the phone's screen. */
private const val PREVIEW_DP = 220f
/** The column stays this far inside the circle, as on the watch. */
private const val MAX_COLUMN_SHARE = 0.85f
private const val UNSUNG = 0.42f
