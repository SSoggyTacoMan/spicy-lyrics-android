package com.tx24.spicyplayer.wear.proto

import com.tx24.spicyplayer.lyrics.NoticeKind
import com.tx24.spicyplayer.platform.cutTo
import com.tx24.spicyplayer.playback.PlayingOn
import kotlin.math.abs

/** Data Layer paths shared by the phone and the watch. */
object WearPaths {
    /** DataItem: the song being played (and its cover as assets). */
    const val TRACK = "/spicy/track"
    /** DataItem: the song's lyrics, or why there are none. */
    const val LYRICS = "/spicy/lyrics"
    /** DataItem: where the song is, stamped on the phone's clock. */
    const val CLOCK = "/spicy/clock"
    /** Message, watch → phone: a [WearCommand]; the phone's answers come back on it too. */
    const val COMMAND = "/spicy/cmd"
    /** Message, watch → phone: a [WearLookupRequest] for a song playing on the watch itself. */
    const val LOOKUP = "/spicy/lookup"
    /** Message, phone → watch: a [WearPlayer], what the player is up to besides the song's clock. */
    const val PLAYER = "/spicy/player"
    /** Message, phone → watch: a [WearQueue], what the player plays next. */
    const val QUEUE = "/spicy/queue"
    /** Message, phone → watch: a [WearProgress], how far a lyric lookup has got. */
    const val PROGRESS = "/spicy/progress"
    /** DataItem: a [WearEnergy], how loud the song is along its length. */
    const val ENERGY = "/spicy/energy"
    /** DataItem: the phone's [com.tx24.spicyplayer.wear.settings.PhoneLook] for the watch. */
    const val SETTINGS = "/spicy/settings"
    /** Message, watch → phone: the [com.tx24.spicyplayer.wear.settings.WatchLook] the watch has now. */
    const val LOOK = "/spicy/look"
    /** DataItem: the phone's own lyrics font, a [WearFont] and its file ([KEY_FONT]). */
    const val FONT = "/spicy/font"
    /** Capability the watch app advertises (res/values/wear.xml). */
    const val WATCH_CAPABILITY = "spicy_lyrics_watch"
    /** Capability the phone app advertises. */
    const val PHONE_CAPABILITY = "spicy_lyrics_phone"

    const val KEY_PAYLOAD = "payload"
    const val KEY_COVER = "cover"
    const val KEY_BACKDROP = "backdrop"
    const val KEY_FONT = "font"
    /** Changes when the phone sends the same payload again on purpose, so the watch hears of it. */
    const val KEY_STAMP = "stamp"
}

/**
 * How the two halves keep in touch. [VERSION] travels in a HELLO's [WearCommand.arg] and in the
 * phone's answer to it; 0 is a build from before it was sent.
 */
object WearProtocol {
    /**
     * 1: HELLO is answered, commands are acknowledged, failures carry a [WearFailure], and `/spicy/lookup`.
     * 2: the phone sends its look, its font, the song's loudness, the player's state and a lookup's progress.
     * 3: the player's queue and the device it plays on, and a song played from the queue or by its name.
     */
    const val VERSION = 3
    /** The first version that reads what 2 added; an older watch isn't sent it. */
    const val EXTRAS = 2
    /** The first version that reads what 3 added. */
    const val QUEUE = 3

    /** The open watch app is heard from this often. */
    const val HEARTBEAT_MS = 18_000L
    /** Silent for this long, the watch app counts as closed: three heartbeats, or one of an older watch's. */
    const val OPEN_FOR_MS = 55_000L
    /** How long the phone keeps the song current for a watch app that closed but stays on the watch face. */
    const val KEEP_FOR_MS = 3 * 60 * 60_000L
    /** A HELLO nothing has answered goes again after each of these. */
    val HELLO_RETRY_MS = longArrayOf(1_000L, 2_000L, 4_000L, 8_000L)
    /** A command a [VERSION] 1 phone hasn't acknowledged in this long didn't arrive. */
    const val ACK_TIMEOUT_MS = 4_000L
}

/** The song the phone follows. [colors]: three shades of the cover's main colour (ARGB), darkest last. */
data class WearTrack(
    val key: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val playerPackage: String,
    val playerName: String,
    val colors: List<Int>,
)

enum class WearSyncType { SYLLABLE, LINE, STATIC }

/** Why the watch shows what it does in place of lyrics, or [READY]. */
enum class WearStatus { WAITING, NO_ACCESS, NO_SONG_INFO, LOOKING, READY, NO_LYRICS, FAILED }

/**
 * Why a lookup failed ([WearStatus.FAILED]), or why the song can't be looked up. [notice] is the
 * phone's own notice for it, so both screens give it the same headline. Appended only: the
 * ordinal travels.
 */
enum class WearFailureReason(val notice: NoticeKind) {
    NO_SOURCES(NoticeKind.NoSources),
    OFFLINE(NoticeKind.Offline),
    RATE_LIMITED(NoticeKind.RateLimited),
    SERVER_ERROR(NoticeKind.ServerError),
    UNAVAILABLE(NoticeKind.Unavailable),
    UNKNOWN_TRACK(NoticeKind.UnknownTrack),
    RENDER_FAILED(NoticeKind.RenderFailed),
    UNKNOWN(NoticeKind.Unknown),
}

/** [retryable]: asking again could help. */
data class WearFailure(val reason: WearFailureReason, val retryable: Boolean = reason.notice.retry) {
    companion object {
        /**
         * The failure for a phone notice; null for [NoticeKind.NoLyrics], which is an answer, and
         * [NoticeKind.Queued], which is still looking.
         */
        fun of(kind: NoticeKind): WearFailure? = WearFailureReason.entries.firstOrNull { it.notice == kind }?.let(::WearFailure)
    }
}

/** One letter of a word sung in syllables: its own text and its own time. */
data class WearLetter(
    val char: String,
    val startMs: Long,
    val endMs: Long,
)

data class WearWord(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    /** Joined to the word before it with no space (a syllable of the same word). */
    val attached: Boolean,
    val romanized: String? = null,
    /** The word's letters and their own times, when it is sung syllable by syllable. */
    val letters: List<WearLetter> = emptyList(),
)

data class WearLine(
    val startMs: Long,
    val endMs: Long,
    val words: List<WearWord>,
    /** Background vocals, drawn smaller under their lead line. */
    val background: Boolean = false,
    /** Lines of one group are sung together; -1 for none. */
    val groupId: Int = -1,
    /** A duet partner sings it, leaning to the other side. */
    val opposite: Boolean = false,
    /** Timed only as a whole line, even in word-synced lyrics. */
    val lineTimed: Boolean = false,
    val translation: String? = null,
)

data class WearCredit(
    val provider: String,
    val source: String? = null,
    val maker: String? = null,
    val uploader: String? = null,
    val songwriters: List<String> = emptyList(),
) {
    /** "Lyrics from Spicy Lyrics · uploaded by X, made by Y", as the API's attribution asks. */
    fun text(): String {
        val origin = source?.takeIf { it.isNotBlank() } ?: provider
        val people = listOfNotNull(uploader?.let { "uploaded by $it" }, maker?.let { "made by $it" })
        return if (people.isEmpty()) "Lyrics from $origin" else "Lyrics from $origin · ${people.joinToString(", ")}"
    }
}

data class WearLyrics(
    val key: String,
    val status: WearStatus,
    val type: WearSyncType = WearSyncType.SYLLABLE,
    val lines: List<WearLine> = emptyList(),
    val credit: WearCredit? = null,
    /** Why there are none, from a phone that says ([WearProtocol.VERSION] 1). */
    val failure: WearFailure? = null,
)

/**
 * Where song [key] is: [positionMs] (lyric time, the phone's delays already taken off) at
 * [atPhoneMs] on the phone's `elapsedRealtime`. [phoneWallMs] is the phone's wall clock at the
 * same moment, a fallback for the offset until a ping has measured it. [seq] grows with every
 * send, so an unchanged state still syncs as a heartbeat.
 */
data class WearClock(
    val key: String,
    val positionMs: Long,
    val atPhoneMs: Long,
    val phoneWallMs: Long,
    val speed: Float,
    val playing: Boolean,
    val canSeek: Boolean,
    val seq: Long,
) {
    fun positionAtPhone(phoneNowMs: Long): Long {
        val elapsed = if (playing) (phoneNowMs - atPhoneMs).coerceAtLeast(0L) else 0L
        return (positionMs + elapsed * speed).toLong().coerceAtLeast(0L)
    }

    /**
     * Whether this was stamped after [before]. The clock comes as a Message and as a DataItem,
     * which can overtake each other or wait for a reconnect; an older one would pull the song back.
     */
    fun supersedes(before: WearClock?): Boolean {
        if (before == null) return true
        // The phone's time since boot orders the stamps of one boot; its wall clock tells boots apart.
        val sameBoot = abs((phoneWallMs - atPhoneMs) - (before.phoneWallMs - before.atPhoneMs)) < SAME_BOOT_MS
        if (!sameBoot) return phoneWallMs > before.phoneWallMs
        return if (atPhoneMs != before.atPhoneMs) atPhoneMs > before.atPhoneMs else seq > before.seq
    }

    private companion object {
        /** The wall clock may be set right while the phone runs; a reboot takes longer than this. */
        const val SAME_BOOT_MS = 10_000L
    }
}

/**
 * What the phone's player is up to besides its clock. Sent to an open watch whenever any of it
 * changes; for the song [key], or null with none.
 */
data class WearPlayer(
    val key: String?,
    /** The volume and its highest step; null where the player has none to turn. */
    val volume: Int? = null,
    val volumeMax: Int = 0,
    /** The song is on its way: connecting, or waiting for sound. */
    val buffering: Boolean = false,
    /** What the player's queue has next, where it shares one. */
    val nextTitle: String? = null,
    val nextArtist: String? = null,
    /** Where the music comes out, when it isn't the phone's own speaker ([WearProtocol.QUEUE]). */
    val device: PlayingOn? = null,
    /** The player takes a song by its name ([WearCommandType.PLAY_SEARCH]). */
    val canSearch: Boolean = false,
) {
    /** The volume as 0..1; null where there is none. */
    val volumeShare: Float? get() = volume?.takeIf { volumeMax > 0 }?.let { (it.toFloat() / volumeMax).coerceIn(0f, 1f) }

    /**
     * This as it holds for the song [shown]. Another song's says nothing of what comes next, but the
     * volume and the device are the phone's own: between songs they stay as they were.
     */
    fun during(shown: String?): WearPlayer =
        if (shown == key) this else WearPlayer(shown, volume, volumeMax, device = device, canSearch = canSearch)
}

/** One song in the player's queue. [id] is the player's own; [thumb] a tiny JPEG of its cover. */
class WearQueueItem(val id: Long, val title: String, val artist: String = "", val thumb: ByteArray? = null) {
    override fun equals(other: Any?) = other is WearQueueItem && id == other.id && title == other.title &&
        artist == other.artist && (thumb contentEquals other.thumb)

    override fun hashCode() = 31 * id.hashCode() + title.hashCode()
}

/**
 * The player's queue from the song playing on, for the song [key]. Empty where the player doesn't
 * share one. [playing]: the first item is the song that's on.
 */
data class WearQueue(val key: String?, val items: List<WearQueueItem> = emptyList(), val playing: Boolean = false) {
    /** What comes after the song that's on. */
    val upNext: List<WearQueueItem> get() = if (playing) items.drop(1) else items

    companion object {
        const val MAX_ITEMS = 24
        /** Together the covers stay well inside what one Message carries (100 kB); past it they're left out. */
        const val MAX_THUMB_BYTES = 72 * 1024
        const val MAX_TEXT = 120

        /** [items] cut to what a Message can carry: the first songs, short names, and covers while they fit. */
        fun of(key: String?, items: List<WearQueueItem>, playing: Boolean): WearQueue {
            var left = MAX_THUMB_BYTES
            return WearQueue(
                key,
                items.take(MAX_ITEMS).map { item ->
                    val thumb = item.thumb?.takeIf { it.size <= left }
                    left -= thumb?.size ?: 0
                    WearQueueItem(item.id, item.title.cutTo(MAX_TEXT), item.artist.cutTo(MAX_TEXT), thumb)
                },
                playing,
            )
        }
    }
}

/** Where a lyric lookup is. Appended only: the ordinal travels. */
enum class WearLookupStep {
    /** Looking through what's saved on the phone. */
    SAVED,
    /** Asking the sources: [WearProgress.done] of [WearProgress.total] have answered. */
    SOURCES,
    /** Found, and being made ready (romanized, timed). */
    PREPARING,
    /** Up already; its translation is on the way. */
    TRANSLATING,
    /** Over: the lyrics, or why there are none, say the rest. */
    DONE,
}

/** How far the lookup for song [key] has got. */
data class WearProgress(val key: String, val step: WearLookupStep, val done: Int = 0, val total: Int = 0)

/**
 * How loud song [key] is along its length, 0 (its own quietest) to 1 (its loudest), one level every
 * [stepMs]: what the moving background swells to.
 */
class WearEnergy(val key: String, val stepMs: Int, val levels: ByteArray) {
    /** The level at [positionMs], eased between two; 0 outside the song. */
    fun at(positionMs: Long): Float {
        if (positionMs < 0L || levels.isEmpty() || stepMs <= 0) return 0f
        val place = positionMs.toFloat() / stepMs
        val i = place.toInt()
        if (i >= levels.size) return 0f
        val from = level(i)
        return from + (level(minOf(i + 1, levels.lastIndex)) - from) * (place - i)
    }

    private fun level(i: Int): Float = (levels[i].toInt() and 0xFF) / 255f

    companion object {
        const val STEP_MS = 500
        /** Three hours of song. */
        const val MAX_LEVELS = 3 * 3_600 * 1_000 / STEP_MS

        /** [level] (0..1 at a time in ms) sampled over [durationMs]: each step its average, so a drum hit doesn't stand for the bar. */
        fun sample(key: String, durationMs: Long, level: (Long) -> Float): WearEnergy {
            val count = (durationMs / STEP_MS + 1L).coerceIn(1L, MAX_LEVELS.toLong()).toInt()
            return WearEnergy(key, STEP_MS, ByteArray(count) { i ->
                val start = i * STEP_MS.toLong()
                var sum = 0f
                for (s in 0 until SAMPLES) sum += level(start + s * STEP_MS / SAMPLES)
                (sum / SAMPLES * 255f).toInt().coerceIn(0, 255).toByte()
            })
        }

        private const val SAMPLES = 5
    }
}

/** The phone's lyrics font: [name] as its owner knows it, blank when none is picked. The file is the item's asset. */
data class WearFont(val name: String, val bytes: Long) {
    companion object {
        /** A bigger file isn't sent: it would take minutes over Bluetooth. */
        const val MAX_BYTES = 6L * 1024 * 1024
    }
}

enum class WearCommandType {
    PLAY_PAUSE, NEXT, PREVIOUS, SEEK, VOLUME_UP, VOLUME_DOWN,
    /**
     * The watch app is in view: send everything, keep the clock fresh. [WearCommand.flags] carries
     * its wants and [WearCommand.arg] its [WearProtocol.VERSION]. The phone answers with a HELLO
     * carrying its own version, or a NACK when the watch is switched off there.
     */
    HELLO,
    /** The watch app left view. [WearCommand.flags] says whether it still shows the song elsewhere ([WearCommand.KEEPS_SONG]). */
    BYE,
    /** A heartbeat: the watch app is open. */
    PING,
    OPEN_ON_PHONE,
    /** Phone → watch, answering a PING: [WearCommand.arg] is the phone's elapsedRealtime, for ClockSync. Appended last so older builds' ordinals don't shift. */
    PONG,
    /**
     * Watch → phone: look up the song playing on the watch itself. [WearCommand.title],
     * [WearCommand.artist], and [WearCommand.arg] its length in ms. The phone answers with a
     * [WearLyrics] Message on [WearPaths.LYRICS] keyed [WearLookup.key].
     */
    LOOKUP,
    /** Phone → watch: the command of type ordinal [WearCommand.arg] was carried out. */
    ACK,
    /** Phone → watch: it wasn't; [WearCommand.flags] is the [WearRefusal]'s ordinal. */
    NACK,
    /** Watch → phone: look the phone's song up again, past what's cached. */
    RETRY,
    /** Watch → phone: play the queue's song whose id is [WearCommand.arg]. */
    PLAY_QUEUE_ITEM,
    /** Watch → phone: have the player find and play [WearCommand.title] (and [WearCommand.artist], when known). */
    PLAY_SEARCH,
    /** Watch → phone: put up the phone's own list of devices to play on. */
    CHOOSE_DEVICE,
}

/** Why the phone didn't carry out a command. Appended only: the ordinal travels. */
enum class WearRefusal { UNKNOWN, DISABLED, NO_ACCESS, NO_PLAYER, CANT_SEEK, FIXED_VOLUME, CANT_JUMP, CANT_SEARCH, CANT_CHOOSE_DEVICE }

/** [arg]: the seek target (lyric ms), or the song's length (LOOKUP). [flags]: what the watch shows (HELLO). */
data class WearCommand(
    val type: WearCommandType,
    val arg: Long = 0L,
    val flags: Int = 0,
    /** LOOKUP: the song playing on the watch. PLAY_SEARCH: the one to play. */
    val title: String? = null,
    val artist: String? = null,
) {
    companion object {
        /** HELLO flag: romanize lyrics on the phone. */
        const val WANTS_ROMANIZATION = 1
        /** HELLO flag: the background moves with the music, so the song's loudness is of use. */
        const val WANTS_ENERGY = 2
        /** HELLO flag: this watch can't run the moving background's shader and shows a still instead. */
        const val NO_SHADER = 4
        /** BYE flag: the song stays on the watch face, so its name and clock are still of use. */
        const val KEEPS_SONG = 1

        fun lookup(title: String, artist: String, durationMs: Long) =
            WearCommand(WearCommandType.LOOKUP, arg = durationMs.coerceAtLeast(0L), title = title, artist = artist)

        fun playSearch(title: String, artist: String = "") =
            WearCommand(WearCommandType.PLAY_SEARCH, title = title.trim().cutTo(WearQueue.MAX_TEXT), artist = artist.trim().cutTo(WearQueue.MAX_TEXT))

        fun ack(type: WearCommandType) = WearCommand(WearCommandType.ACK, arg = type.ordinal.toLong())

        fun nack(type: WearCommandType, why: WearRefusal) =
            WearCommand(WearCommandType.NACK, arg = type.ordinal.toLong(), flags = why.ordinal)
    }

    /** The command an ACK or NACK is about; null for one this build doesn't know. */
    val answered: WearCommandType? get() = WearCommandType.entries.getOrNull(arg.toInt())

    /** Why, for a NACK. */
    val refusal: WearRefusal get() = WearRefusal.entries.getOrElse(flags) { WearRefusal.UNKNOWN }
}

/** A song playing on the watch itself, for the phone to look up. */
data class WearLookupRequest(
    val title: String,
    val artist: String,
    val durationMs: Long,
    val album: String = "",
    /** Romanize it on the phone. */
    val romanize: Boolean = true,
    /** Ask the sources again rather than taking a kept answer. */
    val retry: Boolean = false,
) {
    val key: String get() = WearLookup.key(title, artist)
}

/** Lyrics the phone looks up for a song playing on the watch are keyed apart from the phone's own songs. */
object WearLookup {
    private const val PREFIX = "watch:"

    fun key(title: String, artist: String): String = "$PREFIX$title\u001f$artist"

    fun isWatchKey(key: String?): Boolean = key?.startsWith(PREFIX) == true
}
