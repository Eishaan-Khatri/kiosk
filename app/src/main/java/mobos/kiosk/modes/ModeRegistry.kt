package mobos.kiosk.modes

import mobos.kiosk.logic.device.ModeIds
import mobos.kiosk.logic.device.ModeSpec

/**
 * The list of modes this build knows. Unknown ids (e.g. a policy names a mode that only a newer
 * app version has) fall back to the payments mode instead of crashing.
 */
object ModeRegistry {
    private val factories: LinkedHashMap<String, () -> Mode> = linkedMapOf(
        ModeIds.PAYMENTS to { PaymentsMode() },
        ModeIds.CUSTOMER_DISPLAY to { CustomerDisplayMode() },
        ModeIds.TOKEN to { TokenMode() },
        // Add new modes here, e.g.  "khata" to { KhataMode() },
    )
    private val specs = factories.mapValues { it.value().spec }

    fun create(id: String): Mode = (factories[id] ?: factories.getValue(ModeIds.PAYMENTS))()

    class Info(val spec: ModeSpec)

    /** Cheap: only the spec (used by the security layer and listeners). Mode constructors must not touch Android. */
    fun get(id: String) = Info(specs[id] ?: specs.getValue(ModeIds.PAYMENTS))

    fun ids(): List<String> = factories.keys.toList()
    fun exists(id: String) = id in factories
}
