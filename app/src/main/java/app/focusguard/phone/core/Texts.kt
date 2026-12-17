package app.focusguard.phone.core

/** Short, plain texts for the screen. */
object Texts {
    private const val HOUR = 3_600_000L

    private fun hoursLeft(ms: Long): String {
        val h = ms / HOUR
        return if (h >= 1) "$h h" else Lock.formatLeft(ms)
    }

    /** The big line at the top of the screen. now = phone time corrected by the internet offset. */
    fun headline(s: LockState?, now: Long): String {
        if (s == null) return "NOT LOCKED"
        if (s.delayMinutes <= 0) {
            return if (now >= s.unlockUtc) "Lock ended - you can remove it"
            else "LOCKED - ${Lock.formatLeft(s.unlockUtc - now)} left"
        }
        return when (Lock.delayStatus(s, now)) {
            DelayStatus.WAITING -> "ON - turn-off wait: ${hoursLeft(Lock.readyAt(s) - now)} left"
            DelayStatus.READY -> "READY - you can turn it off now"
            else -> "ON - turning it off takes ${duration(s.delayMinutes)}"
        }
    }

    fun level(l: Level): String = if (l == Level.STRICT) "Strict" else "Standard"

    /** "1 minute", "90 minutes", "24 hours", "7 days". */
    fun duration(minutes: Int): String {
        fun n(v: Int, w: String) = "$v $w" + if (v == 1) "" else "s"
        return when {
            minutes % 1440 == 0 && minutes > 72 * 60 -> n(minutes / 1440, "day")
            minutes % 60 == 0 -> n(minutes / 60, "hour")
            else -> n(minutes, "minute")
        }
    }

    /** The units on the screen, in order. */
    val UNITS = listOf("minutes", "hours", "days")

    /** A typed number and a unit (0 minutes, 1 hours, 2 days) to minutes; null unless 1 minute .. 1 year. */
    fun toMinutes(text: String, unit: Int): Int? {
        val v = text.trim().toLongOrNull() ?: return null
        val m = v * when (unit) { 0 -> 1L; 1 -> 60L; else -> 1440L }
        return if (v < 1 || m > Lock.MAX_MINUTES) null else m.toInt()
    }

    /** The live countdown on the Sorry screen: "12d 04:20:05". */
    fun countdown(ms: Long): String {
        val t = maxOf(0L, ms) / 1000
        return "%dd %02d:%02d:%02d".format(t / 86400, (t / 3600) % 24, (t / 60) % 60, t % 60)
    }
}
