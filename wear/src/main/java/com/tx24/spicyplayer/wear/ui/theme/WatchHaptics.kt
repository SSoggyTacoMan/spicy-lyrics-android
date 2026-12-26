package com.tx24.spicyplayer.wear.ui.theme

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlinx.coroutines.delay

/**
 * The watch's few haptics, one meaning each: a detent under the crown or a snap, a lyric line
 * being reached, a choice taken, and something refused.
 */
internal object WatchHaptics {
    val Detent = HapticFeedbackType.SegmentFrequentTick
    val Line = HapticFeedbackType.SegmentTick
    val Confirm = HapticFeedbackType.Confirm
    val Refused = HapticFeedbackType.Reject

    /** Each of them in turn, for Settings. */
    suspend fun preview(haptic: HapticFeedback) {
        for (type in listOf(Detent, Line, Confirm, Refused)) {
            haptic.performHapticFeedback(type)
            delay(450)
        }
    }
}
