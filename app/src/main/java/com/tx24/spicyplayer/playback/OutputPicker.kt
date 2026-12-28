package com.tx24.spicyplayer.playback

import android.content.Context
import android.content.Intent
import android.os.Build

/** The system's own list of devices to play on, for the player the lyrics follow. */
internal object OutputPicker {
    private const val SYSTEM_UI = "com.android.systemui"

    /** Whether this phone has the list. */
    fun available(context: Context): Boolean = intent(context.packageName)?.let { found(context, it) } == true

    /** Opens it for [playerPackage]; false where there's none, or the system won't have it opened from here. */
    fun open(context: Context, playerPackage: String): Boolean {
        val intent = intent(playerPackage)?.takeIf { found(context, it) } ?: return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) context.sendBroadcast(intent) else context.startActivity(intent)
        }.isSuccess
    }

    private fun intent(playerPackage: String): Intent? = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG").setPackage(SYSTEM_UI).putExtra("package_name", playerPackage)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
            Intent("com.android.settings.panel.action.MEDIA_OUTPUT").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("com.android.settings.panel.extra.PACKAGE_NAME", playerPackage)
        else -> null
    }

    private fun found(context: Context, intent: Intent): Boolean = runCatching {
        val packages = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) packages.queryBroadcastReceivers(intent, 0).isNotEmpty()
        else intent.resolveActivity(packages) != null
    }.getOrDefault(false)
}
