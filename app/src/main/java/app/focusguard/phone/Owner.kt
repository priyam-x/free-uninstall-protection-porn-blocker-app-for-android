package app.focusguard.phone

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.Build
import app.focusguard.phone.core.OwnerRules

/**
 * "Owner mode": FocusGuard set as the phone's device owner (one ADB command, see README).
 * Then Android itself blocks Safe Mode, uninstalling, force stop, VPN changes and second
 * users while a lock is on. Only a factory reset removes it. Without owner mode this does nothing.
 */
object Owner {
    private fun dpm(ctx: Context) = ctx.getSystemService(DevicePolicyManager::class.java)

    fun isOwner(ctx: Context): Boolean = try { dpm(ctx).isDeviceOwnerApp(ctx.packageName) } catch (e: Exception) { false }

    /** Turns the restrictions on while [locked], off otherwise. Safe to call often. */
    fun sync(ctx: Context, locked: Boolean) {
        if (!isOwner(ctx)) return
        val d = dpm(ctx)
        val a = AdminReceiver.component(ctx)
        val pkg = ctx.packageName
        for (r in OwnerRules.restrictions(Build.VERSION.SDK_INT))
            tryIt { if (locked) d.addUserRestriction(a, r) else d.clearUserRestriction(a, r) }
        tryIt { d.setUninstallBlocked(a, pkg, locked) }
        // Always-on VPN, set by Android itself. Lockdown stays off: if the filter ever broke,
        // lockdown would stop all internet.
        tryIt { if (locked) d.setAlwaysOnVpnPackage(a, pkg, false) else d.setAlwaysOnVpnPackage(a, null, false) }
    }

    /** After the lock: give up owner mode so FocusGuard can be uninstalled. */
    fun release(ctx: Context) {
        if (!isOwner(ctx)) return
        sync(ctx, false)
        tryIt { dpm(ctx).clearDeviceOwnerApp(ctx.packageName) }
    }

    private inline fun tryIt(f: () -> Unit) { try { f() } catch (e: Exception) { } }
}
