package com.tx24.spicyplayer.widget

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.tx24.spicyplayer.BuildConfig
import com.tx24.spicyplayer.lyrics.LocalLyricsStore
import com.tx24.spicyplayer.lyrics.LyricsFolder
import com.tx24.spicyplayer.lyrics.LyricsNotices
import com.tx24.spicyplayer.lyrics.LyricsState
import com.tx24.spicyplayer.lyrics.NextLyricsBackend
import com.tx24.spicyplayer.lyrics.NoticeKind
import com.tx24.spicyplayer.playback.AutomaticTranslation
import com.tx24.spicyplayer.lyrics.RemoteLyricsAdapter
import com.tx24.spicyplayer.network.data.LyricsLookupRequest
import com.tx24.spicyplayer.network.data.ProviderResult
import com.tx24.spicyplayer.network.data.RemoteLyricsQuality
import com.tx24.spicyplayer.network.data.RemoteLyricsResolution
import com.tx24.spicyplayer.network.data.RemoteLyricsSelection
import com.tx24.spicyplayer.playback.RapidSwitchGate
import com.tx24.spicyplayer.wear.WatchPayloads
import com.tx24.spicyplayer.wear.proto.WearLookupStep
import com.tx24.spicyplayer.playback.deviceOffline
import com.tx24.spicyplayer.playback.savedLyricsFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Finds the playing song's lyrics for the widget while the lyrics screen is closed, in the
 * screen's order: the Lyrics Manager (a saved song, then the lyrics folder), the source chosen for
 * the song, the disk cache, then the sources. What the sources answer goes into the same disk
 * cache, so the screen opens on it. Only the screen's in-memory picks (a just-once upload) are
 * left out; while the screen is up it hands the widget its own pick instead.
 */
internal class BackgroundLyrics(context: Context) {
    sealed interface Result {
        data class Found(val lyrics: LyricsState.Ready, val sourceId: String = "") : Result
        /** The sources answered, and none has the song. */
        data object None : Result
        /** No answer, with the notice the lyrics screen would show for it. */
        data class Failed(val notice: LyricsState.Error) : Result
    }

    private val context = context.applicationContext
    private val translation by lazy { AutomaticTranslation.of(this.context) }
    private val gate = RapidSwitchGate(windowMs = 1_000L, backoffMs = 400L)
    /** The backend, with the Spicy Lyrics key it was built for: rebuilt when the key changes. */
    private var backend: Pair<String, NextLyricsBackend>? = null

    /**
     * [romanize]: romanize on the device too (only when a widget shows it: it loads a large dictionary for Japanese).
     * [manualSpotifyId]: the Spotify ID the user set for the song, whose picks are stored apart.
     * [force]: drop the song's cached pick first, so the sources are asked again.
     * [onStep] hears how it's getting on, on the lookup's own thread: the step, and for the
     * sources how many have answered of how many.
     * [onFound] gets timed lyrics as soon as there are some, on the same thread, and again when a
     * better source answers; the last of them is the result too.
     */
    suspend fun lookUp(
        request: LyricsLookupRequest,
        romanize: Boolean,
        manualSpotifyId: String? = null,
        force: Boolean = false,
        onStep: (WearLookupStep, Int, Int) -> Unit = { _, _, _ -> },
        onFound: suspend (Result.Found) -> Unit = {},
    ): Result = try {
        find(request, romanize, manualSpotifyId, force, onStep, onFound)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Result.Failed(if (context.deviceOffline()) LyricsState.Error(NoticeKind.Offline) else LyricsNotices.lookupFailed(error))
    }

    private suspend fun find(
        request: LyricsLookupRequest,
        romanize: Boolean,
        manualSpotifyId: String?,
        force: Boolean,
        onStep: (WearLookupStep, Int, Int) -> Unit,
        onFound: suspend (Result.Found) -> Unit,
    ): Result = withContext(Dispatchers.IO) {
        onStep(WearLookupStep.SAVED, 0, 0)
        val writtenRomaji = context.getSharedPreferences("lyrics_sources", 0).getBoolean("writtenRomaji", true)
        saved(request)?.let { return@withContext rendered(it, request, splitBackgroundVocals = true, romanize = romanize, writtenRomaji = writtenRomaji) }
        val backend = backend()
        val known = ConcurrentHashMap<String, ProviderResult>()
        context.getSharedPreferences("source_overrides", 0)
            .getString(LocalLyricsStore.keyOf(request.title, request.artist), null)
            ?.let { chosen ->
                val found = backend.resolveFrom(request, chosen, known) as? RemoteLyricsResolution.Found
                if (found?.selection?.source?.id == chosen) return@withContext rendered(found.selection, request, backend.splitBackgroundVocals, romanize, writtenRomaji)
            }
        if (force) backend.forget(request, manualSpotifyId)
        var shown: Pair<RemoteLyricsSelection, Result>? = null
        // Lyrics with no timing wait for the end: they'd be a page of text that turns into another screen.
        suspend fun show(resolution: RemoteLyricsResolution) {
            val selection = (resolution as? RemoteLyricsResolution.Found)?.selection ?: return
            if (selection.quality.rank < RemoteLyricsQuality.LINE_SYNCED.rank || selection == shown?.first) return
            val result = rendered(selection, request, backend.splitBackgroundVocals, romanize, writtenRomaji)
            shown = selection to result
            if (result is Result.Found) onFound(result)
        }
        backend.cachedResolution(request, manualSpotifyId)?.let { cached ->
            if (cached.settled) {
                val selection = (cached.resolution as? RemoteLyricsResolution.Found)?.selection ?: return@withContext Result.None
                return@withContext rendered(selection, request, backend.splitBackgroundVocals, romanize, writtenRomaji)
            }
            // Picked without an answer from a source ranked above it: it shows now, and only those are asked.
            known.putAll(cached.answers)
            show(cached.resolution)
        }
        delay(gate.waitBeforeNetwork(SystemClock.elapsedRealtime()))
        onStep(WearLookupStep.SOURCES, 0, 0)
        val resolution = backend.resolve(request, known) { update ->
            val (answered, asked) = WatchPayloads.sources(update.attempts)
            onStep(WearLookupStep.SOURCES, answered, asked)
            show(update)
        }
        backend.store(request, resolution, manualSpotifyId)
        val selection = (resolution as? RemoteLyricsResolution.Found)?.selection ?: return@withContext nothing(resolution, backend)
        shown?.takeIf { it.first == selection }?.let { return@withContext it.second }
        onStep(WearLookupStep.PREPARING, 0, 0)
        rendered(selection, request, backend.splitBackgroundVocals, romanize, writtenRomaji)
    }

    private fun saved(request: LyricsLookupRequest): RemoteLyricsSelection? = savedLyricsFor(
        request,
        LocalLyricsStore(File(context.filesDir, "local-lyrics")),
        LyricsFolder(context, File(context.filesDir, "lyrics-folder-index.json")),
    )

    /**
     * Looks the queue's next [songs] up into the disk cache, one at a time, so each is there when
     * it starts. Failures aren't reported: nobody is looking at these songs yet.
     */
    suspend fun fetchAhead(songs: List<Pair<LyricsLookupRequest, String?>>) = withContext(Dispatchers.IO) {
        for ((request, manual) in songs) {
            try {
                val backend = backend()
                if (saved(request) != null || backend.cachedResolution(request, manual) != null) continue
                delay(gate.waitBeforeNetwork(SystemClock.elapsedRealtime()))
                backend.store(request, backend.resolve(request, ConcurrentHashMap()), manual)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.i("LyricsProviders", "fetching ahead failed: ${error.javaClass.simpleName}")
            }
        }
    }

    /** A lookup that picked nothing, read from what each source said, as the lyrics screen does. */
    private fun nothing(resolution: RemoteLyricsResolution, backend: NextLyricsBackend): Result {
        val notice = LyricsNotices.noLyrics(resolution.attempts, offline = context.deviceOffline()) { id ->
            backend.descriptors.firstOrNull { it.id == id }?.displayName ?: id
        }
        return if (notice.kind == NoticeKind.NoLyrics) Result.None else Result.Failed(notice)
    }

    /**
     * [found] with the phone's automatic translation, for the watch; null when there's none to
     * add. [title] and [artist] as the player gives them, which is how the screen asks for a
     * human translation, so both share its cache.
     */
    suspend fun translated(request: LyricsLookupRequest, found: Result.Found, title: String, artist: String): LyricsState.Ready? =
        translation.translate(LocalLyricsStore.keyOf(request.title, request.artist), found.sourceId, found.lyrics) { target ->
            backend().humanTranslation(title, artist, target)
        }

    private fun rendered(selection: RemoteLyricsSelection, request: LyricsLookupRequest, splitBackgroundVocals: Boolean, romanize: Boolean, writtenRomaji: Boolean): Result =
        runCatching<Result> {
            val lyrics = RemoteLyricsAdapter.render(selection, request.durationSeconds * 1_000L, splitBackgroundVocals, romanize, writtenRomaji)
            Result.Found(lyrics, selection.source.id)
        }
            .getOrElse { Result.Failed(LyricsNotices.renderFailed(selection.source.displayName, it)) }

    private fun backend(): NextLyricsBackend {
        val key = context.getSharedPreferences("spicy_lyrics_key", 0).getString("key", null).orEmpty()
            .ifBlank { BuildConfig.SPICY_LYRICS_CLIENT_KEY }
        backend?.takeIf { it.first == key }?.let { return it.second }
        return NextLyricsBackend(context, key).also { backend = key to it }
    }
}
