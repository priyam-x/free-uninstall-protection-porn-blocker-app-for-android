package app.focusguard.phone.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectTest {
    private val H = 3_600_000L
    private val now = 1_800_000_000_000L
    private val date = Lock.newDateLock(now, 30 * 1440, Level.STANDARD, emptyList(), emptyList())!!
    private val on = Protect.Phone(adminActive = true, alwaysOn = true, lockdown = false, usageOn = true, overlayOn = true)

    @Test fun coversAdminDeactivationWhileLocked() {
        assertTrue(Protect.shouldCover("com.android.settings", "com.android.settings.DeviceAdminAdd", date, now, on))
        assertTrue(Protect.shouldCover("com.android.settings", "com.android.settings.applications.specialaccess.deviceadmin.DeviceAdminAdd", date, now, on))
    }

    @Test fun neverCoversAdminActivation() {
        // The same page turns the uninstall lock ON. It must stay usable then.
        assertFalse(Protect.shouldCover("com.android.settings", "com.android.settings.DeviceAdminAdd", date, now, on.copy(adminActive = false)))
    }

    @Test fun coversVpnPagesOnlyOnceAlwaysOnIsSet() {
        val vpn = "com.android.settings.Settings\$VpnSettingsActivity"
        assertTrue(Protect.shouldCover("com.android.settings", vpn, date, now, on))
        assertFalse(Protect.shouldCover("com.android.settings", vpn, date, now, on.copy(alwaysOn = false)))
        assertFalse(Protect.shouldCover("com.android.settings", vpn, date, now, on.copy(lockdown = true)))
    }

    @Test fun coversUninstallOnlyWhenTheAdminIsOff() {
        val u = "com.android.packageinstaller.UninstallerActivity"
        assertTrue(Protect.shouldCover("com.google.android.packageinstaller", u, date, now, on.copy(adminActive = false)))
        assertFalse(Protect.shouldCover("com.google.android.packageinstaller", u, date, now, on))
        assertFalse(Protect.shouldCover("com.google.android.packageinstaller", "com.android.packageinstaller.PackageInstallerActivity", date, now, on.copy(adminActive = false)))
    }

    @Test fun coversPermissionPagesOnlyOnceGranted() {
        val u = "com.android.settings.Settings\$UsageAccessSettingsActivity"
        val o = "com.android.settings.Settings\$AppDrawOverlaySettingsActivity"
        assertTrue(Protect.shouldCover("com.android.settings", u, date, now, on))
        assertFalse(Protect.shouldCover("com.android.settings", u, date, now, on.copy(usageOn = false)))
        assertTrue(Protect.shouldCover("com.android.settings", o, date, now, on))
        assertFalse(Protect.shouldCover("com.android.settings", o, date, now, on.copy(overlayOn = false)))
    }

    @Test fun leavesOtherPagesAlone() {
        assertFalse(Protect.shouldCover("com.android.settings", "com.android.settings.Settings", date, now, on))
        assertFalse(Protect.shouldCover("com.whatsapp", "com.whatsapp.DeviceAdminAdd", date, now, on))
        assertFalse(Protect.shouldCover(null, null, date, now, on))
        assertFalse(Protect.shouldCover("com.android.settings", null, date, now, on))
    }

    @Test fun stopsWhenTheLockEnds() {
        val a = "com.android.settings.DeviceAdminAdd"
        assertFalse(Protect.shouldCover("com.android.settings", a, null, now, on.copy(adminActive = false)))
        assertFalse(Protect.shouldCover("com.android.settings", a, date, now + 30 * 24 * H, on))
        val delay = Lock.newDelayLock(24 * 60, Level.STANDARD, emptyList(), emptyList())!!
        assertTrue(Protect.shouldCover("com.android.settings", a, delay, now, on))
        val ready = delay.copy(pendingStartUtc = now)
        assertFalse(Protect.shouldCover("com.android.settings", a, ready, now + 25 * H, on))
        assertTrue(Protect.shouldCover("com.android.settings", a, ready, now + 50 * H, on))
    }

    @Test fun unknownTimeKeepsCovering() {
        assertTrue(Protect.shouldCover("com.android.settings", "com.android.settings.DeviceAdminAdd", date, null, on))
    }

    private fun danger(pkg: String, vararg t: String, s: LockState? = date, phone: Protect.Phone = on) =
        Protect.dangerScreen(pkg, t.toList(), s, now, phone)

    @Test fun coversPagesThatTurnFocusGuardOff() {
        assertTrue(danger("com.android.settings", "FocusGuard", "Open", "Uninstall", "Force stop"))
        assertTrue(danger("com.android.settings", "Deactivate this admin app?", "FocusGuard"))
        assertTrue(danger("com.android.settings", "Use FocusGuard", "Off"))
        assertTrue(danger("com.google.android.packageinstaller", "FocusGuard", "Do you want to uninstall this app?"))
    }

    @Test fun homeScreenIsNeverCovered() {
        // 2.2 bug: long-pressing ANY app showed "App info"/"Uninstall" next to our icon's name.
        assertFalse(danger("com.android.launcher", "Priyamx Blocker", "WhatsApp", "App info", "Uninstall"))
        assertFalse(danger("com.android.launcher", "Uninstall Priyamx Blocker?", "OK"))
    }

    @Test fun ownPagesProtectedWithoutALockWhileTheUninstallLockIsOn() {
        assertTrue(danger("com.android.settings", "Priyamx Blocker", "Force stop", s = null))
        assertTrue(Protect.shouldCover("com.android.settings", "com.android.settings.DeviceAdminAdd", null, now, on))
        // Off after the app's own Uninstall button turned the uninstall lock off.
        val off = on.copy(adminActive = false)
        assertFalse(danger("com.android.settings", "Priyamx Blocker", "Force stop", s = null, phone = off))
        assertFalse(danger("com.google.android.packageinstaller", "Priyamx Blocker", "Do you want to uninstall this app?", s = null, phone = off))
        // Other apps' pages stay open.
        assertFalse(danger("com.android.settings", "Instagram", "Uninstall", "Force stop", s = null))
    }

    @Test fun leavesSafePagesAlone() {
        assertFalse(danger("com.android.settings", "WhatsApp", "Uninstall", "Force stop"))
        assertFalse(danger("com.whatsapp", "FocusGuard uninstall"))
        assertFalse(danger("com.android.settings", "FocusGuard", "Force stop", s = null, phone = on.copy(adminActive = false)))
        // Turning the uninstall lock ON must always work (its page has an uninstall button too).
        assertFalse(danger("com.android.settings", "Activate device admin app?", "FocusGuard", "Delete app", "Uninstall"))
    }

    @Test fun vpnPagesOnlyOnceAlwaysOnIsOn() {
        assertFalse(danger("com.android.settings", "FocusGuard", "VPN", "Always-on VPN", "Forget", phone = on.copy(alwaysOn = false)))
        assertTrue(danger("com.android.settings", "FocusGuard", "VPN", "Always-on VPN", "Forget"))
        assertFalse(danger("com.android.settings", "FocusGuard", "VPN", "Forget", phone = on.copy(lockdown = true)))
    }

    @Test fun permissionPagesOnlyOnceGranted() {
        assertFalse(danger("com.android.settings", "FocusGuard", "Permit usage access", phone = on.copy(usageOn = false)))
        assertTrue(danger("com.android.settings", "FocusGuard", "Permit usage access"))
        assertTrue(danger("com.android.settings", "FocusGuard", "Allow display over other apps"))
    }

    @Test fun updatesCanAlwaysBeInstalled() {
        // The installer's "update" page shows the app's name. It must never be covered.
        assertFalse(danger("com.google.android.packageinstaller", "Priyamx Blocker", "Do you want to update this app?", "Update", "Cancel"))
        assertFalse(danger("com.android.packageinstaller", "FocusGuard", "Do you want to install an update to this existing app?", "Install"))
        assertTrue(danger("com.android.packageinstaller", "Priyamx Blocker", "Do you want to uninstall this app?", "OK"))
    }

    @Test fun newAppNameIsFoundToo() {
        assertTrue(danger("com.android.settings", "Priyamx Blocker", "Notifications"))
        assertTrue(danger("com.android.settings", "Use Priyamx Blocker", "Off"))
    }

    @Test fun anySettingsPageAboutFocusGuardIsCovered() {
        // Like BlockerHero: any chance to switch it off is covered, not only the final button.
        assertTrue(danger("com.android.settings", "Apps", "FocusGuard", "Notifications", "Battery"))
        assertTrue(danger("com.android.settings", "FocusGuard", "Notifications", "Allowed"))
        assertTrue(danger("com.android.settings", "FocusGuard", "Battery", "Allow background activity"))
        assertFalse(danger("com.android.launcher", "FocusGuard", "WhatsApp", "Chrome"))   // home screen
    }

    @Test fun listOfAllAppsStaysOpen() {
        // Settings > Apps shows our name deep in a long list: other apps must stay reachable.
        assertFalse(danger("com.android.settings", "Apps", "Search apps", "All apps", "Amazon", "Chrome", "Gmail",
            "Instagram", "Maps", "Priyamx Blocker", "WhatsApp", "YouTube"))
        // But a remove word with our name anywhere is still covered (the uninstall dialog).
        assertTrue(danger("com.android.settings", "Apps", "Search", "All", "A", "B", "C", "Priyamx Blocker", "Uninstall"))
    }

    @Test fun setupPagesStayOpenUntilDone() {
        assertFalse(danger("com.android.settings", "FocusGuard", "Battery", "Allow background activity", phone = on.copy(batteryOk = false)))
        assertFalse(danger("com.android.settings", "FocusGuard", "Notifications", "Allow notifications", phone = on.copy(notesOn = false)))
    }

    @Test fun appInfoIsAlwaysCovered() {
        assertTrue(danger("com.android.settings", "FocusGuard", "Uninstall", "Force stop", "Battery", "Notifications",
            phone = on.copy(batteryOk = false, notesOn = false, usageOn = false)))
    }

    @Test fun clonePagesAndDeveloperOptionsAreCovered() {
        assertTrue(danger("com.android.settings", "App clone", "WhatsApp", "Chrome"))
        assertTrue(danger("com.oplus.settings", "System Clone", "Create"))
        assertTrue(danger("com.android.settings", "Dual apps"))
        assertTrue(danger("com.android.settings", "Developer options", "USB debugging"))
        assertFalse(danger("com.android.settings", "App clone", s = null))
        // USB debugging is needed once, to set up owner mode.
        assertFalse(danger("com.android.settings", "Developer options", "USB debugging", phone = on.copy(owner = false)))
        assertTrue(danger("com.android.settings", "App clone", phone = on.copy(owner = false)))
    }

    @Test fun phoneCloneAppIsCovered() {
        assertTrue(Protect.isWatched("com.coloros.backuprestore"))
        assertTrue(Protect.shouldCover("com.coloros.backuprestore", "com.coloros.backuprestore.Main", date, now, on))
        assertTrue(Protect.shouldCover("com.oplus.backuprestore", "x.Main", date, now, on))
        assertFalse(Protect.shouldCover("com.coloros.backuprestore", "x.Main", null, now, on))
    }

    @Test fun watchedPackages() {
        assertTrue(Protect.isWatched("com.android.settings"))
        assertTrue(Protect.isWatched("com.android.packageinstaller"))
        assertFalse(Protect.isWatched("com.whatsapp"))
    }
}

class TrustedClockTest {
    @Test fun countsFromInternetTimeWithTheBootClock() {
        val c = TrustedClock()
        assertNull(c.now(5_000))
        c.set(net = 1_800_000_000_000L, elapsed = 1_000)
        assertEquals(1_800_000_009_000L, c.now(10_000))
    }

    @Test fun aClockThatWentBackIsUnknown() {
        val c = TrustedClock()
        c.set(1_800_000_000_000L, 50_000)
        assertNull(c.now(10_000))  // a restart reset the boot clock
    }
}
