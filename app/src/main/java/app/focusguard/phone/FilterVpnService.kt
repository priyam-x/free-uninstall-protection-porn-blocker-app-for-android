package app.focusguard.phone

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.telecom.TelecomManager
import app.focusguard.phone.core.AppRules
import app.focusguard.phone.core.Dns
import app.focusguard.phone.core.DomainSet
import app.focusguard.phone.core.Domains
import app.focusguard.phone.core.Level
import app.focusguard.phone.core.Lock
import app.focusguard.phone.core.LockState
import app.focusguard.phone.core.Packets
import app.focusguard.phone.core.Protect
import app.focusguard.phone.core.Resolvers
import app.focusguard.phone.core.Schedule
import app.focusguard.phone.core.Socials
import app.focusguard.phone.core.UdpPacket
import app.focusguard.phone.core.Words
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * The filter. A local VPN that only carries DNS: the phone's DNS server is set to an address
 * inside the tunnel, so every lookup comes here. Normal traffic never passes through the app.
 * Traffic to well-known public DNS servers is also routed here and dropped.
 */
class FilterVpnService : VpnService() {
    companion object {
        const val ACTION_START = "start"
        const val ACTION_RELOAD = "reload"
        const val ACTION_STOP = "stop"
        @Volatile var running = false
            private set
        /** From VpnService.isAlwaysOn() / isLockdownEnabled(), read by the screen. */
        @Volatile var alwaysOn = false
            private set
        @Volatile var lockdown = false
            private set

        private const val DNS4 = "10.111.0.1"
        private const val ADDR4 = "10.111.0.2"
        private const val DNS6 = "fd00:6f:6f::1"
        private const val ADDR6 = "fd00:6f:6f::2"
        private val DNS4_BYTES = byteArrayOf(10, 111, 0, 1)
        private val DNS6_BYTES = java.net.InetAddress.getByName(DNS6).address
        private const val CANARY = "use-application-dns.net"   // Firefox: "don't use your own DoH here"

        fun reload(ctx: Context) {
            if (!running) { Starter.tryStart(ctx); return }
            try { ctx.startService(Intent(ctx, FilterVpnService::class.java).setAction(ACTION_RELOAD)) } catch (e: Exception) { }
        }

        fun stop(ctx: Context) {
            try { ctx.startService(Intent(ctx, FilterVpnService::class.java).setAction(ACTION_STOP)) } catch (e: Exception) { }
        }
    }

    private lateinit var store: Store
    @Volatile private var tun: ParcelFileDescriptor? = null
    @Volatile private var blocked = DomainSet()
    /** Scheduled blocking (2.5): the windows, and the sites blocked inside them. */
    @Volatile private var scheduleWindows: List<String> = emptyList()
    @Volatile private var scheduleSet = DomainSet()
    @Volatile private var level = Level.STANDARD
    @Volatile private var words: List<String> = emptyList()
    @Volatile private var apps: Set<String> = emptySet()
    @Volatile private var stopping = false
    private var reader: Thread? = null
    private var watcher: Thread? = null
    private var chores: Thread? = null
    private val pool = ThreadPoolExecutor(8, 8, 30, TimeUnit.SECONDS, ArrayBlockingQueue(256),
        ThreadPoolExecutor.DiscardPolicy()).also { it.allowCoreThreadTimeOut(true) }
    private val outLock = Any()

    private var out: FileOutputStream? = null

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        if (intent?.action == ACTION_STOP) { stopping = true; shutdown(); stopSelf(); return START_NOT_STICKY }
        val lock = store.lock()
        if (lock == null) { stopping = true; shutdown(); stopSelf(); return START_NOT_STICKY }
        stopping = false
        Thread {
            try {
                Owner.sync(this, true)
                loadRules(lock, reloadList = intent?.action != ACTION_RELOAD || blocked.size == 0)
                if (tun == null) establish()
            } catch (e: Exception) {
                // Consent gone or another VPN has the slot: say so, don't pretend to be on.
                failed()
            }
        }.start()
        return START_STICKY
    }

    private fun goForeground() {
        try {
            if (Build.VERSION.SDK_INT >= 34)
                startForeground(Notes.ID_ON, Notes.on(this, running), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(Notes.ID_ON, Notes.on(this, running))
        } catch (e: Exception) { }
    }

    private var listCache: List<String> = emptyList()

    @Synchronized private fun loadRules(s: LockState, reloadList: Boolean) {
        if (reloadList || listCache.isEmpty()) listCache = store.blockList()
        val set = DomainSet()
        set.addAll(listCache)
        set.addAll(s.sites)
        set.addAll(Domains.BYPASS_HOSTS)
        blocked = set
        scheduleWindows = s.schedules
        scheduleSet = DomainSet().also { it.addAll(Schedule.sitesOf(s)) }
        level = s.level
        words = Words.forLevel(s.level, s.words)
        apps = s.apps.toSet()
    }

    @Synchronized private fun establish() {
        if (tun != null || stopping) return
        val b = Builder()
            .setSession("Priyamx Blocker")
            .addAddress(ADDR4, 32).addDnsServer(DNS4).addRoute(DNS4, 32)
            .setBlocking(true)
            .setMtu(1500)
        try { b.addAddress(ADDR6, 128).addDnsServer(DNS6).addRoute(DNS6, 128) } catch (e: Exception) { }
        for (ip in Resolvers.IPV4) try { b.addRoute(ip, 32) } catch (e: Exception) { }
        for (ip in Resolvers.IPV6) try { b.addRoute(ip, 128) } catch (e: Exception) { }
        try { b.addDisallowedApplication(packageName) } catch (e: Exception) { }
        b.setMetered(false)
        val fd = b.establish()
        if (fd == null) { failed(); return }
        tun = fd
        out = FileOutputStream(fd.fileDescriptor)
        running = true
        Notes.cancel(this, Notes.ID_OFF)
        Notes.update(this, Notes.on(this, true))
        alwaysOn = isAlwaysOn; lockdown = isLockdownEnabled
        reader = Thread({ readLoop(fd) }, "fg-dns").also { it.start() }
        watcher = Thread({ watchApps() }, "fg-apps").also { it.start() }
        chores = Thread({ doChores() }, "fg-chores").also { it.start() }
        Starter.scheduleWatchdog(this)
    }

    private fun failed() {
        shutdown()
        if (store.lock() != null) Notes.protectionOff(this)
        stopping = true
        stopSelf()
    }

    private fun readLoop(fd: ParcelFileDescriptor) {
        val input = FileInputStream(fd.fileDescriptor)
        val buf = ByteArray(32767)
        while (!stopping && tun === fd) {
            val n = try { input.read(buf) } catch (e: Exception) { break }
            if (n < 0) break
            if (n == 0) continue
            try { handle(buf, n) } catch (e: Exception) { }   // a bad packet never stops the filter
        }
    }

    /** True if this name is a scheduled site and a window is open now (phone time). Only during a lock. */
    private fun scheduledNow(name: String): Boolean {
        val windows = scheduleWindows
        if (windows.isEmpty() || !scheduleSet.matches(name)) return false
        return Schedule.activeAt(windows, phoneMinutes())
    }

    /** Normal level: the screen can't be read, so blocked words are looked for in website names (2.6). */
    private fun wordInName(name: String): Boolean = !GuardAccessibility.connected && Words.inSiteName(name, words) != null

    private fun phoneMinutes(): Int = java.time.LocalTime.now().let { it.hour * 60 + it.minute }

    private fun handle(buf: ByteArray, n: Int) {
        val p = Packets.parseUdp(buf, n) ?: return               // public DNS servers, TCP: dropped
        if (p.dstPort != 53) return
        if (!(p.dst.contentEquals(DNS4_BYTES) || p.dst.contentEquals(DNS6_BYTES))) return
        val q = Dns.parseQuery(p.payload) ?: return
        if (q.name == CANARY) { send(p, Dns.servfail(p.payload, q)); return }
        if (blocked.matches(q.name) || scheduledNow(q.name) || wordInName(q.name)) { send(p, Dns.blockedReply(p.payload, q)); return }
        val lvl = level
        val queued = System.nanoTime()
        pool.execute {
            if (System.nanoTime() - queued > 4_000_000_000L) return@execute   // the app gave up already
            val ans = Upstream.ask(p.payload, lvl)
            if (ans == null) {
                val now = System.currentTimeMillis()
                if (now - store.lastUpstreamProblem > 60_000) store.lastUpstreamProblem = now
            }
            send(p, ans ?: Dns.servfail(p.payload, q))
        }
    }

    private fun send(req: UdpPacket, payload: ByteArray) {
        val pkt = Packets.reply(req, payload)
        synchronized(outLock) { try { out?.write(pkt) } catch (e: Exception) { } }
    }

    /**
     * Watches the app and page on screen (Usage access). Covers blocked apps, and during a lock
     * the Settings pages that switch the protection off. Checks every 1 s, every 0.25 s while
     * Settings or the app installer is open, and not at all while the screen is off.
     */
    private fun watchApps() {
        val usm = getSystemService(UsageStatsManager::class.java)
        val pm = getSystemService(PowerManager::class.java)
        val dpm = getSystemService(android.app.admin.DevicePolicyManager::class.java)
        var rules = appRules()
        var rulesAt = System.currentTimeMillis()
        var since = System.currentTimeMillis() - 60_000
        var current: String? = null
        var currentCls: String? = null
        var lastShown = 0L
        while (!stopping && running) {
            try {
                Thread.sleep(if (Protect.isWatched(current)) 250 else 1000)
                alwaysOn = isAlwaysOn; lockdown = isLockdownEnabled
                if (!pm.isInteractive) { since = System.currentTimeMillis() - 5_000; continue }
                val now = System.currentTimeMillis()
                if (now - rulesAt > 60_000) { rules = appRules(); rulesAt = now }
                val ev = usm.queryEvents(since, now)
                val e = UsageEvents.Event()
                while (ev.hasNextEvent()) {
                    ev.getNextEvent(e)
                    if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                        if (e.packageName != current || e.className != currentCls) Pages.add(e.packageName, e.className)
                        current = e.packageName; currentCls = e.className
                    }
                }
                since = now - 2_000      // overlap: some events are logged late
                if (now - lastShown < 700) continue
                val phone = Ui.phone(this, alwaysOn, lockdown)
                val lockNow = store.lock()
                val cover = Protect.shouldCover(current, currentCls, lockNow,
                    Trusted.now(), phone)
                // The YouTube app during a scheduled time (2.6), also when it was already open.
                val timed = !cover && lockNow != null && Schedule.blocksApp(lockNow, current, phoneMinutes())
                // Status and Facebook Reels without the Screen guard (2.6). With it, it sees more and goes first.
                val social = if (cover || timed || GuardAccessibility.connected) null
                    else Socials.byPageName(current, currentCls, Socials.parse(lockNow?.socials ?: emptyList()))
                if (cover || timed || social != null || rules.shouldBlock(current, apps)) {
                    lastShown = now
                    try {
                        startActivity(Intent(this, BlockedActivity::class.java)
                            .putExtra(BlockedActivity.EXTRA_PAGE, cover)
                            .putExtra(BlockedActivity.EXTRA_TIMED, timed)
                            .putExtra(BlockedActivity.EXTRA_SOCIAL, social?.label)
                            .putExtra(BlockedActivity.EXTRA_REOPEN, if (social != null) current else null)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
                    } catch (ex: Exception) { }
                }
            } catch (ex: InterruptedException) { break } catch (ex: Exception) { }
        }
    }

    private fun appRules(): AppRules = Ui.appRules(this)

    /** Every 15 minutes: daily list update, Private DNS check, end an expired turn-off request. */
    private fun doChores() {
        while (!stopping && running) {
            try {
                if (System.currentTimeMillis() - store.lastListUpdate > 24 * 3_600_000L) {
                    if (ListDownload.run(store)) {
                        store.lastListUpdate = System.currentTimeMillis()
                        store.lock()?.let { loadRules(it, reloadList = true) }
                    }
                }
                // Internet time for the cover screens: at start, then every 6 hours.
                Trusted.refresh(store)
                LevelSwitch.check(this, Trusted.now())
                if (Ui.privateDnsChanged(this)) Notes.alert(this, Notes.ID_DNS, "Private DNS is changed",
                    "It lets sites skip the filter. Tap to fix it.")
                else Notes.cancel(this, Notes.ID_DNS)
                val s = store.lock()
                if (s != null) Owner.sync(this, true)
                if (s != null && s.pendingStartUtc != 0L &&
                    Lock.delayStatus(s, store.screenNow()) == app.focusguard.phone.core.DelayStatus.EXPIRED) {
                    NetTime.fetch(store)?.let { net ->
                        val c = Lock.clearExpired(s, net)
                        if (c != s) store.saveLock(c)
                    }
                }
                Thread.sleep(15 * 60_000L)
            } catch (e: InterruptedException) { break } catch (e: Exception) {
                try { Thread.sleep(60_000L) } catch (ie: InterruptedException) { break }
            }
        }
    }

    @Synchronized private fun shutdown() {
        running = false
        val fd = tun
        tun = null
        try { fd?.close() } catch (e: Exception) { }
        synchronized(outLock) { out = null }
        reader?.interrupt(); watcher?.interrupt(); chores?.interrupt()
        reader = null; watcher = null; chores = null
    }

    override fun onRevoke() {
        // Another VPN app took over, or someone tapped Disconnect in Settings.
        shutdown()
        if (store.lock() == null) { stopping = true; stopSelf(); return }
        Notes.protectionOff(this)
        Handler(Looper.getMainLooper()).postDelayed({
            if (!stopping && tun == null && store.lock() != null && prepare(this) == null) {
                Thread { try { establish() } catch (e: Exception) { failed() } }.start()
            } else if (tun == null) { stopping = true; stopSelf() }
        }, 3_000)
    }

    override fun onDestroy() {
        shutdown()
        if (!stopping && store.lock() != null) Notes.protectionOff(this)
        pool.shutdownNow()
        super.onDestroy()
    }
}
