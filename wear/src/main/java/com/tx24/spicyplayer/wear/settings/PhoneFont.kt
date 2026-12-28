package com.tx24.spicyplayer.wear.settings

import android.content.Context
import android.graphics.Typeface
import android.util.Log
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.tx24.spicyplayer.lyrics.FontTables
import com.tx24.spicyplayer.wear.proto.WearFont
import java.io.File
import java.io.InputStream

/**
 * The lyrics font picked on the phone, kept in the app's own storage. Each one gets a name of its
 * own: a font is cached by its path once loaded, so reusing one would keep drawing the last.
 */
internal object PhoneFont {
    private fun dir(context: Context) = File(context.filesDir, "phone-font")

    /** Keeps the font [read] gives under [name], or the one that's there already; null when it isn't a font this watch can draw. Not on the main thread. */
    fun save(context: Context, name: String, read: () -> InputStream?): String? {
        val dir = dir(context).apply { mkdirs() }
        val file = File(dir, "font-" + name.filter { it.isLetterOrDigit() })
        if (!file.isFile) {
            val part = File(dir, "part")
            val copied = runCatching {
                read()?.use { input -> part.outputStream().use { copyCapped(input, it) } } == true
            }.onFailure { Log.w("SpicyWear", "the phone's font didn't arrive", it) }.getOrDefault(false)
            if (!copied || !isFont(part) || !part.renameTo(file)) {
                part.delete()
                return null
            }
        }
        dir.listFiles()?.filter { it != file }?.forEach { it.delete() }
        return file.name
    }

    fun forget(context: Context) {
        dir(context).listFiles()?.forEach { it.delete() }
    }

    private fun copyCapped(input: InputStream, out: java.io.OutputStream): Boolean {
        val buffer = ByteArray(32 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return total > 0L
            total += read
            if (total > WearFont.MAX_BYTES) return false
            out.write(buffer, 0, read)
        }
    }

    private fun isFont(file: File): Boolean = FontTables.looksLikeFont(file) &&
        runCatching { Typeface.createFromFile(file) }.getOrNull().let { it != null && it != Typeface.DEFAULT }

    private var made: Pair<String, FontFamily>? = null

    /** The font called [name] as a family; null when it isn't here. */
    fun family(context: Context, name: String): FontFamily? {
        made?.takeIf { it.first == name }?.let { return it.second }
        val file = if (name.isBlank()) null else File(dir(context), name).takeIf { it.isFile }
        if (file == null) return null
        val family = if (FontTables.isVariable(file)) {
            FontFamily(FontTables.WEIGHTS.map { Font(file, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) })
        } else {
            FontFamily(Font(file, FontWeight.Normal))
        }
        made = name to family
        return family
    }
}
