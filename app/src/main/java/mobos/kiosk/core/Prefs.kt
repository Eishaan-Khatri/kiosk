package mobos.kiosk.core

import android.content.Context
import android.content.SharedPreferences
import mobos.kiosk.logic.device.ModeIds
import java.util.UUID

/**
 * Every setting the phone keeps, in one place (Android SharedPreferences, private to this app).
 *
 * Settings can be changed from three places, and all end up here:
 *  1. The setup panel (PIN protected)            -> ui/SetupActivity.kt
 *  2. The QR code used at setup (admin extras)   -> core/AdminReceiver.kt
 *  3. A signed remote policy                     -> core/RemoteSync.kt
 *
 * NO SECRETS are stored here: the PIN is only a salted hash, the policy key is a PUBLIC key in
 * the APK, and the optional heartbeat key is a Supabase "anon" key that can only insert rows.
 * Adding a setting: add a property here, show it in SetupActivity, and (optionally) add it to
 * PolicySettings in logic/.../policy/Policy.kt and RemoteSync.applySettings.
 */
class Prefs(context: Context) {
    private val p: SharedPreferences =
        context.applicationContext.getSharedPreferences("kiosk", Context.MODE_PRIVATE)

    private fun str(k: String, d: String) = p.getString(k, d) ?: d
    private fun put(k: String, v: String?) = p.edit().putString(k, v).apply()
    private fun putB(k: String, v: Boolean) = p.edit().putBoolean(k, v).apply()
    private fun putI(k: String, v: Int) = p.edit().putInt(k, v).apply()
    private fun putL(k: String, v: Long) = p.edit().putLong(k, v).apply()

    /** Random id made on first run. Shown in the setup panel; used to target remote commands. */
    val deviceId: String
        get() {
            p.getString("device_id", null)?.let { return it }
            val id = UUID.randomUUID().toString().replace("-", "").take(10)
            p.edit().putString("device_id", id).apply()
            return id
        }

    var deviceName: String get() = str("device_name", ""); set(v) = put("device_name", v)

    var mode: String get() = str("mode", ModeIds.PAYMENTS); set(v) = put("mode", v)
    var language: String get() = str("lang", "hi"); set(v) = put("lang", v)
    /** "tts" or the id of an installed recorded voice pack. */
    var voicePack: String get() = str("voice_pack", "tts"); set(v) = put("voice_pack", v)
    /** 0-100. Media volume set when the kiosk starts. -1 = don't touch. */
    var volume: Int get() = p.getInt("volume", 90); set(v) = putI("volume", v)

    /** Kiosk locked (normal use). false only while the owner is in maintenance. */
    var kioskLocked: Boolean get() = p.getBoolean("kiosk", true); set(v) = putB("kiosk", v)
    /** When maintenance ends automatically (epoch millis). 0 = not in maintenance. */
    var maintenanceUntil: Long get() = p.getLong("maint_until", 0); set(v) = putL("maint_until", v)

    var smsBackup: Boolean get() = p.getBoolean("sms", false); set(v) = putB("sms", v)
    var firewall: Boolean get() = p.getBoolean("firewall", false); set(v) = putB("firewall", v)
    var firewallAllow: List<String> get() = list("fw_allow"); set(v) = putList("fw_allow", v)
    var extraPaymentApps: List<String> get() = list("extra_apps"); set(v) = putList("extra_apps", v)
    var allowWifiChange: Boolean get() = p.getBoolean("wifi_free", false); set(v) = putB("wifi_free", v)

    // --- shop details (customer display) ---
    var shopName: String get() = str("shop_name", ""); set(v) = put("shop_name", v)
    /** Typed in the setup panel today. A future camera scan of the shop's QR sticker fills the same value. */
    var upiId: String get() = str("upi_id", ""); set(v) = put("upi_id", v)
    var showQr: Boolean get() = p.getBoolean("show_qr", false); set(v) = putB("show_qr", v)
    /** Offers / notice line shown on customer-facing screens (also settable remotely). */
    var message: String get() = str("message", ""); set(v) = put("message", v)

    // --- token mode ---
    var tokenNumber: Int get() = p.getInt("token_no", 0); set(v) = putI("token_no", v)
    var tokenCounter: String get() = str("token_counter", ""); set(v) = put("token_counter", v)

    /** false until "Finish setup" is pressed in the Getting started card. */
    var welcomeDone: Boolean get() = p.getBoolean("welcome_done", false); set(v) = putB("welcome_done", v)

    // --- setup PIN ---
    var pinHash: String? get() = p.getString("pin_hash", null); set(v) = put("pin_hash", v)
    var pinFails: Int get() = p.getInt("pin_fails", 0); set(v) = putI("pin_fails", v)
    var pinLockedUntil: Long get() = p.getLong("pin_locked_until", 0); set(v) = putL("pin_locked_until", v)

    // --- remote management ---
    /** Signed policy file address. Empty = no remote policy. Set by QR extras, setup panel or policy. */
    var policyUrl: String get() = str("policy_url", ""); set(v) = put("policy_url", v)
    var updateUrl: String get() = str("update_url", ""); set(v) = put("update_url", v)
    var lastPolicySerial: Long get() = p.getLong("policy_serial", 0); set(v) = putL("policy_serial", v)
    var lastUpdateSerial: Long get() = p.getLong("update_serial", 0); set(v) = putL("update_serial", v)
    var lastPolicyCheck: Long get() = p.getLong("policy_check", 0); set(v) = putL("policy_check", v)
    var lastPolicyResult: String get() = str("policy_result", "never checked"); set(v) = put("policy_result", v)
    var pollMinutes: Int get() = p.getInt("poll_min", 60); set(v) = putI("poll_min", v)
    var ranCommands: List<String> get() = list("ran_cmds"); set(v) = putList("ran_cmds", v.takeLast(200))
    var heartbeatUrl: String get() = str("hb_url", ""); set(v) = put("hb_url", v)
    var heartbeatKey: String get() = str("hb_key", ""); set(v) = put("hb_key", v)
    var lastHeartbeat: Long get() = p.getLong("hb_last", 0); set(v) = putL("hb_last", v)
    var remoteLocked: Boolean get() = p.getBoolean("remote_locked", false); set(v) = putB("remote_locked", v)
    var updateWindowStart: Int get() = p.getInt("upd_start", 120); set(v) = putI("upd_start", v)
    var updateWindowEnd: Int get() = p.getInt("upd_end", 300); set(v) = putI("upd_end", v)
    var voicePackSha: String get() = str("vp_sha", ""); set(v) = put("vp_sha", v)

    // --- battery ---
    var fullSince: Long get() = p.getLong("full_since", 0); set(v) = putL("full_since", v)
    var batteryAlert: String get() = str("battery_alert", ""); set(v) = put("battery_alert", v)
    var lastBatterySpeech: Long get() = p.getLong("battery_spoke", 0); set(v) = putL("battery_spoke", v)

    private fun list(k: String): List<String> =
        str(k, "").split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    private fun putList(k: String, v: List<String>) = put(k, v.joinToString("\n"))
}
