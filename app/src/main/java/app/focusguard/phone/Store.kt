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
        private const val KEY_LIST = "lastListUpdate"
        private const val KEY_UPSTREAM = "lastUpstreamProblem"
    }
}
