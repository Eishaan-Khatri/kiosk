package mobos.kiosk.core

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.ParcelFileDescriptor

/**
 * App firewall. A local VPN that never sends anything anywhere:
 *  - Allowed apps (us, Google Play services for payment push, UPI apps, TTS) are EXCLUDED from
 *    the VPN, so they use the internet normally.
 *  - Every other app is routed into this VPN, where packets are simply never forwarded = blocked.
 *  - Hardening sets it as "always-on with lockdown", so if it ever stops, nothing gets out
 *    (fail closed), and the user can't switch it off.
 *
 * Allowlist rules: logic/.../device/Firewall.kt. Extra apps: setup panel or policy "firewallAllow".
 */
class FirewallVpnService : VpnService() {

    private var tun: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            close(); stopSelf(); return START_NOT_STICKY
        }
        establish()
        return START_STICKY
    }

    private fun establish() {
        close()
        try {
            val b = Builder()
                .setSession("Kiosk firewall")
                .addAddress("10.111.0.1", 32)
                .addRoute("0.0.0.0", 0)
                .addAddress("fd00:6b69:6f73::1", 128)
                .addRoute("::", 0)
                .setBlocking(false)
            var excluded = 0
            for (pkg in Hardening.firewallAllowList(this)) {
                try { b.addDisallowedApplication(pkg); excluded++ } catch (_: PackageManager.NameNotFoundException) { }
            }
            tun = b.establish()
            running = tun != null
            lastAllow = Hardening.firewallAllowList(this)
            EventLog.add("firewall", if (tun != null) "on, $excluded apps allowed" else "could not start (no VPN consent)")
        } catch (e: Throwable) {
            EventLog.error("firewall", "start failed", e)
        }
    }

    private fun close() { try { tun?.close() } catch (_: Exception) { }; tun = null; running = false }

    override fun onRevoke() { EventLog.add("firewall", "revoked"); close(); super.onRevoke() }
    override fun onDestroy() { close(); super.onDestroy() }

    companion object {
        private const val ACTION_STOP = "mobos.kiosk.FIREWALL_STOP"

        @Volatile var running = false
            private set
        @Volatile private var lastAllow: Set<String> = emptySet()

        /** Start, or rebuild if the allowlist changed. Android also starts it by itself as the always-on VPN. */
        fun restart(ctx: Context) {
            if (running && lastAllow == Hardening.firewallAllowList(ctx)) return
            // As always-on VPN, Android has already granted consent; prepare() returns null then.
            if (prepare(ctx) != null) { EventLog.add("firewall", "no VPN consent yet"); return }
            try {
                ctx.startService(Intent(ctx, FirewallVpnService::class.java))
            } catch (e: Exception) {
                // Android 8+ may refuse a start from the background; the system's always-on start covers it.
                EventLog.error("firewall", "start deferred", e)
            }
        }

        fun stop(ctx: Context) {
            if (!running) return
            try { ctx.startService(Intent(ctx, FirewallVpnService::class.java).setAction(ACTION_STOP)) } catch (_: Exception) { }
        }
    }
}
