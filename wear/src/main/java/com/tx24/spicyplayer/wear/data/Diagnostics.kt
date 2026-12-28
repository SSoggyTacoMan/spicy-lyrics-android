package com.tx24.spicyplayer.wear.data

import android.os.Build
import android.os.SystemClock
import com.tx24.spicyplayer.wear.BuildConfig
import com.tx24.spicyplayer.wear.anim.FrameStats
import com.tx24.spicyplayer.wear.proto.WearProtocol
import com.tx24.spicyplayer.wear.settings.WearSettings
import java.util.concurrent.ConcurrentHashMap

/** What the watch knows about its own running, for Settings, the frame probe and bug reports. */
internal object Diagnostics {
    /** The lyrics' last drawn frames. */
    val frames = FrameStats()
    /** How much the looks are reduced for slow frames (0 is not at all), and the background's rate. */
    @Volatile var qualityLevel = 0
    @Volatile var backdropFps = 0
    /** The size of each payload last received from the phone, by path, in bytes. */
    val payloadBytes = ConcurrentHashMap<String, Int>()

    /** How long the last song's words took to measure, and how many rows it has. */
    @Volatile var measured = "none yet"

    fun quality(): String = if (qualityLevel == 0) "Full" else "Reduced, level $qualityLevel"

    /** The state in full as plain text, without names or IDs. */
    fun report(repository: WatchRepository, settings: WearSettings): String {
        val state = repository.state.value
        val sync = repository.sync
        val now = SystemClock.elapsedRealtime()
        return buildString {
            appendLine("Spicy Lyrics watch ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Watch: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Protocol: watch ${WearProtocol.VERSION}, phone ${state.phoneProtocol ?: "not heard"}")
            appendLine("Phone: " + if (state.connected) "connected" else if (state.phoneKnown) "not answering" else "not found")
            appendLine("Following: ${state.source.name.lowercase()}, lyrics ${state.lyrics?.status ?: "none"} ${state.lyrics?.type ?: ""}".trimEnd())
            appendLine("Clock: " + (if (sync.measured) "measured, ${sync.bestRttMs} ms round trip" else "wall clock") +
                repository.clockAgeMs(now)?.let { ", last ${it / 1_000} s ago" }.orEmpty())
            appendLine("Payloads: " + payloadBytes.entries.sortedBy { it.key }.joinToString { "${it.key} ${it.value} B" }.ifEmpty { "none yet" })
            appendLine("Look: " + when {
                !settings.phoneHasLook -> "none from the phone"
                !settings.sync.follows -> "not following the phone"
                else -> "from the phone, ${settings.sync.own.size} changed here" + if (settings.phoneFont.isNotEmpty()) ", with its font" else ""
            })
            appendLine("Measured: $measured")
            appendLine("Frames: ${frames.summary()}")
            append("Quality: ${quality()}, background $backdropFps fps")
        }
    }
}
