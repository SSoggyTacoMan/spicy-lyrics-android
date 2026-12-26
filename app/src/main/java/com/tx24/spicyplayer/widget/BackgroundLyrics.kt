package com.tx24.spicyplayer.widget

import android.content.Context
import android.os.SystemClock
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
     */
    suspend fun lookUp(
        request: LyricsLookupRequest,
        romanize: Boolean,
        manualSpotifyId: String? = null,
        force: Boolean = false,
        onStep: (WearLookupStep, Int, Int) -> Unit = { _, _, _ -> },
    ): Result = try {
        find(request, romanize, manualSpotifyId, force, onStep)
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
    ): Result = withContext(Dispatchers.IO) {
        onStep(WearLookupStep.SAVED, 0, 0)
        val folder = LyricsFolder(context, File(context.filesDir, "lyrics-folder-index.json"))
        val store = LocalLyricsStore(File(context.filesDir, "local-lyrics"))
        val writtenRomaji = context.getSharedPreferences("lyrics_sources", 0).getBoolean("writtenRomaji", true)
        savedLyricsFor(request, store, folder)?.let { return@withContext rendered(it, request, splitBackgroundVocals = true, romanize = romanize, writtenRomaji = writtenRomaji) }
        val backend = backend()
        val known = ConcurrentHashMap<String, ProviderResult>()
        context.getSharedPreferences("source_overrides", 0)
            .getString(LocalLyricsStore.keyOf(request.title, request.artist), null)
            ?.let { chosen ->
                val found = backend.resolveFrom(request, chosen, known) as? RemoteLyricsResolution.Found
                if (found?.selection?.source?.id == chosen) return@withContext rendered(found.selection, request, backend.splitBackgroundVocals, romanize, writtenRomaji)
            }
        if (force) backend.forget(request, manualSpotifyId)
        backend.cachedResolution(request, manualSpotifyId)?.takeIf { it.settled }?.let { cached ->
            val selection = (cached.resolution as? RemoteLyricsResolution.Found)?.selection ?: return@withContext Result.None
            return@withContext rendered(selection, request, backend.splitBackgroundVocals, romanize, writtenRomaji)
        }
        delay(gate.waitBeforeNetwork(SystemClock.elapsedRealtime()))
        onStep(WearLookupStep.SOURCES, 0, 0)
        val resolution = backend.resolve(request, known) { update ->
            val (answered, asked) = WatchPayloads.sources(update.attempts)
            onStep(WearLookupStep.SOURCES, answered, asked)
        }
        backend.store(request, resolution, manualSpotifyId)
        val selection = (resolution as? RemoteLyricsResolution.Found)?.selection ?: return@withContext nothing(resolution, backend)
        onStep(WearLookupStep.PREPARING, 0, 0)
        rendered(selection, request, backend.splitBackgroundVocals, romanize, writtenRomaji)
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
