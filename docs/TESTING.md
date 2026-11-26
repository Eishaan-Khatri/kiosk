# Testing

## 1. Automatic tests (every push, ~2 min)

`./gradlew :logic:test` (CI) or `LOGIC_ONLY=1 ./gradlew :logic:test` (no Android SDK). 43+ tests:

| Test file | Covers |
|-----------|--------|
| `PaymentParserTest` | Real notification texts from UPI apps (accepted and rejected), payer names, bank SMS accepted/rejected, UTR, dedupe sequences |
| `HistoryTest` / `UpiQrTest` | Grouping by date, Hindi labels, test rows not counted, 12-hour times, Indian number format, UPI links |
| `VoiceTest` | Exact Hindi/English sentences, clip tokens, number splitting |
| `PolicyTest` | Signed policy round trip, tampered/other-key/http rejected, serial/expiry/target gate, commands, PIN, lockout |
| `DeviceTest` | Restriction plans per mode/SDK/maintenance, compat tiers, battery levels, update windows, firewall allowlist |
| `ToolInteropTest` | Python `policy_tool.py` signatures and PIN hashes verify in Kotlin |

Add a test with EVERY parser fix (RUNBOOK #3).

## 2. Manual test on a normal phone (no reset needed)

Good for UI and voice. Use your current phone or any spare.
1. Download `kiosk.apk` from the release, install (allow "unknown apps"; Play Protect → Install anyway).
2. Open Kiosk. Setup opens by itself with "Getting started" (later: ⚙ Setup at top right; no PIN on a normal install).
3. Language & voice → Test sound (Hindi, then English).
4. Payments → Test payment ×3 → main screen shows them under Today with "(test)", not counted in total.
5. Notification access → ON (Android 13: Allow restricted settings first). Receive ₹1 on a UPI app
   installed on that phone → announced and listed with payer name.
6. Mode → Customer display (set Shop name + UPI ID first) → QR visible; Test payment → green screen.
7. Mode → Token → Next ×3 → hears "टोकन नंबर 3". Back → 2 (silent). Repeat.
Device Owner features show as "not owner" here; that's expected.

## 3. Full test on a provisioned phone (do before every shop install)

Use the old Mi or Samsung after PROVISIONING.md.

### Kiosk lock
- [ ] Boots straight into Kiosk after restart (power menu → Restart).
- [ ] Home, back, recents do nothing; status bar can't be pulled down.
- [ ] Long-press power shows only the power menu (Restart works).
- [ ] 7 taps + wrong PIN ×5 → "Too many wrong PINs" wait.
- [ ] Settings can't be opened from setup unless maintenance is on.

### Security (Setup → Security → "Currently enforced" list should show these)
- [ ] Developer options: USB debugging can't be enabled (in maintenance it can).
- [ ] Plug into a laptop: no file transfer.
- [ ] Play Store install button fails/blocked while locked; works in maintenance.
- [ ] Settings → Reset options greyed out (in maintenance only).
- [ ] Safe mode: long-press "Power off" doesn't offer safe mode (Android 6+).
- [ ] Camera app (in maintenance it works; locked: "camera disabled by admin").

### Maintenance
- [ ] Start → banner "Maintenance… N min"; Settings/Play/UPI apps open.
- [ ] Wait for timer (or set 1 min via policy) → locks itself; restrictions back.

### Payments
- [ ] Real ₹1 from another phone → voice within ~5 s, row with name & time under Today.
- [ ] Two quick payments of the same amount from two people → both announced.
- [ ] SMS backup ON + bank SMS for the same payment → announced once.
- [ ] After 2-3 h idle (screen on, charging) → still announces (Xiaomi killer check).
- [ ] After restart → still announces without opening anything.
- [ ] Notifications seen list shows the raw texts.

### Firewall
- [ ] Turn ON → payments still announced (test ₹1); event log "firewall: on, N apps allowed".
- [ ] Turn OFF again (or keep ON per shop).

### Battery
- [ ] Event log shows no battery alert at room temperature.

### Remote (if policy key set up)
- [ ] Policy with `"message": "Test"` → banner appears after "Check now".
- [ ] Policy with `lock` command for this device id → cover appears; PIN unlock works.
- [ ] New CI build → during maintenance "Check now" → app updates itself, version number goes up.

### Take back
- [ ] Danger zone → Remove Device Owner → phone behaves normally; app uninstallable.

## 4. Xiaomi-specific checks
- [ ] Settings → Apps → Kiosk → Autostart ON, Battery saver: No restrictions (in maintenance).
- [ ] Same for the UPI business app.
- [ ] Overnight test: payments announced next morning without touching the phone.

## 5. Recording results

Copy the checklist into a note per phone: model, Android version, date, app version, pass/fail,
event log excerpt for failures. Good phones go to shops; models that fail the overnight test need
the RUNBOOK #2 steps or should be avoided.
