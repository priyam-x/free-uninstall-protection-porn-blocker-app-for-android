package app.focusguard.phone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** Notifications: one quiet "FocusGuard is on", and loud ones when something is wrong. */
object Notes {
    const val ID_ON = 1
    const val ID_OFF = 2
    const val ID_ADMIN = 3
    const val ID_DNS = 4
    const val ID_ENDED = 5
    const val ID_LEVEL = 6
    private const val CH_ON = "on"
    private const val CH_ALERT = "alert"

    private fun nm(ctx: Context) = ctx.getSystemService(NotificationManager::class.java)

    private fun channels(ctx: Context) {
        val m = nm(ctx)
        m.createNotificationChannel(NotificationChannel(CH_ON, "Priyamx Blocker is on", NotificationManager.IMPORTANCE_MIN))
        m.createNotificationChannel(NotificationChannel(CH_ALERT, "Problems", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(ctx, 0,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun on(ctx: Context, filtering: Boolean): Notification {
        channels(ctx)
        return Notification.Builder(ctx, CH_ON)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(if (filtering) "Priyamx Blocker is on" else "Priyamx Blocker is starting")
            .setContentText(if (filtering) "Adult sites are blocked." else "Turning the filter on...")
            .setContentIntent(openApp(ctx))
            .setOngoing(true)
            .build()
    }

    fun alert(ctx: Context, id: Int, title: String, text: String, ongoing: Boolean = true) {
        channels(ctx)
        try {
            nm(ctx).notify(id, Notification.Builder(ctx, CH_ALERT)
                .setSmallIcon(R.drawable.ic_shield)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(openApp(ctx))
                .setOngoing(ongoing)
                .setAutoCancel(!ongoing)
                .build())
        } catch (e: Exception) { }
    }

    fun update(ctx: Context, n: Notification) { try { nm(ctx).notify(ID_ON, n) } catch (e: Exception) { } }

    fun cancel(ctx: Context, id: Int) { try { nm(ctx).cancel(id) } catch (e: Exception) { } }

    fun protectionOff(ctx: Context) =
        alert(ctx, ID_OFF, "Protection is OFF", "Tap to turn it back on.")

    fun ended(ctx: Context) =
        alert(ctx, ID_ENDED, "Your lock ended", "Well done! Tap to renew your lock.", ongoing = false)
}
