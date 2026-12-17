package app.focusguard.phone.core

/**
 * Which apps may be blocked. Phone essentials never are: FocusGuard, Settings, the phone app,
 * the home screen, System UI, emergency apps and the app installer (needed to remove FocusGuard).
 */
class AppRules(private val self: String, private val dialer: String?, private val launchers: Set<String>) {
    private val never = setOf(
        "android", "com.android.settings", "com.android.systemui", "com.android.phone",
        "com.android.server.telecom", "com.android.dialer", "com.google.android.dialer",
        "com.android.contacts", "com.android.packageinstaller", "com.google.android.packageinstaller",
        "com.android.permissioncontroller", "com.google.android.permissioncontroller",
        "com.android.vpndialogs", "com.android.emergency", "com.android.launcher3",
    )

    fun canBlock(pkg: String?): Boolean {
        if (pkg.isNullOrBlank()) return false
        val p = pkg.lowercase()
        if (p == self || p == dialer || p in launchers || p in never) return false
        if (p.contains("emergency")) return false
        if (p.split('.').any { it.startsWith("sos") }) return false
        return true
    }

    fun shouldBlock(foreground: String?, blocked: Set<String>): Boolean =
        foreground != null && foreground in blocked && canBlock(foreground)
}
