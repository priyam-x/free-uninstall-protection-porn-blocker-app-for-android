package app.focusguard.phone.core

/**
 * Short videos and status (2.4): the user picks which to block. Only that part of the app is
 * covered; the rest (videos, chats, posts) keeps working. Apps change their screens often, so
 * there are several signs per app: view ids, the activity name, and a selected bottom tab.
 */
enum class Social(
    val key: String,
    val label: String,
    val pkgs: Set<String>,
    /** View ids (the part after ":id/") that only exist on that screen; a prefix ends with '*'. */
    val ids: List<String>,
    /** Activity class names (parts) of that screen. */
    val classes: List<String>,
    /** Name of the bottom tab; when that tab is selected, it's on screen. */
    val tab: String?,
    /** Web addresses (parts, lower case). */
    val urls: List<String>,
    /**
     * Blocked without the Screen guard too (2.6)? Usage access only gives the name of the page that
     * opened: enough when the app opens it as a page of its own, not when it is a part of a bigger page.
     */
    val withoutGuard: Boolean = false,
) {
    YT_SHORTS("yt", "YouTube Shorts", setOf("com.google.android.youtube"),
        listOf("reel_player_page_container", "reel_recycler", "reel_watch_player", "reel_player_*"),
        listOf("ShortsActivity"), "Shorts", listOf("youtube.com/shorts")),
    IG_REELS("ig", "Instagram Reels", setOf("com.instagram.android", "com.instagram.lite"),
        listOf("clips_viewer_*", "clips_video_container"),
        listOf("ClipsViewer"), "Reels", listOf("instagram.com/reel")),
    FB_REELS("fb", "Facebook Reels", setOf("com.facebook.katana", "com.facebook.lite"),
        emptyList(),   // Facebook hides its view ids: activity name and tab only.
        listOf("ReelsActivity", "FbShortsViewerActivity"), "Reels", listOf("facebook.com/reel", "fb.watch/reel"), withoutGuard = true),
    WA_STATUS("wa", "WhatsApp Status", setOf("com.whatsapp", "com.whatsapp.w4b"),
        listOf("status_playback_*"),
        listOf("StatusPlayback"), null, emptyList(), withoutGuard = true);

    companion object {
        fun byKey(k: String): Social? = values().firstOrNull { it.key == k }
    }
}

object Socials {
    fun parse(keys: List<String>): Set<Social> = keys.mapNotNull { Social.byKey(it) }.toSet()

    /**
     * Which chosen screen is open in [pkg], or null.
     * [ids]: view ids on screen (after ":id/"); [selected]: texts/descriptions of selected nodes.
     */
    fun onScreen(pkg: String, className: String?, ids: Collection<String>, selected: Collection<String>,
                 chosen: Set<Social>): Social? {
        for (s in chosen) {
            if (pkg !in s.pkgs) continue
            if (className != null && s.classes.any { className.contains(it) }) return s
            if (ids.any { id -> s.ids.any { idMatch(it, id) } }) return s
            if (s.tab != null && selected.any { tabMatch(s.tab, it) }) return s
        }
        return null
    }

    /** The same, without the Screen guard: only the app and page names are known (Usage access). */
    fun byPageName(pkg: String?, className: String?, chosen: Set<Social>): Social? =
        if (pkg == null || className == null) null else onScreen(pkg, className, emptyList(), emptyList(), chosen)

    private fun idMatch(pattern: String, id: String): Boolean =
        if (pattern.endsWith("*")) id.startsWith(pattern.dropLast(1)) else id == pattern

    /** "Shorts", "Shorts, tab 2 of 5" and "Reels" count; "Shorts remixing this video" doesn't. */
    private fun tabMatch(tab: String, text: String): Boolean {
        val t = text.trim()
        return t.equals(tab, ignoreCase = true) || t.startsWith("$tab,", ignoreCase = true)
    }

    /** A chosen web address in a browser's address bar, or null. */
    fun inUrl(text: String?, chosen: Set<Social>): Social? {
        if (text.isNullOrBlank()) return null
        val t = text.lowercase()
        return chosen.firstOrNull { s -> s.urls.any { t.contains(it) } }
    }
}
