package com.tx24.spicyplayer.wear.data

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.tx24.spicyplayer.wear.R
import com.tx24.spicyplayer.wear.WearActivity
import com.tx24.spicyplayer.wear.proto.WearClock
import com.tx24.spicyplayer.wear.proto.WearTrack

/**
 * The now-playing ongoing activity: the watch face lists the app while a song plays, so one tap
 * opens the lyrics. The system's own media controller lists the same song from the phone, and only
 * it can say where that one leads; this one is the way to the lyrics.
 *
 * It outlives the app while the song plays ([leave], with "Song on the watch face" on): the phone
 * goes on telling the watch the song ([com.tx24.spicyplayer.wear.proto.WearCommand.KEEPS_SONG]) and
 * [WatchDataService] keeps it current. Each has an end of its own ([staysMs]), so a phone that goes
 * out of reach can't leave a song up that has long been over.
 */
internal object OngoingSong {
    private const val CHANNEL = "now_playing"
    private const val ID = 4_201
    private const val LEFT = "left"
    private const val PAUSED_MS = 10 * 60_000L
    private const val PAST_END_MS = 45_000L
    private const val UNKNOWN_LENGTH_MS = 2 * 60 * 60_000L

    /** True when the watch may post: the grant is asked for when the app opens. */
    fun allowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        return ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    @Suppress("DEPRECATION")
    fun ask(context: Context) {
        if (Build.VERSION.SDK_INT < 33) return
        if (allowed(context)) return
        val activity = context as? android.app.Activity ?: return
        activity.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 42)
    }

    /** The song stays on the watch face with the app closed: [refresh] may put it up again. */
    fun leave(context: Context, track: WearTrack, clock: WearClock) {
        prefs(context).edit().putBoolean(LEFT, true).apply()
        show(context, track.title, track.artist, clock.playing, staysMs(clock, track.durationMs))
    }

    /** The song or its clock moved on while the app is closed. */
    fun refresh(context: Context, track: WearTrack, clock: WearClock?) {
        if (clock == null || clock.key != track.key || !prefs(context).getBoolean(LEFT, false)) return
        show(context, track.title, track.artist, clock.playing, staysMs(clock, track.durationMs))
    }

    private fun prefs(context: Context) = context.getSharedPreferences("ongoing", Context.MODE_PRIVATE)

    /** How long the song stays up without a further word from the phone: to its end and a little over, or a while paused. */
    internal fun staysMs(clock: WearClock, durationMs: Long): Long = when {
        !clock.playing -> PAUSED_MS
        durationMs <= 0L -> UNKNOWN_LENGTH_MS
        else -> (durationMs - clock.positionMs).coerceIn(0L, UNKNOWN_LENGTH_MS) + PAST_END_MS
    }

    /**
     * Shows or updates the chip for [title] by [artist]; [playing] only changes the status line.
     * [staysMs]: gone by itself after this long, with the app closed.
     */
    @SuppressLint("MissingPermission") // allowed() is that check.
    fun show(context: Context, title: String, artist: String?, playing: Boolean, staysMs: Long? = null) {
        if (staysMs == null) prefs(context).edit().putBoolean(LEFT, false).apply()
        if (!allowed(context)) return
        val manager = NotificationManagerCompat.from(context)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.ongoing_channel), NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                    description = context.getString(R.string.ongoing_channel_about)
                },
            )
        }
        val tap = PendingIntent.getActivity(
            context,
            0,
            Intent(context, WearActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.tile_icon)
            .setContentTitle(title)
            .setContentText(artist?.takeIf { it.isNotBlank() } ?: context.getString(R.string.app_name))
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setContentIntent(tap)
        if (staysMs != null) builder.setTimeoutAfter(staysMs)
        val status = Status.Builder().apply {
            if (playing) addTemplate("#song#").addPart("song", Status.TextPart(title)) else addTemplate(context.getString(R.string.ongoing_paused))
        }.build()
        OngoingActivity.Builder(context, ID, builder)
            .setStaticIcon(R.drawable.tile_icon)
            .setTouchIntent(tap)
            .setStatus(status)
            .setTitle(context.getString(R.string.ongoing_title))
            .build()
            .apply(context)
        // apply() only writes the chip into the builder: posting it is a step of its own.
        manager.notify(ID, builder.build())
    }

    fun hide(context: Context) {
        prefs(context).edit().putBoolean(LEFT, false).apply()
        NotificationManagerCompat.from(context).cancel(ID)
    }
}
