# Runbook: what to do when something goes wrong

**First step for almost everything:** open the setup panel (tap the title 7 times → PIN) and
read the **Event log** (newest first) and **Notifications / SMS seen**. Most problems explain
themselves there. Watch for lines tagged `CRASH`, `hardening`, `remote`, `update`, `firewall`.

Index:
1. [Payments not announced](#1-payments-not-announced)
2. [Payments stop being announced after a while (Xiaomi etc.)](#2-payments-stop-being-announced-after-a-while)
3. [Wrong amount / name, or a non-payment was announced](#3-wrong-amount-or-name-or-a-non-payment-was-announced)
4. [Same payment announced twice](#4-same-payment-announced-twice)
5. [No sound / English instead of Hindi](#5-no-sound-or-english-instead-of-hindi)
6. [Notification access switch is greyed out (Android 13+)](#6-notification-access-switch-is-greyed-out)
7. [Play Protect blocks the app](#7-play-protect-blocks-the-app)
8. [QR provisioning fails](#8-qr-provisioning-fails)
9. [Stuck in kiosk / forgot the PIN](#9-stuck-in-kiosk-or-forgot-the-pin)
10. [App crashes in a loop / boot loop](#10-app-crashes-in-a-loop)
11. [No internet after turning on the firewall](#11-no-internet-after-turning-on-the-firewall)
12. [Phone doesn't update itself](#12-phone-doesnt-update-itself)
13. [Remote policy not applied](#13-remote-policy-not-applied)
14. [Battery hot / swelling](#14-battery-hot-or-swelling)
15. [Screen turns off / phone shows lock screen](#15-screen-turns-off)
16. [Wi-Fi changed / shop can't connect](#16-wi-fi-changed)
17. [CI build red](#17-ci-build-red)
18. [Phone lost or stolen](#18-phone-lost-or-stolen)
19. [Factory reset protection after reset](#19-factory-reset-protection)
20. [Collecting information to fix a hard bug](#20-collecting-information-for-a-hard-bug)
21. [UPI app says "update required" / stops working](#21-upi-app-needs-an-update)
22. [UPI app logged out or can't sign in](#22-upi-app-logged-out)

---

## 1. Payments not announced

Work down the list:
1. **Status line on the payments screen** says "Notification access is OFF" → Maintenance →
   Notification access settings → turn ON Kiosk (see #6 if greyed out).
2. **Is the UPI app's own notification showing?** Open the UPI business app's settings and the
   phone's Settings → Apps → (UPI app) → Notifications: must be ON. No notification = nothing to read.
   Also: is the business app signed in on THIS phone? Many apps only notify one device.
3. **Setup → Notifications / SMS seen**:
   - Nothing listed → the listener isn't getting notifications. Toggle notification access OFF and
     ON, then "Run watchdog now". Restart the phone. On Xiaomi see #2.
   - Listed with ✘ → the parser didn't recognise the text. See #3.
   - Listed with ✔ but silent → see #5.
4. **Mode**: token mode ignores payments by design. Use payments or customer display.
5. **Firewall ON?** Turn it OFF and test. If that fixes it, see #11.
6. **Internet**: UPI apps get alerts via Google push. Phone needs internet; check Wi-Fi.
7. **Bank SMS backup** as a safety net: Payments → Bank SMS backup ON (needs a SIM that gets the
   shop account's bank SMS).

## 2. Payments stop being announced after a while

Phone makers (Xiaomi/MIUI, Oppo, Vivo, Realme, some Samsung) kill background apps to save battery,
and sometimes silently disconnect notification listeners.
- The watchdog asks Android to reconnect the listener every 15 min and whenever the screen resumes.
- In maintenance:
  - **Xiaomi**: Settings → Apps → Manage apps → Kiosk → **Autostart ON**; **Battery saver → No
    restrictions**; Other permissions → all allowed. Settings → Battery → turn off "Battery saver"/
    "Ultra battery saver". In recents, long-press Kiosk → lock icon.
  - **Samsung**: Settings → Battery → Background usage limits → **Never sleeping apps** → add Kiosk
    (and the UPI app). Turn off "Put unused apps to sleep".
  - **Oppo/Realme/Vivo**: Battery → App battery management → Kiosk → Allow background activity,
    Allow auto launch.
  - Do the SAME for the UPI business app: if it's killed, it never posts the notification.
- Keep the phone on the charger. Low battery modes kill apps.
- https://dontkillmyapp.com has steps for every brand.

## 3. Wrong amount or name, or a non-payment was announced

UPI apps change their notification wording. Fix the parser:
1. Setup → **Notifications / SMS seen** → long-press to copy the exact title and text of the bad one.
2. Open `logic/src/test/kotlin/mobos/kiosk/logic/PaymentParserTest.kt` and add a test, e.g.:
   ```kotlin
   @Test fun phonepeNewWording() = assertEquals(150.0, app("com.phonepe.app", "₹150 credited", "Paid by Rahul via UPI"))
   ```
   For something that must NOT be announced, expect `null`.
3. Run `LOGIC_ONLY=1 ./gradlew :logic:test` → it fails.
4. Edit `logic/src/main/kotlin/mobos/kiosk/logic/payments/PaymentParser.kt`:
   - New "received" word → add to `CREDIT`.
   - Something announced that isn't a payment ("cashback", "collection") → add a word to `NOT_A_CREDIT`.
   - New app → add its package to `UPI_APPS` (package from its Play Store URL `?id=...`).
   - Name not found → adjust `PAYER_*` regexes.
5. Run tests until all pass (old cases too!). Push → CI builds → phones update.
Quick fix without a new build: a remote policy can add a new app package with `"extraPaymentApps"`.

## 4. Same payment announced twice

Normal duplicate sources are filtered (same UTR, app + SMS within 2 min, repeat within 15 s).
If two different apps both notify for the same payment (e.g. PhonePe consumer AND PhonePe Business
on one phone): uninstall or mute the one you don't need. If a bank SMS has a different amount
format, add a test in PaymentParserTest `dedupe` and adjust `Dedupe.kt` windows.

## 5. No sound or English instead of Hindi

- Media volume: Setup → Volume +, then 🔊 Test sound. Check the phone isn't on a Bluetooth speaker.
- "Hindi voice data is not installed" shown in setup → Maintenance → Text-to-speech settings →
  preferred engine "Speech Services by Google" → Install voice data → Hindi (हिन्दी).
  If Speech Services is missing, install it from Play Store ("Speech Recognition & Synthesis").
- Event log `text-to-speech not available` → no TTS engine; install Speech Services.
- Old phones' speakers are quiet: use a small AUX/USB speaker.
- If a recorded voice pack is selected but some clip is missing, that announcement uses TTS.

## 6. Notification access switch is greyed out

Android 13+ blocks "restricted settings" for apps installed from files. Apps installed by QR
provisioning are normally NOT restricted. If it happens (e.g. installed by hand on a test phone):
Settings → Apps → Kiosk → ⋮ (top right) → **Allow restricted settings** → then turn on access.
The ⋮ menu only appears after you tried to turn the switch on once.

## 7. Play Protect blocks the app

Play Protect in India blocks/warns about sideloaded apps that ask for notification access or SMS.
- **QR provisioning and adb installs avoid this.** Use them for shop phones.
- On a normal test phone: in the Play Protect dialog → "More details" → "Install anyway". Or
  temporarily turn off: Play Store → profile → Play Protect → ⚙ → Scan apps with Play Protect OFF.
- Never ask a shopkeeper to turn off Play Protect on their personal phone.

## 8. QR provisioning fails

| Message / symptom | Cause | Fix |
|-------------------|-------|-----|
| No QR screen after 6 taps | Tapping wrong screen/too slow, or ROM lacks it (Chinese MIUI, some carrier models) | Tap 6× quickly on the first welcome screen; else use adb (PROVISIONING.md Method B) |
| "Can't set up device. Contact your IT admin" right after download | APK checksum doesn't match the QR (APK at "latest" was rebuilt) | Use `setup-qr.png` from the SAME release as the APK; or make a fresh QR |
| "Couldn't download" | No internet / Wi-Fi captive portal / URL wrong | Use plain Wi-Fi with internet; test the URL in a browser |
| "Device admin component not found" | Wrong component name in QR | Must be `in.mobos.kiosk/mobos.kiosk.core.AdminReceiver` (make_qr.py does this) |
| "This app is incompatible" / parse error | Android older than 7, or broken download | Check Android version |
| Asks for previous Google account | Factory Reset Protection | See #19 |
| Setup finishes but app shows "Device Owner: NO" | Provisioning fell back to normal setup | Reset and redo; check event log `provisioning complete` |

## 9. Stuck in kiosk or forgot the PIN

- **Know the PIN**: Setup → Maintenance (30 min, unlocks everything) or Danger zone → Remove Device Owner.
- **Forgot the PIN, remote management works**: push a policy with a new
  `"setupPinHash"` (`python tools/policy_tool.py pin 1234`).
- **Too many wrong PINs**: wait (1 min, 2, 4… max 1 h). The wait survives restarts.
- **Forgot the PIN, no remote**: factory reset from **recovery mode**: power off → hold
  Power + Volume Up (Samsung: Power + Volume Up, with USB cable plugged in on newer models;
  Xiaomi: Power + Volume Up → "Wipe data") → Wipe data/factory reset. Then re-provision.
  Recovery reset is intentionally NOT blocked.
- **Need Settings for a minute**: use Maintenance, never Remove Device Owner, if you want to keep the kiosk.

## 10. App crashes in a loop

Because Kiosk is the home screen, a crash on start can repeat. Defences: every Device Owner call
is wrapped, and crashes are written to the Event log as `CRASH ...`.
1. If the screen flickers but you can reach the setup panel: read `CRASH` lines, report them.
2. Power menu (long-press power, still allowed in kiosk) → **Restart**.
3. Bad update? Push a fixed build (higher versionCode). Phones fetch updates every poll interval
   even if the UI crashes, because the watchdog runs separately… unless the crash is in
   `KioskApp.onCreate`. Keep that function tiny.
4. Last resort: recovery-mode factory reset and re-provision.
5. To read crash logs by USB you need adb, which the kiosk disables. Start maintenance first
   (USB debugging can then be enabled in Developer options), then `adb logcat | grep Kiosk`.

## 11. No internet after turning on the firewall

The firewall is "always-on with lockdown": if it misbehaves, apps lose internet (fail closed).
- Setup → Security → App firewall OFF. If Setup is unreachable remotely, push policy `"firewall": false`.
  (Policy fetch uses the Kiosk app itself, which is always allowed.)
- Payments silent but other things fine → the UPI app or Google Play services isn't allowed.
  Built-in allowed: Kiosk, `com.google.android.gms`, `com.google.android.gsf`, Google TTS, all
  known UPI apps. Add others with policy `"firewallAllow": ["com.example.app"]`.
- Android 7 phones get the firewall forced ON (old, unpatched OS). Same fixes apply.
- Event log `firewall: could not start (no VPN consent)`: the phone isn't Device Owner, or the OEM
  blocks always-on VPN. Turn the firewall off on that model.

## 12. Phone doesn't update itself

Check in order (Setup → Remote management shows the last result):
1. Was the APK built with secrets? A throwaway-key APK can't update a release-key APK or vice versa.
   Event log shows `install failed: status ... INSTALL_FAILED_UPDATE_INCOMPATIBLE` → signature mismatch → re-provision.
2. Does `keys/policy_public.pem` exist in the build the phone runs, and is `POLICY_PRIVATE_KEY` set
   in GitHub? Otherwise `update.json` isn't published ("Remote management is off" in setup).
3. Release page has `update.json`? Its versionCode must be higher than the phone's (Setup → Device).
4. Updates install only between **02:00 and 05:00** (configurable: policy `updateWindowStart/End`, minutes)
   unless the phone is in maintenance. Use "Check for policy and updates now" during maintenance.
5. `REJECTED: checksum mismatch` → the APK at the URL changed after update.json was signed
   (e.g. a rebuild raced). Re-run the CI build.
6. A failed version is retried after 6 hours.

## 13. Remote policy not applied

Setup → Remote management → "Check… now", read the result:
- `failed (HTTP 404)` → URL wrong / file not public.
- `failed (bad signature)` → signed with a different private key, or the file was edited after signing.
  Re-sign with `policy_tool.py sign`.
- `no change (serial 5 is not newer than 5)` → bump `"serial"`.
- `no change (not for this device)` → `"devices"` doesn't include this phone's id (or `"*"`).
- `no change (policy expired)` → fix `"expires"`.
- `failed (only https:// URLs are allowed…)` → use https.
- Commands run once per id. Re-running needs a NEW id.

## 14. Battery hot or swelling

Banner shows 🔥 and the phone speaks a warning (max once an hour) when critical.
- ≥ 45 °C: move out of sun / away from the stove or other electronics; remove the case.
- ≥ 50 °C or "battery failed": unplug, power off, inspect. **A swollen battery (bulging back,
  lifted screen) is a fire risk: stop using the phone, don't charge it, recycle it properly.**
- "On charge at 100% for 72h+": use a timer plug (e.g. 2 h on / 4 h off) or a charger with
  battery protection. Samsung: Settings → Battery → "Protect battery" (85% limit) helps a lot.

## 15. Screen turns off

- Screen stays on while charging (Device Owner sets "stay awake"). Unplugged = normal timeout.
- If a lock screen appears: the kiosk disables the keyguard; if a PIN/pattern was set before
  provisioning, it remains; remove it in maintenance (Settings → Lock screen → None).
- After a remote `lock` command the phone shows "locked by its owner": unlock with PIN or an `unlock` command.

## 16. Wi-Fi changed

Wi-Fi settings are locked in kiosk. Options: Setup → Maintenance → Wi-Fi settings; or Setup →
Security → "Shop can change Wi-Fi without PIN: YES" (still needs a way to reach Settings, so
maintenance is simplest); or a policy with `"allowWifiChange": true`.

## 17. CI build red

See BUILD_AND_RELEASE.md "Reading a failed build".

## 18. Phone lost or stolen

1. Policy with a `lock` command for that device id → it shows the locked cover and blocks use.
2. If it can't be recovered: `wipe` command naming that device id (never `*`) → factory reset.
   Both run the next time the phone is online and polls (default every 60 min).
3. Sign the shop's UPI business account out from another device and change its password/PIN.
4. Since no secrets are stored on the phone, nothing else needs rotating.

## 19. Factory reset protection

After a reset, Android asks for the Google (or Mi) account that was on the phone. Sign in with
it, finish setup, remove the account in Settings → Accounts, and reset again. Always remove
accounts BEFORE resetting a phone for kiosk use. Kiosk phones in use have no Google account
(blocked by `no_modify_accounts`) so they never get FRP-locked by the kiosk itself… unless an
account was added during maintenance and not removed.

## 20. Collecting information for a hard bug

1. Setup → Event log: long-press, select all, copy. Same for Notifications / SMS seen.
2. Setup → Device: app version, Android version, model.
3. What happened, when (time), what you expected.
4. If possible (maintenance + USB debugging on a test phone): `adb logcat -d > log.txt`.
Open a GitHub issue with all of that (remove customer names).

## 21. UPI app needs an update

While the kiosk is locked, installs (including Play Store updates) are blocked, and with no Google
account Play can't auto-update anyway. Plan a **monthly maintenance visit** (or remote `maintenance`
command + a call to the shop):
1. Setup → Maintenance → Open Play Store → sign in with a Google account if needed.
2. Update the UPI business app (and "Speech Services by Google").
3. Remove the Google account again (Settings → Accounts), then Lock kiosk now.
4. Make a ₹1 test payment.

## 22. UPI app logged out

Some apps add an Android account or need a fresh OTP login. Accounts are blocked while locked
(`no_modify_accounts`). Start maintenance, sign in again (OTP comes to the shop owner's phone),
lock. If it keeps happening on one app, note it in the event log/issue; that app may not like
being on a second device.
