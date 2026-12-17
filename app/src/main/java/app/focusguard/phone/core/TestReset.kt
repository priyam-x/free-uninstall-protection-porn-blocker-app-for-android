package app.focusguard.phone.core

/**
 * TESTING ONLY (his request, 11 Dec 2026): every update ends the running lock, so he can test
 * each new version from the start. This is a way out of the lock: [ON] must be false in the
 * final build.
 */
object TestReset {
    const val ON = true

    fun shouldReset(lastVersion: Long, version: Long, on: Boolean, locked: Boolean): Boolean =
        on && locked && lastVersion != version
}
