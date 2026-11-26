package mobos.kiosk.logic.device

import mobos.kiosk.logic.policy.UpdateInfo

/** When to install an app update that a signed policy/update file offers. */
object Updates {
    /**
     * @param minuteOfDay now, 0..1439, phone local time
     * @param windowStart/windowEnd install window in minutes (may wrap past midnight). null = any time.
     */
    fun shouldInstall(currentVersionCode: Int, info: UpdateInfo?, minuteOfDay: Int, windowStart: Int?, windowEnd: Int?): Boolean {
        if (info == null || info.versionCode <= currentVersionCode) return false
        if (windowStart == null || windowEnd == null || windowStart == windowEnd) return true
        return inWindow(minuteOfDay, windowStart, windowEnd)
    }

    fun inWindow(m: Int, start: Int, end: Int): Boolean =
        if (start < end) m in start until end else m >= start || m < end
}
