package app.focusguard.phone.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.1: deleting from the blocklist during a lock waits 24 hours (his "temptation killer"). */
class RemovalTest {
    private val H = 3_600_000L
    private val now = 1_800_000_000_000L
    private val s = Lock.newDateLock(now, 30 * 1440, Level.STANDARD, listOf("a.com", "b.com"), listOf("com.x"))!!
        .copy(words = listOf("bad"))

    @Test fun requestKeepsTheItemBlockedFor24Hours() {
        val r = Lock.requestRemoval(s, 's', "a.com", now)
        assertEquals(listOf("a.com", "b.com"), r.state.sites)
        assertEquals(listOf(Removal('s', "a.com", now + 24 * H)), r.state.removals)
        assertEquals(r.state, Lock.applyRemovals(r.state, now + 24 * H - 1))
    }

    @Test fun afterTheWaitTheItemGoes() {
        var st = Lock.requestRemoval(s, 's', "a.com", now).state
        st = Lock.requestRemoval(st, 'w', "bad", now).state
        st = Lock.requestRemoval(st, 'a', "com.x", now + H).state
        val done = Lock.applyRemovals(st, now + 24 * H)
        assertEquals(listOf("b.com"), done.sites)
        assertEquals(emptyList<String>(), done.words)
        assertEquals(listOf("com.x"), done.apps)          // asked 1 hour later: not yet
        assertEquals(1, done.removals.size)
        assertEquals(emptyList<String>(), Lock.applyRemovals(done, now + 25 * H).apps)
    }

    @Test fun askingAgainDoesNotRestartOrShorten() {
        val st = Lock.requestRemoval(s, 's', "a.com", now).state
        assertEquals(st, Lock.requestRemoval(st, 's', "a.com", now + 5 * H).state)
    }

    @Test fun cancelKeepsTheItem() {
        val st = Lock.requestRemoval(s, 's', "a.com", now).state
        val c = Lock.cancelRemoval(st, 's', "a.com")
        assertTrue(c.removals.isEmpty())
        assertEquals(s.sites, Lock.applyRemovals(c, now + 48 * H).sites)
    }

    @Test fun unknownItemIsIgnored() {
        assertEquals(s, Lock.requestRemoval(s, 's', "zzz.com", now).state)
    }

    @Test fun addingBackCancelsTheRemoval() {
        val st = Lock.requestRemoval(s, 's', "a.com", now).state
        // The item is still in the list, so adding it does nothing, but a stronger change keeps it.
        assertEquals(1, Lock.apply(st, Change(addSites = listOf("a.com")), now).state.removals.size)
    }

    @Test fun savedAndRead() {
        val st = Lock.requestRemoval(Lock.requestRemoval(s, 's', "a.com", now).state, 'a', "com.x", now).state
        assertEquals(st, StateText.parse(StateText.write(st)))
        // Old files have no removals.
        assertTrue(StateText.parse(StateText.write(s).replace(Regex("removals=.*\n"), ""))!!.removals.isEmpty())
    }

    @Test fun presetsAreTheFourChoices() {
        assertEquals(listOf(1440, 30 * 1440, 90 * 1440, 365 * 1440), Lock.PRESETS.map { it.first })
        assertEquals(listOf("24 hours", "30 days", "90 days", "365 days"), Lock.PRESETS.map { it.second })
    }

    @Test fun countdown() {
        assertEquals("0d 00:00:00", Texts.countdown(-5))
        assertEquals("0d 00:00:59", Texts.countdown(59_999))
        assertEquals("29d 23:59:59", Texts.countdown(30 * 24 * H - 1))
        assertEquals("1d 01:01:01", Texts.countdown(25 * H + 61_000))
    }
}
