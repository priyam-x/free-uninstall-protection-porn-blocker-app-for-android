package app.focusguard.phone.core

/** Puts a server that just failed last in line for a minute, so one slow server doesn't slow every lookup. */
class Failover(private val count: Int, private val skipMs: Long = 60_000) {
    private val failedAt = LongArray(count)

    @Synchronized fun order(now: Long): List<Int> {
        val (bad, good) = (0 until count).partition { failedAt[it] != 0L && now - failedAt[it] < skipMs }
        return good + bad
    }

    @Synchronized fun failed(i: Int, now: Long) { failedAt[i] = now }
    @Synchronized fun worked(i: Int) { failedAt[i] = 0L }
}
