package app.focusguard.phone.core

import org.junit.Assert.assertTrue
import org.junit.Test

class ResolversTest {
    @Test fun allAreIpLiterals() {
        assertTrue(Resolvers.IPV4.size >= 15 && Resolvers.IPV6.size >= 10)
        for (ip in Resolvers.IPV4) assertTrue(ip, Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(ip) && ip.split('.').all { it.toInt() in 0..255 })
        for (ip in Resolvers.IPV6) assertTrue(ip, ip.contains(':') && Regex("^[0-9a-f:]+$").matches(ip))
    }

    @Test fun neverDropsTheFilterItself() {
        // CleanBrowsing's filtering resolvers are the plain-DNS fallback; they must stay reachable.
        for (ip in listOf("185.228.168.10", "185.228.169.11", "185.228.168.168", "185.228.169.168", "1.1.1.3", "1.0.0.3"))
            assertTrue(ip, ip !in Resolvers.IPV4)
    }
}
