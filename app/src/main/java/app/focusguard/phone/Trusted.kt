package app.focusguard.phone

import android.os.SystemClock
import app.focusguard.phone.core.TrustedClock

/** Internet time shared by the filter and the screen watcher. Unknown until the first check. */
object Trusted {
    private val clock = TrustedClock()
    @Volatile private var checkedAt = -1L

    fun now(): Long? = clock.now(SystemClock.elapsedRealtime())

    /** Call from a background thread. Checks at most every 6 hours (sooner while unknown). */
    fun refresh(store: Store) {
        val el = SystemClock.elapsedRealtime()
        if (now() != null && checkedAt >= 0 && el - checkedAt < 6 * 3_600_000L) return
        if (now() == null && checkedAt >= 0 && el - checkedAt < 60_000L) return
        checkedAt = el
        NetTime.fetch(store)?.let { clock.set(it, SystemClock.elapsedRealtime()) }
    }
}
