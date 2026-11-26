package mobos.kiosk.core

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import mobos.kiosk.payments.PaymentHub

/**
 * The heartbeat of the phone. Android runs this about every 15 minutes (the shortest period
 * Android allows), even if the screen is off, and it survives reboots (setPersisted).
 *
 * Each run: end expired maintenance -> re-apply security -> battery check -> reconnect the
 * notification listener -> remote policy + update check (if due) -> heartbeat -> trim old data.
 * Network work runs on a background thread.
 */
class WatchdogJob : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            try { runOnce(applicationContext) } catch (e: Throwable) { EventLog.error("watchdog", "run failed", e) }
            jobFinished(params, false)
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters) = true

    companion object {
        private const val JOB_ID = 4201

        fun schedule(ctx: Context) {
            try {
                val js = ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
                if (js.allPendingJobs.any { it.id == JOB_ID }) return
                val job = JobInfo.Builder(JOB_ID, ComponentName(ctx, WatchdogJob::class.java))
                    .setPeriodic(15 * 60_000L)
                    .setPersisted(true) // needs RECEIVE_BOOT_COMPLETED
                    .build()
                js.schedule(job)
            } catch (e: Throwable) {
                EventLog.error("watchdog", "schedule failed", e)
            }
        }

        fun runOnce(ctx: Context) {
            Maintenance.endIfExpired(ctx)
            Hardening.applyAll(ctx)
            BatteryMonitor.check(ctx)
            PaymentHub.rebindListener(ctx)
            RemoteSync.runIfDue(ctx, force = false)
            Heartbeat.sendIfDue(ctx)
            PaymentHub.trimOldData(ctx)
        }
    }
}
