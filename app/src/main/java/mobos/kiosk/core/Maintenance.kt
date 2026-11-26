package mobos.kiosk.core

import android.content.Context

/**
 * Maintenance = the owner temporarily unlocks the kiosk to install/sign in to the UPI app,
 * change Wi-Fi, grant notification access, etc. It ALWAYS ends by itself after the timer,
 * so a phone can never be left unlocked by mistake.
 */
object Maintenance {
    const val DEFAULT_MINUTES = 30

    fun start(ctx: Context, minutes: Int = DEFAULT_MINUTES) {
        val p = Prefs(ctx)
        p.kioskLocked = false
        p.maintenanceUntil = System.currentTimeMillis() + minutes.coerceIn(1, 240) * 60_000L
        EventLog.add("maintenance", "started for $minutes min")
        Hardening.applyAll(ctx)
    }

    fun end(ctx: Context, reason: String) {
        val p = Prefs(ctx)
        if (p.kioskLocked && p.maintenanceUntil == 0L) return
        p.kioskLocked = true
        p.maintenanceUntil = 0
        EventLog.add("maintenance", "ended ($reason)")
        Hardening.applyAll(ctx)
    }

    /** Called by the watchdog and on screen resume. */
    fun endIfExpired(ctx: Context) {
        val p = Prefs(ctx)
        if (!p.kioskLocked && p.maintenanceUntil in 1 until System.currentTimeMillis()) end(ctx, "timer")
    }

    fun active(ctx: Context) = !Prefs(ctx).kioskLocked

    fun minutesLeft(ctx: Context): Long {
        val until = Prefs(ctx).maintenanceUntil
        return if (until == 0L) 0 else ((until - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0)
    }
}
