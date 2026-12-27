package app.focusguard.phone.core

/**
 * Scheduled blocking (2.5). A window is "HH:MM-HH:MM" in phone local time, e.g. 17:00-19:00. A window
 * may cross midnight (22:00-02:00). During a window the schedule's sites get a fake answer.
 * It works only while the lock is on: the filter only runs during a lock.
 */
object Schedule {
    const val MAX_WINDOWS = 10
    /** Sites blocked in a window when none were chosen: YouTube. */
    val DEFAULT_SITES = listOf("youtube.com", "youtu.be", "youtube-nocookie.com")
    private val WINDOW = Regex("^([01]\\d|2[0-3]):([0-5]\\d)-([01]\\d|2[0-3]):([0-5]\\d)$")

    /** "17:00-19:00" (spaces ignored) -> the normalized window, or null. Start equal to end is refused. */
    fun toWindow(text: String): String? {
        val t = text.trim().replace(Regex("\\s+"), "")
        val m = WINDOW.matchEntire(t) ?: return null
        val start = m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
        val end = m.groupValues[3].toInt() * 60 + m.groupValues[4].toInt()
        return if (start == end) null else t
    }

    /** Windows typed in one box, separated by spaces, commas or semicolons. */
    class Parsed(val valid: List<String>, val invalid: List<String>)

    fun parseWindows(text: String): Parsed {
        val valid = LinkedHashSet<String>()
        val invalid = ArrayList<String>()
        for (tok in text.split(Regex("[\\s,;]+")).filter { it.isNotBlank() }) {
            val w = toWindow(tok)
            if (w != null) valid.add(w) else invalid.add(tok)
        }
        return Parsed(valid.toList(), invalid)
    }

    /** True if minute-of-day [nowMinutes] (0..1439) is inside any window. */
    fun activeAt(windows: List<String>, nowMinutes: Int): Boolean {
        for (w in windows) {
            val n = toWindow(w) ?: continue
            val parts = n.split('-')
            val s = parts[0].split(':').let { it[0].toInt() * 60 + it[1].toInt() }
            val e = parts[1].split(':').let { it[0].toInt() * 60 + it[1].toInt() }
            val inside = if (s < e) nowMinutes in s until e else (nowMinutes >= s || nowMinutes < e)
            if (inside) return true
        }
        return false
    }

    /** The YouTube app gets its videos from other Google names, so blocking youtube.com can't stop it. */
    const val YOUTUBE_APP = "com.google.android.youtube"

    /** Apps to cover inside a window (2.6): the YouTube app, when YouTube is a scheduled site. */
    fun appsOf(s: LockState): Set<String> =
        if (s.schedules.isNotEmpty() && sitesOf(s).any { it in DEFAULT_SITES || it.endsWith(".youtube.com") }) setOf(YOUTUBE_APP)
        else emptySet()

    /** True if [pkg] must be covered at minute-of-day [nowMinutes]. */
    fun blocksApp(s: LockState, pkg: String?, nowMinutes: Int): Boolean =
        pkg != null && pkg in appsOf(s) && activeAt(s.schedules, nowMinutes)

    /** The sites to block in a window: the chosen ones, or YouTube when none were chosen. */
    fun sitesOf(s: LockState): List<String> = if (s.scheduleSites.isEmpty()) DEFAULT_SITES else s.scheduleSites
}
