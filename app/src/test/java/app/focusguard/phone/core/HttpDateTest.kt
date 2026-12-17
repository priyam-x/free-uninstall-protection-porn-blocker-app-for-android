package app.focusguard.phone.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HttpDateTest {
    @Test fun parsesDateHeader() {
        assertEquals(1_796_860_800_000L + 3_723_000L, HttpDate.parse("Thu, 10 Dec 2026 01:02:03 GMT"))
    }

    @Test fun refusesOldOrBroken() {
        assertNull(HttpDate.parse(null))
        assertNull(HttpDate.parse(""))
        assertNull(HttpDate.parse("yesterday"))
        assertNull(HttpDate.parse("Sat, 01 Jan 2000 00:00:00 GMT"))
    }
}
