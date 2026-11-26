package mobos.kiosk.logic.device

/**
 * What hardware and permissions a mode needs. The security layer turns this into restrictions:
 * anything a mode does NOT ask for is switched off (camera, mic, SMS, Bluetooth, location...).
 *
 * When you write a new mode, ask for the minimum. Example: a counter camera mode would set
 * camera = true, everything else false.
 */
data class ModeSpec(
    /** Stable id stored in settings and remote policies. Never rename once phones use it. */
    val id: String,
    val camera: Boolean = false,
    val microphone: Boolean = false,
    /** Receiving SMS (bank SMS backup). */
    val sms: Boolean = false,
    /** Reading notifications of UPI apps. */
    val notifications: Boolean = false,
    val location: Boolean = false,
    val bluetooth: Boolean = false,
    /** Other apps the mode must be able to open inside the kiosk (e.g. a UPI business app). */
    val companionApps: List<String> = emptyList(),
)

/** Ids of built-in modes. Keep in sync with app/.../modes/ModeRegistry.kt. */
object ModeIds {
    const val PAYMENTS = "payments"
    const val CUSTOMER_DISPLAY = "customer_display"
    const val TOKEN = "token"
}
