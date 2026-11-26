package mobos.kiosk.core

import android.app.Application
import mobos.kiosk.payments.PaymentHub
import mobos.kiosk.voice.Voice

/**
 * Runs first whenever the app process starts (screen, listener, SMS receiver or watchdog).
 * Keeps start-up tiny and crash-proof.
 */
class KioskApp : Application() {
    override fun onCreate() {
        super.onCreate()
        EventLog.init(this)
        installCrashLogger()
        PaymentHub.init(this)
        Voice.init(this)
        WatchdogJob.schedule(this)
    }

    /** Writes any crash to the event log before Android kills the app, so it can be read later. */
    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                EventLog.add("CRASH", "${e.javaClass.name}: ${e.message} at ${e.stackTrace.take(4).joinToString(" < ")}")
            } catch (_: Throwable) { }
            previous?.uncaughtException(t, e)
        }
    }
}
