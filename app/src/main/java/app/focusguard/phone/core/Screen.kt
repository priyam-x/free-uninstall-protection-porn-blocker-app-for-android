package app.focusguard.phone.core

/** Which app to judge for an Accessibility event: the one really on screen, never our own. */
object Screen {
    /**
     * Events can come late, or from apps in the background. Only the active window counts.
     * Returns null (do nothing) when it is unknown or is this app.
     */
    fun judge(eventPkg: String?, activePkg: String?, self: String): String? {
        if (eventPkg == null || activePkg == null) return null
        if (eventPkg == self || activePkg == self) return null
        return activePkg
    }
}
