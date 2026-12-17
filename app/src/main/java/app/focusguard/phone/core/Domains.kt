package app.focusguard.phone.core

/** Cleans site names typed by the owner, the same way the PC app does. */
object Domains {
    /** Sites the app reads the internet time from. Blocking them could keep the lock on forever. */
    val TIME_SITES = setOf("google.com", "microsoft.com", "cloudflare.com", "github.com")

    /** Short public endings. A name equal to one of these is not one site. */
    private val PUBLIC_SUFFIXES = setOf(
        "co.in", "net.in", "org.in", "gen.in", "firm.in", "ind.in", "ac.in", "edu.in", "gov.in", "res.in",
        "co.uk", "org.uk", "me.uk", "ac.uk", "gov.uk", "com.au", "net.au", "org.au", "co.nz", "co.jp",
        "co.za", "com.br", "com.cn", "com.sg", "com.pk", "com.bd", "com.np", "com.lk", "co.id", "com.my",
        "com.ph", "com.mx", "com.ar", "com.tr", "co.kr", "com.tw", "com.hk", "blogspot.com", "github.io",
        "appspot.com", "herokuapp.com", "netlify.app", "vercel.app", "pages.dev", "workers.dev"
    )

    /** Hosts of encrypted-DNS services and Tor. Blocked so the filter can't be skipped. */
    val BYPASS_HOSTS = setOf(
        "dns.google", "dns.google.com", "cloudflare-dns.com", "mozilla.cloudflare-dns.com",
        "chrome.cloudflare-dns.com", "one.one.one.one", "1dot1dot1dot1.cloudflare-dns.com",
        "security.cloudflare-dns.com", "family.cloudflare-dns.com", "dns.quad9.net", "dns9.quad9.net",
        "dns10.quad9.net", "dns11.quad9.net", "doh.opendns.com", "dns.nextdns.io", "dns.adguard-dns.com",
        "dns.adguard.com", "unfiltered.adguard-dns.com", "doh.mullvad.net", "dns.mullvad.net",
        "freedns.controld.com", "dns.controld.com", "doh.dns.sb", "dns.alidns.com", "doh.pub",
        "torproject.org", "www.torproject.org", "dist.torproject.org", "bridges.torproject.org"
    )

    private val DOMAIN = Regex("^([a-z0-9_]([a-z0-9_-]{0,61}[a-z0-9_])?\\.)+[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])$")

    fun isDomain(name: String): Boolean = name.length <= 253 && DOMAIN.matches(name)

    /** Returns the plain site name, or null when the text is not one blockable site. */
    fun cleanSite(text: String): String? {
        var s = text.trim().lowercase()
        if (s.isEmpty()) return null
        s = s.replace(Regex("^[a-z][a-z0-9+.-]*://"), "")
        s = s.split(Regex("[/?#:]"))[0]
        if (s.startsWith("*.")) s = s.substring(2)
        if (s.startsWith("www.")) s = s.substring(4)
        s = s.trimEnd('.')
        if (!isDomain(s)) return null
        if (s.split('.').last().all { it.isDigit() }) return null
        if (s in PUBLIC_SUFFIXES || s in TIME_SITES) return null
        return s
    }

    class Parsed(val valid: List<String>, val invalid: List<String>)

    /** Splits text on commas, spaces and new lines. Keeps each good site once, in order. */
    fun sitesFromText(text: String): Parsed {
        val valid = LinkedHashSet<String>()
        val invalid = ArrayList<String>()
        for (part in text.split(Regex("[,;\\s]+"))) {
            if (part.isBlank()) continue
            val c = cleanSite(part)
            if (c == null) invalid.add(part.trim()) else valid.add(c)
        }
        return Parsed(valid.toList(), invalid)
    }
}

/** A set of blocked names. A name matches when it, or any parent of it, is in the set. */
class DomainSet {
    private val names = HashSet<String>()
    val size: Int get() = names.size

    fun add(name: String) {
        val n = name.trim().lowercase().trimEnd('.')
        if (n.isNotEmpty()) names.add(n)
    }

    fun addAll(list: Iterable<String>) = list.forEach { add(it) }

    fun matches(query: String): Boolean {
        var n = query.trim().lowercase().trimEnd('.')
        while (n.isNotEmpty()) {
            if (n in names) return true
            val dot = n.indexOf('.')
            if (dot < 0) return false
            n = n.substring(dot + 1)
        }
        return false
    }
}
