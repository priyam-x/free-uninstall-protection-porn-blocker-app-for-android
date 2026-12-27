package app.focusguard.phone.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LockTest {
    private val H = 3_600_000L
    private val D = 24 * H
    private val now = 1_800_000_000_000L   // Jan 2027

    private fun dateLock(days: Int = 30, level: Level = Level.STANDARD) =
        Lock.newDateLock(now, days * 1440, level, listOf("reddit.com"), listOf("com.x"))!!

    @Test fun newDateLockChecksDays() {
        assertEquals(now + 30 * D, dateLock().unlockUtc)
        assertEquals(0, dateLock().delayMinutes)
        assertNull(Lock.newDateLock(now, 0, Level.STANDARD, emptyList(), emptyList()))
        assertNull(Lock.newDateLock(now, 365 * 1440 + 1, Level.STANDARD, emptyList(), emptyList()))
        assertTrue(Lock.newDateLock(now, 365 * 1440, Level.STANDARD, emptyList(), emptyList()) != null)
        // From 1 minute.
        assertEquals(now + 60_000L, Lock.newDateLock(now, 1, Level.STANDARD, emptyList(), emptyList())!!.unlockUtc)
    }

    @Test fun newDelayLockUsesOldUnlockDate() {
        val s = Lock.newDelayLock(48 * 60, Level.STRICT, emptyList(), emptyList())!!
        assertEquals(Lock.DELAY_UNLOCK_UTC, s.unlockUtc)
        assertEquals(48 * 60, s.delayMinutes)
        assertEquals(0L, s.pendingStartUtc)
        assertEquals(1, Lock.newDelayLock(1, Level.STANDARD, emptyList(), emptyList())!!.delayMinutes)
        assertNull(Lock.newDelayLock(0, Level.STANDARD, emptyList(), emptyList()))
        assertNull(Lock.newDelayLock(365 * 1440 + 1, Level.STANDARD, emptyList(), emptyList()))
    }

    @Test fun applyOnlyMakesItLongerOrStricter() {
        val s = dateLock(level = Level.STRICT)
        val r = Lock.apply(s, Change(addMinutes = 10 * 1440, strict = false, addSites = listOf("reddit.com", "x.com", "com")), now)
        assertEquals(s.unlockUtc + 10 * D, r.state.unlockUtc)
        assertEquals(Level.STRICT, r.state.level)
        assertEquals(listOf("reddit.com", "x.com"), r.state.sites)
        assertTrue(r.messages.any { it.contains("x.com") })
    }

    @Test fun wordsAddOnly() {
        val r = Lock.apply(dateLock(), Change(addWords = listOf("hot stuff", "ab", "the")), now)
        assertEquals(listOf("hot stuff"), r.state.words)
        assertEquals(listOf("hot stuff"), Lock.apply(r.state, Change(addWords = listOf("hot stuff")), now).state.words)
    }

    @Test fun extensionIsCapped() {
        val s = dateLock(days = 300)
        val r = Lock.apply(s, Change(addMinutes = 300 * 1440), now)
        assertEquals(now + 366 * D, r.state.unlockUtc)
    }

    @Test fun standardToStrictOnly() {
        val s = dateLock()
        assertEquals(Level.STRICT, Lock.apply(s, Change(strict = true), now).state.level)
        assertTrue(Lock.apply(s, Change(), now).messages.isEmpty())
    }

    @Test fun appsAddOnlyAndFiltered() {
        val s = dateLock()
        val r = Lock.apply(s, Change(addApps = listOf("com.y", "com.x", "com.android.settings")), now) { it != "com.android.settings" }
        assertEquals(listOf("com.x", "com.y"), r.state.apps)
    }

    @Test fun delayModeIgnoresDaysAndRaisesHoursOnly() {
        val s = Lock.newDelayLock(48 * 60, Level.STANDARD, emptyList(), emptyList())!!
        val r = Lock.apply(s, Change(addMinutes = 10 * 1440, delayMinutes = 24 * 60), now)
        assertEquals(Lock.DELAY_UNLOCK_UTC, r.state.unlockUtc)
        assertEquals(48 * 60, r.state.delayMinutes)
        assertEquals(365 * 1440, Lock.apply(s, Change(delayMinutes = 400 * 1440), now).state.delayMinutes)
        assertEquals(72 * 60, Lock.apply(s, Change(delayMinutes = 72 * 60), now).state.delayMinutes)
    }

    @Test fun dateModeIgnoresDelayHours() {
        assertEquals(0, Lock.apply(dateLock(), Change(delayMinutes = 72 * 60), now).state.delayMinutes)
    }

    /** 2.6: the 24-hour request on a date lock. */
    @Test fun dateLockEndsByRequestAfter24Hours() {
        val lock = Lock.newDateLock(now, 365 * 1440, Level.STANDARD, emptyList(), emptyList())!!
        assertFalse(Lock.removalAllowed(lock, now + 48 * H))                 // never asked
        val asked = Lock.startDelay(lock, now).state
        assertEquals(now + 24 * H, Lock.readyAt(asked))
        assertFalse(Lock.removalAllowed(asked, now + 24 * H - 1))
        assertFalse(Lock.removalAllowed(asked, null))                        // no internet time
        assertTrue(Lock.removalAllowed(asked, now + 24 * H))
        assertTrue(Lock.removalAllowed(asked, now + 48 * H - 1))
        assertFalse(Lock.removalAllowed(asked, now + 48 * H))                // not confirmed in time
        assertTrue(Lock.removalAllowed(asked, now + 365 * D))                // the date still ends it
        assertFalse(Lock.removalAllowed(Lock.cancelDelay(asked).state, now + 25 * H))
        assertEquals(0L, Lock.clearExpired(asked, now + 48 * H).pendingStartUtc)
        assertEquals(asked, StateText.parse(StateText.write(asked)))         // survives a restart
        assertTrue(Lock.removalMessage(asked, now + H).startsWith("Still waiting"))
    }

    @Test fun delayStatusSteps() {
        val s = Lock.newDelayLock(24 * 60, Level.STANDARD, emptyList(), emptyList())!!.copy(pendingStartUtc = now)
        assertEquals(DelayStatus.NONE, Lock.delayStatus(s.copy(pendingStartUtc = 0), now))
        assertEquals(DelayStatus.WAITING, Lock.delayStatus(s, now + 23 * H))
        assertEquals(DelayStatus.READY, Lock.delayStatus(s, now + 24 * H))
        assertEquals(DelayStatus.READY, Lock.delayStatus(s, now + 47 * H))
        assertEquals(DelayStatus.EXPIRED, Lock.delayStatus(s, now + 48 * H))
        val m = s.copy(delayMinutes = 1)
        assertEquals(DelayStatus.WAITING, Lock.delayStatus(m, now + 59_000))
        assertEquals(DelayStatus.READY, Lock.delayStatus(m, now + 60_000))
    }

    @Test fun removalNeedsInternetTime() {
        val d = dateLock()
        assertFalse(Lock.removalAllowed(d, null))
        assertFalse(Lock.removalAllowed(d, now + 29 * D))
        assertTrue(Lock.removalAllowed(d, now + 30 * D))
        val s = Lock.newDelayLock(24 * 60, Level.STANDARD, emptyList(), emptyList())!!
        assertFalse(Lock.removalAllowed(s, now))
        val p = s.copy(pendingStartUtc = now)
        assertFalse(Lock.removalAllowed(p, now + H))
        assertTrue(Lock.removalAllowed(p, now + 25 * H))
        assertFalse(Lock.removalAllowed(p, now + 49 * H))
        assertTrue(Lock.removalMessage(d, null).contains("internet"))
        assertTrue(Lock.removalMessage(d, now).startsWith("Still locked until"))
        assertTrue(Lock.removalMessage(p, now + H).startsWith("Still waiting"))
        assertTrue(Lock.removalMessage(s, now).contains("Start the turn-off wait"))
        assertTrue(Lock.removalMessage(p, now + 49 * H).contains("ran out"))
    }

    @Test fun startCancelAndClear() {
        val s = Lock.newDelayLock(24 * 60, Level.STANDARD, emptyList(), emptyList())!!
        assertEquals(0L, Lock.startDelay(s, null).state.pendingStartUtc)
        assertTrue(Lock.startDelay(s, null).messages[0].contains("internet"))
        val started = Lock.startDelay(s, now).state
        assertEquals(now, started.pendingStartUtc)
        assertEquals(now, Lock.startDelay(started, now + H).state.pendingStartUtc)          // already running
        assertEquals(now + 49 * H, Lock.startDelay(started, now + 49 * H).state.pendingStartUtc) // expired: new wait
        assertEquals(0L, Lock.cancelDelay(started).state.pendingStartUtc)
        assertEquals(started, Lock.clearExpired(started, now + 47 * H))
        assertEquals(0L, Lock.clearExpired(started, now + 48 * H).pendingStartUtc)
        val date = dateLock()
        assertEquals(now, Lock.startDelay(date, now).state.pendingStartUtc)                 // 2.6: date locks can ask too
    }
}
