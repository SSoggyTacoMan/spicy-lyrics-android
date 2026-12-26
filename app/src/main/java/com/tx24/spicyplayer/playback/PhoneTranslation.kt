package com.tx24.spicyplayer.playback

import android.content.Context
import android.os.SystemClock
import com.tx24.spicyplayer.lyrics.LyricsState
import com.tx24.spicyplayer.network.data.counted
import com.tx24.spicyplayer.translation.DeepLTranslator
import com.tx24.spicyplayer.translation.DiskTranslationCache
import com.tx24.spicyplayer.translation.GeminiNanoTranslator
import com.tx24.spicyplayer.translation.GeminiTranslator
import com.tx24.spicyplayer.translation.GeniusTranslationPair
import com.tx24.spicyplayer.translation.GoogleTranslator
import com.tx24.spicyplayer.translation.OpenAiTranslator
import com.tx24.spicyplayer.translation.SongLanguageDetector
import com.tx24.spicyplayer.translation.SystemLanguageDetector
import com.tx24.spicyplayer.translation.TranslationDocument
import com.tx24.spicyplayer.translation.TranslationEngine
import com.tx24.spicyplayer.translation.TranslationOutcome
import com.tx24.spicyplayer.translation.TranslationPreferences
import com.tx24.spicyplayer.translation.TranslationProvider
import com.tx24.spicyplayer.translation.TranslationResult
import com.tx24.spicyplayer.translation.Translator
import com.tx24.spicyplayer.translation.languageCode
import com.tx24.spicyplayer.translation.mixedScripts
import com.tx24.spicyplayer.translation.openAiEndpoint
import com.tx24.spicyplayer.translation.plainTranslation
import com.tx24.spicyplayer.translation.skipTranslation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

internal fun translationClient(): OkHttpClient = OkHttpClient.Builder().counted().callTimeout(45, TimeUnit.SECONDS).build()

internal fun TranslationSettingsStore.translator(client: OkHttpClient, provider: TranslationProvider): Translator = when (provider) {
    TranslationProvider.Google -> GoogleTranslator(client)
    TranslationProvider.DeepL -> DeepLTranslator(client, key())
    TranslationProvider.OpenAi -> ai().let { OpenAiTranslator(client, it.baseUrl, key(TranslationProvider.OpenAi), it.model) }
    TranslationProvider.Gemini -> GeminiTranslator(client, key(TranslationProvider.Gemini), ai().geminiModel)
    TranslationProvider.GeminiNano -> GeminiNanoTranslator()
}

/** Google stands in for a slow or busy translator, only once it's been agreed to. */
internal fun TranslationSettingsStore.fallbackTranslator(client: OkHttpClient, provider: TranslationProvider): Translator? =
    GoogleTranslator(client).takeIf { provider != TranslationProvider.Google && disclosed(TranslationProvider.Google, false) }

/** Whether lyrics may go to the chosen translator without asking first. */
internal fun TranslationSettingsStore.agreed(preferences: TranslationPreferences): Boolean {
    val provider = preferences.provider
    val service = if (provider == TranslationProvider.OpenAi) openAiEndpoint(ai().baseUrl)?.host else null
    // On the phone with no Genius lookup, nothing leaves it: nothing to consent to.
    return disclosed(provider, preferences.humanTranslations, service) || (provider.onDevice && !preferences.humanTranslations)
}

/** The lyrics with [result]'s lines as their translations; unchanged when it's for other lines. */
internal fun LyricsState.Ready.withTranslation(result: TranslationResult?): LyricsState.Ready {
    if (result == null || result.texts.size != lines.size) return this
    return copy(lines = lines.mapIndexed { index, line ->
        line.copy(translation = result.texts[index]?.let { plainTranslation(line.words.joinToString("") { it.text }, it) })
    })
}

/**
 * "Translate automatically" for lyrics no screen is showing, which the watch gets: the same
 * settings, consent and cache as the lyrics screen. One per process ([of]), so a translator that
 * asked to be left alone is.
 */
internal class AutomaticTranslation private constructor(context: Context) {
    private val store = TranslationSettingsStore(context)
    private val languageGuesser = SystemLanguageDetector(context)
    private val engine = TranslationEngine(
        SongLanguageDetector { null }, DiskTranslationCache(File(context.cacheDir, "translations")), ownDetector = languageGuesser,
    )
    private val client by lazy { translationClient() }

    /**
     * [lyrics] of [song] (its Lyrics Manager key), picked from [sourceId], translated; null when
     * there's nothing to add or it couldn't be done.
     */
    suspend fun translate(
        song: String,
        sourceId: String,
        lyrics: LyricsState.Ready,
        human: suspend (targetLanguage: String) -> GeniusTranslationPair?,
    ): LyricsState.Ready? = withContext(Dispatchers.IO) {
        try {
            val preferences = store.read()
            if (!preferences.automatic) return@withContext null
            val document = TranslationDocument.from(song, "$sourceId:${lyrics.provider}:${lyrics.source.orEmpty()}", lyrics.lines, lyrics.translationLanguage)
            val source = engine.language(document, store.language(song))
            // A song the phone is sure is in the target language isn't sent anywhere.
            val guess = source ?: languageCode(
                document.lines.filterNot { it.boundary }.map { it.text }
                    .takeUnless(::mixedScripts)?.let { languageGuesser.detect(document.context) },
            )
            if (skipTranslation(guess, preferences.targetLanguage, preferences.excludedLanguages)) return@withContext null
            engine.ownResult(document, preferences, source)?.let { return@withContext lyrics.withTranslation(it) }
            if (!store.agreed(preferences)) return@withContext null
            val outcome = engine.translate(
                document, preferences, source, store.translator(client, preferences.provider),
                trace = ::trace,
                fallback = store.fallbackTranslator(client, preferences.provider),
                human = { human(preferences.targetLanguage) },
            )
            (outcome as? TranslationOutcome.Translated)?.let { lyrics.withTranslation(it.result) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            trace("failed for the watch: ${error.message ?: error.javaClass.simpleName}")
            null
        }
    }

    private fun trace(line: String) = TranslationTrace.add(SystemClock.elapsedRealtime(), line)

    companion object {
        private var shared: AutomaticTranslation? = null

        @Synchronized
        fun of(context: Context): AutomaticTranslation = shared ?: AutomaticTranslation(context.applicationContext).also { shared = it }
    }
}
