package mobos.kiosk.core

import android.content.Context
import android.content.pm.PackageManager
import mobos.kiosk.logic.device.Restrictions

/**
 * Gives the phone back to normal WITHOUT a factory reset: clears every restriction, the home
 * screen override, the firewall, and finally gives up Device Owner. After this the app is a normal
 * app and can be uninstalled. Used from the setup panel (testing) or a remote "remove_owner" command.
 */
object OwnerRemoval {
    @Suppress("DEPRECATION")
    fun remove(ctx: Context) {
        if (!DeviceOwner.isOwner(ctx)) return
        val dpm = DeviceOwner.dpm(ctx)
        val admin = DeviceOwner.admin(ctx)
        fun step(name: String, b: () -> Unit) = try { b() } catch (e: Throwable) { EventLog.error("owner", name, e) }
        EventLog.add("owner", "removing device owner")
        for (r in Restrictions.ALL) step("clear ${r.key}") { dpm.clearUserRestriction(admin, r.key) }
        step("camera") { dpm.setCameraDisabled(admin, false) }
        step("status bar") { dpm.setStatusBarDisabled(admin, false) }
        step("keyguard") { dpm.setKeyguardDisabled(admin, false) }
        step("vpn") { dpm.setAlwaysOnVpnPackage(admin, null, false) }
        step("vpn stop") { FirewallVpnService.stop(ctx) }
        step("lock task") { dpm.setLockTaskPackages(admin, arrayOf()) }
        step("update policy") { dpm.setSystemUpdatePolicy(admin, null) }
        step("home") {
            dpm.clearPackagePersistentPreferredActivities(admin, ctx.packageName)
            ctx.packageManager.setComponentEnabledSetting(
                DeviceOwner.homeAlias(ctx), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
        step("clear owner") { dpm.clearDeviceOwnerApp(ctx.packageName) }
    }
}
