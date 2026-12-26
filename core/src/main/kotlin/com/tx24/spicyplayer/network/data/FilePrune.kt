package com.tx24.spicyplayer.network.data

import java.io.File

/** Drops [dir]'s files older than [maxAgeMs], then the oldest ones past [maxFiles]. */
fun pruneFiles(dir: File, maxAgeMs: Long, maxFiles: Int, now: Long = System.currentTimeMillis()) {
    val (old, fresh) = (dir.listFiles() ?: return).partition { now - it.lastModified() > maxAgeMs }
    old.forEach(File::delete)
    if (fresh.size > maxFiles) fresh.sortedBy(File::lastModified).take(fresh.size - maxFiles).forEach(File::delete)
}
