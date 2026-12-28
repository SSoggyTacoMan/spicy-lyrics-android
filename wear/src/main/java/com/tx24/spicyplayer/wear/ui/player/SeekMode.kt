package com.tx24.spicyplayer.wear.ui.player

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tx24.spicyplayer.wear.anim.SeekDial
import kotlinx.coroutines.delay

/** The player while it seeks: a [SeekDial], open or not, as state the player draws. */
@Stable
internal class SeekMode {
    private var dial: SeekDial? = null
    var targetMs by mutableStateOf<Long?>(null)
        private set
    /** Opened by holding play, so it says how it works; a finger on the ring needs no telling. */
    var held by mutableStateOf(false)
        private set
    /** Where it was let go, until the page has taken the song there. */
    var chosen by mutableStateOf<Long?>(null)

    val active: Boolean get() = targetMs != null
    private fun now() = SystemClock.elapsedRealtime()

    fun open(positionMs: Long, durationMs: Long, held: Boolean) {
        dial = SeekDial(durationMs, positionMs, now())
        this.held = held
        targetMs = dial?.targetMs
    }

    fun press() = change { it.press(now()) }
    fun point(x: Float, y: Float, radius: Float) = change { it.point(x, y, radius, now()) }
    fun put(share: Float) = change { it.put(share, now()) }
    fun step(steps: Int) = change { it.step(steps, now()) }
    fun lift() = settle(dial?.lift(now()))
    fun idle() = settle(dial?.idle(now()))

    fun close() {
        dial = null
        targetMs = null
        held = false
    }

    private inline fun change(block: (SeekDial) -> Unit) {
        val dial = dial ?: return
        block(dial)
        targetMs = dial.targetMs
    }

    private fun settle(next: SeekDial.Next?) {
        when (next) {
            SeekDial.Next.SEEK -> {
                chosen = targetMs
                close()
            }
            SeekDial.Next.LEAVE -> close()
            SeekDial.Next.WAIT, null -> Unit
        }
    }
}

/** Takes what [seek] settles on to [onSeek], and closes a dial that's left alone or whose [song] has gone. */
@Composable
internal fun SeekModeEffects(seek: SeekMode, song: String?, onSeek: (Long) -> Unit) {
    LaunchedEffect(song) { seek.close() }
    LaunchedEffect(seek.active) {
        while (seek.active) {
            delay(120)
            seek.idle()
        }
    }
    LaunchedEffect(seek.chosen) {
        seek.chosen?.let {
            seek.chosen = null
            onSeek(it)
        }
    }
}
