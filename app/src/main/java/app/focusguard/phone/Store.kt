package app.focusguard.phone

import android.content.Context
import app.focusguard.phone.core.BlockList
import app.focusguard.phone.core.LockState
import app.focusguard.phone.core.StateText
import java.io.File

/** Saved data in the app's private storage. The lock is written to two files. */
class Store(context: Context) {
    private val ctx = context.applicationContext
    private val dir: File = ctx.filesDir
    private val main = File(dir, "lock.txt")
    private val backup = File(dir, "lock.bak")
    private val prefs = ctx.getSharedPreferences("fg", Context.MODE_PRIVATE)

    fun lock(): LockState? = synchronized(LOCK) {
        read(main) ?: read(backup)
    }

    private fun read(f: File): LockState? = try { if (f.exists()) StateText.parse(f.readText()) else null } catch (e: Exception) { null }

    fun saveLock(s: LockState) = synchronized(LOCK) {
        val text = StateText.write(s)
        writeAtomic(main, text)
        writeAtomic(backup, text)
    }

    fun clearLock() = synchronized(LOCK) {
        main.delete(); backup.delete()
        levelDrop = null
        prefs.edit().remove(KEY_OFFSET).apply()
    }

    private fun writeAtomic(f: File, text: String) {
        val tmp = File(f.path + ".tmp")
        java.io.FileOutputStream(tmp).use { out ->
            out.write(text.toByteArray())
            out.fd.sync()                     // on disk before the rename, so a power cut can't empty it
        }
        if (!tmp.renameTo(f)) { f.writeText(text); tmp.delete() }
    }

    /** Internet time minus phone time, from the last check. */
    var clockOffsetMs: Long
        get() = prefs.getLong(KEY_OFFSET, 0L)
        set(v) { prefs.edit().putLong(KEY_OFFSET, v).apply() }

    /** Phone time corrected by the last internet-time check. For the screen only. */
    fun screenNow(): Long = System.currentTimeMillis() + clockOffsetMs

    var lastListUpdate: Long
        get() = prefs.getLong(KEY_LIST, 0L)
        set(v) { prefs.edit().putLong(KEY_LIST, v).apply() }

    var lastUpstreamProblem: Long
        get() = prefs.getLong(KEY_UPSTREAM, 0L)
        set(v) { prefs.edit().putLong(KEY_UPSTREAM, v).apply() }

    /**
     * The level (2.6, his request). True = Normal: blocks without Accessibility, because Google Pay
     * complains about it. Weaker. False = Strict: the Screen guard (Accessibility) too.
     */
    var withoutGuard: Boolean
        get() = prefs.getBoolean(KEY_WITHOUT_GUARD, true)
        set(v) { prefs.edit().putBoolean(KEY_WITHOUT_GUARD, v).apply() }

    /** The hours for going down a level during a lock: his own setting. */
    var levelHours: Int
        get() = prefs.getInt(KEY_LEVEL_HOURS, app.focusguard.phone.core.Levels.DEFAULT_HOURS)
        set(v) { prefs.edit().putInt(KEY_LEVEL_HOURS, v).apply() }

    /** A running request to go down a level, or null. */
    var levelDrop: app.focusguard.phone.core.LevelDrop?
        get() = prefs.getLong(KEY_DROP_START, 0L).takeIf { it > 0 }
            ?.let { app.focusguard.phone.core.LevelDrop(it, prefs.getInt(KEY_DROP_HOURS, app.focusguard.phone.core.Levels.DEFAULT_HOURS)) }
        set(v) {
            val e = prefs.edit()
            if (v == null) e.remove(KEY_DROP_START).remove(KEY_DROP_HOURS)
            else e.putLong(KEY_DROP_START, v.startUtc).putInt(KEY_DROP_HOURS, v.hours)
            e.apply()
        }

    private val listFile = File(dir, "blocklist.txt")

    /** The downloaded list if it's good, else the list that came with the app. */
    fun blockList(): List<String> {
        try {
            if (listFile.exists()) BlockList.parse(listFile.readText())?.let { return it }
        } catch (e: Exception) { }
        return try {
            BlockList.parse(ctx.assets.open("blocklist.txt").bufferedReader().readText(), 0) ?: emptyList()
        } catch (e: Exception) { emptyList() }
    }

    fun saveBlockList(text: String) = writeAtomic(listFile, text)

    companion object {
        private val LOCK = Any()
        private const val KEY_OFFSET = "clockOffsetMs"
        private const val KEY_WITHOUT_GUARD = "withoutGuard"
        private const val KEY_LEVEL_HOURS = "levelHours"
        private const val KEY_DROP_START = "dropStart"
        private const val KEY_DROP_HOURS = "dropHours"
        private const val KEY_LIST = "lastListUpdate"
        private const val KEY_UPSTREAM = "lastUpstreamProblem"
    }
}
