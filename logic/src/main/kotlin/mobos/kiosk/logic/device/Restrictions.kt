package mobos.kiosk.logic.device

/**
 * Turns "which mode + which state" into the exact Android restrictions to switch on and off.
 * Pure logic so it can be unit-tested; app/.../core/Hardening.kt applies the result.
 *
 * Strings are Android's UserManager.DISALLOW_* constant VALUES (they never change between
 * Android versions). minSdk says from which Android version a restriction exists; on older
 * phones it is skipped.
 */
object Restrictions {

    data class R(val key: String, val minSdk: Int = 21, val why: String)

    /** Always on while the kiosk is locked, in every mode. */
    val ALWAYS = listOf(
        R("no_install_unknown_sources", why = "No sideloading APKs"),
        R("no_install_apps", why = "Nobody can install apps (our updater lifts this for a moment)"),
        R("no_uninstall_apps", why = "Nobody can remove apps"),
        R("no_debugging_features", why = "USB debugging / developer options off"),
        R("no_safe_boot", 23, "Safe mode can't be used to bypass the kiosk"),
        R("no_factory_reset", why = "Settings factory reset blocked (recovery-mode reset still works, by design)"),
        R("no_add_user", why = "No guest/second users"),
        R("no_physical_media", why = "No SD cards / USB drives"),
        R("no_usb_file_transfer", why = "No copying files over USB"),
        R("no_modify_accounts", why = "No Google or other accounts can be added"),
        R("no_config_credentials", why = "No user certificates (stops traffic interception)"),
        R("no_config_vpn", why = "Only our own firewall VPN"),
        R("no_config_tethering", why = "No hotspot / tethering"),
        R("no_network_reset", 23, "Network settings can't be reset"),
        R("no_outgoing_calls", why = "Phone can't make calls"),
        R("no_share_location", why = "Location sharing off"),
        R("no_outgoing_beam", 22, "NFC beam off"),
        R("no_create_windows", why = "No pop-up windows over the kiosk"),
        R("no_fun", 23, "No easter eggs"),
        R("no_config_mobile_networks", why = "Mobile network settings locked"),
        R("no_system_error_dialogs", 28, "No 'app stopped' dialogs that could open Settings"),
        R("no_airplane_mode", 28, "Airplane mode can't cut the kiosk off"),
        R("no_config_date_time", 28, "Clock can't be changed (keeps payment times honest)"),
        R("disallow_config_private_dns", 29, "Private DNS locked"),
        R("no_bluetooth_sharing", 26, "No Bluetooth file sharing"),
    )

    val WIFI_LOCK = R("no_config_wifi", why = "Wi-Fi settings locked")
    val NO_BLUETOOTH = listOf(R("no_bluetooth", 26, "Bluetooth off"), R("no_config_bluetooth", why = "Bluetooth settings locked"))
    val NO_MIC = R("no_unmute_microphone", why = "Microphone muted")
    val NO_SMS = R("no_sms", why = "SMS off")
    val NO_LOCATION = R("no_config_location", 28, "Location settings locked")

    /** Every key this app may ever set, so leaving kiosk / maintenance can clear all of them. */
    val ALL: List<R> = ALWAYS + WIFI_LOCK + NO_BLUETOOTH + NO_MIC + NO_SMS + NO_LOCATION

    data class Plan(
        /** Restriction keys to switch ON. */
        val on: Set<String>,
        /** Restriction keys to switch OFF (everything else we manage). */
        val off: Set<String>,
        val cameraDisabled: Boolean,
        val statusBarDisabled: Boolean,
        val keyguardDisabled: Boolean,
    )

    /**
     * @param locked      kiosk locked (normal shop use). false = maintenance: owner is setting up apps.
     * @param smsEnabled  bank SMS backup switched on (only matters if the mode allows SMS)
     * @param allowWifiChange let the shop change Wi-Fi without the PIN
     */
    fun plan(spec: ModeSpec, locked: Boolean, sdk: Int, smsEnabled: Boolean = false, allowWifiChange: Boolean = false): Plan {
        if (!locked) {
            // Maintenance: lift everything so the owner can install the UPI app, add Wi-Fi, etc.
            // The app re-locks automatically after the maintenance timer runs out.
            return Plan(on = emptySet(), off = ALL.map { it.key }.toSet(),
                cameraDisabled = false, statusBarDisabled = false, keyguardDisabled = true)
        }
        val on = ArrayList<R>(ALWAYS)
        if (!allowWifiChange) on.add(WIFI_LOCK)
        if (!spec.bluetooth) on.addAll(NO_BLUETOOTH)
        if (!spec.microphone) on.add(NO_MIC)
        if (!(spec.sms && smsEnabled)) on.add(NO_SMS)
        if (!spec.location) on.add(NO_LOCATION)
        val onKeys = on.filter { sdk >= it.minSdk }.map { it.key }.toSet()
        return Plan(
            on = onKeys,
            off = ALL.map { it.key }.toSet() - onKeys,
            cameraDisabled = !spec.camera,
            statusBarDisabled = true,
            keyguardDisabled = true,
        )
    }

    /** Human-readable list for the setup panel's "Security" screen. */
    fun describe(plan: Plan): List<String> =
        ALL.filter { it.key in plan.on }.map { it.why } +
            (if (plan.cameraDisabled) listOf("Camera off") else emptyList())
}
