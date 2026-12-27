package app.focusguard.phone.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WordsTest {
    @Test fun wordsInSiteNames() {
        val w = listOf("casino", "app", "hot girls")
        assertEquals("casino", Words.inSiteName("casino.com", w))
        assertEquals("casino", Words.inSiteName("www.best-casino.in", w))
        assertEquals("hot girls", Words.inSiteName("hot-girls.example.com", w))
        assertNull(Words.inSiteName("bestcasino.com", w))        // not a whole word
        assertNull(Words.inSiteName("priyamx.app", w))           // the ending doesn't count
        assertNull(Words.inSiteName("whatsapp.net", w))
        assertNull(Words.inSiteName("casino", w))
    }

    private val w = Words.forLevel(Level.STRICT, listOf("my word"))

    @Test fun ownWordRules() {
        assertEquals("hot stuff", Words.toWord("  Hot   Stuff "))
        assertNull(Words.toWord("ab"))
        assertNull(Words.toWord("the"))
        assertNull(Words.toWord("google"))
        assertNull(Words.toWord("bad-word"))
        assertNull(Words.toWord("x".repeat(61)))
    }

    @Test fun matchesWholeWordsLikeThePc() {
        assertEquals("porn", Words.find("free PORN videos - Google Search", w))
        assertEquals("porn", Words.find("https://www.google.com/search?q=free+porn+videos", w))
        assertEquals("hot girls", Words.find("Hot-Girls 2026 | site", w))
        assertEquals("my word", Words.find("this is my word here", w))
        assertNull(Words.find("Sussex weather", w))
        assertNull(Words.find("Middlesex University", w))
        assertNull(Words.find("analysis of data", w))
        assertNull(Words.find("", w))
        assertNull(Words.find(null, w))
    }

    @Test fun standardLevelIsNarrower() {
        val s = Words.forLevel(Level.STANDARD, emptyList())
        assertNull(Words.find("sexy dress", s))
        assertEquals("porn", Words.find("porn", s))
        assertTrue(Words.STANDARD.all { Words.toWord(it) == it })
        assertTrue(Words.STRICT_EXTRA.all { Words.toWord(it) == it })
    }

    @Test fun wordsFromText() {
        val r = Words.fromText("hot stuff, ab\nmy word")
        assertEquals(listOf("hot stuff", "my word"), r.valid)
        assertEquals(listOf("ab"), r.invalid)
    }
}

class FriendPinTest {
    @Test fun checksThePin() {
        val h = FriendPin.hash("482913")!!
        assertTrue(FriendPin.check("482913", h))
        assertTrue(!FriendPin.check("482914", h))
        assertTrue(!FriendPin.check("482913", ""))
        assertTrue(FriendPin.hash("482913") != h)   // a new salt each time
    }

    @Test fun pinRules() {
        assertNull(FriendPin.hash("12345"))         // at least 6 digits
        assertNull(FriendPin.hash("12a456"))
        assertTrue(FriendPin.hash("123456") != null)
    }
}
