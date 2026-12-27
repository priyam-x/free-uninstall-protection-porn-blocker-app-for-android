package app.focusguard.phone.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SwipeTest {
    private fun go(tab: Int, dx: Float, dy: Float = 0f) = Swipe.next(tab, 3, dx, dy, 100f)

    @Test fun leftGoesOnRightGoesBack() {
        assertEquals(1, go(0, -200f))
        assertEquals(2, go(1, -200f))
        assertEquals(0, go(1, 200f))
    }

    @Test fun stopsAtTheFirstAndLastTab() {
        assertEquals(0, go(0, 300f))
        assertEquals(2, go(2, -300f))
    }

    @Test fun tapsAndShortMovesDoNothing() {
        assertEquals(1, go(1, 0f))
        assertEquals(1, go(1, -99f))
    }

    @Test fun scrollingIsNotASwipe() {
        assertEquals(1, go(1, -200f, 150f))
        assertEquals(1, go(1, 120f, -900f))
        assertEquals(2, go(1, -200f, 90f))
    }
}
