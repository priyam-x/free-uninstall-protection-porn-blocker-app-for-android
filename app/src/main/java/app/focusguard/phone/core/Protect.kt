package app.focusguard.phone.core

/**
 * Which Settings pages get covered by FocusGuard's "locked" screen during a lock.
 * Only the pages that switch the protection off; Settings itself always stays usable.
 */
object Protect {
    data class Phone(val adminActive: Boolean, val alwaysOn: Boolean, val lockdown: Boolean,
                     val usageOn: Boolean = true, val overlayOn: Boolean = true,
                     val batteryOk: Boolean = true, val notesOn: Boolean = true,
                     val owner: Boolean = true)

    private val SETTINGS = setOf("com.android.settings", "com.oplus.settings", "com.coloros.settings")
    private val INSTALLERS = setOf("com.android.packageinstaller", "com.google.android.packageinstaller")
    /** realme / OPPO "Phone Clone". Copying apps to a second space would get round the lock. */
    private val CLONE_APPS = setOf("com.coloros.backuprestore", "com.oplus.backuprestore")

    fun isSettings(pkg: String?): Boolean = pkg != null && pkg in SETTINGS

    fun isWatched(pkg: String?): Boolean = pkg != null && (pkg in SETTINGS || pkg in INSTALLERS || pkg in CLONE_APPS)

    /** now = trusted internet time, or null when unknown (then the lock is treated as still on). */
    /**
     * 2.2 (his choice): the app's own pages are protected whenever the uninstall lock is on, even
     * with no lock running. Removing it then goes only through the app's own Uninstall button
     * (which turns the uninstall lock off first). Clone apps and escapes: only during a lock.
     */
    fun armed(s: LockState?, p: Phone): Boolean = s != null || p.adminActive

    fun shouldCover(pkg: String?, cls: String?, s: LockState?, now: Long?, p: Phone): Boolean {
        if (pkg == null || cls == null || !armed(s, p)) return false
        if (s != null && now != null && Lock.removalAllowed(s, now)) return false
        if (pkg in CLONE_APPS) return s != null
        val name = cls.substringAfterLast('.').substringAfterLast('$')
        if (pkg in SETTINGS) {
            // The same page also turns the lock ON: only cover it once it's on.
            if (name.contains("DeviceAdminAdd") && p.adminActive) return true
            // VPN pages: only once Always-on is set, and never while the internet-stopping
            // "Block connections without VPN" is on (he must be able to turn that off).
            if (name.contains("Vpn", ignoreCase = true) && p.alwaysOn && !p.lockdown) return true
            // The two permissions the lock screens need: only once they're granted.
            if (name.contains("UsageAccess") && p.usageOn) return true
            if ((name.contains("DrawOverlay") || name.contains("Overlay")) && p.overlayOn) return true
        }
        // With the uninstall lock on, Android already refuses to uninstall FocusGuard.
        if (pkg in INSTALLERS && name.contains("Uninstall") && !p.adminActive) return true
        return false
    }
}

/** The app's names, old and new (lower case). */
private val NAMES = listOf("focusguard", "priyamx blocker")

/** Words that mean "this page can remove FocusGuard" (lower case). Covered even on setup pages. */
private val STRONG = listOf("deactivate", "uninstall", "force stop", "clear storage", "clear data")

/** Settings pages that make a second space where FocusGuard doesn't run, or open ADB. */
private val ESCAPES = listOf("app clone", "system clone", "clone app", "dual apps", "parallel apps",
    "second space")
/** How many texts from the top of a page count as its title area. */
private const val TITLE_ZONE = 6

/** ADB. Left open until owner mode is set: its one-time setup needs USB debugging. */
private val DEBUG = listOf("usb debugging", "wireless debugging")

/**
 * Reads the page's words (Accessibility). Like BlockerHero: during a lock, any Settings page
 * that mentions FocusGuard is covered, except the pages still needed to finish the setup.
 */
fun Protect.dangerScreen(pkg: String?, texts: List<String>, s: LockState?, now: Long?,
                         p: Protect.Phone): Boolean {
    // 2.2: the home screen is never covered. It always shows our icon's name, so every app's
    // long-press menu ("App info", "Uninstall") looked like ours. Android itself refuses to
    // uninstall us while the uninstall lock is on.
    if (pkg == null || !isWatched(pkg) || !armed(s, p)) return false
    if (s != null && now != null && Lock.removalAllowed(s, now)) return false
    val all = texts.joinToString("\n").lowercase()
    if (s != null && isSettings(pkg) && ESCAPES.any { all.contains(it) }) return true
    if (s != null && isSettings(pkg) && p.owner && DEBUG.any { all.contains(it) }) return true
    if (NAMES.none { all.contains(it) }) return false
    if (all.contains("activate device admin")) return false          // turning the lock ON
    if (STRONG.any { all.contains(it) }) return true                  // app info, uninstall
    // The installer only matters for uninstalling. Its install/update pages stay open:
    // otherwise no update of the app could ever be installed.
    if (!isSettings(pkg)) return false
    // 2.2: only pages ABOUT the app (its name near the top, as a title). A list of all apps
    // (Settings > Apps) shows the name too, deep down; covering it blocked every other app.
    if (texts.take(TITLE_ZONE).none { t -> NAMES.any { t.lowercase().contains(it) } }) return false
    // Pages still needed to finish the setup stay open until that step is done.
    if (all.contains("vpn") && (!p.alwaysOn || p.lockdown)) return false
    if (all.contains("usage access") && !p.usageOn) return false
    if (all.contains("display over other apps") && !p.overlayOn) return false
    if (all.contains("battery") && !p.batteryOk) return false
    if (all.contains("notification") && !p.notesOn) return false
    return true
}

/** Internet time carried forward with the boot clock, which the owner can't change. */
class TrustedClock {
    private var net = 0L
    private var at = -1L

    @Synchronized fun set(net: Long, elapsed: Long) { this.net = net; at = elapsed }

    @Synchronized fun now(elapsed: Long): Long? = if (at < 0 || elapsed < at) null else net + (elapsed - at)
}
