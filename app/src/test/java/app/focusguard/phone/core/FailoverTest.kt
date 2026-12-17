package app.focusguard.phone.core

import org.junit.Assert.assertEquals
import org.junit.Test

class FailoverTest {
    @Test fun skipsAFailedServerForAMinute() {
        val f = Failover(2)
        assertEquals(listOf(0, 1), f.order(1_000))
        f.failed(0, 1_000)
        assertEquals(listOf(1, 0), f.order(2_000))
        assertEquals(listOf(1, 0), f.order(60_999))
        assertEquals(listOf(0, 1), f.order(61_000))
    }

    @Test fun workingAgainClearsIt() {
        val f = Failover(2)
        f.failed(0, 1_000); f.worked(0)
        assertEquals(listOf(0, 1), f.order(2_000))
    }

    @Test fun allFailedStillTriesAll() {
        val f = Failover(2)
        f.failed(0, 1_000); f.failed(1, 1_000)
        assertEquals(2, f.order(2_000).size)
    }
}
