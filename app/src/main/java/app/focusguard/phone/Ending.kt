package app.focusguard.phone

import android.app.admin.DevicePolicyManager
import android.app.job.JobScheduler
import android.content.Context
import app.focusguard.phone.core.Lock

/** 2.1: the lock ends by itself, blocklist deletes after 24 hours, and the Developer Reset. */
object Ending {
    /** Lock over: filter off, owner rules off (owner mode itself stays). */
    fun end(ctx: Context) {
        try { FilterVpnService.stop(ctx) } catch (e: Exception) { }
        Owner.sync(ctx, false)
        Store(ctx).clearLock()
        for (id in listOf(Notes.ID_OFF, Notes.ID_ADMIN, Notes.ID_DNS, Notes.ID_ON)) Notes.cancel(ctx, id)
    }

    /**
     * With internet time: removes blocklist items whose 24 hours are over, and ends a lock whose
     * date has passed (then a "Renew?" notification). Returns true when the lock ended.
     */
    fun check(ctx: Context, net: Long?): Boolean {
        if (net == null) return false
        val store = Store(ctx)
        val s = store.lock() ?: return false
        if (s.delayMinutes <= 0 && net >= s.unlockUtc) {
            end(ctx)
            Notes.ended(ctx)
            return true
        }
        val after = Lock.applyRemovals(s, net)
        if (after != s) { store.saveLock(after); FilterVpnService.reload(ctx) }
        return false
    }

    /** Developer Reset: everything off, like a fresh install (owner mode and uninstall lock too). */
    fun resetAll(ctx: Context) {
        end(ctx)
        Owner.release(ctx)
        GuardAccessibility.turnOff()
        try { ctx.getSystemService(DevicePolicyManager::class.java).removeActiveAdmin(AdminReceiver.component(ctx)) } catch (e: Exception) { }
        try { ctx.getSystemService(JobScheduler::class.java).cancelAll() } catch (e: Exception) { }
        ctx.getSharedPreferences("fg", Context.MODE_PRIVATE).edit().clear().commit()
        Notes.cancel(ctx, Notes.ID_ENDED)
    }
}
