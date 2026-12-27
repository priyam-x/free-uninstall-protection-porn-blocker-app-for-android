package app.focusguard.phone

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import app.focusguard.phone.core.AppRules
import app.focusguard.phone.core.Change
import app.focusguard.phone.core.DelayStatus
import app.focusguard.phone.core.Domains
import app.focusguard.phone.core.DropPhase
import app.focusguard.phone.core.GuardLevel
import app.focusguard.phone.core.Level
import app.focusguard.phone.core.LevelDrop
import app.focusguard.phone.core.Levels
import app.focusguard.phone.core.Lock
import app.focusguard.phone.core.LockState
import app.focusguard.phone.core.Schedule
import app.focusguard.phone.core.Swipe
import app.focusguard.phone.core.Texts
import app.focusguard.phone.core.TypeOut
import app.focusguard.phone.core.Words

/**
 * Priyamx Blocker's one screen, built in code. Three tabs at the bottom (Blocking, Blocklist,
 * Settings), square boxes, black and orange.
 */
class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var scroll: ScrollView
    private lateinit var content: LinearLayout
    private lateinit var nav: LinearLayout
    /** Where the helpers add views: the page, or the box of the current section. */
    private lateinit var root: LinearLayout
    private var tab = 0
    private var listTab = 0
    private var pickedApps = ArrayList<String>()
    private val pendingSites = ArrayList<String>()
    private val pendingWords = ArrayList<String>()
    private val pendingSocials = ArrayList<String>()
    /** Setup choices, kept when the screen is drawn again: a swipe must not change them (2.6). */
    private var pendingPreset = 1
    private var pendingStrict = false
    private var pendingSched = ""
    private var pendingSchedSites = ""
    private var busy = false
    private var askedAdminThisOpen = false
    private var vpnDenied = false
    private var pickerOpen = false
    /** Just switched the Screen guard off; Android may take a moment to say so. */
    private var leavingGuard = false

    private val dp get() = resources.displayMetrics.density
    private fun px(v: Int) = (v * dp).toInt()
    private val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
    private val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        if (Reset.afterUpdate(this)) say("Test version: the update ended the old lock. Start a new one to test.")
        window.statusBarColor = Theme.BG
        window.navigationBarColor = Theme.CARD
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Theme.BG); fitsSystemWindows = true }
        page.addView(topBar())
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(14), px(4), px(14), px(32)) }
        root = content
        scroll = ScrollView(this).apply { addView(content) }
        page.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(Theme.CARD) }
        page.addView(View(this).apply { setBackgroundColor(Theme.LINE) }, LinearLayout.LayoutParams(MATCH, px(1)))
        page.addView(nav, LinearLayout.LayoutParams(MATCH, WRAP))
        setContentView(page)
    }

    override fun onResume() {
        super.onResume()
        // The Screen guard was turned on in Settings: from now on, say so when it goes off.
        if (Ui.accessibilityOn(this) && !leavingGuard && store.withoutGuard) { store.withoutGuard = false; store.levelDrop = null }
        if (Ui.accessibilityOn(this)) Notes.cancel(this, Notes.ID_LEVEL)
        if (!Ui.accessibilityOn(this)) leavingGuard = false
        render()
        Owner.sync(this, store.lock() != null)
        val s = store.lock() ?: return
        if (!FilterVpnService.running && !vpnDenied) startFilter()
        if (!adminOn() && !askedAdminThisOpen) {
            askedAdminThisOpen = true
            AlertDialog.Builder(this)
                .setMessage("The uninstall lock is off. Turn it back on?")
                .setPositiveButton("Turn on") { _, _ -> askAdmin() }
                .setNegativeButton("Not now", null)
                .show()
        }
        // A quiet check: not background(), which would lock the buttons while offline.
        Thread {
            val net = try { NetTime.fetch(store) } catch (e: Exception) { null }
            val cur = store.lock()
            if (net != null && cur != null) {
                val c = Lock.clearExpired(cur, net)
                if (c != cur) store.saveLock(c)
            }
            LevelSwitch.check(this, net)
            val ended = Ending.check(this, net)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (ended) { tab = 0; render(); askRenew() } else if (!busy) render()
            }
        }.start()
    }

    /** 2.1: the lock ended by itself. */
    private fun askRenew() {
        Notes.cancel(this, Notes.ID_ENDED)
        AlertDialog.Builder(this).setTitle("Your lock ended")
            .setMessage("Well done! Renew your lock to stay protected?")
            .setPositiveButton("Renew") { _, _ -> tab = 0; render() }
            .setNegativeButton("Not now", null).show()
    }

    // ------------------------------------------------------------ swipe between tabs (2.6)

    private var swipeX = 0f
    private var swipeY = 0f
    private var swipeOk = false

    /** Swipe left or right for the next tab. Not from a text box: it uses the finger itself. A switch gets a cancel, so it stays as it was. */
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                swipeX = e.rawX; swipeY = e.rawY
                swipeOk = !busy && !usesFinger(window.decorView, e.rawX.toInt(), e.rawY.toInt())
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> swipeOk = false
            MotionEvent.ACTION_UP -> if (swipeOk) {
                swipeOk = false
                val to = Swipe.next(tab, TABS.size, e.rawX - swipeX, e.rawY - swipeY, px(80).toFloat())
                if (to != tab) {
                    // The button under the finger must not count this as a tap.
                    val cancel = MotionEvent.obtain(e).apply { action = MotionEvent.ACTION_CANCEL }
                    super.dispatchTouchEvent(cancel)
                    cancel.recycle()
                    goTab(to)
                    return true
                }
            }
        }
        return super.dispatchTouchEvent(e)
    }

    private fun usesFinger(v: View, x: Int, y: Int): Boolean {
        if (v.visibility != View.VISIBLE) return false
        val r = android.graphics.Rect()
        if (!v.getGlobalVisibleRect(r)) return false
        // getGlobalVisibleRect counts from the window; the finger from the screen.
        val at = IntArray(2); window.decorView.getLocationOnScreen(at)
        if (!r.contains(x - at[0], y - at[1])) return false
        if (v is EditText) return true
        if (v is ViewGroup) for (i in 0 until v.childCount) if (usesFinger(v.getChildAt(i), x, y)) return true
        return false
    }

    private fun goTab(i: Int) { tab = i; render(); scroll.scrollTo(0, 0) }

    // ------------------------------------------------------------ frame: top bar and tabs

    private fun topBar(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(px(14), px(12), px(14), px(10))
        }
        bar.addView(TextView(this).apply {
            text = android.text.SpannableString("PRIYAMX BLOCKER").apply {
                setSpan(android.text.style.ForegroundColorSpan(Theme.ORANGE), 0, 7, 0)
            }
            textSize = 20f; setTextColor(Theme.TEXT); setTypeface(typeface, Typeface.BOLD); letterSpacing = 0.04f
        }, LinearLayout.LayoutParams(0, WRAP, 1f))
        bar.addView(Button(this).apply {
            text = "Guide"; Theme.style(this, dp, main = false)
            setOnClickListener { say(GUIDE) }
        })
        return bar
    }

    private fun renderNav() {
        nav.removeAllViews()
        val names = TABS
        val icons = listOf("▣", "☰", "⚙")
        for (i in names.indices) {
            val on = i == tab
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                setPadding(0, px(10), 0, px(10))
                setOnClickListener { goTab(i) }
            }
            item.addView(TextView(this).apply {
                text = icons[i]; textSize = 18f; gravity = Gravity.CENTER
                setTextColor(if (on) Color.BLACK else Theme.MUTED)
                background = if (on) Theme.box(Theme.ORANGE) else null
                setPadding(px(18), px(2), px(18), px(2))
            })
            item.addView(TextView(this).apply {
                text = names[i]; textSize = 13f; gravity = Gravity.CENTER
                setTextColor(if (on) Theme.ORANGE else Theme.MUTED)
                setPadding(0, px(4), 0, 0)
            })
            nav.addView(item, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
    }

    // ------------------------------------------------------------ small view helpers

    private fun text(s: String, size: Float = 16f, bold: Boolean = false, color: Int = Theme.TEXT, top: Int = 0): TextView =
        TextView(this).apply {
            text = s; textSize = size; setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, px(top), 0, px(4))
        }.also { root.addView(it) }

    private fun note(s: String) = text(s, 14f, color = Theme.MUTED)

    /** A section like BlockerHero's: a square title tab, then a bordered box. Rows go inside. */
    private fun section(title: String, body: () -> Unit) {
        root = content
        val label = TextView(this).apply {
            text = title.uppercase(); textSize = 14f; setTextColor(Color.BLACK)
            setTypeface(typeface, Typeface.BOLD); letterSpacing = 0.06f
            background = Theme.box(Theme.ORANGE)
            setPadding(px(14), px(7), px(18), px(7))
        }
        content.addView(label, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = px(20) })
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Theme.box(Theme.CARD, px(1), Theme.LINE)
            setPadding(px(14), px(8), px(14), px(12))
        }
        content.addView(box, LinearLayout.LayoutParams(MATCH, WRAP))
        root = box
        try { body() } finally { root = content }
    }

    private fun divider() {
        if (root.childCount == 0) return
        root.addView(View(this).apply { setBackgroundColor(Theme.LINE) }, LinearLayout.LayoutParams(MATCH, px(1)).apply { topMargin = px(4); bottomMargin = px(4) })
    }

    private fun button(label: String, enabled: Boolean = true, main: Boolean = true, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label; isEnabled = enabled
            Theme.style(this, dp, main)
            if (!enabled) alpha = 0.4f
            setOnClickListener { if (!busy) onClick() }
        }.also {
            root.addView(it, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = px(8) })
        }

    private fun infoIcon(info: String): TextView = TextView(this).apply {
        text = "ⓘ"; textSize = 22f; setTextColor(Theme.MUTED)
        setPadding(px(12), 0, 0, 0)
        setOnClickListener { say(info) }
    }

    /**
     * "Label  [switch]  (i)". The switch shows the state. Tapping it when it's off runs [fix];
     * when it's on, it explains that it stays on during the lock.
     */
    private fun row(label: String, sub: String?, on: Boolean, info: String? = null, fix: (() -> Unit)? = null) {
        divider()
        val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, px(6), 0, px(6)) }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(this).apply { text = label; textSize = 17f; setTextColor(Theme.TEXT) })
        if (sub != null) texts.addView(TextView(this).apply { text = sub; textSize = 13f; setTextColor(if (on) Theme.MUTED else Theme.BAD) })
        line.addView(texts, LinearLayout.LayoutParams(0, WRAP, 1f))
        line.addView(Switch(this).apply {
            isChecked = on
            val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
            thumbTintList = ColorStateList(states, intArrayOf(Theme.ORANGE, Color.rgb(120, 120, 120)))
            trackTintList = ColorStateList(states, intArrayOf(Color.rgb(120, 60, 0), Color.rgb(60, 60, 60)))
            setOnClickListener {
                isChecked = on
                if (busy) return@setOnClickListener
                if (!on && fix != null) fix()
                else if (on) say("This stays on during your lock.")
            }
        })
        if (info != null) line.addView(infoIcon(info))
        root.addView(line)
    }

    /** The four lock lengths (24 hours, 30, 90, 365 days). Returns a getter for the chosen minutes. */
    private fun presetPicker(first: Int, picked: (Int) -> Unit = {}): () -> Int {
        val g = RadioGroup(this)
        val ids = Lock.PRESETS.mapIndexed { i, (_, label) ->
            RadioButton(this).apply {
                text = label; id = View.generateViewId(); setTextColor(Theme.TEXT); textSize = 17f
                buttonTintList = ColorStateList.valueOf(Theme.ORANGE)
                g.addView(this); if (i == first) isChecked = true
            }.id
        }
        g.setOnCheckedChangeListener { _, id -> picked(maxOf(0, ids.indexOf(id))) }
        root.addView(g)
        return { Lock.PRESETS[maxOf(0, ids.indexOf(g.checkedRadioButtonId))].first }
    }

    private fun input(hint: String, number: Boolean = false, lines: Int = 1, value: String = ""): EditText =
        EditText(this).apply {
            this.hint = hint; setText(value)
            setTextColor(Theme.TEXT); setHintTextColor(Theme.MUTED)
            background = Theme.box(Theme.BG, px(1), Theme.LINE)
            setPadding(px(14), px(12), px(14), px(12))
            minLines = lines
            if (number) inputType = InputType.TYPE_CLASS_NUMBER
        }

    private fun <T> background(work: () -> T, done: (T) -> Unit) {
        busy = true
        Thread {
            val r = try { work() } catch (e: Exception) { null }
            runOnUiThread {
                busy = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                @Suppress("UNCHECKED_CAST")
                done(r as T)
            }
        }.start()
    }

    private fun say(msg: String) {
        if (msg.isBlank() || isFinishing || isDestroyed) return
        AlertDialog.Builder(this).setMessage(msg).setPositiveButton("OK", null).show()
    }

    private fun ask(title: String, view: View, ok: String, done: () -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setView(view)
            .setPositiveButton(ok) { _, _ -> done() }.setNegativeButton("Cancel", null).show()
    }

    private fun open(i: Intent) {
        try { startActivity(i) } catch (e: Exception) {
            try { startActivity(Intent(Settings.ACTION_SETTINGS)) } catch (e2: Exception) { }
        }
    }

    // ------------------------------------------------------------ checks

    private fun adminOn(): Boolean =
        getSystemService(DevicePolicyManager::class.java).isAdminActive(AdminReceiver.component(this))

    private fun usageAccessOn(): Boolean {
        val ops = getSystemService(AppOpsManager::class.java)
        return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName) ==
            AppOpsManager.MODE_ALLOWED
    }

    private fun batteryOk(): Boolean =
        getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

    private fun notificationsOk(): Boolean = Build.VERSION.SDK_INT < 33 ||
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun appRules(): AppRules = Ui.appRules(this)

    // ------------------------------------------------------------ texts

    private val GUIDE = """How Priyamx Blocker works

1. First setup: choose the level, then turn on every permission on the Blocking tab, in order. On Strict, turn on the Screen guard LAST.
   Normal: no Accessibility, made for phones where Google Pay or a bank app complains. Weaker.
   Strict: uses Accessibility and blocks the most.
2. Blocklist tab: add extra sites, words and apps (optional). 77,000 adult sites and adult words are always blocked.
3. Blocking tab: choose 24 hours, 30, 90 or 365 days, and the level. Tap Start lock.

Once set up, the app's own settings are protected even without a lock. To remove the app, use Settings > App > Uninstall app in this app (not during a lock).

During a lock you can only make it stronger: more time, the stronger site filter, more sites, words and apps. Removing something from the blocklist takes 24 hours. Two ways to turn a lock off early: ask and wait 24 hours, or type 150 mixed characters. When the time is over, the lock turns off by itself and you can renew it."""

    private val WHATS_NEW = """What's new

2.6
- Levels. Normal blocks without Accessibility, for payment apps that complain about it. Strict blocks the most. The Blocking tab shows what each one blocks.
- "Payment trouble?" button: during a lock, go down to Normal at once for 24 hours, or the hours you set.
- On Normal, your words are looked for in website names.
- Two ways to turn a lock off early: ask and wait 24 hours, or type 150 mixed characters.
- The Reset button is gone.
- Swipe left or right to change the tab.
- "Unlock code from support" moved to Settings > App > Feedback.
- The YouTube app is blocked during your scheduled times too, not only the site.

2.5
- Schedule: block YouTube (or other sites) at the times you choose, during a lock.

2.4
- New Socials section: block YouTube Shorts, Instagram Reels, Facebook Reels and WhatsApp Status. Only that part is blocked; the rest of the app works. Also in browsers.

2.3
- Feedback in Settings > App: pick a subject, your email app opens.
- Unlock code from support: during a lock, send your request code and reason by email. The code from support ends the lock.

2.2
- First setup: every permission asked in order, before the first lock.
- The app's settings stay protected even without a lock. Remove it with Settings > App > Uninstall app.
- Long-press, App info and Uninstall work again for every other app.
- Blocked words are erased from the search box, and checked again when you come back.
- New app picker: search box, one Done.
- Turning the lock off no longer asks to uninstall.
- Blocking tab is simpler: no blocklist box, no "Block apps" row.

2.1
- New logo: the Priyamx shield.
- Lock for 24 hours, 30, 90 or 365 days. It turns off by itself at the end, then asks you to renew.
- Blocklist: remove an item with \u2715. During a lock it stays blocked 24 hours first (you can cancel).
- Sorry page: live countdown of the time left.
- Settings in order: Protection, App, Developer.
- Developer: Reset (everything off, for testing).

2.0
- New app ID for Google Play. One fresh install.

1.7
- Updates can be installed during a lock.

1.6
- Fixed: the app covered itself and apps you didn't choose.

1.5
- New look: tabs, square boxes, black and orange. Name: Priyamx Blocker.

1.4
- Any lock time from 1 minute to 365 days.

1.3
- Owner mode: no Safe Mode, no uninstall. The Sorry page."""

    private val OWNER_HOW = """Owner mode. Do this once, on your laptop:

1. Phone: Settings > Accounts. Remove ALL accounts (Google, realme/HeyTap). You add them back at the end.
2. Phone: turn off App Clone / System Clone if you use them.
3. Phone: Settings > About phone > tap "Version" 7 times. Then Developer options > turn on USB debugging.
4. Laptop: download "SDK Platform-Tools" from Google. Connect the phone by USB. Allow the question on the phone.
5. Laptop: open a terminal in the platform-tools folder and type:
adb shell dpm set-device-owner app.priyamx.blocker/app.focusguard.phone.AdminReceiver
6. It must say "Success". Then add your accounts back.

After this, while a lock is on: no Safe Mode, no uninstall, no force stop, no USB debugging. Only a factory reset removes Priyamx Blocker."""

    // ------------------------------------------------------------ screen

    private fun render() {
        pendingSchedBox?.let { pendingSched = it.text.toString() }
        pendingSchedSitesBox?.let { pendingSchedSites = it.text.toString() }
        pendingSchedBox = null; pendingSchedSitesBox = null
        root = content
        content.removeAllViews()
        renderNav()
        val s = store.lock()
        when (tab) {
            0 -> if (s == null) renderSetup() else renderLocked(s)
            1 -> renderBlocklist(s)
            else -> renderSettings(s)
        }
    }

    /** The big box at the top: the lock type, its time and the turn-off button. */
    private fun lockCard(title: String, big: String, sub: String, s: LockState?) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Theme.box(Theme.CARD, px(1), if (s == null) Theme.LINE else Theme.ORANGE)
            setPadding(px(16), px(14), px(16), px(14))
        }
        content.addView(card, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = px(8) })
        root = card
        text(title, 14f, bold = true, color = Theme.ORANGE)
        text(big, 24f, bold = true)
        note(sub)
        if (s != null) {
            renderOff(s, store.screenNow())
            if (s.pinHash.isNotEmpty()) button("Turn off early with friend's PIN", main = false) { friendOff() }
        }
        root = content
    }

    /** The permissions, in the order to give them. Screen guard last: it then protects the others. */
    private fun setupSteps(): List<Triple<String, Boolean, () -> Unit>> = listOfNotNull(
        Triple("Battery: not limited", batteryOk()) { open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))) },
        Triple("Notifications", notificationsOk()) { if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 3) },
        Triple("VPN (the site filter)", VpnService.prepare(this) == null) {
            val prep = VpnService.prepare(this)
            if (prep != null) try { startActivityForResult(prep, REQ_VPN) } catch (e: Exception) { }
        },
        Triple("Usage access", usageAccessOn()) { open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
        Triple("Display over other apps", Settings.canDrawOverlays(this)) {
            open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        },
        Triple("Uninstall lock", adminOn()) { askAdmin() },
        if (normalLevel()) null else Triple("Screen guard (turn on LAST)", Ui.accessibilityOn(this)) { turnOnA11y() },
    )

    // ------------------------------------------------------------ levels: Normal and Strict (2.6)

    /** Normal: blocking without Accessibility. True when chosen and the Screen guard is really off. */
    private fun normalLevel(): Boolean = store.withoutGuard && !(Ui.accessibilityOn(this) && !leavingGuard)

    /** One place for the levels: what each one does, which one is on, and the button to change it. */
    private fun levelSection(s: LockState?) {
        section("Level") {
            val normal = normalLevel()
            text("Now: " + (if (normal) GuardLevel.NORMAL else GuardLevel.STRICT).label, 20f, bold = true)
            if (s == null) for (g in GuardLevel.values()) {
                divider()
                text(g.label, 17f, bold = true, color = Theme.ORANGE, top = 6)
                note(g.text())
            } else button("What each level blocks", main = false) { say(levelsText()) }
            val drop = store.levelDrop
            val phase = Levels.phase(drop, store.screenNow(), Levels.RULE)
            if (drop != null && phase == DropPhase.WAITING) {
                note("You asked for Normal. It starts ${Ui.date(Levels.changesAt(drop))}.")
                button("Stay on Strict", main = false) { store.levelDrop = null; render() }
            } else if (drop != null && phase == DropPhase.NORMAL && Levels.RULE == Levels.Rule.AT_ONCE)
                note("Normal until ${Ui.date(Levels.changesAt(drop))}. $BY_HAND")
            else if (s != null && !normal && !Ui.accessibilityOn(this)) {
                text("The Screen guard is off, so you only have Normal protection now.", 14f, color = Theme.BAD)
                button("Turn on the Screen guard") { turnOnA11y() }
            }
            if (normal) button("Go up to Strict", main = false) { goStrict() }
            else if (phase != DropPhase.WAITING) button("Payment trouble? Go down to Normal", main = false) { askNormal() }
            if (s == null) note("The button during a lock: down to Normal at once for the hours you set, then back up. $BY_HAND")
            if (s == null) button("Hours for going down during a lock: ${store.levelHours}", main = false) { askHours() }
        }
    }

    private fun levelsText(): String = GuardLevel.values().joinToString("\n\n") { it.label.uppercase() + "\n" + it.text() }

    private fun goStrict() {
        AlertDialog.Builder(this).setTitle("Go up to Strict?").setMessage(GuardLevel.STRICT.text())
            .setPositiveButton("Go up") { _, _ -> upToStrict() }
            .setNegativeButton("Stay on Normal", null).show()
    }

    private fun upToStrict() { store.withoutGuard = false; store.levelDrop = null; render(); turnOnA11y() }

    /** His own hours, set before a lock. */
    private fun askHours() {
        val box = input("1 to ${Levels.MAX_HOURS}", number = true, value = store.levelHours.toString())
        ask("Hours for going down to Normal", box, "Save") {
            val v = Levels.toHours(box.text.toString())
            if (v == null) say("Type a number from 1 to ${Levels.MAX_HOURS}.") else { store.levelHours = v; render() }
        }
    }

    /** Without a lock: at once, no end. During a lock: by the rule in core/Levels. */
    private fun askNormal() {
        val locked = store.lock() != null
        val h = Texts.duration(store.levelHours * 60)
        val how = if (!locked) "It changes at once and stays on Normal until you go up."
            else when (Levels.RULE) {
                Levels.Rule.AT_ONCE -> "It changes at once, for $h. The lock itself keeps running.\n\n$BY_HAND"
                Levels.Rule.AFTER_WAIT -> "It changes after $h. Until then you stay on Strict, and you can cancel."
            }
        AlertDialog.Builder(this).setTitle("Go down to Normal?").setMessage(how + "\n\n" + GuardLevel.NORMAL.text())
            .setPositiveButton("Go down") { _, _ -> if (locked) dropDuringLock() else goNormal() }
            .setNegativeButton("Stay on Strict", null).show()
    }

    private fun dropDuringLock() {
        background({ NetTime.fetch(store) }) { net ->
            if (store.lock() == null) return@background
            if (net == null) { say("Connect to the internet and try again."); return@background }
            val at = Levels.RULE == Levels.Rule.AT_ONCE
            // Down at once: only count the hours when it really went down.
            if (at && !goNormal()) return@background
            store.levelDrop = LevelDrop(net, store.levelHours)
            render()
        }
    }

    /** Turns the Screen guard off. False when he has to do it in Settings first. */
    private fun goNormal(): Boolean {
        val was = Ui.accessibilityOn(this)
        if (was && !GuardAccessibility.turnOff()) {
            say("Turn off Priyamx Blocker here, then come back and tap the button again.")
            open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); return false
        }
        leavingGuard = was
        store.withoutGuard = true
        // These can't work on Normal: don't show them as on.
        pendingSocials.removeAll(app.focusguard.phone.core.Social.values().filter { !it.withoutGuard }.map { it.key })
        render()
        say("You are on Normal. Accessibility is off for Priyamx Blocker.")
        return true
    }

    private fun needStrict(what: String) {
        AlertDialog.Builder(this).setMessage("$what needs the Strict level (Accessibility). Google Pay may complain while it is on.")
            .setPositiveButton("Go up to Strict") { _, _ -> upToStrict() }
            .setNegativeButton("Not now", null).show()
    }

    private fun renderSetup() {
        val steps = setupSteps()
        val done = steps.count { it.second }
        if (done < steps.size) {
            lockCard("FIRST SETUP", "$done of ${steps.size} done", "Turn on every permission, in this order. Tap a row to turn it on.", null)
            levelSection(null)
            section("Permissions") {
                for ((label, on, fix) in steps) row(label, if (on) "On" else "Off - tap to turn on", on, null, fix)
            }
            note("After this, the app protects these settings. To remove the app, use Settings > App > Uninstall in this app.")
            return
        }
        lockCard("NOT LOCKED", "Set up your lock", "Blocks adult sites in every app and browser on this phone.", null)

        levelSection(null)

        var minutes: (() -> Int)? = null
        section("Lock for") {
            minutes = presetPicker(pendingPreset) { pendingPreset = it }
            note("To turn it off early: ask and wait 24 hours, or type 150 mixed characters. When the time is over, it turns off by itself and you can renew it.")
        }

        var strict: RadioButton? = null
        section("Site filter") {
            val lv = RadioGroup(this)
            val std = RadioButton(this).apply { text = "Standard - adult sites"; id = View.generateViewId(); setTextColor(Theme.TEXT) }
            val st = RadioButton(this).apply { text = "Stronger - also proxy and mixed sites, safe search"; id = View.generateViewId(); setTextColor(Theme.TEXT) }
            lv.addView(std); lv.addView(st); (if (pendingStrict) st else std).isChecked = true
            lv.setOnCheckedChangeListener { _, id -> pendingStrict = id == st.id }
            root.addView(lv)
            strict = st
        }

        socialsSection(null)
        scheduleSection(null)

        var pin1: EditText? = null
        var pin2: EditText? = null
        section("Friend PIN (optional)") {
            note("A friend types a secret PIN (6-12 digits). With it, your friend can turn it off early. Don't look, and don't write it down.")
            val a = input("Friend's PIN", number = true).apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD }
            val b = input("Friend's PIN again", number = true).apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD }
            root.addView(a); root.addView(b, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = px(6) })
            pin1 = a; pin2 = b
        }

        root = content
        button("Start lock") {
            val level = if (strict!!.isChecked) Level.STRICT else Level.STANDARD
            val p1 = pin1!!.text.toString(); val p2 = pin2!!.text.toString()
            var pinHash = ""
            if (p1.isNotEmpty() || p2.isNotEmpty()) {
                if (p1 != p2) { say("The two PINs are not the same."); return@button }
                pinHash = app.focusguard.phone.core.FriendPin.hash(p1) ?: run { say("The PIN must be 6 to 12 digits."); return@button }
            }
            var lock: LockState = Lock.newDateLock(store.screenNow(), minutes!!(), level, pendingSites, pickedApps) ?: return@button
            val warn = "The lock runs until ${Ui.date(lock.unlockUtc)}. Before that there are two ways to turn it off: ask and wait 24 hours, or type 150 mixed characters.\n\n" +
                "Removing something from your blocklist will take 24 hours.\n\nStart the lock?"
            val sch = Schedule.parseWindows(pendingSchedBox?.text?.toString() ?: "")
            if (sch.invalid.isNotEmpty()) { say("These times can't be used: ${sch.invalid.joinToString(", ")}. Use 24-hour times like 17:00-19:00."); return@button }
            val schSites = Domains.sitesFromText(pendingSchedSitesBox?.text?.toString() ?: "")
            if (schSites.invalid.isNotEmpty()) { say("These are not sites I can block: ${schSites.invalid.joinToString(", ")}"); return@button }
            lock = lock.copy(words = pendingWords.toList(), pinHash = pinHash, socials = pendingSocials.toList(),
                schedules = sch.valid, scheduleSites = schSites.valid)
            AlertDialog.Builder(this)
                .setTitle("Are you sure?")
                .setMessage(warn)
                .setPositiveButton("Start lock") { _, _ ->
                    store.saveLock(lock)
                    Owner.sync(this, true)
                    clearSetup()
                    render()
                    startFilter()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    /** Forget the setup choices: a lock started. */
    private fun clearSetup() {
        pickedApps.clear(); pendingSites.clear(); pendingWords.clear(); pendingSocials.clear()
        pendingPreset = 1; pendingStrict = false
        pendingSchedBox = null; pendingSchedSitesBox = null; pendingSched = ""; pendingSchedSites = ""
    }

    private fun renderLocked(s: LockState) {
        val now = store.screenNow()
        if (s.delayMinutes <= 0) lockCard("DATE LOCK", Lock.formatLeft(maxOf(0L, s.unlockUtc - now)) + " left",
            "Locked until ${Ui.date(s.unlockUtc)}.", s)
        else lockCard("TIME DELAY", Texts.duration(s.delayMinutes),
            "Turning it off needs a ${Texts.duration(s.delayMinutes)} wait. " + Texts.headline(s, now), s)

        levelSection(s)

        section("Content blocking") {
            row("Block adult content", "77,000 sites + filter servers", FilterVpnService.running,
                "Every website name any app looks up is checked. Adult sites get a fake answer, so they don't open.") {
                vpnDenied = false; startFilter()
            }
            if (store.lastUpstreamProblem > System.currentTimeMillis() - 5 * 60_000)
                note("The filter server didn't answer a few minutes ago. Some sites may not open.")
            row("Stronger site filter", "Proxy and mixed sites, safe search", s.level == Level.STRICT,
                "Also blocks proxy sites, mixed sites, and turns on safe search. You can switch it on, never off.") {
                AlertDialog.Builder(this).setMessage("Turn on the stronger site filter? You can't switch back during the lock.")
                    .setPositiveButton("Turn on") { _, _ -> applyChange(Change(strict = true)) }
                    .setNegativeButton("Cancel", null).show()
            }
            val a11y = Ui.accessibilityOn(this)
            if (normalLevel()) row("Block adult words", "Normal level: in website names only", FilterVpnService.running,
                "On Normal, a site is blocked when its name has one of your words, like best-casino.in for \"casino\". Words you type or search need the Strict level.") { needStrict("Blocking words") }
            else row("Block adult words", "In address bars and search boxes" + if (s.words.isEmpty()) "" else " + ${s.words.size} of yours", a11y,
                "Words are checked in a browser's address bar and in what you type. Needs the Screen guard switch.") { turnOnA11y() }
        }

        socialsSection(s)
        scheduleSection(s)

        section("Protection") {
            row("Battery", if (batteryOk()) "Not limited" else "Limited - tap to fix", batteryOk(),
                "Android may stop the app to save battery. realme: also open Settings > Apps > Priyamx Blocker > Battery and allow background activity and auto launch. Do this BEFORE Screen guard: after that, this page is blocked.") {
                open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            }
            row("Uninstall lock", if (adminOn()) "On" else "Off - tap to turn on", adminOn(),
                "Android refuses to uninstall the app while this is on.") { askAdmin() }
            val owner = Owner.isOwner(this)
            row("Owner mode (no Safe Mode)", if (owner) "On - only a factory reset removes it" else "Off - needs a computer once", owner,
                "Strongest lock. Blocks Safe Mode, uninstall, force stop, USB debugging and clone apps. Only a factory reset removes it.") { say(OWNER_HOW) }
            val a11y = Ui.accessibilityOn(this)
            if (!normalLevel()) row("Screen guard (Accessibility)", if (a11y) "On" else "Off - turn on LAST", a11y,
                "Covers every page that could turn the app off with a \"Sorry\" screen. Also needed for words.") { turnOnA11y() }
            val alwaysOn = vpnAlwaysOn()
            row("Always-on VPN", if (alwaysOn) "On" else "Off - tap to open", alwaysOn,
                "Starts the filter by itself. Leave \"Block connections without VPN\" OFF.") {
                say("Tap the gear next to Priyamx Blocker. Turn ON \"Always-on VPN\".\n\nLeave \"Block connections without VPN\" OFF. If it's on, the internet stops working.")
                open(Intent(Settings.ACTION_VPN_SETTINGS))
            }
            if (vpnLockdown()) row("Block connections without VPN", "On - turn it OFF", false,
                "The app only filters names. This setting would stop normal internet.") { open(Intent(Settings.ACTION_VPN_SETTINGS)) }
            val dnsOk = !Ui.privateDnsChanged(this)
            row("Private DNS", if (dnsOk) "Automatic" else "Changed - tap to fix", dnsOk,
                "Private DNS set to another server skips the filter.") {
                say("Open Settings and search \"Private DNS\". Set it to \"Automatic\".")
                open(Intent(Settings.ACTION_WIRELESS_SETTINGS))
            }
            row("Notifications", if (notificationsOk()) "Allowed" else "Off - tap to allow", notificationsOk(),
                "Tells you when the protection is off.") {
                if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 3)
            }
            row("Usage access", if (usageAccessOn()) "Allowed" else "Off - needed to block apps", usageAccessOn(),
                "Lets the app see which app is open, to block apps.") { open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            val overlay = Settings.canDrawOverlays(this)
            row("Display over other apps", if (overlay) "Allowed" else "Off - needed to block apps", overlay,
                "Lets the \"Sorry\" screen show over other apps.") {
                open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
        }

        section("Make it longer") {
            val dated = s.delayMinutes <= 0
            val more = presetPicker(0)
            note(if (dated) "Adds this time to your lock. At most 365 days from now."
                 else "Now: ${Texts.duration(s.delayMinutes)}. Only a longer wait is used.")
            button("Add time") {
                val mins = more()
                applyChange(if (dated) Change(addMinutes = mins) else Change(delayMinutes = mins))
            }
        }
    }

    /**
     * Shorts, Reels, Status (2.4). Before a lock: free on/off. During a lock: can only be
     * turned on, like the other switches. Needs the Screen guard.
     */
    private fun socialsSection(s: LockState?) {
        section("Socials") {
            val light = normalLevel()
            note(if (light) "On Normal, only WhatsApp Status and Facebook Reels can be blocked, when they open full screen in the app. For the others, go up to Strict or block the whole app in Blocklist > Apps."
                 else "Blocks only that part. The rest of the app (videos, chats, posts) still works. Also in browsers. Needs the Screen guard.")
            for (so in app.focusguard.phone.core.Social.values()) {
                val on = so.key in (s?.socials ?: pendingSocials)
                if (light && !so.withoutGuard) {
                    row("Block " + so.label, "Needs the Strict level", false) { needStrict("Blocking ${so.label}") }
                    continue
                }
                if (s == null) {
                    // A free switch: no redraw, so the chosen lock time and PIN stay.
                    divider()
                    root.addView(Switch(this).apply {
                        text = "Block " + so.label; textSize = 17f; setTextColor(Theme.TEXT); isChecked = on
                        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
                        thumbTintList = ColorStateList(states, intArrayOf(Theme.ORANGE, Color.rgb(120, 120, 120)))
                        trackTintList = ColorStateList(states, intArrayOf(Color.rgb(120, 60, 0), Color.rgb(60, 60, 60)))
                        setPadding(0, px(6), 0, px(6))
                        setOnCheckedChangeListener { _, c -> pendingSocials.remove(so.key); if (c) pendingSocials.add(so.key) }
                    }, LinearLayout.LayoutParams(MATCH, WRAP))
                } else row("Block " + so.label, if (on) "On" else "Off - tap to turn on", on, null) {
                    AlertDialog.Builder(this).setMessage("Block ${so.label}? You can't turn it off during the lock.")
                        .setPositiveButton("Block") { _, _ -> applyChange(Change(addSocials = listOf(so.key))) }
                        .setNegativeButton("Cancel", null).show()
                }
            }
        }
    }

    // Scheduled blocking (2.5). Before a lock: two boxes, read by Start lock. During a lock: only add.
    private var pendingSchedBox: EditText? = null
    private var pendingSchedSitesBox: EditText? = null

    private fun scheduleSection(s: LockState?) {
        section("Schedule") {
            note("Blocks YouTube, its app too, or the sites you add, only in these times. Example: 17:00-19:00 (phone time). It works only while the lock is on. You can't remove a time during a lock.")
            if (s == null) {
                val a = input("17:00-19:00, 21:00-22:00", value = pendingSched)
                val b = input("Sites, e.g. youtube.com (blank = YouTube)", value = pendingSchedSites)
                root.addView(a, LinearLayout.LayoutParams(MATCH, WRAP))
                root.addView(b, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = px(6) })
                pendingSchedBox = a; pendingSchedSitesBox = b
            } else {
                note(if (s.schedules.isEmpty()) "No times yet." else "Times now: " + s.schedules.joinToString(", ") + ".")
                note("Sites now: " + Schedule.sitesOf(s).joinToString(", ") + (if (s.scheduleSites.isEmpty()) " (YouTube, the default)" else "") + ".")
                button("Add a time or site") {
                    val box = input("17:00-19:00 or youtube.com")
                    ask("Add a time or site", box, "Add") {
                        val text = box.text.toString()
                        val w = Schedule.parseWindows(text)
                        val d = Domains.sitesFromText(text)
                        if (w.valid.isEmpty() && d.valid.isEmpty()) say("Nothing to add. Use times like 17:00-19:00 or sites like youtube.com.")
                        else applyChange(Change(addSchedules = w.valid, addScheduleSites = d.valid))
                    }
                }
            }
        }
    }

    /** Lock.apply (only stronger), save, reload the filter, show what changed. */
    private fun applyChange(c: Change) {
        val cur = store.lock() ?: return
        val rules = appRules()
        val r = Lock.apply(cur, c, store.screenNow(), Ui::date) { rules.canBlock(it) }
        if (r.messages.isEmpty()) { say("Nothing to change."); return }
        store.saveLock(r.state)
        FilterVpnService.reload(this)
        render()
        say(r.messages.joinToString("\n"))
    }

    private fun turnOnA11y() {
        say("Tap \"Installed apps\" (or \"Downloaded apps\"), then Priyamx Blocker, then turn it ON.\n\nIf the switch is grey: Settings > Apps > Priyamx Blocker > three dots > \"Allow restricted settings\".")
        open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    // ------------------------------------------------------------ Blocklist tab

    private fun renderBlocklist(s: LockState?) {
        val sites = s?.sites ?: pendingSites
        val words = s?.words ?: pendingWords
        val apps = s?.apps ?: pickedApps
        // Three square tabs: Sites | Words | Apps.
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, px(12), 0, px(4)) }
        val names = listOf("Sites (${sites.size})", "Words (${words.size})", "Apps (${apps.size})")
        for (i in names.indices) bar.addView(TextView(this).apply {
            text = names[i]; textSize = 15f; gravity = Gravity.CENTER
            val on = i == listTab
            setTextColor(if (on) Color.BLACK else Theme.ORANGE)
            setTypeface(typeface, if (on) Typeface.BOLD else Typeface.NORMAL)
            background = if (on) Theme.box(Theme.ORANGE) else Theme.box(Color.TRANSPARENT, px(1), Theme.ORANGE)
            setPadding(0, px(10), 0, px(10))
            setOnClickListener { listTab = i; render() }
        }, LinearLayout.LayoutParams(0, WRAP, 1f))
        content.addView(bar)

        note(when (listTab) {
            0 -> "77,000 adult sites are always blocked. Add more here."
            1 -> "Built-in adult words are always blocked. Add your own (3+ letters, a-z and 0-9)."
            else -> "Blocked apps are covered the moment they open."
        })
        if (listTab == 1 && normalLevel()) note("You are on Normal: words are looked for in website names only, not in what you type.")
        if (s != null) note("During a lock, tap \u2715 to remove an item. It stays blocked for 24 hours first, so a moment of temptation can't remove it.")

        button(when (listTab) { 0 -> "+  Add site"; 1 -> "+  Add word"; else -> "+  Add apps" }) { addToList(s) }

        val items: List<Pair<String, String>> = when (listTab) {
            0 -> sites.map { it to it }
            1 -> words.map { it to it }
            else -> apps.map { it to appLabel(it) }
        }
        if (items.isEmpty()) {
            text("Empty list", 16f, color = Theme.MUTED, top = 40).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(MATCH, WRAP) }
            return
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Theme.box(Theme.CARD, px(1), Theme.LINE)
            setPadding(px(14), px(4), px(14), px(4))
        }
        content.addView(box, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = px(12) })
        root = box
        for ((key, label) in items) {
            divider()
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, px(8), 0, px(8)) }
            val kind = "swa"[listTab]
            val waiting = s?.removals?.firstOrNull { it.kind == kind && it.key == key }
            val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(TextView(this).apply { text = label; textSize = 16f; setTextColor(Theme.TEXT) })
            if (waiting != null) texts.addView(TextView(this).apply {
                text = "Removed in ${Lock.formatLeft(maxOf(0L, waiting.readyUtc - store.screenNow()))}"
                textSize = 13f; setTextColor(Theme.ORANGE)
            })
            line.addView(texts, LinearLayout.LayoutParams(0, WRAP, 1f))
            if (waiting != null) line.addView(TextView(this).apply {
                text = "Cancel"; textSize = 15f; setTextColor(Theme.ORANGE); setPadding(px(12), px(4), px(4), px(4))
                setOnClickListener {
                    val cur = store.lock() ?: return@setOnClickListener
                    store.saveLock(Lock.cancelRemoval(cur, kind, key)); render()
                }
            }) else line.addView(TextView(this).apply {
                text = "✕"; textSize = 18f; setTextColor(Theme.BAD); setPadding(px(12), 0, px(4), 0)
                setOnClickListener {
                    if (busy) return@setOnClickListener
                    if (store.lock() == null) {
                        when (listTab) { 0 -> pendingSites.remove(key); 1 -> pendingWords.remove(key); else -> pickedApps.remove(key) }
                        render(); return@setOnClickListener
                    }
                    AlertDialog.Builder(this@MainActivity).setTitle("Remove $label?")
                        .setMessage("It stays blocked for 24 hours, then it is removed. You can cancel before.")
                        .setPositiveButton("Remove in 24 h") { _, _ -> askRemoval(kind, key) }
                        .setNegativeButton("Keep it", null).show()
                }
            })
            root.addView(line)
        }
        root = content
    }

    /** Starts the 24-hour wait, by internet time (the phone clock could be changed). */
    private fun askRemoval(kind: Char, key: String) {
        background({ NetTime.fetch(store) }) { net ->
            val cur = store.lock() ?: return@background
            if (net == null) { say("Connect to the internet and try again."); return@background }
            store.saveLock(Lock.requestRemoval(cur, kind, key, net).state)
            render()
        }
    }

    private fun addToList(s: LockState?) {
        if (listTab == 2) {
            pickApps(s?.apps?.toSet() ?: pickedApps.toSet()) { chosen ->
                if (s == null) { pickedApps.addAll(chosen.filter { it !in pickedApps }); render() }
                else if (chosen.isNotEmpty()) applyChange(Change(addApps = chosen))
            }
            return
        }
        val box = input(if (listTab == 0) "example.com, other.com" else "word, another word", lines = 2)
        ask(if (listTab == 0) "Add sites" else "Add words", box, "Add") {
            if (listTab == 0) {
                val p = Domains.sitesFromText(box.text.toString())
                if (p.invalid.isNotEmpty()) say("These are not sites I can block: ${p.invalid.joinToString(", ")}")
                if (s == null) { pendingSites.addAll(p.valid.filter { it !in pendingSites }); render() }
                else if (p.valid.isNotEmpty()) applyChange(Change(addSites = p.valid))
            } else {
                val w = Words.fromText(box.text.toString())
                if (w.invalid.isNotEmpty()) say("These words can't be used (3+ letters, a-z and 0-9 only): ${w.invalid.joinToString(", ")}")
                if (s == null) { pendingWords.addAll(w.valid.filter { it !in pendingWords }); render() }
                else if (w.valid.isNotEmpty()) applyChange(Change(addWords = w.valid))
            }
        }
    }

    // ------------------------------------------------------------ Settings tab

    private fun settingsRow(icon: String, label: String, sub: String? = null, onClick: () -> Unit) {
        divider()
        val line = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, px(12), 0, px(12))
            setOnClickListener { if (!busy) onClick() }
        }
        line.addView(TextView(this).apply { text = icon; textSize = 20f; setTextColor(Theme.ORANGE); gravity = Gravity.CENTER }, LinearLayout.LayoutParams(px(40), WRAP))
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(this).apply { text = label; textSize = 17f; setTextColor(Theme.TEXT) })
        if (sub != null) texts.addView(TextView(this).apply { text = sub; textSize = 13f; setTextColor(Theme.MUTED) })
        line.addView(texts, LinearLayout.LayoutParams(0, WRAP, 1f))
        line.addView(TextView(this).apply { text = "›"; textSize = 22f; setTextColor(Theme.MUTED) })
        root.addView(line)
    }

    private fun renderSettings(s: LockState?) {
        val owner = Owner.isOwner(this)
        section("Protection") {
            settingsRow("☘", "Owner mode", if (owner) "On - tap for options" else "Off - how to set it up") {
                if (!owner) { say(OWNER_HOW); return@settingsRow }
                val b = AlertDialog.Builder(this).setTitle("Owner mode is on").setMessage(OWNER_HOW)
                if (s == null) b.setPositiveButton("Remove owner mode") { _, _ -> Owner.release(this); render() }
                    .setNegativeButton("Close", null)
                else b.setPositiveButton("OK", null)
                b.show()
            }
        }
        section("App") {
            val v = try { packageManager.getPackageInfo(packageName, 0).let { "${it.versionName} - ${it.longVersionCode}" } } catch (e: Exception) { "" }
            settingsRow("↻", "Version $v", "What's new") { say(WHATS_NEW) }
            settingsRow("✉", "Feedback", if (s == null) "Report a bug, ask for a feature, get help" else "Report a bug, get help, unlock code from support") { feedback() }
            settingsRow("✗", "Uninstall app", if (s == null) null else "Locked") {
                if (s != null) { say("Locked until ${Ui.date(s.unlockUtc)}."); return@settingsRow }
                // Owner mode and the uninstall lock would refuse the uninstall: give them up first.
                Owner.release(this)
                try { getSystemService(DevicePolicyManager::class.java).removeActiveAdmin(AdminReceiver.component(this)) } catch (e: Exception) { }
                open(Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")))
            }
        }
        // For testing only. This whole box goes before Google Play.
        section("Developer") {
            settingsRow("☰", "Test info", "Last pages seen, for checking the lock screens") {
                val pages = Pages.recent()
                say(if (pages.isEmpty()) "None yet." else pages.joinToString("\n"))
            }
        }
    }

    // ------------------------------------------------------------ turning off

    /** Inside the lock card: the two ways out (2.6), or "Turn off" once the date has passed. */
    private fun renderOff(s: LockState, now: Long) {
        if (s.delayMinutes <= 0 && now >= s.unlockUtc) {
            button("Turn off") { tryRemove() }
            note("Checks the real time on the internet first.")
            return
        }
        val wait = Texts.duration(Lock.waitMinutes(s))
        when (Lock.delayStatus(s, now)) {
            DelayStatus.NONE, DelayStatus.EXPIRED -> {
                button("Ask to turn off ($wait wait)", main = false) {
                    AlertDialog.Builder(this)
                        .setMessage("Start the $wait wait? After it, you have 24 hours to turn it off. Everything stays blocked until then, and you can cancel.")
                        .setPositiveButton("Start wait") { _, _ ->
                            background({ NetTime.fetch(store) }) { net ->
                                val cur = store.lock() ?: return@background
                                val r = Lock.startDelay(cur, net, Ui::date)
                                store.saveLock(r.state); render(); say(r.messages.joinToString("\n"))
                            }
                        }
                        .setNegativeButton("Cancel", null).show()
                }
            }
            DelayStatus.WAITING -> {
                note("You asked to turn it off. You can do it from ${Ui.date(Lock.readyAt(s))}.")
                button("Cancel request", main = false) {
                    val cur = store.lock() ?: return@button
                    val r = Lock.cancelDelay(cur)
                    store.saveLock(r.state); render(); say(r.messages.joinToString("\n"))
                }
            }
            DelayStatus.READY -> {
                note("Ready until ${Ui.date(Lock.readyAt(s) + Lock.CONFIRM_HOURS * 3_600_000L)}.")
                button("Turn off now") { tryRemove() }
                button("Cancel request", main = false) {
                    val cur = store.lock() ?: return@button
                    store.saveLock(Lock.cancelDelay(cur).state); render()
                }
            }
        }
        button("Type 150 characters to turn off", main = false) { typeOut() }
    }

    /**
     * The typing challenge (2.6): ten lines of 15 mixed characters, one after the other. A wrong
     * line is typed again; the finished ones count. Works offline. Closing it starts over.
     */
    private fun typeOut() {
        val lines = TypeOut.newText()
        var at = 0
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(20), px(8), px(20), 0) }
        val head = TextView(this).apply { textSize = 15f; setTextColor(Theme.MUTED) }
        val show = TextView(this).apply {
            textSize = 24f; setTextColor(Theme.ORANGE); typeface = Typeface.MONOSPACE
            setPadding(0, px(8), 0, px(8))
        }
        val problem = TextView(this).apply { textSize = 14f; setTextColor(Theme.BAD) }
        val box = input("Type the line here").apply {
            textSize = 20f; typeface = Typeface.MONOSPACE
            // No suggestions, no auto-capitals, no long-press menu.
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            typeface = Typeface.MONOSPACE
            isLongClickable = false
        }
        var last = ""
        box.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(t: CharSequence?, start: Int, count: Int, after: Int) { }
            override fun onTextChanged(t: CharSequence?, start: Int, before: Int, count: Int) { }
            override fun afterTextChanged(t: Editable) {
                val now = t.toString()
                if (TypeOut.isPaste(last, now)) {
                    problem.text = "Type it by hand. Pasting doesn't work."
                    t.replace(0, t.length, last)       // comes back here with last == now
                } else last = now
            }
        })
        fun next() {
            head.text = "Line ${at + 1} of ${lines.size}. Type it exactly: capitals, numbers and signs count."
            show.text = lines[at]; last = ""; box.setText("")
        }
        next()
        for (v in listOf(head, show, box, problem)) page.addView(v, LinearLayout.LayoutParams(MATCH, WRAP))
        val d = AlertDialog.Builder(this).setTitle("Type to turn off").setView(ScrollView(this).apply { addView(page) })
            .setPositiveButton("Next", null).setNegativeButton("Keep my lock", null)
            .setCancelable(false).create()
        d.setOnShowListener {
            // Set here, so a wrong line doesn't close the box.
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val wrong = TypeOut.firstWrong(lines[at], box.text.toString())
                if (wrong > 0) { problem.text = "Not the same yet. Look at character $wrong."; return@setOnClickListener }
                problem.text = ""
                at++
                if (at < lines.size) next() else { d.dismiss(); if (store.lock() != null) removeNow() }
            }
        }
        d.show()
    }

    /** Opens the email app to support, with the subject and text filled in. */
    private fun emailSupport(subject: String, body: String) {
        val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(SUPPORT_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        try { startActivity(i) } catch (e: Exception) { say("No email app found. Write to $SUPPORT_EMAIL") }
    }

    private fun versionText(): String =
        try { packageManager.getPackageInfo(packageName, 0).let { "${it.versionName} (${it.longVersionCode})" } } catch (e: Exception) { "" }

    /** 2.3 Feedback: pick a subject, then the email app opens. 2.6: the unlock code is here too, during a lock. */
    private fun feedback() {
        val mail = listOf("Report a bug", "New feature idea", "Feedback / suggestion", "Help with my lock", "Other")
        val subjects = (if (store.lock() != null) mail + UNLOCK_ROW else mail).toTypedArray()
        AlertDialog.Builder(this).setTitle("Choose a subject")
            .setItems(subjects) { _, i ->
                if (subjects[i] == UNLOCK_ROW) supportUnlock()
                else emailSupport("Priyamx Blocker - ${subjects[i]}",
                    "Write here:\n\n\n---\nApp version ${versionText()}, Android ${Build.VERSION.RELEASE}")
            }
            .setNegativeButton("Cancel", null).show()
    }

    /**
     * 2.3 Unlock code from support (his choice: it ends the lock right away). The request code
     * stays the same until it is used, so the email and the answer always match.
     * 5 wrong codes: wait 1 hour (6 digits must not be guessable by trying).
     */
    private fun supportUnlock() {
        val secret = BuildConfig.UNLOCK_SECRET
        if (secret.isEmpty()) { say("Unlock codes are not available in this version."); return }
        val prefs = getSharedPreferences("fg", MODE_PRIVATE)
        val el = android.os.SystemClock.elapsedRealtime()
        val until = prefs.getLong("codeWaitUntil", 0L)
        if (until > el && until - el < 3_600_000L) { say("Too many wrong codes. Try again in ${(until - el) / 60_000 + 1} minutes."); return }
        val req = prefs.getString("unlockReq", null) ?: app.focusguard.phone.core.UnlockCode.newRequest().also {
            prefs.edit().putString("unlockReq", it).apply()
        }
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(20), px(8), px(20), 0) }
        page.addView(TextView(this).apply {
            text = "Your request code:"; textSize = 15f; setTextColor(Theme.MUTED)
        })
        page.addView(TextView(this).apply {
            text = req; textSize = 30f; setTextColor(Theme.ORANGE); setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(0, px(4), 0, px(8))
        })
        page.addView(TextView(this).apply {
            text = "1. Tap \"Email support\" and write why you need to unlock.\n2. Support sends you an unlock code.\n3. Type it below. It ends the lock right away."
            textSize = 15f; setTextColor(Theme.TEXT)
        })
        val box = input("Unlock code", number = true)
        page.addView(box, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = px(10) })
        AlertDialog.Builder(this).setTitle("Unlock code from support").setView(page)
            .setNeutralButton("Email support") { _, _ ->
                emailSupport("Priyamx Blocker - Unlock request $req",
                    "My request code: $req\n\nWhy I need to unlock:\n\n\n---\nApp version ${versionText()}")
            }
            .setPositiveButton("Unlock") { _, _ ->
                if (app.focusguard.phone.core.UnlockCode.check(secret, req, box.text.toString())) {
                    prefs.edit().remove("unlockReq").putInt("codeWrong", 0).apply()   // one code, one use
                    removeNow()
                } else {
                    val wrong = prefs.getInt("codeWrong", 0) + 1
                    val e = prefs.edit().putInt("codeWrong", if (wrong >= 5) 0 else wrong)
                    if (wrong >= 5) e.putLong("codeWaitUntil", android.os.SystemClock.elapsedRealtime() + 3_600_000L)
                    e.apply()
                    say(if (wrong >= 5) "Wrong code. Wait 1 hour." else "Wrong code.")
                }
            }
            .setNegativeButton("Cancel", null).show()
    }

    /** The friend types the PIN. 5 wrong tries: wait 1 hour. */
    private fun friendOff() {
        val prefs = getSharedPreferences("fg", MODE_PRIVATE)
        val el = android.os.SystemClock.elapsedRealtime()
        val until = prefs.getLong("pinWaitUntil", 0L)
        if (until > el && until - el < 3_600_000L) { say("Too many wrong PINs. Try again in ${(until - el) / 60_000 + 1} minutes."); return }
        val box = input("Friend's PIN", number = true).apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD }
        AlertDialog.Builder(this).setTitle("Friend's PIN").setView(box)
            .setPositiveButton("Turn off") { _, _ ->
                val cur = store.lock() ?: return@setPositiveButton
                if (app.focusguard.phone.core.FriendPin.check(box.text.toString(), cur.pinHash)) {
                    prefs.edit().putInt("pinWrong", 0).apply()
                    removeNow()
                } else {
                    val wrong = prefs.getInt("pinWrong", 0) + 1
                    val e = prefs.edit().putInt("pinWrong", if (wrong >= 5) 0 else wrong)
                    if (wrong >= 5) e.putLong("pinWaitUntil", android.os.SystemClock.elapsedRealtime() + 3_600_000L)
                    e.apply()
                    say(if (wrong >= 5) "Wrong PIN. Wait 1 hour." else "Wrong PIN.")
                }
            }
            .setNegativeButton("Cancel", null).show()
    }

    /** Removal: internet time must allow it. Then filter off, uninstall lock off, uninstall prompt. */
    private fun tryRemove() {
        background({ NetTime.fetch(store) }) { net ->
            val cur = store.lock() ?: return@background
            if (!Lock.removalAllowed(cur, net)) {
                if (net != null) store.saveLock(Lock.clearExpired(cur, net))
                render(); say(Lock.removalMessage(cur, net, Ui::date)); return@background
            }
            removeNow()
        }
    }

    /** 2.2: the lock ends, the app stays (no uninstall popup). Uninstall is in Settings > App. */
    private fun removeNow() {
        Ending.end(this)
        render()
        say("The lock is off.")
    }

    // ------------------------------------------------------------ system prompts

    private fun vpnAlwaysOn(): Boolean = FilterVpnService.running && FilterVpnService.alwaysOn

    private fun vpnLockdown(): Boolean = FilterVpnService.running && FilterVpnService.lockdown

    private fun startFilter() {
        val prep = VpnService.prepare(this)
        if (prep != null) {
            try { startActivityForResult(prep, REQ_VPN) } catch (e: Exception) { say("Couldn't open the VPN prompt.") }
            return
        }
        Starter.tryStart(this)
        Starter.scheduleWatchdog(this)
        root.postDelayed({ render(); if (!adminOn() && !askedAdminThisOpen) { askedAdminThisOpen = true; askAdmin() } }, 1500)
    }

    private fun askAdmin() {
        val s = store.lock()
        val i = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, AdminReceiver.component(this))
            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Keep this on during your lock" +
                    (if (s != null && s.delayMinutes <= 0) " (until ${Ui.date(s.unlockUtc)})." else "."))
        try { startActivityForResult(i, REQ_ADMIN) } catch (e: Exception) { }
    }

    @Deprecated("Plain Activity API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_VPN) {
            vpnDenied = resultCode != RESULT_OK
            if (resultCode == RESULT_OK) startFilter()
            else say("Priyamx Blocker needs the VPN permission to filter sites. Tap \"Turn on\" to try again.")
        }
        render()
    }

    // ------------------------------------------------------------ app picker

    private fun appLabel(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) { pkg }

    /** 2.2: search box on top, tick apps, one Done. Each app once (by package). */
    private fun pickApps(already: Set<String>, done: (List<String>) -> Unit) {
        val rules = appRules()
        val list = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { rules.canBlock(it) && it !in already }
            .map { it to appLabel(it) }
            .sortedBy { it.second.lowercase() }
        if (list.isEmpty()) { say("No apps to choose."); return }
        if (pickerOpen) return                        // never two pickers at once
        pickerOpen = true
        val chosen = LinkedHashSet<String>()
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(16), px(8), px(16), 0) }
        val search = input("Search apps")
        page.addView(search)
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val boxes = list.map { (pkg, label) ->
            android.widget.CheckBox(this).apply {
                text = label; textSize = 16f; setTextColor(Theme.TEXT); tag = label.lowercase()
                buttonTintList = ColorStateList.valueOf(Theme.ORANGE)
                setPadding(0, px(6), 0, px(6))
                setOnCheckedChangeListener { _, on -> if (on) chosen.add(pkg) else chosen.remove(pkg) }
            }.also { rows.addView(it) }
        }
        page.addView(ScrollView(this).apply { addView(rows) }, LinearLayout.LayoutParams(MATCH, px(380)))
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(t: android.text.Editable?) {
                val q = t.toString().trim().lowercase()
                for (b in boxes) b.visibility = if (q.isEmpty() || (b.tag as String).contains(q)) View.VISIBLE else View.GONE
            }
        })
        AlertDialog.Builder(this)
            .setTitle("Apps to block")
            .setView(page)
            .setPositiveButton("Done") { _, _ -> if (chosen.isNotEmpty()) done(chosen.toList()) }
            .setNegativeButton("Cancel", null)
            .setOnDismissListener { pickerOpen = false }
            .show()
    }

    companion object {
        private const val SUPPORT_EMAIL = "priyam.official.org@gmail.com"
        private val TABS = listOf("Blocking", "Blocklist", "Settings")
        /** True for every phone, also in owner mode. */
        private const val BY_HAND = "Android doesn't let an app turn Accessibility on by itself. When the hours are over, the app reminds you, and you turn the Screen guard on by hand."
        private const val UNLOCK_ROW = "Unlock code from support"
        private const val REQ_VPN = 1
        private const val REQ_ADMIN = 2
    }
}
