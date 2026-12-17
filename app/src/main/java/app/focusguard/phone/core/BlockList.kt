package app.focusguard.phone.core

/** Reads a hosts-style block list ("0.0.0.0 site.com"). */
object BlockList {
    const val MIN_ENTRIES = 20000
    private val SKIP = setOf("localhost", "localhost.localdomain", "local", "broadcasthost", "0.0.0.0", "ip6-localhost", "ip6-loopback")

    /** Returns the sites, or null when the list is too short to trust (a broken download). */
    fun parse(text: String, minEntries: Int = MIN_ENTRIES): List<String>? {
        val out = LinkedHashSet<String>()
        for (raw in text.lineSequence()) {
            val line = raw.substringBefore('#').trim()
            if (line.isEmpty()) continue
            val parts = line.split(Regex("\\s+"))
            val names = if (parts[0] == "0.0.0.0" || parts[0] == "127.0.0.1" || parts[0] == "::" || parts[0] == "::1") parts.drop(1) else parts
            for (n0 in names) {
                val n = n0.lowercase().trimEnd('.')
                if (n in SKIP || !Domains.isDomain(n)) continue
                out.add(n)
            }
        }
        return if (out.size < minEntries) null else out.toList()
    }
}
