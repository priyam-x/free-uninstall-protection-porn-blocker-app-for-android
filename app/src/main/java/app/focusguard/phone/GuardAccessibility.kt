package app.focusguard.phone

import android.accessibilityservice.AccessibilityService
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.os.Process
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import app.focusguard.phone.core.LockState
import app.focusguard.phone.core.Protect
import app.focusguard.phone.core.Schedule
import app.focusguard.phone.core.Screen
import app.focusguard.phone.core.Socials
import app.focusguard.phone.core.Words
import app.focusguard.phone.core.dangerScreen

/**
 * Reads the screen (Accessibility) during a lock:
 * - pages that switch FocusGuard off (Settings, the uninstaller, the home screen's uninstall) get covered;
 * - blocked words in a browser's address bar or in a search box close it;
 * - blocked apps get covered the moment they open.
 * Nothing it reads leaves the phone.
 */
class GuardAccessibility : AccessibilityService() {
    companion object {
        @Volatile var connected = false
            private set
        @Volatile private var self: GuardAccessibility? = null
        /** The app's own switch to the way without Accessibility. False when it couldn't be turned off here. */
        fun turnOff(): Boolean = try { self?.let { it.disableSelf(); true } ?: false } catch (e: Exception) { false }
        private val URL_BARS = setOf("url_bar", "url_field", "mozac_browser_toolbar_url_view", "omnibarTextInput",
            "location_bar_edit_text", "search_box", "address_bar_edit_text", "url", "addressbar_url", "search_src_text")
    }

    private lateinit var store: Store
    private var lock: LockState? = null
    private var lockAt = 0L
    private var words: List<String> = emptyList()
    private var lastCover = 0L
    private var lastCheck = HashMap<String, Long>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        store = Store(this)
        connected = true
        self = this
        Thread { try { Trusted.refresh(store) } catch (e: Exception) { } }.start()
    }

    override fun onDestroy() { connected = false; self = null; super.onDestroy() }
    override fun onInterrupt() { }

    private fun currentLock(fresh: Boolean): LockState? {
        val t = System.currentTimeMillis()
        if (fresh || t - lockAt > 3000) {
            lockAt = t
            lock = store.lock()
            words = lock?.let { Words.forLevel(it.level, it.words) } ?: emptyList()
            if (Trusted.now() == null || !fresh) Thread { try { Trusted.refresh(store) } catch (e: Exception) { } }.start()
        }
        return lock
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        try { handle(e ?: return) } catch (ex: Exception) { }   // never crash the phone's screen reader
    }

    private fun handle(e: AccessibilityEvent) {
        val evPkg = e.packageName?.toString() ?: return
        if (evPkg == packageName) return
        val now = System.currentTimeMillis()
        if (now - lastCover < 800) return
        // Look at a changing page at most ~4 times a second per app.
        val last = lastCheck[evPkg] ?: 0L
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && now - last < 250) return
        lastCheck[evPkg] = now
        // Judge the window really on screen: events can be late or come from background apps.
        // Never our own app (it showed the "Sorry" screen over itself before).
        val root = rootInActiveWindow ?: return
        val pkg = Screen.judge(evPkg, root.packageName?.toString(), packageName) ?: return
        // Settings and the uninstaller: read the lock fresh, so removal works right after the lock ends.
        val s = currentLock(fresh = Protect.isWatched(pkg))

        // The app's own pages: protected during a lock, and (2.2) whenever the uninstall lock is on.
        if (Protect.isWatched(pkg)) {
            val phone = phone()
            val trusted = Trusted.now()
            if (Protect.shouldCover(pkg, if (evPkg == pkg) e.className?.toString() else null, s, trusted, phone) ||
                Protect.dangerScreen(pkg, texts(root, 400), s, trusted, phone)) {
                cover(true, null); return
            }
        }
        if (s == null) return

        // Blocked apps: only the ones on the list, only when they are on screen.
        if (pkg in s.apps && Ui.appRules(this).canBlock(pkg)) { cover(false, null); return }

        // The YouTube app during a scheduled time (2.6).
        val clock = java.time.LocalTime.now()
        if (Schedule.blocksApp(s, pkg, clock.hour * 60 + clock.minute)) { cover(false, null, timed = true); return }

        // Shorts, Reels, Status (2.4): only that screen; going back keeps the rest of the app.
        val chosen = Socials.parse(s.socials)
        if (chosen.isNotEmpty()) {
            val cls = if (evPkg == pkg && e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) e.className?.toString() else null
            val ids = ArrayList<String>(); val selected = ArrayList<String>(); val bars = ArrayList<String>()
            scan(root, ids, selected, bars)
            val hit = Socials.onScreen(pkg, cls, ids, selected, chosen) ?: bars.firstNotNullOfOrNull { Socials.inUrl(it, chosen) }
            if (hit != null) { coverSocial(hit.label); return }
        }

        // Typing in a search box of the app on screen.
        if (e.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED && evPkg == pkg && !e.isPassword) {
            val hit = Words.find(e.text?.joinToString(" "), words)
            if (hit != null) { clearBoxes(root); cover(false, hit); return }
        }

        // Any text box or address bar on screen, every time (2.2): a word left in a search box
        // and found again from Recents is caught too, and erased so Search can't send it.
        val hit = boxWord(root)
        if (hit != null) { clearBoxes(root); cover(false, hit) }
    }

    /** A blocked word in an address bar or any editable box on screen, or null. */
    private fun boxWord(root: AccessibilityNodeInfo): String? {
        for (n in boxes(root)) Words.find(n.text?.toString(), words)?.let { return it }
        return null
    }

    /** Address bars and editable boxes (not passwords), at most 300 nodes read. */
    private fun boxes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val out = ArrayList<AccessibilityNodeInfo>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var seen = 0
        while (queue.isNotEmpty() && seen < 300) {
            val n = queue.removeFirst(); seen++
            val id = n.viewIdResourceName?.substringAfter(":id/")
            if (n.text != null && !n.isPassword && (n.isEditable || (id != null && id in URL_BARS))) out.add(n)
            for (i in 0 until n.childCount) n.getChild(i)?.let { queue.add(it) }
        }
        return out
    }

    /** View ids, selected tabs' names, and address bar texts (at most 400 nodes). */
    private fun scan(root: AccessibilityNodeInfo, ids: MutableList<String>, selected: MutableList<String>, bars: MutableList<String>) {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var seen = 0
        while (queue.isNotEmpty() && seen < 400) {
            val n = queue.removeFirst(); seen++
            val id = n.viewIdResourceName?.substringAfter(":id/")
            if (id != null) ids.add(id)
            if (n.isSelected) { n.contentDescription?.let { selected.add(it.toString()) }; n.text?.let { selected.add(it.toString()) } }
            if (n.text != null && id != null && id in URL_BARS) bars.add(n.text.toString())
            for (i in 0 until n.childCount) n.getChild(i)?.let { queue.add(it) }
        }
    }

    /** Back out of the short videos / status (the app stays open), then the "Sorry" screen. */
    private fun coverSocial(label: String) {
        lastCover = System.currentTimeMillis()
        performGlobalAction(GLOBAL_ACTION_BACK)
        try {
            startActivity(Intent(this, BlockedActivity::class.java)
                .putExtra(BlockedActivity.EXTRA_SOCIAL, label)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        } catch (ex: Exception) { }
    }

    /** Erases the blocked word: empties every box on screen that holds one. */
    private fun clearBoxes(root: AccessibilityNodeInfo) {
        for (n in boxes(root)) {
            if (n.isEditable && Words.find(n.text?.toString(), words) != null) {
                try {
                    n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, android.os.Bundle().apply {
                        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "")
                    })
                } catch (e: Exception) { }
            }
        }
    }

    private fun phone(): Protect.Phone = Ui.phone(this, FilterVpnService.alwaysOn, FilterVpnService.lockdown)

    /** All text and descriptions on the page (at most [max] items). */
    private fun texts(root: AccessibilityNodeInfo, max: Int): List<String> {
        val out = ArrayList<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var seen = 0
        while (queue.isNotEmpty() && seen < max) {
            val n = queue.removeFirst(); seen++
            n.text?.let { out.add(it.toString()) }
            n.contentDescription?.let { out.add(it.toString()) }
            for (i in 0 until n.childCount) n.getChild(i)?.let { queue.add(it) }
        }
        return out
    }

    /** Leave the page and show FocusGuard's screen with one Close button. */
    private fun cover(page: Boolean, word: String?, timed: Boolean = false) {
        lastCover = System.currentTimeMillis()
        if (word != null) performGlobalAction(GLOBAL_ACTION_BACK)
        performGlobalAction(GLOBAL_ACTION_HOME)
        try {
            startActivity(Intent(this, BlockedActivity::class.java)
                .putExtra(BlockedActivity.EXTRA_PAGE, page)
                .putExtra(BlockedActivity.EXTRA_WORD, word != null)
                .putExtra(BlockedActivity.EXTRA_TIMED, timed)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        } catch (ex: Exception) { }
    }
}
