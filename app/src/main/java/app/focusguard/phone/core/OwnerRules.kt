package app.focusguard.phone.core

/**
 * Android user restrictions FocusGuard sets while it is the phone's "device owner" and a lock
 * is on. Factory reset and installing apps (FocusGuard's own updates) stay allowed.
 */
object OwnerRules {
    fun restrictions(sdk: Int): List<String> {
        val r = mutableListOf(
            "no_safe_boot",            // no Safe Mode
            "no_control_apps",         // no force stop / clear data / disable in Settings
            "no_debugging_features",   // no USB debugging (ADB)
            "no_config_vpn",           // VPN settings can't be changed
            "no_config_private_dns",   // Private DNS can't be changed
            "no_config_date_time",     // the clock can't be changed
            "no_add_user",             // no second user or guest without the filter
            "no_user_switch",
            "no_add_managed_profile",  // no work profile
        )
        if (sdk >= 34) r += "no_add_clone_profile"   // no App Clone
        return r
    }
}
