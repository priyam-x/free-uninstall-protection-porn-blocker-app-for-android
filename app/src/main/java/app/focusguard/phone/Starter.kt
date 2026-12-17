package app.focusguard.phone

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.VpnService

/** Starts the filter when it should run. Shows a notification when it can't. */
object Starter {
    fun tryStart(ctx: Context) {
        if (Store(ctx).lock() == null) return
        if (VpnService.prepare(ctx) != null) { Notes.protectionOff(ctx); return }
        try {
            ctx.startForegroundService(Intent(ctx, FilterVpnService::class.java).setAction(FilterVpnService.ACTION_START))
        } catch (e: Exception) { Notes.protectionOff(ctx) }
    }

    fun scheduleWatchdog(ctx: Context) {
        try {
            val js = ctx.getSystemService(JobScheduler::class.java)
            if (js.getPendingJob(JOB_ID) != null) return
            js.schedule(JobInfo.Builder(JOB_ID, ComponentName(ctx, WatchdogJob::class.java))
                .setPeriodic(15 * 60 * 1000L)
                .setPersisted(true)
                .build())
        } catch (e: Exception) { }
    }

    private const val JOB_ID = 42
}

/**
 * Every 15 minutes: if the filter should be on but isn't, start it. Also (2.1) ends a lock whose
 * date has passed and removes blocklist items whose 24 hours are over, by internet time.
 */
class WatchdogJob : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        if (!FilterVpnService.running) Starter.tryStart(this)
        if (Store(this).lock() == null) return false
        Thread {
            try { Ending.check(this, NetTime.fetch(Store(this))) } catch (e: Exception) { }
            jobFinished(params, false)
        }.start()
        return true
    }
    override fun onStopJob(params: JobParameters?): Boolean = true
}

/** After a restart of the phone or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) Reset.afterUpdate(ctx)
            Starter.scheduleWatchdog(ctx)
            Starter.tryStart(ctx)
        }
    }
}
