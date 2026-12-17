package app.focusguard.phone

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/** Device admin with no powers. It only makes uninstalling take a few more taps. */
class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(ctx: Context, intent: Intent): CharSequence {
        val s = Store(ctx).lock() ?: return "Turn off Priyamx Blocker's protection?"
        val until = if (s.delayMinutes > 0) "until you ask and wait ${app.focusguard.phone.core.Texts.duration(s.delayMinutes)}" else "until ${Ui.date(s.unlockUtc)}"
        return "Priyamx Blocker is locked $until. You set this up for a reason."
    }

    override fun onDisabled(ctx: Context, intent: Intent) {
        if (Store(ctx).lock() != null)
            Notes.alert(ctx, Notes.ID_ADMIN, "Uninstall lock is OFF", "Tap to turn it back on.")
    }

    override fun onEnabled(ctx: Context, intent: Intent) = Notes.cancel(ctx, Notes.ID_ADMIN)

    companion object {
        fun component(ctx: Context) = ComponentName(ctx, AdminReceiver::class.java)
    }
}
