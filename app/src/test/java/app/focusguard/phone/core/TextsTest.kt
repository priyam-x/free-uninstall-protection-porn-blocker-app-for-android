package app.focusguard.phone.core

import org.junit.Assert.assertEquals
import org.junit.Test

class TextsTest {
    private val H = 3_600_000L
    private val now = 1_800_000_000_000L

    @Test fun headlineForDateLock() {
        val s = Lock.newDateLock(now, 30 * 1440, Level.STANDARD, emptyList(), emptyList())!!
        assertEquals("LOCKED - 30 days left", Texts.headline(s, now))
        assertEquals("LOCKED - 29 days 23 h left", Texts.headline(s, now + H))
        assertEquals("Lock ended - you can remove it", Texts.headline(s, now + 31 * 24 * H))
    }

    @Test fun headlineForDelayLock() {
        val s = Lock.newDelayLock(48 * 60, Level.STANDARD, emptyList(), emptyList())!!
        assertEquals("ON - turning it off takes 48 hours", Texts.headline(s, now))
        val w = s.copy(pendingStartUtc = now)
        assertEquals("ON - turn-off wait: 47 h left", Texts.headline(w, now + H))
        assertEquals("READY - you can turn it off now", Texts.headline(w, now + 48 * H))
        assertEquals("ON - turning it off takes 48 hours", Texts.headline(w, now + 80 * H))
    }

    @Test fun none() { assertEquals("NOT LOCKED", Texts.headline(null, now)) }

    @Test fun levelAndDelayNames() {
        assertEquals("Strict", Texts.level(Level.STRICT))
        assertEquals("7 days", Texts.duration(7 * 1440))
        assertEquals("24 hours", Texts.duration(24 * 60))
        assertEquals("1 minute", Texts.duration(1))
        assertEquals("90 minutes", Texts.duration(90))
        assertEquals("365 days", Texts.duration(365 * 1440))
    }

    @Test fun toMinutesFromAnyUnit() {
        assertEquals(1, Texts.toMinutes("1", 0))            // minutes
        assertEquals(120, Texts.toMinutes("2", 1))          // hours
        assertEquals(3 * 1440, Texts.toMinutes(" 3 ", 2))   // days
        assertEquals(365 * 1440, Texts.toMinutes("365", 2))
        assertEquals(null, Texts.toMinutes("366", 2))       // more than a year
        assertEquals(null, Texts.toMinutes("0", 0))
        assertEquals(null, Texts.toMinutes("abc", 1))
        assertEquals(null, Texts.toMinutes("99999999999", 0))
    }
}
