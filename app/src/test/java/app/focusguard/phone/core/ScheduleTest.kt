package app.focusguard.phone.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleTest {
    private val now = 1_800_000_000_000L

    private fun lock(schedules: List<String> = emptyList(), sites: List<String> = emptyList()) =
        LockState(now + 30 * 24 * 3_600_000L, Level.STANDARD, 0, 0, emptyList(), emptyList(), now,
            schedules = schedules, scheduleSites = sites)

    @Test fun windowsAreChecked() {
        assertEquals("17:00-19:00", Schedule.toWindow("17:00-19:00"))
        assertEquals("22:00-02:00", Schedule.toWindow(" 22:00 - 02:00 "))
        assertNull(Schedule.toWindow("25:00-26:00"))
        assertNull(Schedule.toWindow("17:00-17:00"))
        assertNull(Schedule.toWindow("5pm-7pm"))
        assertNull(Schedule.toWindow("17:60-18:00"))
        assertNull(Schedule.toWindow("17:00"))
    }

    @Test fun parseWindowsSplitsAndKeepsBadOnes() {
        val p = Schedule.parseWindows("17:00-19:00, 21:00-22:00; bad 17:00-19:00")
        assertEquals(listOf("17:00-19:00", "21:00-22:00"), p.valid)
        assertEquals(listOf("bad"), p.invalid)
    }

    @Test fun activeInsideWindowOnly() {
        val w = listOf("17:00-19:00")
        assertTrue(Schedule.activeAt(w, 17 * 60))           // 17:00 is inside
        assertTrue(Schedule.activeAt(w, 18 * 60 + 59))
        assertFalse(Schedule.activeAt(w, 19 * 60))          // 19:00 is outside (end is not included)
        assertFalse(Schedule.activeAt(w, 16 * 60 + 59))
    }

    @Test fun windowCanCrossMidnight() {
        val w = listOf("22:00-02:00")
        assertTrue(Schedule.activeAt(w, 23 * 60 + 30))
        assertTrue(Schedule.activeAt(w, 60))                // 01:00
        assertFalse(Schedule.activeAt(w, 2 * 60))           // 02:00 is outside
        assertFalse(Schedule.activeAt(w, 3 * 60))
    }

    @Test fun noWindowsNeverActive() {
        assertFalse(Schedule.activeAt(emptyList(), 17 * 60))
    }

    @Test fun defaultSitesAreYouTube() {
        assertEquals(Schedule.DEFAULT_SITES, Schedule.sitesOf(lock()))
        assertEquals(listOf("vimeo.com"), Schedule.sitesOf(lock(sites = listOf("vimeo.com"))))
        assertTrue(Schedule.DEFAULT_SITES.contains("youtube.com"))
    }

    @Test fun youTubeAppIsCoveredOnlyInsideTheWindow() {
        val s = lock(schedules = listOf("17:00-19:00"))
        assertTrue(Schedule.blocksApp(s, Schedule.YOUTUBE_APP, 18 * 60))
        assertFalse(Schedule.blocksApp(s, Schedule.YOUTUBE_APP, 19 * 60))
        assertFalse(Schedule.blocksApp(s, "com.whatsapp", 18 * 60))
        assertFalse(Schedule.blocksApp(s, "com.google.android.apps.youtube.creator", 18 * 60))   // YouTube Studio
        assertFalse(Schedule.blocksApp(s, null, 18 * 60))
    }

    @Test fun youTubeAppIsFreeWithoutAWindowOrWhenYouTubeIsNotScheduled() {
        assertTrue(Schedule.appsOf(lock()).isEmpty())
        assertTrue(Schedule.appsOf(lock(listOf("17:00-19:00"), listOf("vimeo.com"))).isEmpty())
        assertEquals(setOf(Schedule.YOUTUBE_APP), Schedule.appsOf(lock(listOf("17:00-19:00"), listOf("vimeo.com", "m.youtube.com"))))
    }

    @Test fun lockAddsWindowsAndSitesOnlyAndCapsThem() {
        val r = Lock.apply(lock(), Change(addSchedules = listOf("17:00-19:00", "bad", "17:00-19:00"),
            addScheduleSites = listOf("vimeo.com")), now)
        assertEquals(listOf("17:00-19:00"), r.state.schedules)
        assertEquals(listOf("vimeo.com"), r.state.scheduleSites)
        val many = (0 until 12).map { "%02d:00-%02d:30".format(it, it) }
        val capped = Lock.apply(lock(), Change(addSchedules = many), now).state
        assertEquals(Schedule.MAX_WINDOWS, capped.schedules.size)
        // Once added, a window can't be removed by a later change.
        val later = Lock.apply(r.state, Change(), now).state
        assertEquals(listOf("17:00-19:00"), later.schedules)
    }

    @Test fun lockFileKeepsSchedules() {
        val s = lock(schedules = listOf("17:00-19:00", "22:00-02:00"), sites = listOf("vimeo.com"))
        val back = StateText.parse(StateText.write(s))!!
        assertEquals(s.schedules, back.schedules)
        assertEquals(s.scheduleSites, back.scheduleSites)
    }

    @Test fun oldLockFileHasNoSchedule() {
        val old = "version=1\nunlock=1800000000000\nlevel=STANDARD\ndelaymin=0\npending=0\nsites=a.com\napps=\nstarted=1700000000000\nend=1\n"
        val s = StateText.parse(old)!!
        assertEquals(emptyList<String>(), s.schedules)
        assertEquals(emptyList<String>(), s.scheduleSites)
    }
}
