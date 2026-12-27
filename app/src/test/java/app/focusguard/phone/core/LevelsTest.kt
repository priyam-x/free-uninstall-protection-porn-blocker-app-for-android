package app.focusguard.phone.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelsTest {
    private val h = 3_600_000L
    private val d = LevelDrop(1000L, 24)

    @Test fun atOnceGoesDownNowAndUpAfterTheHours() {
        val r = Levels.Rule.AT_ONCE
        assertEquals(DropPhase.NORMAL, Levels.phase(d, 1000L, r))
        assertEquals(DropPhase.NORMAL, Levels.phase(d, 1000L + 24 * h - 1, r))
        assertEquals(DropPhase.OVER, Levels.phase(d, 1000L + 24 * h, r))
        assertEquals(DropPhase.OVER, Levels.phase(LevelDrop(1000L, 2), 1000L + 2 * h, r))
    }

    @Test fun afterWaitGoesDownOnlyWhenTheHoursAreOver() {
        val r = Levels.Rule.AFTER_WAIT
        assertEquals(DropPhase.WAITING, Levels.phase(d, 1000L, r))
        assertEquals(DropPhase.WAITING, Levels.phase(d, 1000L + 24 * h - 1, r))
        assertEquals(DropPhase.NORMAL, Levels.phase(d, 1000L + 24 * h, r))
    }

    @Test fun nothingWithoutARequest() {
        for (r in Levels.Rule.values()) assertEquals(DropPhase.NONE, Levels.phase(null, 0L, r))
    }

    @Test fun hoursHeCanSet() {
        assertEquals(24, Levels.toHours(" 24 "))
        assertEquals(1, Levels.toHours("1"))
        assertEquals(168, Levels.toHours("168"))
        for (bad in listOf("0", "169", "-3", "", "two", "1.5")) assertNull(Levels.toHours(bad))
    }

    /** The lists on the screen must match what Normal can really find. */
    @Test fun theNormalListIsTrue() {
        val blocks = GuardLevel.NORMAL.blocks.joinToString("\n"); val gaps = GuardLevel.NORMAL.gaps.joinToString("\n")
        for (s in Social.values()) {
            val where = if (s.withoutGuard) blocks else gaps
            assertTrue(s.label, where.contains(s.label))
        }
    }
}
