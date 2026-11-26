package mobos.kiosk.ui

import android.app.Activity
import android.app.AlertDialog
import android.text.InputType
import android.widget.EditText
import android.widget.Toast
import mobos.kiosk.core.EventLog
import mobos.kiosk.core.Prefs
import mobos.kiosk.logic.policy.Pin
import mobos.kiosk.logic.policy.PinLockout

/**
 * Protects the setup panel. First time: asks to CREATE a PIN (4-12 digits, typed twice).
 * After that: asks for the PIN. 5 wrong tries -> wait 1 min, then 2, 4, 8 ... up to 1 hour.
 * Forgot the PIN? Push a new setupPinHash with a remote policy, or factory reset (docs/RUNBOOK.md).
 */
object PinGate {

    fun ask(a: Activity, onOk: () -> Unit) {
        val p = Prefs(a)
        if (p.pinHash.isNullOrEmpty()) create(a, onOk) else enter(a, onOk)
    }

    private fun field(a: Activity, hint: String) = EditText(a).apply {
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        this.hint = hint
        textSize = 22f
    }

    private fun enter(a: Activity, onOk: () -> Unit) {
        val p = Prefs(a)
        val wait = p.pinLockedUntil - System.currentTimeMillis()
        if (wait > 0) {
            Toast.makeText(a, "Too many wrong PINs. Try again in ${wait / 60_000 + 1} min.", Toast.LENGTH_LONG).show()
            return
        }
        val f = field(a, "Setup PIN")
        AlertDialog.Builder(a)
            .setTitle("Enter setup PIN")
            .setView(f)
            .setPositiveButton("OK") { _, _ ->
                if (Pin.verify(f.text.toString(), p.pinHash)) {
                    p.pinFails = 0
                    onOk()
                } else {
                    p.pinFails = p.pinFails + 1
                    val lock = PinLockout.waitMillis(p.pinFails)
                    if (lock > 0) p.pinLockedUntil = System.currentTimeMillis() + lock
                    EventLog.add("pin", "wrong PIN (${p.pinFails} in a row)")
                    Toast.makeText(a, "Wrong PIN", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    fun create(a: Activity, onOk: () -> Unit) {
        val box = a.column(8)
        val f1 = field(a, "New PIN (4-12 digits)")
        val f2 = field(a, "Same PIN again")
        box.addView(a.label("Choose a PIN for the setup panel. Write it down somewhere safe.", 14f, color = C.MUTED))
        box.addView(f1); box.addView(f2)
        AlertDialog.Builder(a)
            .setTitle("Create setup PIN")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                val pin = f1.text.toString()
                when {
                    !Pin.isValidPin(pin) -> Toast.makeText(a, "PIN must be 4-12 digits", Toast.LENGTH_LONG).show()
                    pin != f2.text.toString() -> Toast.makeText(a, "The two PINs don't match", Toast.LENGTH_LONG).show()
                    else -> {
                        Prefs(a).pinHash = Pin.hash(pin)
                        EventLog.add("pin", "setup PIN set")
                        onOk()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
