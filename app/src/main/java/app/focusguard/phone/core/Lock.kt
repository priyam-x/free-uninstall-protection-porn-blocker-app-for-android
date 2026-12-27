package app.focusguard.phone.core

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

enum class Level { STANDARD, STRICT }

enum class DelayStatus { NONE, WAITING, READY, EXPIRED }

/**
 * The lock. Times are UTC milliseconds; 0 means "none".
 * delayMinutes = 0 is a date lock; 1 minute .. 1 year is a time-delay lock (then unlockUtc is 2020-01-01).
 */
data class LockState(
    val unlockUtc: Long,
    val level: Level,
    val delayMinutes: Int,
    val pendingStartUtc: Long,
    val sites: List<String>,
    val apps: List<String>,
    val startedUtc: Long,
    val words: List<String> = emptyList(),
    /** The friend's PIN ("salt:hash"), or "" when there is no friend. */
    val pinHash: String = "",
    /** Blocklist items waiting 24 hours to be removed (2.1). */
    val removals: List<Removal> = emptyList(),
    /** Short videos / status to block (2.4): Social keys. Only added during a lock. */
    val socials: List<String> = emptyList(),
    /** Scheduled blocking windows, "HH:MM-HH:MM" phone time (2.5). Only added during a lock. */
    val schedules: List<String> = emptyList(),
    /** Sites blocked inside the windows (2.5). Empty = YouTube. Only added during a lock. */
    val scheduleSites: List<String> = emptyList(),
)

/** kind: 's' site, 'w' word, 'a' app. The item stays blocked until [readyUtc]. */
data class Removal(val kind: Char, val key: String, val readyUtc: Long)

/** What the owner asked to change on the screen. */
data class Change(
    val addMinutes: Int = 0,
    val strict: Boolean = false,
    val addSites: List<String> = emptyList(),
    val addApps: List<String> = emptyList(),
    val delayMinutes: Int = 0,
    val addWords: List<String> = emptyList(),
    val addSocials: List<String> = emptyList(),
    val addSchedules: List<String> = emptyList(),
    val addScheduleSites: List<String> = emptyList(),
)

class LockResult(val state: LockState, val messages: List<String>)

/** Lock rules, the same as the PC app: only longer or stricter, removal by internet time only. */
object Lock {
    const val MAX_DAYS = 365
    /** Any lock or wait: 1 minute to 1 year. */
    const val MAX_MINUTES = MAX_DAYS * 24 * 60
    const val CONFIRM_HOURS = 24
    /** 2.6 (his choice): any date lock can be asked to end; that takes this long. */
    const val EXIT_WAIT_MINUTES = 24 * 60
    /** Removing anything from the blocklist during a lock waits this long. */
    const val REMOVE_WAIT_HOURS = 24
    /** The only lock lengths on the screen (2.1, his choice): minutes and label. */
    val PRESETS = listOf(1440 to "24 hours", 30 * 1440 to "30 days", 90 * 1440 to "90 days", 365 * 1440 to "365 days")
    /** 2020-01-01 UTC: surely passed, even with a wrong phone clock. */
    const val DELAY_UNLOCK_UTC = 1_577_836_800_000L
    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR
    private const val MINUTE = 60_000L

    private val UTC_FMT = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm 'UTC'").withZone(ZoneOffset.UTC)
    fun formatUtc(ms: Long): String = UTC_FMT.format(Instant.ofEpochMilli(ms))

    /** "3 h 20 min", "2 days 4 h", "less than a minute". */
    fun formatLeft(ms: Long): String {
        val min = ms / 60_000L
        if (min < 1) return "less than a minute"
        val days = min / (24 * 60); val h = (min / 60) % 24; val m = min % 60
        return when {
            days > 0 -> "$days day" + (if (days > 1) "s" else "") + (if (h > 0) " $h h" else "")
            h > 0 -> "$h h" + (if (m > 0) " $m min" else "")
            else -> "$m min"
        }
    }

    private fun cleanSites(list: List<String>): List<String> =
        LinkedHashSet(list.mapNotNull { Domains.cleanSite(it) }).toList()

    fun newDateLock(now: Long, minutes: Int, level: Level, sites: List<String>, apps: List<String>): LockState? {
        if (minutes < 1 || minutes > MAX_MINUTES) return null
        return LockState(now + minutes * MINUTE, level, 0, 0, cleanSites(sites), LinkedHashSet(apps).toList(), now)
    }

    fun newDelayLock(minutes: Int, level: Level, sites: List<String>, apps: List<String>, now: Long = 0): LockState? {
        if (minutes < 1 || minutes > MAX_MINUTES) return null
        return LockState(DELAY_UNLOCK_UTC, level, minutes, 0, cleanSites(sites), LinkedHashSet(apps).toList(), now)
    }

    /** Applies only the parts that make the lock longer or stricter. */
    fun apply(s: LockState, c: Change, now: Long, fmt: (Long) -> String = ::formatUtc,
              appAllowed: (String) -> Boolean = { true }): LockResult {
        var st = s
        val msg = ArrayList<String>()
        if (st.delayMinutes <= 0 && c.addMinutes > 0) {
            val want = minOf(st.unlockUtc + c.addMinutes * MINUTE, now + (MAX_DAYS + 1) * DAY)
            if (want > st.unlockUtc) {
                st = st.copy(unlockUtc = want)
                msg.add("Lock extended until ${fmt(want)}.")
            }
        }
        if (c.strict && st.level != Level.STRICT) {
            st = st.copy(level = Level.STRICT)
            msg.add("Switched to the stronger site filter.")
        }
        val newSites = cleanSites(c.addSites).filter { it !in st.sites }
        if (newSites.isNotEmpty()) {
            st = st.copy(sites = st.sites + newSites)
            msg.add("Now also blocking ${newSites.joinToString(", ")}.")
        }
        val newApps = LinkedHashSet(c.addApps.filter { it.isNotBlank() && it !in st.apps && appAllowed(it) }).toList()
        if (newApps.isNotEmpty()) {
            st = st.copy(apps = st.apps + newApps)
            msg.add("Now also blocking ${newApps.size} more app" + (if (newApps.size > 1) "s." else "."))
        }
        val newWords = LinkedHashSet(c.addWords.mapNotNull { Words.toWord(it) }).filter { it !in st.words }
        if (newWords.isNotEmpty()) {
            st = st.copy(words = st.words + newWords)
            msg.add("Now also blocking the words: ${newWords.joinToString(", ")}.")
        }
        val newSocials = Socials.parse(c.addSocials).map { it.key }.filter { it !in st.socials }.distinct()
        if (newSocials.isNotEmpty()) {
            st = st.copy(socials = st.socials + newSocials)
            msg.add("Now also blocking " + newSocials.mapNotNull { Social.byKey(it)?.label }.joinToString(", ") + ".")
        }
        val newScheds = LinkedHashSet(c.addSchedules.mapNotNull { Schedule.toWindow(it) }).filter { it !in st.schedules }
            .take(maxOf(0, Schedule.MAX_WINDOWS - st.schedules.size))
        if (newScheds.isNotEmpty()) {
            st = st.copy(schedules = st.schedules + newScheds)
            msg.add("Schedule added: ${newScheds.joinToString(", ")}.")
        }
        val newSchedSites = cleanSites(c.addScheduleSites).filter { it !in st.scheduleSites }
        if (newSchedSites.isNotEmpty()) {
            st = st.copy(scheduleSites = st.scheduleSites + newSchedSites)
            msg.add("Scheduled sites now: ${newSchedSites.joinToString(", ")}.")
        }
        if (st.delayMinutes > 0) {
            val m = minOf(c.delayMinutes, MAX_MINUTES)
            if (m > st.delayMinutes) {
                st = st.copy(delayMinutes = m)
                msg.add("Turning it off now takes ${Texts.duration(m)}.")
            }
        }
        return LockResult(st, msg)
    }

    fun delayStatus(s: LockState, now: Long): DelayStatus {
        if (s.pendingStartUtc == 0L) return DelayStatus.NONE
        val ready = readyAt(s)
        return when {
            now < ready -> DelayStatus.WAITING
            now < ready + CONFIRM_HOURS * HOUR -> DelayStatus.READY
            else -> DelayStatus.EXPIRED
        }
    }

    /** How long turning it off takes: the lock's own delay, or 24 hours for a date lock. */
    fun waitMinutes(s: LockState): Int = if (s.delayMinutes > 0) s.delayMinutes else EXIT_WAIT_MINUTES

    /** When the wait ends (0 if no wait is running). */
    fun readyAt(s: LockState): Long = if (s.pendingStartUtc == 0L) 0 else s.pendingStartUtc + waitMinutes(s) * MINUTE

    /** net = internet time, or null when offline. Never the phone clock. */
    fun removalAllowed(s: LockState, net: Long?): Boolean {
        if (net == null) return false
        if (s.delayMinutes <= 0 && net >= s.unlockUtc) return true
        return delayStatus(s, net) == DelayStatus.READY
    }

    fun removalMessage(s: LockState, net: Long?, fmt: (Long) -> String = ::formatUtc): String {
        if (net == null) return "Couldn't check the real time. Connect to the internet and try again."
        if (s.delayMinutes <= 0 && net >= s.unlockUtc) return ""
        return when (delayStatus(s, net)) {
            DelayStatus.NONE -> if (s.delayMinutes > 0) "Start the turn-off wait first." else "Still locked until ${fmt(s.unlockUtc)}."
            DelayStatus.WAITING -> "Still waiting: ${formatLeft(readyAt(s) - net)} left."
            DelayStatus.EXPIRED -> "That request ran out. Ask again to start a new wait."
            DelayStatus.READY -> ""
        }
    }

    fun startDelay(s: LockState, net: Long?, fmt: (Long) -> String = ::formatUtc): LockResult {
        if (net == null) return LockResult(s, listOf("Connect to the internet to start the wait."))
        if (s.pendingStartUtc != 0L && delayStatus(s, net) != DelayStatus.EXPIRED)
            return LockResult(s, listOf("A turn-off wait is already running."))
        val st = s.copy(pendingStartUtc = net)
        return LockResult(st, listOf("Turn-off wait started. You can turn it off from ${fmt(readyAt(st))}."))
    }

    fun cancelDelay(s: LockState): LockResult =
        if (s.pendingStartUtc == 0L) LockResult(s, listOf("There was no turn-off request."))
        else LockResult(s.copy(pendingStartUtc = 0), listOf("Turn-off request cancelled."))

    /** Ends a request that was not confirmed in time. Pass internet time only. */
    fun clearExpired(s: LockState, net: Long): LockState =
        if (delayStatus(s, net) == DelayStatus.EXPIRED) s.copy(pendingStartUtc = 0) else s

    private fun listOf(s: LockState, kind: Char): List<String> = when (kind) { 's' -> s.sites; 'w' -> s.words; else -> s.apps }

    /** Starts the 24-hour wait to remove one item. Asking again changes nothing. now = internet time. */
    fun requestRemoval(s: LockState, kind: Char, key: String, now: Long): LockResult {
        if (key !in listOf(s, kind) || s.removals.any { it.kind == kind && it.key == key }) return LockResult(s, emptyList())
        val r = Removal(kind, key, now + REMOVE_WAIT_HOURS * HOUR)
        return LockResult(s.copy(removals = s.removals + r), kotlin.collections.listOf("It stays blocked for 24 hours, then it is removed. You can cancel before."))
    }

    fun cancelRemoval(s: LockState, kind: Char, key: String): LockState =
        s.copy(removals = s.removals.filterNot { it.kind == kind && it.key == key })

    /** Removes the items whose wait is over. Pass internet time only. */
    fun applyRemovals(s: LockState, net: Long): LockState {
        val due = s.removals.filter { net >= it.readyUtc }
        if (due.isEmpty()) return s
        fun gone(kind: Char, k: String) = due.any { it.kind == kind && it.key == k }
        return s.copy(
            sites = s.sites.filterNot { gone('s', it) },
            words = s.words.filterNot { gone('w', it) },
            apps = s.apps.filterNot { gone('a', it) },
            removals = s.removals - due.toSet(),
        )
    }
}
