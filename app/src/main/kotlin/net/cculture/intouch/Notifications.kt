package net.cculture.intouch

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Two channels: one quiet channel for the persistent listener notice, one normal
 * channel for new messages. Nothing here talks to a server; notifications are
 * generated on the device from messages that already arrived over the encrypted
 * link.
 */
object Notifications {
    const val SERVICE_ID = 41
    private const val CHANNEL_SERVICE = "listener"
    private const val CHANNEL_MESSAGES = "messages"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SERVICE,
                "Background listener",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Keeps the encrypted endpoint open so messages can arrive."
                setShowBadge(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_MESSAGES,
                "Messages",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "New messages from a contact you paired with."
            },
        )
    }

    fun ongoing(context: Context): android.app.Notification {
        ensureChannels(context)
        return NotificationCompat.Builder(context, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("InTouch is listening")
            .setContentText("Encrypted endpoint open. Messages arrive on this device.")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openApp(context))
            .build()
    }

    @SuppressLint("MissingPermission") // guarded by canNotify() above and runCatching below
    fun message(context: Context, peerName: String, body: String, peerId: String) {
        if (!canNotify(context)) return
        ensureChannels(context)
        val preview = body.replace('\n', ' ').take(180)
        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(peerName)
            .setContentText(preview)
            .setStyle(NotificationCompat.BigTextStyle().bigText(preview))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(openChat(context, peerId))
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(peerId.hashCode(), notification)
        }
    }

    fun clearMessages(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancelAll() }
    }

    private fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.POST_NOTIFICATIONS,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun openChat(context: Context, peerId: String): PendingIntent = PendingIntent.getActivity(
        context,
        peerId.hashCode(),
        Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_PEER, peerId)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
