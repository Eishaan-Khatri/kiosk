package mobos.kiosk.core

import android.app.admin.DevicePolicyManager
import android.app.admin.SystemUpdatePolicy
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import mobos.kiosk.logic.device.Compat
import mobos.kiosk.logic.device.Firewall
import mobos.kiosk.logic.device.Restrictions
import mobos.kiosk.logic.payments.PaymentParser
import mobos.kiosk.modes.ModeRegistry

/**
 * Applies ALL Device Owner security settings for the current mode and state.
 *
 * Safe to call any number of times (it's called on start, after boot, after every setting change
 * and every ~15 minutes by the watchdog), so if anything is ever changed behind our back it gets
 * put back. Every step is wrapped separately: one failing call (some OEMs reject some policies)
 * must never stop the others, and must never crash the app (a crash in a HOME app = boot loop).
 *
 * What it does, in order:
 *  1. Lock task (kiosk pinning) allowlist + which system UI is allowed
 *  2. Become the HOME screen (so the phone boots into the kiosk)
 *  3. User restrictions from logic/.../Restrictions.plan (installs, USB debug, safe mode, ...)
 *  4. Camera on/off for the mode, status bar, keyguard
 *  5. Screen stays on while charging, automatic time, OS update window
 *  6. SMS permission grant (only if SMS backup is on)
 *  7. Firewall VPN on/off (always-on + lockdown)
 */
object Hardening {

    fun applyAll(ctx: Context) {
        if (!DeviceOwner.isOwner(ctx)) return
        val prefs = Prefs(ctx)
        val dpm = DeviceOwner.dpm(ctx)
        val admin = DeviceOwner.admin(ctx)
        val mode = ModeRegistry.get(prefs.mode)
        val spec = mode.spec
        val locked = prefs.kioskLocked
        val sdk = Build.VERSION.SDK_INT

        step("lock task packages") {
            val allowed = (listOf(ctx.packageName) + spec.companionApps).toTypedArray()
            dpm.setLockTaskPackages(admin, allowed)
        }
        if (sdk >= 28) step("lock task features") {
            // Power menu stays available so a shopkeeper can restart a stuck phone.
            dpm.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_GLOBAL_ACTIONS)
        }
        step("home screen") {
            ctx.packageManager.setComponentEnabledSetting(
                DeviceOwner.homeAlias(ctx), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP
            )
            val home = IntentFilter(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME); addCategory(Intent.CATEGORY_DEFAULT)
            }
            dpm.addPersistentPreferredActivity(admin, home, DeviceOwner.homeAlias(ctx))
        }

        val plan = Restrictions.plan(spec, locked, sdk, prefs.smsBackup, prefs.allowWifiChange)
        for (key in plan.on) step("restrict $key") { dpm.addUserRestriction(admin, key) }
        for (key in plan.off) step("allow $key") { dpm.clearUserRestriction(admin, key) }
        step("camera") { dpm.setCameraDisabled(admin, plan.cameraDisabled) }
        step("status bar") { dpm.setStatusBarDisabled(admin, plan.statusBarDisabled) }
        step("keyguard") { dpm.setKeyguardDisabled(admin, plan.keyguardDisabled) }
        if (sdk >= 30 && !spec.location && locked) step("location off") { dpm.setLocationEnabled(admin, false) }

        step("stay awake on charger") {
            dpm.setGlobalSetting(admin, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, "7") // AC | USB | wireless
        }
        step("auto time") {
            if (sdk >= 30) dpm.setAutoTimeEnabled(admin, true)
            else { @Suppress("DEPRECATION") dpm.setAutoTimeRequired(admin, true) }
        }
        step("OS update window") {
            // Android system updates install only at night, so a shop isn't interrupted.
            dpm.setSystemUpdatePolicy(admin, SystemUpdatePolicy.createWindowedInstallPolicy(
                prefs.updateWindowStart, prefs.updateWindowEnd))
        }
        step("sms permission") {
            val state = if (prefs.smsBackup && spec.sms) DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED
                        else DevicePolicyManager.PERMISSION_GRANT_STATE_DEFAULT
            dpm.setPermissionGrantState(admin, ctx.packageName, android.Manifest.permission.RECEIVE_SMS, state)
        }
        step("firewall") { applyFirewall(ctx) }
    }

    /** The firewall is on if the owner switched it on, or the Android version is too old to trust. */
    fun firewallWanted(ctx: Context): Boolean {
        val compat = Compat.evaluate(Build.VERSION.SDK_INT, securityPatch(), System.currentTimeMillis())
        return Prefs(ctx).firewall || compat.forceFirewall
    }

    fun firewallAllowList(ctx: Context): Set<String> {
        val prefs = Prefs(ctx)
        val spec = ModeRegistry.get(prefs.mode).spec
        return Firewall.allowed(
            ctx.packageName, spec,
            PaymentParser.UPI_APPS.keys + prefs.extraPaymentApps,
            prefs.firewallAllow,
            maintenance = !prefs.kioskLocked,
        )
    }

    private fun applyFirewall(ctx: Context) {
        val dpm = DeviceOwner.dpm(ctx)
        val admin = DeviceOwner.admin(ctx)
        if (firewallWanted(ctx)) {
            // lockdown = true: if our VPN isn't running, NO app can reach the internet.
            dpm.setAlwaysOnVpnPackage(admin, ctx.packageName, true)
            FirewallVpnService.restart(ctx)
        } else {
            dpm.setAlwaysOnVpnPackage(admin, null, false)
            FirewallVpnService.stop(ctx)
        }
    }

    fun securityPatch(): String? = if (Build.VERSION.SDK_INT >= 23) Build.VERSION.SECURITY_PATCH else null

    /** Short human list of what is currently enforced (setup panel "Security" section). */
    fun describe(ctx: Context): List<String> {
        val prefs = Prefs(ctx)
        val spec = ModeRegistry.get(prefs.mode).spec
        val plan = Restrictions.plan(spec, prefs.kioskLocked, Build.VERSION.SDK_INT, prefs.smsBackup, prefs.allowWifiChange)
        val out = ArrayList(Restrictions.describe(plan))
        out.add(if (firewallWanted(ctx)) "App firewall ON (only allowed apps reach the internet)" else "App firewall OFF")
        return out
    }

    private inline fun step(name: String, block: () -> Unit) {
        try { block() } catch (e: Throwable) { EventLog.error("hardening", "step '$name' failed", e) }
    }
}
