package app.focusguard.phone.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenTest {
    private val self = "app.focusguard.phone"

    @Test fun judgesTheWindowOnScreenNotTheEvent() {
        // A late event from the home screen while our own app is open: never cover our app.
        assertNull(Screen.judge("com.android.launcher", self, self))
        // A background event from a blocked app while another app is on screen.
        assertEquals("com.whatsapp", Screen.judge("com.instagram.android", "com.whatsapp", self))
        assertEquals("com.instagram.android", Screen.judge("com.instagram.android", "com.instagram.android", self))
    }

    @Test fun unknownWindowIsNotJudged() {
        assertNull(Screen.judge("com.instagram.android", null, self))
        assertNull(Screen.judge(self, self, self))
    }
}

class TestResetTest {
    @Test fun aNewVersionEndsTheLockInTestBuilds() {
        org.junit.Assert.assertTrue(TestReset.shouldReset(lastVersion = 6, version = 7, on = true, locked = true))
        org.junit.Assert.assertTrue(TestReset.shouldReset(lastVersion = -1, version = 7, on = true, locked = true))
    }

    @Test fun neverOtherwise() {
        org.junit.Assert.assertFalse(TestReset.shouldReset(7, 7, on = true, locked = true))      // same version
        org.junit.Assert.assertFalse(TestReset.shouldReset(6, 7, on = false, locked = true))     // final build
        org.junit.Assert.assertFalse(TestReset.shouldReset(6, 7, on = true, locked = false))     // nothing to reset
    }
}
