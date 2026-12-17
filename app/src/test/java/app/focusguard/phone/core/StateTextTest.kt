package app.focusguard.phone.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StateTextTest {
    @Test fun roundTrip() {
        val s = LockState(1_800_000_000_000L, Level.STRICT, 72, 1_800_000_100_000L,
            listOf("a.com", "b.org"), listOf("com.x", "org.y"), 1_700_000_000_000L)
        assertEquals(s, StateText.parse(StateText.write(s)))
        val e = s.copy(sites = emptyList(), apps = emptyList(), pendingStartUtc = 0)
        assertEquals(e, StateText.parse(StateText.write(e)))
    }

    @Test fun wordsAndPin() {
        val s = LockState(1L, Level.STANDARD, 0, 0, emptyList(), emptyList(), 0, listOf("hot stuff", "abc"), "salt:hash")
        assertEquals(s, StateText.parse(StateText.write(s)))
    }

    @Test fun readsFilesFromVersion1() {
        val v1 = "version=1\nunlock=5\nlevel=STANDARD\ndelay=0\npending=0\nsites=\napps=\nstarted=0\nend=1\n"
        assertEquals(LockState(5L, Level.STANDARD, 0, 0, emptyList(), emptyList(), 0), StateText.parse(v1))
        // Old files kept the delay in hours.
        assertEquals(48 * 60, StateText.parse(v1.replace("delay=0", "delay=48"))!!.delayMinutes)
    }

    @Test fun savesTheDelayInMinutes() {
        val s = LockState(5L, Level.STANDARD, 90, 0, emptyList(), emptyList(), 0)
        val t = StateText.write(s)
        assertTrue(t.contains("delaymin=90"))
        assertEquals(s, StateText.parse(t))
    }

    @Test fun refusesBrokenText() {
        assertNull(StateText.parse(""))
        assertNull(StateText.parse("garbage"))
        assertNull(StateText.parse("version=1\nunlock=abc\nlevel=STRICT"))
        val good = StateText.write(LockState(1L, Level.STANDARD, 0, 0, emptyList(), emptyList(), 0))
        assertNull(StateText.parse(good.replace("level=STANDARD", "level=HUGE")))
        assertNull(StateText.parse(good.lines().filterNot { it.startsWith("unlock=") }.joinToString("\n")))
    }

    @Test fun refusesCutFiles() {
        val good = StateText.write(LockState(1L, Level.STANDARD, 72, 5L, listOf("a.com"), listOf("com.x"), 0))
        for (key in listOf("delaymin=", "pending=", "sites=", "apps=", "started=", "end="))
            assertNull(key, StateText.parse(good.lines().filterNot { it.startsWith(key) }.joinToString("\n")))
        assertNull(StateText.parse(good.substring(0, good.length / 2)))
    }

    @Test fun dropsBadListEntries() {
        val good = StateText.write(LockState(1L, Level.STANDARD, 0, 0, listOf("a.com"), emptyList(), 0))
        val s = StateText.parse(good.replace("sites=a.com", "sites=a.com,,bad name,b.com"))!!
        assertEquals(listOf("a.com", "b.com"), s.sites)
    }
}
