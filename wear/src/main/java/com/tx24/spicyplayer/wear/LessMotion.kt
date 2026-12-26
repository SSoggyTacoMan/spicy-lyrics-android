package com.tx24.spicyplayer.wear

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * Whether the watch asks for less movement: "Remove animations" in its accessibility settings (the
 * animator scale at zero), or the battery saver. [onChange] is told at [start] and on every change.
 */
internal class LessMotion(private val context: Context, private val onChange: (Boolean) -> Unit) {
    private var started = false

    private val saver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = read()
    }

    private val animations = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = read()
    }

    fun start() {
        if (started) return
        started = true
        ContextCompat.registerReceiver(
            context, saver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        context.contentResolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, animations,
        )
        read()
    }

    fun stop() {
        if (!started) return
        started = false
        context.unregisterReceiver(saver)
        context.contentResolver.unregisterContentObserver(animations)
    }

    private fun read() {
        val scale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        onChange(scale == 0f || context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true)
    }
}
