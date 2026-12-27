package app.focusguard.phone

import android.content.Context
import app.focusguard.phone.core.DropPhase
import app.focusguard.phone.core.Levels

/** Carries out a level change that was asked for during a lock (2.6). Call it often, with internet time. */
object LevelSwitch {
    /** Returns true when the level changed. */
    @Synchronized fun check(ctx: Context, net: Long?): Boolean {
        val store = Store(ctx)
        val d = store.levelDrop ?: return false
        if (net == null) return false
        return when (Levels.phase(d, net, Levels.RULE)) {
            DropPhase.OVER -> {
                store.levelDrop = null
                store.withoutGuard = false
                // An app can't turn Accessibility on by itself: only he can. So ask, loudly.
                if (!Ui.accessibilityOn(ctx)) Notes.alert(ctx, Notes.ID_LEVEL, "Time to go back to Strict",
                    "The Normal hours are over. Tap, then turn the Screen guard on.")
                true
            }
            DropPhase.NORMAL -> {
                if (store.withoutGuard) return false
                if (Ui.accessibilityOn(ctx) && !GuardAccessibility.turnOff()) return false
                store.withoutGuard = true
                Notes.alert(ctx, Notes.ID_LEVEL, "You are on Normal now", "Accessibility is off for Priyamx Blocker.", ongoing = false)
                true
            }
            else -> false
        }
    }
}
