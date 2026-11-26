package mobos.kiosk.logic.device

/**
 * App firewall allowlist. The firewall is a local VPN (nothing leaves the phone through it):
 * allowed apps bypass the VPN and reach the internet normally; every other app's traffic is sent
 * into the VPN and dropped. With "always-on + lockdown", if the VPN stops, nothing gets out.
 *
 * Payment notifications reach UPI apps through Google's push service (Google Play services),
 * so com.google.android.gms MUST stay allowed or payments go silent.
 */
object Firewall {
    val GOOGLE_PUSH = listOf(
        "com.google.android.gms",   // Google Play services: push messages (FCM), time, SafetyNet
        "com.google.android.gsf",   // Google services framework (push on older phones)
    )
    /** Allowed only while the owner is in maintenance (installing/updating apps). */
    val MAINTENANCE_ONLY = listOf("com.android.vending")
    val VOICE = listOf("com.google.android.tts")

    fun allowed(
        selfPackage: String,
        spec: ModeSpec,
        paymentApps: Collection<String>,
        extraAllowed: Collection<String>,
        maintenance: Boolean,
    ): Set<String> {
        val out = LinkedHashSet<String>()
        out.add(selfPackage)
        out.addAll(GOOGLE_PUSH)
        out.addAll(VOICE)
        out.addAll(spec.companionApps)
        if (spec.notifications) out.addAll(paymentApps)
        out.addAll(extraAllowed)
        if (maintenance) out.addAll(MAINTENANCE_ONLY)
        return out
    }
}
