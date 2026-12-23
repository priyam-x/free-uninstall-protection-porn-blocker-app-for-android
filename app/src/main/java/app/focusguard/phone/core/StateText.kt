package app.focusguard.phone.core

/** Saves the lock as simple "key=value" lines. A broken file reads as null. */
object StateText {
    private val PACKAGE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

    fun write(s: LockState): String = buildString {
        append("version=1\n")
        append("unlock=").append(s.unlockUtc).append('\n')
        append("level=").append(s.level.name).append('\n')
        append("delaymin=").append(s.delayMinutes).append('\n')
        append("pending=").append(s.pendingStartUtc).append('\n')
        append("sites=").append(s.sites.joinToString(",")).append('\n')
        append("apps=").append(s.apps.joinToString(",")).append('\n')
        append("started=").append(s.startedUtc).append('\n')
        append("words=").append(s.words.joinToString(",")).append('\n')
        append("pin=").append(s.pinHash).append('\n')
        append("removals=").append(s.removals.joinToString(";") { "${it.kind}|${it.key}|${it.readyUtc}" }).append('\n')
        append("socials=").append(s.socials.joinToString(",")).append('\n')
        append("schedules=").append(s.schedules.joinToString(",")).append('\n')
        append("schedulesites=").append(s.scheduleSites.joinToString(",")).append('\n')
        append("end=1\n")
    }

    fun parse(text: String): LockState? {
        val m = HashMap<String, String>()
        for (line in text.lineSequence()) {
            val i = line.indexOf('=')
            if (i > 0) m[line.substring(0, i).trim()] = line.substring(i + 1).trim()
        }
        if (m["version"] != "1" || m["end"] != "1") return null
        // A cut file must never read as a weaker lock: every key has to be there.
        for (k in listOf("unlock", "level", "pending", "sites", "apps", "started")) if (k !in m) return null
        // The delay: minutes since 1.4, hours before.
        val delay = when {
            "delaymin" in m -> m["delaymin"]!!.toIntOrNull() ?: return null
            "delay" in m -> (m["delay"]!!.toIntOrNull() ?: return null) * 60
            else -> return null
        }
        val unlock = m["unlock"]?.toLongOrNull() ?: return null
        val level = Level.values().firstOrNull { it.name == m["level"] } ?: return null
        if (delay < 0 || delay > Lock.MAX_MINUTES) return null
        val pending = (m["pending"] ?: "0").toLongOrNull() ?: return null
        val started = (m["started"] ?: "0").toLongOrNull() ?: return null
        val sites = (m["sites"] ?: "").split(',').map { it.trim() }.filter { Domains.isDomain(it) }.distinct()
        val apps = (m["apps"] ?: "").split(',').map { it.trim() }.filter { PACKAGE.matches(it) }.distinct()
        // words and pin came in version 1.2; older files have neither.
        val words = (m["words"] ?: "").split(',').mapNotNull { Words.toWord(it) }.distinct()
        val pin = m["pin"] ?: ""
        // removals came in 2.1. A broken entry is dropped: the item then simply stays blocked.
        val removals = (m["removals"] ?: "").split(';').mapNotNull { e ->
            val p = e.split('|')
            if (p.size != 3 || p[0].length != 1 || p[0][0] !in "swa") null
            else p[2].toLongOrNull()?.let { Removal(p[0][0], p[1], it) }
        }
        // socials came in 2.4.
        val socials = Socials.parse((m["socials"] ?: "").split(',').map { it.trim() }).map { it.key }
        // schedules came in 2.5. Older files have none; a broken window is dropped.
        val schedules = (m["schedules"] ?: "").split(',').mapNotNull { Schedule.toWindow(it) }.distinct().take(Schedule.MAX_WINDOWS)
        val scheduleSites = (m["schedulesites"] ?: "").split(',').map { it.trim() }.filter { Domains.isDomain(it) }.distinct()
        return LockState(unlock, level, delay, pending, sites, apps, started, words, pin, removals, socials,
            schedules = schedules, scheduleSites = scheduleSites)
    }
}
