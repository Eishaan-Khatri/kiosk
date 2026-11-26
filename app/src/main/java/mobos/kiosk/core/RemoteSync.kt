package mobos.kiosk.core

import android.content.Context
import android.os.Build
import mobos.kiosk.BuildConfig
import mobos.kiosk.logic.policy.Command
import mobos.kiosk.logic.policy.Policy
import mobos.kiosk.logic.policy.PolicyGate
import mobos.kiosk.logic.policy.PolicyParser
import mobos.kiosk.logic.policy.PolicySettings
import mobos.kiosk.logic.policy.SignatureVerifier
import mobos.kiosk.payments.PaymentHub
import mobos.kiosk.voice.VoicePacks
import java.util.Calendar

/**
 * Remote management, with NO server needed and NO incoming connections:
 *
 *   phone --HTTPS GET--> policy.json (signed)  -> settings + commands
 *   phone --HTTPS GET--> update.json (signed)  -> new APK version (CI publishes this)
 *
 * Both files are checked with the PUBLIC key built into the app (keys/policy_public.pem).
 * A file that isn't signed by your private key is ignored, so even if someone takes over the
 * web address, they can't control the phones. Each file's "serial" must be higher than the
 * last one applied, so an old file can't be replayed.
 *
 * If the app was built without a public key, this whole class does nothing (offline mode).
 */
object RemoteSync {

    fun enabled() = SignatureVerifier.isUsable(BuildConfig.POLICY_PUBLIC_KEY)

    private val verifier by lazy { SignatureVerifier(BuildConfig.POLICY_PUBLIC_KEY) }

    /** Call from a background thread. */
    @Synchronized
    fun runIfDue(ctx: Context, force: Boolean): String {
        if (!enabled()) return "Remote management is off (no public key in this build)."
        val prefs = Prefs(ctx)
        val now = System.currentTimeMillis()
        if (!force && now - prefs.lastPolicyCheck < prefs.pollMinutes * 60_000L) return prefs.lastPolicyResult
        prefs.lastPolicyCheck = now

        val results = ArrayList<String>()
        if (prefs.policyUrl.isNotEmpty()) results.add("policy: " + fetchAndApply(ctx, prefs.policyUrl, isUpdateFile = false))
        val updateUrl = prefs.updateUrl.ifEmpty { BuildConfig.DEFAULT_UPDATE_URL }
        results.add("update: " + fetchAndApply(ctx, updateUrl, isUpdateFile = true))
        val summary = results.joinToString(" | ")
        prefs.lastPolicyResult = summary
        return summary
    }

    private fun fetchAndApply(ctx: Context, url: String, isUpdateFile: Boolean): String {
        val prefs = Prefs(ctx)
        val policy: Policy = try {
            PolicyParser.parseSigned(Net.getText(url), verifier)
        } catch (e: Exception) {
            val msg = "failed (${e.message})"
            EventLog.add("remote", "${if (isUpdateFile) "update" else "policy"} $msg")
            return msg
        }
        val lastSerial = if (isUpdateFile) prefs.lastUpdateSerial else prefs.lastPolicySerial
        val gate = PolicyGate.check(policy, lastSerial, prefs.deviceId, System.currentTimeMillis())
        if (gate is PolicyGate.Result.Skip) {
            // Still offer the update: an unchanged update.json is normal and its APK may not be installed yet.
            if (isUpdateFile) maybeUpdate(ctx, policy)
            return "no change (${gate.reason})"
        }

        if (!isUpdateFile) {
            applySettings(ctx, policy.settings)
            val ran = prefs.ranCommands.toMutableList()
            for (c in PolicyGate.pendingCommands(policy, prefs.deviceId, ran.toSet())) {
                ran.add(c.id)
                prefs.ranCommands = ran // saved BEFORE running, so a reboot/wipe command never repeats
                runCommand(ctx, c)
            }
            prefs.lastPolicySerial = policy.serial
            Hardening.applyAll(ctx)
        } else {
            prefs.lastUpdateSerial = policy.serial
        }
        EventLog.add("remote", "${if (isUpdateFile) "update file" else "policy"} serial ${policy.serial} applied")
        maybeUpdate(ctx, policy)
        return "applied serial ${policy.serial}"
    }

    private fun maybeUpdate(ctx: Context, policy: Policy) {
        val info = policy.update ?: return
        val prefs = Prefs(ctx)
        val minute = Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
        // Phones still being set up (maintenance) update straight away; shops only in the night window.
        val window = if (Maintenance.active(ctx)) null else prefs.updateWindowStart
        if (mobos.kiosk.logic.device.Updates.shouldInstall(BuildConfig.VERSION_CODE, info, minute, window, prefs.updateWindowEnd)) {
            Updater.install(ctx, info)
        }
    }

    fun applySettings(ctx: Context, s: PolicySettings) {
        val p = Prefs(ctx)
        s.mode?.let { p.mode = it }
        s.language?.let { p.language = it }
        s.voicePack?.let { p.voicePack = it }
        s.kiosk?.let { if (it) Maintenance.end(ctx, "policy") else Maintenance.start(ctx, 60) }
        s.smsBackup?.let { p.smsBackup = it }
        s.firewall?.let { p.firewall = it }
        s.firewallAllow?.let { p.firewallAllow = it }
        s.extraPaymentApps?.let { p.extraPaymentApps = it }
        s.heartbeatUrl?.let { p.heartbeatUrl = it }
        s.heartbeatKey?.let { p.heartbeatKey = it }
        s.pollMinutes?.let { p.pollMinutes = it }
        s.setupPinHash?.let { if (it.startsWith("pbkdf2:")) p.pinHash = it }
        s.shopName?.let { p.shopName = it }
        s.upiId?.let { p.upiId = it }
        s.showQr?.let { p.showQr = it }
        s.tokenCounter?.let { p.tokenCounter = it }
        s.volume?.let { p.volume = it }
        s.allowWifiChange?.let { p.allowWifiChange = it }
        s.updateWindowStart?.let { p.updateWindowStart = it }
        s.updateWindowEnd?.let { p.updateWindowEnd = it }
        s.message?.let { p.message = it }
        s.policyUrl?.let { p.policyUrl = it }
        if (s.voicePackUrl != null && s.voicePackSha256 != null && s.voicePackSha256 != p.voicePackSha) {
            if (VoicePacks.installFromUrl(ctx, s.voicePackUrl!!, s.voicePackSha256!!)) p.voicePackSha = s.voicePackSha256!!
        }
        UiBus.post()
    }

    private fun runCommand(ctx: Context, c: Command) {
        EventLog.add("remote", "command ${c.type} (${c.id})")
        val dpm = DeviceOwner.dpm(ctx)
        val admin = DeviceOwner.admin(ctx)
        val owner = DeviceOwner.isOwner(ctx)
        try {
            when (c.type) {
                "lock" -> { Prefs(ctx).remoteLocked = true; if (owner) dpm.lockNow() }
                "unlock" -> Prefs(ctx).remoteLocked = false
                "maintenance" -> Maintenance.start(ctx, c.arg?.toIntOrNull() ?: Maintenance.DEFAULT_MINUTES)
                "message" -> Prefs(ctx).message = c.arg ?: ""
                "clear_history" -> PaymentHub.clearAll(ctx)
                "reboot" -> if (owner && Build.VERSION.SDK_INT >= 24) dpm.reboot(admin)
                // Factory reset. Only runs for commands that name this device's id (never "*").
                "wipe" -> if (owner) dpm.wipeData(0)
                "remove_owner" -> if (owner) OwnerRemoval.remove(ctx)
            }
        } catch (e: Throwable) {
            EventLog.error("remote", "command ${c.type} failed", e)
        }
        UiBus.post()
    }
}
