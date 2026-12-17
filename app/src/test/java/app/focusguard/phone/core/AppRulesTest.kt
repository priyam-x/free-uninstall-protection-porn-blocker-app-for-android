package app.focusguard.phone.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRulesTest {
    private val rules = AppRules(self = "app.focusguard.phone", dialer = "com.google.android.dialer", launchers = setOf("com.oplus.launcher", "com.teslacoilsw.launcher"))

    @Test fun neverBlocksPhoneEssentials() {
        for (p in listOf("app.focusguard.phone", "com.android.settings", "com.google.android.dialer",
                "com.oplus.launcher", "com.android.systemui", "com.oplus.sos", "com.android.emergency",
                "com.google.android.apps.safetyhub.emergency", "com.android.packageinstaller",
                "com.google.android.packageinstaller", "com.android.phone", "android", "")) {
            assertFalse(p, rules.canBlock(p))
        }
    }

    @Test fun allowsNormalApps() {
        assertTrue(rules.canBlock("com.instagram.android"))
        assertTrue(rules.canBlock("org.telegram.messenger"))
    }

    @Test fun everyHomeAppIsSafe() {
        assertFalse(rules.canBlock("com.teslacoilsw.launcher"))
    }

    @Test fun sosOnlyAsAWord() {
        assertFalse(rules.canBlock("com.oplus.sos"))
        assertFalse(rules.canBlock("com.example.sosalert"))
        assertTrue(rules.canBlock("com.lasso.app"))
        assertTrue(rules.canBlock("com.picsos.viewer"))
    }

    @Test fun shouldBlockOnlyListedAndAllowed() {
        val list = setOf("com.instagram.android", "com.android.settings")
        assertTrue(rules.shouldBlock("com.instagram.android", list))
        assertFalse(rules.shouldBlock("com.android.settings", list))
        assertFalse(rules.shouldBlock("com.whatsapp", list))
        assertFalse(rules.shouldBlock(null, list))
    }

    @Test fun worksWithoutKnownDialer() {
        val r = AppRules("app.focusguard.phone", null, emptySet())
        assertFalse(r.canBlock("com.android.dialer"))
        assertTrue(r.canBlock("com.instagram.android"))
        assertEquals(false, r.canBlock("com.android.contacts"))
    }
}
