package app.focusguard.phone.core

import kotlin.math.abs

/** Swiping left or right on the main screen goes to the next tab (2.6). */
object Swipe {
    /**
     * The tab after a finger moved by [dx], [dy] pixels. Left = next tab, right = the one before.
     * A short move, or one that is mostly up or down (scrolling), changes nothing.
     */
    fun next(tab: Int, tabs: Int, dx: Float, dy: Float, minPx: Float): Int {
        if (abs(dx) < minPx || abs(dx) < 2 * abs(dy)) return tab
        return (if (dx < 0) tab + 1 else tab - 1).coerceIn(0, tabs - 1)
    }
}
