package app.focusguard.phone

import android.content.Context
import app.focusguard.phone.core.TestReset

/** Runs [TestReset] once per installed version: after an update, or when the app opens. */
object Reset {
    fun afterUpdate(ctx: Context): Boolean {
        val prefs = ctx.getSharedPreferences("reset", Context.MODE_PRIVATE)
        val version = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode } catch (e: Exception) { return false }
        val last = prefs.getLong("lastVersion", -1L)
        if (last == version) return false
        val store = Store(ctx)
        val reset = TestReset.shouldReset(last, version, TestReset.ON, store.lock() != null)
        if (reset) {
            try { FilterVpnService.stop(ctx) } catch (e: Exception) { }
            Owner.sync(ctx, false)
            store.clearLock()
            for (id in listOf(Notes.ID_OFF, Notes.ID_ADMIN, Notes.ID_DNS, Notes.ID_ON)) Notes.cancel(ctx, id)
        }
        prefs.edit().putLong("lastVersion", version).commit()
        return reset
    }
}
