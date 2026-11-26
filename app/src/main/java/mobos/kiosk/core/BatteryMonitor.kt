package mobos.kiosk.core

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import mobos.kiosk.logic.device.Battery
import mobos.kiosk.logic.voice.Announcement
import mobos.kiosk.voice.Voice

/**
 * Reads battery temperature/health and raises an alert (banner on screen, event log, heartbeat,
 * and a spoken warning at most once an hour when CRITICAL). Rules live in logic/.../Battery.kt.
 */
object BatteryMonitor {

    data class Reading(val tempTenthsC: Int, val health: Int, val level: Int, val plugged: Boolean)

    fun read(ctx: Context): Reading? {
        val i: Intent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        return Reading(
            tempTenthsC = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0),
            health = i.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN),
            level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / scale,
            plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0,
        )
    }

    fun check(ctx: Context) {
        val r = read(ctx) ?: return
        val prefs = Prefs(ctx)
        val now = System.currentTimeMillis()
        if (r.plugged && r.level >= 100) { if (prefs.fullSince == 0L) prefs.fullSince = now } else prefs.fullSince = 0
        val hoursFull = if (prefs.fullSince == 0L) 0 else ((now - prefs.fullSince) / 3_600_000L).toInt()

        val s = Battery.evaluate(r.tempTenthsC, r.health, r.level, r.plugged, hoursFull)
        val text = if (s.level == Battery.Level.OK) "" else s.reasons.joinToString(" ")
        if (text != prefs.batteryAlert) {
            prefs.batteryAlert = text
            if (text.isNotEmpty()) EventLog.add("battery", "${s.level}: $text")
        }
        if (s.level == Battery.Level.CRITICAL && now - prefs.lastBatterySpeech > 3_600_000L) {
            prefs.lastBatterySpeech = now
            val say = if (prefs.language == "hi") "चेतावनी. फ़ोन की बैटरी बहुत गरम है." else "Warning. The phone battery is too hot."
            Voice.say(ctx, Announcement.Custom(say))
        }
    }
}
