package net.cculture.intouch

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.content.ContextCompat

/**
 * Keeps the iroh endpoint and the local socket open while the app is in the
 * background, so a message can arrive with the screen off. This is a plain
 * foreground service on this device: no push service, no server-side mailbox,
 * no wake-up message from a third party. If the process is killed and not
 * restarted, senders simply retry when you open the app again.
 */
class InTouchService : Service() {

    override fun onCreate() {
        super.onCreate()
        runCatching { startForeground(Notifications.SERVICE_ID, Notifications.ongoing(this)) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        runCatching { startForeground(Notifications.SERVICE_ID, Notifications.ongoing(this)) }
        val controller = (application as InTouchApp).controller
        controller.resume()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, InTouchService::class.java),
                )
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, InTouchService::class.java)) }
        }
    }
}
