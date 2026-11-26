package mobos.kiosk.core

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context

/** Tiny helpers for "are we the Device Owner?" and the admin component. */
object DeviceOwner {
    fun admin(ctx: Context) = ComponentName(ctx, AdminReceiver::class.java)
    fun dpm(ctx: Context) = ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    fun isOwner(ctx: Context): Boolean = try { dpm(ctx).isDeviceOwnerApp(ctx.packageName) } catch (_: Exception) { false }
    fun homeAlias(ctx: Context) = ComponentName(ctx.packageName, "mobos.kiosk.HomeAlias")
}
