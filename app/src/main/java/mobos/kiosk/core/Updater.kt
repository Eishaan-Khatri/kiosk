package mobos.kiosk.core

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import mobos.kiosk.logic.policy.UpdateInfo
import java.io.File

/**
 * Silent self-update.
 *
 *  1. Download the APK named in a SIGNED policy/update file (HTTPS only).
 *  2. Check its SHA-256 equals the one in that signed file (so the download can't be swapped).
 *  3. Install with PackageInstaller. A Device Owner installs WITHOUT any prompt.
 *     Android itself also refuses an APK signed with a different key than the installed app,
 *     which is why the release signing key must never change (docs/SIGNING.md).
 *  4. Android restarts the app; BootReceiver (MY_PACKAGE_REPLACED) re-applies everything.
 *
 * "no_install_apps" also blocks the Device Owner, so it's lifted just for the install and put
 * back by Hardening.applyAll right after (and by the watchdog if the app dies mid-install).
 */
object Updater {
    private const val RETRY_GAP_MS = 6 * 3_600_000L

    @Synchronized
    fun install(ctx: Context, info: UpdateInfo) {
        val prefs = ctx.getSharedPreferences("updater", Context.MODE_PRIVATE)
        val lastTry = prefs.getLong("try_${info.versionCode}", 0)
        if (System.currentTimeMillis() - lastTry < RETRY_GAP_MS) return
        prefs.edit().putLong("try_${info.versionCode}", System.currentTimeMillis()).apply()

        val apk = File(ctx.cacheDir, "update.apk")
        try {
            EventLog.add("update", "downloading version ${info.versionCode}")
            val sha = Net.download(info.url, apk)
            if (!sha.equals(info.sha256, ignoreCase = true)) {
                EventLog.add("update", "REJECTED: checksum mismatch (got $sha)")
                apk.delete()
                return
            }
            val owner = DeviceOwner.isOwner(ctx)
            if (owner) try {
                DeviceOwner.dpm(ctx).clearUserRestriction(DeviceOwner.admin(ctx), "no_install_apps")
            } catch (_: Exception) { }

            val installer = ctx.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(ctx.packageName)
            if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            val id = installer.createSession(params)
            installer.openSession(id).use { session ->
                session.openWrite("kiosk.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val pi = PendingIntent.getBroadcast(ctx, id, Intent(ctx, InstallResultReceiver::class.java), flags)
                session.commit(pi.intentSender)
            }
            EventLog.add("update", "install started (owner=$owner)")
        } catch (e: Throwable) {
            EventLog.error("update", "failed", e)
            apk.delete()
            Hardening.applyAll(ctx)
        }
    }
}
