package app.focusguard.phone

import app.focusguard.phone.core.BlockList
import app.focusguard.phone.core.HttpDate
import app.focusguard.phone.core.Level
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Internet time from HTTPS "Date" headers. Never the phone clock. */
object NetTime {
    private val SITES = listOf("https://www.google.com/", "https://www.microsoft.com/",
        "https://www.cloudflare.com/", "https://github.com/")

    /** Returns internet time (UTC ms) or null. Saves the clock offset for the screen. */
    fun fetch(store: Store?): Long? {
        for (u in SITES) {
            try {
                val c = URL(u).openConnection() as HttpURLConnection
                c.requestMethod = "HEAD"
                c.instanceFollowRedirects = false
                c.connectTimeout = 8000; c.readTimeout = 8000
                c.setRequestProperty("User-Agent", "FocusGuard/1.0")
                try {
                    c.responseCode
                    val t = HttpDate.parse(c.getHeaderField("Date"))
                    if (t != null) {
                        store?.clockOffsetMs = t - System.currentTimeMillis()
                        return t
                    }
                } finally { c.disconnect() }
            } catch (e: Exception) { }
        }
        return null
    }
}

/**
 * Asks the real DNS over HTTPS: CleanBrowsing, then Cloudflare for Families. A server that just
 * failed goes last for a minute. No plain port-53 fallback: some networks answer that themselves,
 * unfiltered, and no answer is better than an unfiltered one.
 */
object Upstream {
    private const val CB_ADULT = "https://doh.cleanbrowsing.org/doh/adult-filter/"
    private const val CB_FAMILY = "https://doh.cleanbrowsing.org/doh/family-filter/"
    private const val CF_FAMILY = "https://family.cloudflare-dns.com/dns-query"
    private val health = app.focusguard.phone.core.Failover(2)

    fun ask(query: ByteArray, level: Level): ByteArray? {
        val urls = listOf(if (level == Level.STRICT) CB_FAMILY else CB_ADULT, CF_FAMILY)
        for (i in health.order(System.currentTimeMillis())) {
            val ans = doh(urls[i], query)
            if (ans != null) { health.worked(i); return ans }
            health.failed(i, System.currentTimeMillis())
        }
        return null
    }

    private fun doh(url: String, query: ByteArray): ByteArray? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.connectTimeout = 2000; c.readTimeout = 2000
        c.setRequestProperty("Content-Type", "application/dns-message")
        c.setRequestProperty("Accept", "application/dns-message")
        c.outputStream.use { it.write(query) }
        if (c.responseCode != 200) null else {
            val out = ByteArrayOutputStream()
            c.inputStream.use { inp ->
                val buf = ByteArray(4096)
                while (true) { val n = inp.read(buf); if (n < 0) break; out.write(buf, 0, n); if (out.size() > 65535) break }
            }
            out.toByteArray().takeIf { it.size >= 12 && it[0] == query[0] && it[1] == query[1] }
        }
    } catch (e: Exception) { null }
}

/** The daily block-list download. A list under 20k sites is refused. */
object ListDownload {
    private const val URL_LIST = "https://raw.githubusercontent.com/StevenBlack/hosts/master/alternates/porn-only/hosts"

    fun run(store: Store): Boolean = try {
        val c = URL(URL_LIST).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 30000
        c.setRequestProperty("User-Agent", "FocusGuard/1.0")
        val text = c.inputStream.bufferedReader().use { it.readText() }
        if (BlockList.parse(text) != null) { store.saveBlockList(text); true } else false
    } catch (e: Exception) { false }
}
