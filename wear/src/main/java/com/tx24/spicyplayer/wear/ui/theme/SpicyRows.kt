package com.tx24.spicyplayer.wear.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text

// The rows of a settings list: sections, choices, switches, plates and buttons.

/** A section's icon and title, after a hairline, as the phone's are. */
@Composable
internal fun SpicySection(text: String, icon: ImageVector) {
    val ink = SpicyInk
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.padding(top = 8.dp).fillMaxWidth(0.6f).height(1.dp).background(ink.hairline))
        Row(
            Modifier.padding(top = 8.dp, bottom = 2.dp).semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = ink.secondary, modifier = Modifier.padding(end = 5.dp).size(13.dp))
            Text(text, style = SpicyText.Headline.copy(color = ink.primary, fontSize = 14.sp, letterSpacing = (-0.005).em))
        }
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
            .heightIn(min = 48.dp)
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
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** A row's label over its value. */
@Composable
internal fun RowScope.SpicyLabelValue(label: String, value: String?, changed: Boolean = false) {
    val ink = SpicyInk
    Column(Modifier.weight(1f).then(if (changed) Modifier.semantics { stateDescription = "Changed" } else Modifier)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = SpicyText.Body.copy(color = ink.primary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            // A quiet dot on a row that isn't how a new install has it.
            if (changed) Box(Modifier.padding(start = 5.dp).size(5.dp).clip(RoundedCornerShape(50)).background(ink.secondary))
        }
        if (value != null) {
            Text(value, style = SpicyText.Footnote.copy(color = ink.secondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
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
    if (open) {
        Dialog(onDismissRequest = { open = false }) {
            WithInk(ink) { ChoiceMenu(label, value, choices, onPick = { onPick(it); open = false }) }
        }
    }
}

/** The menu a [Picker] opens: a dark plate with a hairline edge, as the phone's select menus are. */
@Composable
private fun <T> ChoiceMenu(label: String, value: String, choices: List<Pair<String, T>>, onPick: (T) -> Unit) {
    val ink = SpicyInk
    val plate = RoundedCornerShape(22.dp)
    val haptic = LocalHapticFeedback.current
    Column(
        Modifier
            .fillMaxWidth(0.84f)
            .clip(plate)
            .background(MENU_FILL)
            .border(1.dp, ink.hairlineStrong, plate)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 6.dp),
    ) {
        Text(
            label,
            style = SpicyText.Footnote.copy(color = ink.secondary, fontWeight = FontWeight.SemiBold),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
        )
        choices.forEach { (text, choice) ->
            val selected = text == value
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (pressed) ink.tintPressed else Color.Transparent)
                    .selectable(selected, interaction, indication = null, role = Role.RadioButton) {
                        haptic.performHapticFeedback(WatchHaptics.Line)
                        onPick(choice)
                    }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text,
                    style = SpicyText.Body.copy(
                        color = if (selected) ink.primary else ink.secondary,
                        fontSize = 13.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    modifier = Modifier.weight(1f),
                )
                if (selected) {
                    Icon(Glyphs.Check, contentDescription = null, tint = ink.primary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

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
    SpicySurface(onClick = onClick, modifier = Modifier.size(34.dp), horizontalPadding = 0.dp, minHeight = 34.dp) {
        Icon(glyph, contentDescription = description, tint = SpicyInk.primary, modifier = Modifier.size(16.dp))
    }
}

/** A flat full-width button; [primary] takes the lavender call to action. */
@Composable
internal fun SpicyWideButton(text: String, primary: Boolean = false, onClick: () -> Unit) {
    SpicyButton(text, onClick = onClick, primary = primary, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp))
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
            .padding(horizontal = 14.dp, vertical = 3.dp),
        content = content,
    )
}

/** The select menus' plate: a near-opaque dark grey, as on the phone. */
private val MENU_FILL = Color(30, 30, 34).copy(alpha = 0.98f)
