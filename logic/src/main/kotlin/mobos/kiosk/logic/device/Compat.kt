package mobos.kiosk.logic.device

/**
 * How much we trust this phone's Android version.
 *
 *  - Android 6 and older (API < 24): the APK won't even install (minSdk 24). QR setup fails with
 *    "Can't set up device". Docs explain this.
 *  - Android 7.x (API 24-25)  LEGACY: works, but no security updates for years. The app firewall is
 *    forced on (only allowlisted apps get internet) and a warning shows in the setup panel.
 *  - Android 8.x (API 26-27)  OLD: works; firewall recommended; warning shown.
 *  - Android 9+  (API 28+)    OK.
 *
 * Security patch older than [STALE_PATCH_DAYS] also adds a warning.
 */
object Compat {
    enum class Tier { UNSUPPORTED, LEGACY, OLD, OK }

    const val MIN_SDK = 24
    const val STALE_PATCH_DAYS = 3 * 365

    data class Report(val tier: Tier, val forceFirewall: Boolean, val warnings: List<String>)

    fun evaluate(sdk: Int, securityPatch: String?, nowMillis: Long): Report {
        val tier = when {
            sdk < MIN_SDK -> Tier.UNSUPPORTED
            sdk < 26 -> Tier.LEGACY
            sdk < 28 -> Tier.OLD
            else -> Tier.OK
        }
        val w = ArrayList<String>()
        when (tier) {
            Tier.UNSUPPORTED -> w.add("Android is too old. This phone can't run the kiosk safely.")
            Tier.LEGACY -> w.add("Android 7: no security updates. Internet is limited to allowed apps only.")
            Tier.OLD -> w.add("Android 8: old. Turning on the app firewall is recommended.")
            Tier.OK -> {}
        }
        patchAgeDays(securityPatch, nowMillis)?.let {
            if (it > STALE_PATCH_DAYS) w.add("Security patch is ${it / 365} years old ($securityPatch).")
        }
        return Report(tier, forceFirewall = tier == Tier.LEGACY, warnings = w)
    }

    fun patchAgeDays(patch: String?, nowMillis: Long): Long? {
        if (patch.isNullOrBlank()) return null
        return try {
            val then = mobos.kiosk.logic.policy.PolicyParser.parseIsoUtc(patch.trim())
            (nowMillis - then) / 86_400_000L
        } catch (_: Exception) { null }
    }
}
