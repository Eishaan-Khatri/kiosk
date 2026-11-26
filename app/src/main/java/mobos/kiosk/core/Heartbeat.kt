package mobos.kiosk.core

import android.content.Context
import android.os.Build
import mobos.kiosk.BuildConfig
import mobos.kiosk.payments.PaymentHub
import org.json.JSONObject

/**
 * OPTIONAL "I'm alive" report, so a dashboard can show which phones are online.
 * Off unless a heartbeatUrl is set (by remote policy or setup panel).
 *
 * Built for Supabase's REST API (backend/supabase/schema.sql), but any HTTPS endpoint that
 * accepts a JSON POST works. The key sent is Supabase's PUBLIC "anon" key: the database only
 * lets it INSERT heartbeat rows (row level security), never read, so it isn't a secret.
 *
 * What is sent: device id/name, app version, mode, Android version, phone model, battery,
 * today's payment count and total, last error. No customer names, no SMS, no notifications.
 */
object Heartbeat {
    fun sendIfDue(ctx: Context) {
        val p = Prefs(ctx)
        if (p.heartbeatUrl.isEmpty()) return
        val now = System.currentTimeMillis()
        if (now - p.lastHeartbeat < p.pollMinutes.coerceAtLeast(15) * 60_000L) return
        p.lastHeartbeat = now
        try {
            val b = BatteryMonitor.read(ctx)
            val today = PaymentHub.todaySummary(ctx)
            val json = JSONObject()
                .put("device_id", p.deviceId)
                .put("device_name", p.deviceName)
                .put("app_version", BuildConfig.VERSION_CODE)
                .put("mode", p.mode)
                .put("sdk", Build.VERSION.SDK_INT)
                .put("model", "${Build.MANUFACTURER} ${Build.MODEL}")
                .put("owner", DeviceOwner.isOwner(ctx))
                .put("locked", p.kioskLocked)
                .put("battery_level", b?.level ?: -1)
                .put("battery_temp", (b?.tempTenthsC ?: 0) / 10.0)
                .put("battery_alert", p.batteryAlert)
                .put("today_count", today.first)
                .put("today_total", today.second)
                .put("policy_serial", p.lastPolicySerial)
                .put("last_event", EventLog.read().firstOrNull() ?: "")
            val headers = HashMap<String, String>()
            if (p.heartbeatKey.isNotEmpty()) {
                headers["apikey"] = p.heartbeatKey
                headers["Authorization"] = "Bearer ${p.heartbeatKey}"
                headers["Prefer"] = "return=minimal"
            }
            val code = Net.postJson(p.heartbeatUrl, json.toString(), headers)
            if (code !in 200..299) EventLog.add("heartbeat", "HTTP $code")
        } catch (e: Exception) {
            EventLog.error("heartbeat", "failed", e)
        }
    }
}
