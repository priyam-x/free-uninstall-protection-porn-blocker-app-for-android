package app.focusguard.phone.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnerRulesTest {
    @Test fun blocksSafeModeAndTheOtherWaysOut() {
        val r = OwnerRules.restrictions(29)
        for (k in listOf("no_safe_boot", "no_control_apps", "no_debugging_features", "no_config_vpn",
                "no_config_private_dns", "no_add_user", "no_add_managed_profile", "no_config_date_time"))
            assertTrue(k, k in r)
        // Factory reset stays possible: that is his last way out.
        assertFalse("no_factory_reset" in r)
        // Installing updates of FocusGuard must keep working.
        assertFalse("no_install_unknown_sources" in r)
        assertFalse("no_install_apps" in r)
    }

    @Test fun cloneProfileOnlyOnAndroid14() {
        assertFalse("no_add_clone_profile" in OwnerRules.restrictions(33))
        assertTrue("no_add_clone_profile" in OwnerRules.restrictions(34))
    }
}
