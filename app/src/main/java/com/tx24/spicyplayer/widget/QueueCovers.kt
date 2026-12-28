package com.tx24.spicyplayer.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.media.MediaDescription
import android.net.Uri
import android.os.Build
import android.util.LruCache
import coil.ImageLoader
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream

/** The queue's covers as tiny JPEGs for the watch's list, kept while the app runs: a queue changes by a song at a time. */
internal object QueueCovers {
    /** The cover in a row of the watch's list, on its sharpest screen. */
    private const val PX = 72
    private const val QUALITY = 78
    /** Only what's looked at first: the rest of a long queue keeps to its names. */
    private const val MAX_LOADED = 12
    private const val TIMEOUT_MS = 6_000L
    private val kept = LruCache<String, ByteArray>(64)

    /** The app's image loader and its caches, over a connection that stays on the public web. */
    private fun loader(context: Context): ImageLoader = loader
        ?: context.imageLoader.newBuilder().okHttpClient(PublicWeb.client).build().also { loader = it }

    @Volatile private var loader: ImageLoader? = null

    /** What a song's cover goes by, from what [cover] makes it of: the picture first, then the address. Empty with neither. */
    fun keyOf(song: MediaDescription): String = when {
        song.iconBitmap != null -> "${song.title}\u001f${song.subtitle}\u001f${song.iconUri ?: ""}"
        else -> song.iconUri?.toString().orEmpty()
    }

    /**
     * Whether [uri], which another app handed over, is a cover to fetch: a web address by name, or a
     * picture the player itself serves. This app's own files, other apps' and the local network aren't.
     */
    private fun allowed(context: Context, uri: Uri, playerPackage: String): Boolean = when (uri.scheme?.lowercase()) {
        "https" -> isPublicHost(uri.host)
        "content" -> uri.authority?.let { authority ->
            runCatching { context.packageManager.resolveContentProvider(authority, 0)?.packageName }.getOrNull() == playerPackage
        } == true
        else -> false
    }

    /** A named host out on the web, not an address or a name of the local network. */
    internal fun isPublicHost(host: String?): Boolean {
        val name = host?.trimEnd('.')?.lowercase()?.takeIf { '.' in it } ?: return false
        return ':' !in name && name.last().isLetter() && LOCAL_NAMES.none(name::endsWith)
    }

    private val LOCAL_NAMES = listOf(".local", ".localhost", ".internal", ".lan", ".home.arpa")

    /** The covers made already. A song without one counts as done, under "". */
    fun known(songs: List<MediaDescription>): Map<String, ByteArray> {
        val keys = songs.map(::keyOf).toSet()
        return keys.mapNotNull { key -> kept.get(key)?.let { key to it } }.toMap() + if ("" in keys) mapOf("" to NONE) else emptyMap()
    }

    suspend fun load(context: Context, playerPackage: String, songs: List<MediaDescription>): Map<String, ByteArray> = coroutineScope {
        songs.take(MAX_LOADED).distinctBy(::keyOf).filter { song -> keyOf(song).let { it.isNotEmpty() && kept.get(it) == null } }
            .map { song -> async { withTimeoutOrNull(TIMEOUT_MS) { cover(context, playerPackage, song) }?.let { kept.put(keyOf(song), it) } } }
            .awaitAll()
        known(songs)
    }

    private suspend fun cover(context: Context, playerPackage: String, song: MediaDescription): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val uri = song.iconUri?.takeIf { allowed(context, it, playerPackage) }
            if (song.iconBitmap == null && uri == null) return@withContext null
            val picture = song.iconBitmap ?: fetch(context, uri!!, PX) ?: return@withContext null
            val side = minOf(picture.width, picture.height)
            val hardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && picture.config == Bitmap.Config.HARDWARE
            val readable = if (hardware) picture.copy(Bitmap.Config.ARGB_8888, false) else picture
            val square = Bitmap.createBitmap(readable, (readable.width - side) / 2, (readable.height - side) / 2, side, side)
            ByteArrayOutputStream().also {
                Bitmap.createScaledBitmap(square, PX, PX, true).compress(Bitmap.CompressFormat.JPEG, QUALITY, it)
            }.toByteArray()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    /** The picture at [uri], which [playerPackage] gave as its song's cover, no larger than asked for; null when it can't be had. */
    suspend fun picture(context: Context, playerPackage: String, uri: Uri, px: Int): Bitmap? = withContext(Dispatchers.IO) {
        try {
            if (allowed(context, uri, playerPackage)) withTimeoutOrNull(TIMEOUT_MS) { fetch(context, uri, px) } else null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun fetch(context: Context, uri: Uri, px: Int): Bitmap? = (loader(context).execute(
        ImageRequest.Builder(context).data(uri).size(px).allowHardware(false).build(),
    ).drawable as? BitmapDrawable)?.bitmap

    private val NONE = ByteArray(0)
}
