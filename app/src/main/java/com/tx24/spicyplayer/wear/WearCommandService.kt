package com.tx24.spicyplayer.wear

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.tx24.spicyplayer.wear.proto.WearCodec
import com.tx24.spicyplayer.wear.proto.WearCommand
import com.tx24.spicyplayer.wear.proto.WearCommandType
import com.tx24.spicyplayer.wear.proto.WearPaths

/**
 * The watch app's messages: hello, bye, pings, lookups and the transport. Wakes the app's process
 * if it isn't running, so a watch opening starts the bridge even with the phone in a pocket.
 */
class WearCommandService : WearableListenerService() {
    private val main = Handler(Looper.getMainLooper())

    override fun onMessageReceived(event: MessageEvent) {
        if (!event.path.startsWith("/spicy/")) return
        // A heartbeat is answered with the phone's clock at once, from here and past the bridge's
        // other sends: the watch measures the offset between the two by the round trip
        // (ClockSync.onPong), and any wait would count as one.
        if (event.path == WearPaths.COMMAND && WearCodec.decodeCommand(event.data)?.type == WearCommandType.PING) {
            runCatching {
                Wearable.getMessageClient(applicationContext).sendMessage(
                    event.sourceNodeId,
                    WearPaths.COMMAND,
                    WearCodec.encodeCommand(WearCommand(WearCommandType.PONG, SystemClock.elapsedRealtime())),
                )
            }
        }
        // The holder and the bridge are main-thread: this arrives on the binder's.
        main.post { WearBridge.onMessage(applicationContext, event.sourceNodeId, event.path, event.data) }
    }
}
