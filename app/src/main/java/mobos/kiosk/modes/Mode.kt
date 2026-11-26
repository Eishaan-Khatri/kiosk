package mobos.kiosk.modes

import android.view.View
import mobos.kiosk.logic.device.ModeSpec
import mobos.kiosk.logic.payments.PaymentRecord
import mobos.kiosk.ui.HostActivity

/**
 * A MODE is one job the phone can do (payments soundbox, customer display, token screen, ...).
 * The core (Device Owner, security, voice, remote management, updates) is shared; a mode only
 * draws its screen and reacts to events.
 *
 * HOW TO ADD A MODE (full walkthrough in docs/ADDING_A_MODE.md):
 *  1. Create modes/MyMode.kt implementing [Mode].
 *  2. Give it a ModeSpec that asks only for the hardware it needs (camera, mic, ...).
 *  3. Register it in [ModeRegistry].
 *  4. Pick it in the setup panel, or remotely with  "settings": {"mode": "my_mode"}.
 */
interface Mode {
    /** Id + hardware needs. The security layer switches off everything not asked for. */
    val spec: ModeSpec
    /** Name in the setup panel's mode list. */
    fun title(language: String): String

    /** Build the screen. Called each time the mode becomes visible. */
    fun createView(host: HostActivity): View

    /** Redraw from current data (called on resume, every few seconds, and after any change). */
    fun refresh() {}

    /** A new payment arrived (only for modes whose spec asks for notifications or SMS). */
    fun onPayment(record: PaymentRecord) {}

    /** The screen is going away (stop timers, release camera, ...). */
    fun onHide() {}
}
