package app.focusguard.phone

import android.app.AlertDialog
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import app.focusguard.phone.core.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowSettings

/** Opens the app's real screens on a computer (Android 15 classes, no phone) and presses the buttons. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.LEGACY)
@org.robolectric.annotation.SQLiteMode(org.robolectric.annotation.SQLiteMode.Mode.LEGACY)
class ScreenTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val store get() = Store(app)
    private lateinit var a: MainActivity

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun open(): MainActivity {
        a = Robolectric.buildActivity(MainActivity::class.java).setup().visible().get(); idle(); return a
    }
    private fun views(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { views(v.getChildAt(it)) } else emptyList()
    private fun screen() = views(a.window.decorView).filterIsInstance<TextView>().joinToString("\n") { it.text }
    private fun tap(label: String, root: View = a.window.decorView) {
        val v = views(root).filterIsInstance<TextView>().firstOrNull { it.text.toString().startsWith(label) } ?: throw AssertionError("no '$label' in:\n" + screen())
        var t: View = v
        while (!t.hasOnClickListeners() && t.parent is View) t = t.parent as View
        t.performClick(); idle()
    }
    private fun dialog(): AlertDialog = ShadowAlertDialog.getLatestAlertDialog()
    private fun press(which: Int) { dialog().getButton(which).performClick(); idle() }

    private fun allow() {
        shadowOf(app.getSystemService(PowerManager::class.java)).setIgnoringBatteryOptimizations(app.packageName, true)
        shadowOf(app).grantPermissions("android.permission.POST_NOTIFICATIONS")
        shadowOf(app.getSystemService(AppOpsManager::class.java)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), app.packageName, AppOpsManager.MODE_ALLOWED)
        ShadowSettings.setCanDrawOverlays(true)
        shadowOf(app.getSystemService(DevicePolicyManager::class.java)).setActiveAdmin(AdminReceiver.component(app))
    }
    private fun lock(days: Int = 30, change: (LockState) -> LockState = { it }) =
        store.saveLock(change(Lock.newDateLock(System.currentTimeMillis(), days * 1440, Level.STANDARD, listOf("example.com"), emptyList())!!))

    /** As if this version was opened before: the first start of a test version ends a running lock. */
    @Before fun clean() {
        store.clearLock()
        app.getSharedPreferences("reset", 0).edit().putLong("lastVersion", app.packageManager.getPackageInfo(app.packageName, 0).longVersionCode).commit()
        org.robolectric.shadows.ShadowVpnService.setPrepareResult(null)
    }

    @Test fun firstSetupShowsTheLevelsAndEveryPermission() {
        open(); val s = screen()
        for (t in listOf("FIRST SETUP", "Now: Normal", "Blocks:", "Doesn't block:", "YouTube Shorts and Instagram Reels", "Go up to Strict",
            "Battery: not limited", "Usage access", "Display over other apps", "Uninstall lock")) assertTrue(t, s.contains(t))
        assertFalse("Normal doesn't ask for Accessibility", s.contains("Screen guard (turn on LAST)"))
    }

    @Test fun strictAsksForTheScreenGuard() {
        store.withoutGuard = false; open()
        assertTrue(screen().contains("Now: Strict")); assertTrue(screen().contains("Screen guard (turn on LAST)"))
    }

    @Test fun startsALockWithAScheduleAndShowsBothWaysOut() {
        allow(); open(); assertTrue(screen(), screen().contains("Set up your lock"))
        views(a.window.decorView).filterIsInstance<EditText>().first { it.hint.toString().startsWith("17:00") }.setText("17:00-19:00")
        tap("Start lock")
        assertTrue(shadowOf(dialog()).message.toString().contains("type 150 mixed characters"))
        press(AlertDialog.BUTTON_POSITIVE)
        val l = store.lock()!!; assertEquals(listOf("17:00-19:00"), l.schedules)
        for (t in listOf("DATE LOCK", "Ask to turn off (24 hours wait)", "Type 150 characters to turn off")) assertTrue(t, screen().contains(t))
        assertFalse(screen().contains("Unlock code from support"))
    }

    @Test fun typingEndsTheLockButPastingDoesNot() {
        allow(); lock(365); open(); tap("Type 150 characters")
        val d = dialog(); val root = d.window!!.decorView
        fun texts() = views(root).filterIsInstance<TextView>()
        val box = texts().filterIsInstance<EditText>().first()
        fun line() = texts().first { it !is EditText && it.typeface == android.graphics.Typeface.MONOSPACE && it.text.length == 15 }.text.toString()
        box.setText(line()); assertEquals("a paste is thrown away", "", box.text.toString())
        for (n in 1..10) {
            val want = line()
            if (n == 3) {   // one wrong character: the same line stays, nothing is lost
                for (c in want.dropLast(1)) box.append(c.toString()); box.append("~"); press(AlertDialog.BUTTON_POSITIVE)
                assertEquals(want, line()); assertTrue(texts().any { it.text.contains("character 15") })
                box.text.delete(14, 15); box.append(want.last().toString())
            } else for (c in want) box.append(c.toString())
            assertNotNull(store.lock()); press(AlertDialog.BUTTON_POSITIVE)
        }
        assertNull("the lock is off", store.lock()); assertTrue(screen().contains("Set up your lock"))
    }

    @Test fun theRequestShowsWaitingThenReady() {
        allow(); val now = System.currentTimeMillis()
        lock { it.copy(pendingStartUtc = now - 3_600_000) }; open()
        assertTrue(screen().contains("You asked to turn it off")); assertFalse(screen().contains("Turn off now"))
        tap("Cancel request"); assertEquals(0L, store.lock()!!.pendingStartUtc)
        lock { it.copy(pendingStartUtc = now - 25 * 3_600_000L) }; open()
        assertTrue(screen().contains("Turn off now"))
    }

    @Test fun paymentButtonAndItsHours() {
        allow(); store.withoutGuard = false; store.levelHours = 5; lock(); open()
        assertTrue(screen().contains("The Screen guard is off, so you only have Normal protection now."))
        tap("Payment trouble?"); val m = shadowOf(dialog()).message.toString()
        assertTrue(m, m.contains("at once, for 5 hours")); assertTrue(m.contains("by hand"))
        store.withoutGuard = true; store.levelDrop = LevelDrop(System.currentTimeMillis(), 5); open()
        assertTrue(screen().contains("Normal until"))
        LevelSwitch.check(app, System.currentTimeMillis() + 6 * 3_600_000L)
        assertNull(store.levelDrop); assertFalse("back to Strict", store.withoutGuard); assertNotNull("the lock goes on", store.lock())
    }

    private fun swipe(from: Float, to: Float, y: Float = 1200f) {
        val t = SystemClock.uptimeMillis()
        fun ev(w: Int, x: Float, dt: Long) = MotionEvent.obtain(t, t + dt, w, x, y, 0)
        a.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, from, 0)); a.dispatchTouchEvent(ev(MotionEvent.ACTION_MOVE, (from + to) / 2, 40)); a.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, to, 80)); idle()
    }

    /** The middle of a view on the screen, after scrolling to it. */
    private fun middle(v: View): Pair<Float, Float> {
        v.requestRectangleOnScreen(android.graphics.Rect(0, 0, v.width, v.height), true); idle()
        val p = IntArray(2); v.getLocationOnScreen(p); return Pair(p[0] + v.width * 0.9f, p[1] + v.height / 2f)
    }

    @Test fun swipingChangesTheTab() {
        allow(); lock(); open()
        swipe(600f, 100f); assertTrue(screen(), screen().contains("+  Add site"))
        swipe(600f, 100f); assertTrue(screen().contains("Feedback")); assertFalse("no Reset", screen().contains("Reset"))
        swipe(600f, 100f); assertTrue("stays on the last", screen().contains("Feedback"))
        swipe(100f, 600f); assertTrue(screen().contains("+  Add site"))
        // From a switch: the tab changes, the switch doesn't. From a text box: nothing.
        store.clearLock(); store.withoutGuard = true; open()
        val sw = views(a.window.decorView).filterIsInstance<android.widget.Switch>().first { it.text.startsWith("Block WhatsApp") }
        val at = middle(sw); val was = sw.isChecked
        swipe(at.first, at.first - 500f, at.second); assertTrue(screen().contains("+  Add site")); assertEquals(was, sw.isChecked)
        open(); val box = views(a.window.decorView).filterIsInstance<EditText>().first(); val b = middle(box)
        swipe(b.first, b.first - 300f, b.second); assertFalse(screen().contains("+  Add site"))
    }

    @Test fun unlockCodeIsInFeedbackOnlyDuringALock() {
        allow(); lock(); open(); tap("Settings"); tap("Feedback")
        assertTrue(shadowOf(dialog()).items.any { it.toString() == "Unlock code from support" })
        store.clearLock(); open(); tap("Settings"); tap("Feedback")
        assertFalse(shadowOf(dialog()).items.any { it.toString() == "Unlock code from support" })
    }

    @Test fun theSorryScreenOpensForEveryReason() {
        lock()
        for ((extra, want) in listOf("page" to "this page is blocked", "word" to "this is blocked", "timed" to "blocked right now", "" to "this app is blocked")) {
            val b = Robolectric.buildActivity(BlockedActivity::class.java, Intent().putExtra(extra, true)).setup().get()
            val s = views(b.window.decorView).filterIsInstance<TextView>().joinToString("\n") { it.text }
            assertTrue("$extra: $s", s.contains(want)); assertTrue(s.contains("TIME LEFT"))
            views(b.window.decorView).filterIsInstance<Button>().first().performClick(); assertTrue(b.isFinishing)
        }
    }
}
