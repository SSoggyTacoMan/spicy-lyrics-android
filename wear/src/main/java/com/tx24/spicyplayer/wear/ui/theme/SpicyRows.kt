package com.tx24.spicyplayer.wear.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Dialog
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.tx24.spicyplayer.wear.settings.WearSettings

// The rows of a settings page: choices, switches, plates and buttons.

/** A row of the settings' menu: the page's glyph on a soft disc, its name, and how it's set now. */
@Composable
internal fun SpicyMenuRow(icon: ImageVector, label: String, summary: String, onClick: () -> Unit) {
    val ink = SpicyInk
    SpicyRow(onClick = onClick) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(ink.tintPressed), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = ink.primary, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(12.dp))
        SpicyLabelValue(label, summary)
    }
}

/**
 * A settings row: a tinted rounded plate with a hairline ring, brightening while held, holding
 * [content]. Tapping it runs [onClick].
 */
@Composable
internal fun SpicyRow(
    onClick: (() -> Unit)?,
    role: Role = Role.Button,
    /** A switch's state, read out by TalkBack. */
    checked: Boolean? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val ink = SpicyInk
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RowShape)
            .background(if (pressed) ink.tintPressed else ink.tint)
            .border(1.dp, if (pressed) ink.hairlineStrong else ink.hairline, RowShape)
            .then(
                when {
                    onClick == null -> Modifier
                    checked != null -> Modifier.toggleable(checked, interaction, indication = null, role = role) {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onClick()
                    }
                    else -> Modifier.clickable(interaction, indication = null, role = role) {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onClick()
                    }
                },
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** A row's label over its value. A label too long for two lines rolls along one instead. */
@Composable
internal fun RowScope.SpicyLabelValue(label: String, value: String?, changed: Boolean = false) {
    val ink = SpicyInk
    val style = SpicyText.Body.copy(color = ink.primary, fontSize = 15.sp, lineHeight = 1.2.em, fontWeight = FontWeight.Medium)
    val still = WearSettings.of(LocalContext.current).reducedMotion
    var cut by remember(label) { mutableStateOf(false) }
    Column(Modifier.weight(1f).then(if (changed) Modifier.semantics { stateDescription = "Changed" } else Modifier)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (cut && !still) RollingLine(label, style, Modifier.weight(1f, fill = false))
            else Text(
                label, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (it.hasVisualOverflow) cut = true },
                modifier = Modifier.weight(1f, fill = false),
            )
            // A quiet dot on a row that isn't how a new install has it.
            if (changed) Box(Modifier.padding(start = 5.dp).size(5.dp).clip(RoundedCornerShape(50)).background(ink.secondary))
        }
        if (value != null) RollingLine(value, SpicyText.Footnote.copy(color = ink.secondary), Modifier.fillMaxWidth())
    }
}

/** A [RollingText] set back by its own edge, to start where plain text beside it does. */
@Composable
private fun RollingLine(text: String, style: TextStyle, modifier: Modifier) = BoxWithConstraints(modifier) {
    RollingText(
        text, style, maxWidth + ROLL_EDGE,
        Modifier.wrapContentWidth(Alignment.Start, unbounded = true).offset(x = -ROLL_EDGE), alignment = Alignment.CenterStart,
    )
}

/** A setting with a fixed list of choices: a row that opens a menu of them, the chosen one ticked. */
@Composable
internal fun <T> SpicyPicker(
    label: String,
    value: String,
    choices: List<Pair<String, T>>,
    changed: Boolean = false,
    onPick: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val ink = SpicyInk
    SpicyRow(onClick = { open = true }, role = Role.DropdownList) {
        SpicyLabelValue(label, value, changed)
        Icon(Glyphs.Chevron, contentDescription = null, tint = ink.secondary, modifier = Modifier.size(16.dp))
    }
    Dialog(visible = open, onDismissRequest = { open = false }) {
        WithInk(ink) { ChoicePage(label, value, choices, onPick = { onPick(it); open = false }) }
    }
}

/** What a [SpicyPicker] opens: the choices over the whole screen, the chosen one lit. Swiping it away leaves things be. */
@Composable
private fun <T> ChoicePage(label: String, value: String, choices: List<Pair<String, T>>, onPick: (T) -> Unit) {
    val ink = SpicyInk
    val haptic = LocalHapticFeedback.current
    // Opens on the chosen one; the title is the first item.
    val listState = rememberScalingLazyListState(initialCenterItemIndex = choices.indexOfFirst { it.first == value }.coerceAtLeast(0) + 1)
    ScreenScaffold(scrollState = listState) { padding ->
        ScalingLazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().drawBehind { drawBrandRamp() },
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item { SpicyPageTitle(label) }
            items(choices) { (text, choice) ->
                val selected = text == value
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RowShape)
                        .background(if (selected) ink.fill else if (pressed) ink.tintPressed else ink.tint)
                        .selectable(selected, interaction, indication = null, role = Role.RadioButton) {
                            haptic.performHapticFeedback(WatchHaptics.Line)
                            onPick(choice)
                        }
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text,
                        style = SpicyText.Body.copy(color = if (selected) ink.onFill else ink.primary, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                        modifier = Modifier.weight(1f),
                    )
                    if (selected) Icon(Glyphs.Check, contentDescription = null, tint = ink.onFill, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/** The name at the top of a settings page. */
@Composable
internal fun SpicyPageTitle(text: String) = Text(
    text,
    style = SpicyText.Title.copy(color = SpicyInk.primary, fontSize = 18.sp, letterSpacing = (-0.01).em, textAlign = TextAlign.Center),
    modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 6.dp).semantics { heading() },
)

/** A row with the phone's toggle; the whole row flips it. */
@Composable
internal fun SpicyToggleRow(label: String, checked: Boolean, changed: Boolean = false, onChange: (Boolean) -> Unit) {
    val haptic = LocalHapticFeedback.current
    SpicyRow(
        onClick = {
            haptic.performHapticFeedback(if (!checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
            onChange(!checked)
        },
        role = Role.Switch,
        checked = checked,
    ) {
        SpicyLabelValue(label, null, changed)
        Spacer(Modifier.width(8.dp))
        SpicyToggle(checked)
    }
}

@Composable
internal fun SpicyStepButton(glyph: ImageVector, description: String, onClick: () -> Unit) {
    SpicySurface(onClick = onClick, modifier = Modifier.size(42.dp), horizontalPadding = 0.dp, minHeight = 42.dp) {
        Icon(glyph, contentDescription = description, tint = SpicyInk.primary, modifier = Modifier.size(16.dp))
    }
}

/** A flat full-width button; [primary] takes the lavender call to action. */
@Composable
internal fun SpicyWideButton(text: String, primary: Boolean = false, onClick: () -> Unit) {
    SpicyButton(text, onClick = onClick, primary = primary, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp))
}

/** A tinted plate for text, not a control. */
@Composable
internal fun SpicyPlate(content: @Composable ColumnScope.() -> Unit) {
    val ink = SpicyInk
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RowShape)
            .background(ink.tint)
            .border(1.dp, ink.hairline, RowShape)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        content = content,
    )
}
