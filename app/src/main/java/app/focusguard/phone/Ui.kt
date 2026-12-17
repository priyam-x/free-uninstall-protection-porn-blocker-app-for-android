package app.focusguard.phone

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.telecom.TelecomManager
import app.focusguard.phone.core.AppRules
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object Ui {
    fun batteryOk(ctx: Context): Boolean = try {
        ctx.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
    } catch (e: Exception) { true }

    fun notesOn(ctx: Context): Boolean = try {
        ctx.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()
    } catch (e: Exception) { true }

    /** Everything the page rules need to know about the phone right now. */
    fun phone(ctx: Context, alwaysOn: Boolean, lockdown: Boolean): app.focusguard.phone.core.Protect.Phone {
        val dpm = ctx.getSystemService(android.app.admin.DevicePolicyManager::class.java)
        val usage = ctx.getSystemService(android.app.AppOpsManager::class.java).unsafeCheckOpNoThrow(
            android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), ctx.packageName) ==
            android.app.AppOpsManager.MODE_ALLOWED
        return app.focusguard.phone.core.Protect.Phone(dpm.isAdminActive(AdminReceiver.component(ctx)),
            alwaysOn, lockdown, usage, android.provider.Settings.canDrawOverlays(ctx),
            batteryOk(ctx), notesOn(ctx), Owner.isOwner(ctx))
    }

    private val FMT = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm")

    /** A date in the phone's own time zone. */
    fun date(ms: Long): String = FMT.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

    fun homeApps(ctx: Context): Set<String> = try {
        ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .map { it.activityInfo.packageName }.toSet()
    } catch (e: Exception) { emptySet() }

    /** Is FocusGuard's Accessibility switch on? */
    fun accessibilityOn(ctx: Context): Boolean = try {
        (android.provider.Settings.Secure.getString(ctx.contentResolver,
            android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "")
            .split(':').any { it.startsWith(ctx.packageName + "/") }
    } catch (e: Exception) { false }

    /** Which apps may be blocked. Every home-screen app and the phone app are always safe. */
    fun appRules(ctx: Context): AppRules {
        val pm = ctx.packageManager
        val homes = try {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
                .map { it.activityInfo.packageName }.toSet()
        } catch (e: Exception) { emptySet() }
        val dialer = try { ctx.getSystemService(TelecomManager::class.java).defaultDialerPackage } catch (e: Exception) { null }
        return AppRules(ctx.packageName, dialer, homes)
    }

    /** True when Private DNS is set to a named server (that sends DNS around the filter). */
    fun privateDnsChanged(ctx: Context): Boolean = try {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val lp = cm.getLinkProperties(cm.activeNetwork)
        lp != null && lp.isPrivateDnsActive && lp.privateDnsServerName != null
    } catch (e: Exception) { false }
}
