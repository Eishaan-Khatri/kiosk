# Adding a new mode

Example: a **Khata (udhaar) book** mode. Same steps for any mode on the list in FUTURE.md.

## 1. Decide what it needs

Write down which hardware the mode needs. Ask for the minimum: everything you don't ask for is
switched OFF by the security layer.

```kotlin
ModeSpec(
    id = "khata",          // stable forever; stored in settings and policies
    camera = false,
    microphone = false,    // true for voice billing
    sms = false,
    notifications = false, // true if it reacts to UPI payments
    location = false,
    bluetooth = false,     // true for a Bluetooth printer
    companionApps = emptyList(), // other apps it must open inside the kiosk
)
```

If it's a new id used in several places, add it to `logic/.../device/ModeSpec.kt` → `ModeIds`.

## 2. Put the rules in logic/ with tests

Anything that decides something (balances, reminder wording, parsing "2 Maggi 1 doodh") goes in
`logic/src/main/kotlin/mobos/kiosk/logic/<area>/`, with a test in `logic/src/test/...`.
Run `LOGIC_ONLY=1 ./gradlew :logic:test`.

## 3. Write the mode

`app/src/main/java/mobos/kiosk/modes/KhataMode.kt`:

```kotlin
package mobos.kiosk.modes

import android.view.View
import mobos.kiosk.logic.device.ModeSpec
import mobos.kiosk.ui.HostActivity
import mobos.kiosk.ui.column
import mobos.kiosk.ui.label

class KhataMode : Mode {
    override val spec = ModeSpec("khata")
    override fun title(language: String) = if (language == "hi") "खाता बही" else "Khata book"

    private lateinit var host: HostActivity

    override fun createView(host: HostActivity): View {
        this.host = host
        val col = host.column(16)
        col.addView(host.label("Customers who owe money", 20f, bold = true))
        // build your screen here
        return col
    }

    override fun refresh() { /* redraw from data; called every 3 s and on changes */ }
    override fun onHide() { /* stop timers, release camera */ }
}
```

Rules:
- The constructor must NOT touch Android (the registry creates modes just to read `spec`).
  Do Android work in `createView`.
- Wrap risky calls in try/catch. A crash here crashes the home screen.
- Store data: small settings in `Prefs`, lists in your own SQLite table (copy `PaymentDb`).
- Speak with `Voice.say(host, Announcement.Custom("..."))`, or add a new `Announcement` type +
  phrases in `logic/.../voice/Voice.kt` so recorded voice packs can say it too.
- React to payments: set `notifications = true` / `sms = true` and override `onPayment`.

## 4. Register it

`app/src/main/java/mobos/kiosk/modes/ModeRegistry.kt`:
```kotlin
"khata" to { KhataMode() },
```

## 5. Settings for the mode (if any)

Add properties to `core/Prefs.kt`, a section in `ui/SetupActivity.kt`, and (for remote control)
fields in `logic/.../policy/Policy.kt` `PolicySettings` + `PolicyParser.parse` + `RemoteSync.applySettings`.
Document them in REMOTE_MANAGEMENT.md.

## 6. Permissions

- Runtime permissions (camera, mic, location): add `<uses-permission>` to the manifest and grant
  silently in `Hardening.applyAll` with `dpm.setPermissionGrantState(...)` when the mode is active.
- Network needed? It goes through the firewall: add hostnames' apps (if external) to
  `companionApps` or `firewallAllow`.

## 7. Test

- Unit tests green.
- Setup panel → Mode → pick it. Check the "Security → Currently enforced" list matches what you expect
  (e.g. camera off for khata).
- Switch back to payments; make sure nothing of your mode keeps running.
- Add a section to docs/TESTING.md and docs/USER_GUIDE.md.

## Bigger modes (camera, sensors, cloud AI)

- **Camera modes** (counter camera, stock watcher, attendance): use `android.hardware.camera2`,
  set `camera = true`, keep processing on-device, send only alerts. Old phones overheat with the
  camera on 24/7: check BatteryMonitor alerts.
- **Background work** that must run with the screen off: use JobScheduler (copy `WatchdogJob`),
  or a foreground service with a type (`camera`, `microphone`, `location`) declared in the manifest
  (required on Android 14).
- **Cloud features** (WhatsApp reminders, AI): call your own backend over HTTPS. Never ship an API
  key in the APK; the backend holds keys and the phone authenticates with something revocable.
