package app.focusguard.phone.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainsTest {
    @Test fun cleansSiteNamesLikeThePcApp() {
        assertEquals("reddit.com", Domains.cleanSite("https://www.Reddit.com/r/x?y=1"))
        assertEquals("reddit.com", Domains.cleanSite("reddit.com"))
        assertEquals("example.org", Domains.cleanSite("*.example.org"))
        assertEquals("x.com", Domains.cleanSite("x.com:443"))
        assertNull(Domains.cleanSite("localhost"))
        assertNull(Domains.cleanSite("1.2.3.4"))
        assertNull(Domains.cleanSite(""))
        assertNull(Domains.cleanSite("bad name.com"))
    }

    @Test fun refusesPublicSuffixesAndTimeSites() {
        assertNull(Domains.cleanSite("com"))
        assertNull(Domains.cleanSite("co.in"))
        assertNull(Domains.cleanSite("www.co.uk"))
        assertNull(Domains.cleanSite("google.com"))
        assertNull(Domains.cleanSite("https://github.com/x"))
        assertEquals("mail.google.com", Domains.cleanSite("mail.google.com"))
        assertEquals("example.co.in", Domains.cleanSite("example.co.in"))
    }

    @Test fun sitesFromTextSplitsValidAndInvalid() {
        val r = Domains.sitesFromText("reddit.com, x.com\nnot_a site\n\nreddit.com")
        assertEquals(listOf("reddit.com", "x.com"), r.valid)
        assertEquals(listOf("not_a", "site"), r.invalid)
    }

    @Test fun domainSetMatchesNameAndParents() {
        val s = DomainSet()
        s.add("pornhub.com"); s.add("Bad.Example.ORG.")
        assertTrue(s.matches("pornhub.com"))
        assertTrue(s.matches("www.pornhub.com"))
        assertTrue(s.matches("a.b.PORNHUB.com."))
        assertTrue(s.matches("bad.example.org"))
        assertFalse(s.matches("example.org"))
        assertFalse(s.matches("notpornhub.com"))
        assertFalse(s.matches("com"))
        assertFalse(s.matches(""))
        assertEquals(2, s.size)
    }

    @Test fun bypassHostsAreBlocked() {
        assertTrue(Domains.BYPASS_HOSTS.contains("dns.google"))
        assertTrue(Domains.BYPASS_HOSTS.contains("torproject.org"))
    }
}
