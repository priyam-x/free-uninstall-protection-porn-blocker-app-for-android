package app.focusguard.phone.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BlockListTest {
    @Test fun parsesHostsLines() {
        val text = "# comment\n0.0.0.0 a.com\r\n127.0.0.1 b.com c.com # x\n0.0.0.0 localhost\n0.0.0.0 0.0.0.0\nd.com\n\n   0.0.0.0   E.COM  "
        assertEquals(listOf("a.com", "b.com", "c.com", "d.com", "e.com"), BlockList.parse(text, minEntries = 0))
    }

    @Test fun refusesShortLists() {
        assertNull(BlockList.parse("0.0.0.0 a.com\n", minEntries = 20000))
    }

    @Test fun acceptsBigLists() {
        val text = (1..20000).joinToString("\n") { "0.0.0.0 site$it.com" }
        assertEquals(20000, BlockList.parse(text)!!.size)
    }
}
