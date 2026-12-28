package com.tx24.spicyplayer.wear.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.hierarchicalFocusGroup
import androidx.wear.compose.foundation.pager.PagerDefaults
import androidx.wear.compose.foundation.pager.PagerState
import androidx.wear.compose.foundation.pager.VerticalPager
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import com.tx24.spicyplayer.wear.data.WatchRepository
import com.tx24.spicyplayer.wear.settings.WearSettings
import com.tx24.spicyplayer.wear.ui.CommandNote
import com.tx24.spicyplayer.wear.ui.VolumeNote
import com.tx24.spicyplayer.wear.ui.lyrics.LyricsFrame
import com.tx24.spicyplayer.wear.ui.theme.LocalWatchMetrics
import kotlin.math.abs
import kotlinx.coroutines.delay

/** The player's three pages, top to bottom: the list (swipe down), the controls, and the cover (swipe up). */
internal object PlayerLayout {
    const val BROWSE = 0
    const val PLAYER = 1
    const val COVER = 2
    const val PAGES = 3
}

@Composable
internal fun PlayerPages(
    state: WatchRepository.State,
    repository: WatchRepository,
    settings: WearSettings,
    frame: LyricsFrame,
    seek: SeekMode,
    pager: PagerState,
    /** The player is the page on the screen, so the crown is its. */
    active: Boolean,
    secVersion: Long,
    preview: (Long) -> Pair<Int, String>?,
    /** The crown's last volume step, and how many there have been. */
    volume: Pair<Int, Int>,
    onLyrics: () -> Unit,
    onOpen: (PlayerPage) -> Unit,
    onSearch: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        VerticalPager(
            state = pager,
            flingBehavior = PagerDefaults.snapFlingBehavior(state = pager),
            rotaryScrollableBehavior = null,
            userScrollEnabled = !seek.active,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val current = active && pager.currentPage == page
            Box(Modifier.fillMaxSize().hierarchicalFocusGroup(current)) {
                when (page) {
                    PlayerLayout.BROWSE -> BrowsePage(state, repository, settings, onOpen, onSearch)
                    // Focus stays in the page, so the crown's turns come by whoever listens above.
                    PlayerLayout.PLAYER -> Box(Modifier.fillMaxSize().requestFocusOnHierarchyActive().focusable()) {
                        Player(
                            state, repository, settings, frame, seek, overlay = false, open = 1f, secVersion = secVersion,
                            preview = preview, onDone = onLyrics, onOpen = onOpen,
                        )
                    }
                    else -> Box(Modifier.fillMaxSize().requestFocusOnHierarchyActive().focusable()) {
                        CoverPage(state, repository, settings)
                    }
                }
            }
        }
        if (!seek.active) PageDots(pager, Modifier.align(Alignment.Center))
        if (volume.first != 0) VolumeNote(state, volume.first)
        else CommandNote(state, repository, settings.haptics, Modifier.align(Alignment.BottomCenter))
    }
}

/** Which of the pages is up, on the right by the crown. They sit back once the page has settled. */
@Composable
private fun PageDots(pager: PagerState, modifier: Modifier) {
    val d = LocalWatchMetrics.current.diameterDp.dp
    var awake by remember { mutableStateOf(true) }
    LaunchedEffect(pager.isScrollInProgress, pager.currentPage) {
        awake = true
        if (!pager.isScrollInProgress) {
            delay(DOTS_AWAKE_MS)
            awake = false
        }
    }
    val alpha by animateFloatAsState(if (awake) 1f else 0.7f, tween(400), label = "dots")
    Canvas(modifier.offset(x = d * DOTS_X).size(width = 8.dp, height = 32.dp).graphicsLayer { this.alpha = alpha }) {
        val at = pager.currentPage + pager.currentPageOffsetFraction
        repeat(PlayerLayout.PAGES) { i ->
            val near = (1f - abs(i - at)).coerceIn(0f, 1f)
            drawCircle(
                lerp(Color.White.copy(alpha = 0.35f), Color.White, near),
                radius = (2.1f + 0.9f * near).dp.toPx(),
                center = Offset(size.width / 2f, size.height / 2f + (i - 1) * 9.dp.toPx()),
            )
        }
    }
}

private const val DOTS_AWAKE_MS = 1_600L
/** Halfway between the progress ring and the skip glyph, clear of both, from the middle as a share of the screen. */
private const val DOTS_X = 0.406f
