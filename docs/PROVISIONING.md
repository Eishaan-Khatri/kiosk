# Turning a phone into a kiosk (provisioning)

"Provisioning" = making the Kiosk app the **Device Owner** of a freshly reset phone. Only a
phone with no accounts and no user setup done can get a Device Owner, so it always starts with a
factory reset. Two ways: **QR code** (normal) or **adb** (backup method).

## Before you start (checklist)

- [ ] Android **7.0 or newer** (Settings → About phone → Android version). Older can't be a kiosk.
- [ ] **Remove the Google account and the Mi/Samsung account** from the phone BEFORE resetting
      (Settings → Accounts). Otherwise "Factory Reset Protection" asks for that account after the
      reset and you're stuck until you sign in with it. On Xiaomi also turn off **Find device**.
- [ ] Battery above 50%, charger nearby.
- [ ] Wi-Fi name and password ready (or baked into the QR, see below).
- [ ] `setup-qr.png` from the SAME release as the current `kiosk.apk` (open it on your laptop screen,
      or print it). Release page: `https://github.com/Eishaan-Khatri/kiosk/releases/tag/latest`
- [ ] Signing secrets are set (docs/SIGNING.md) so the phone can update later.

## Method A: QR code

1. **Factory reset**: Settings → System → Reset → Erase all data (Samsung: General management →
   Reset → Factory data reset; Xiaomi: About phone → Factory reset).
2. On the very first **welcome / "Hi there" / language** screen, **tap the same empty spot 6 times**
   quickly.
3. A QR setup screen appears.
   - Android 7 and 8: it first asks for Wi-Fi and downloads a QR reader. Wait.
   - Android 9+: the camera opens straight away.
4. Connect to Wi-Fi if asked. Scan `setup-qr.png`.
5. The phone shows "Setting up your device…" / "This device belongs to your organisation".
   Accept. It downloads `kiosk.apk` (~2-5 MB) and installs it as Device Owner.
6. Android 10+: you may see a couple of "Your organisation…" info screens. Continue.
7. The phone finishes and opens **Kiosk** as the home screen, locked.

Then do the **first-time setup** below.

### Baking settings into the QR (optional)

```bash
pip install "qrcode[pil]"
python tools/make_qr.py kiosk.apk https://github.com/Eishaan-Khatri/kiosk/releases/download/latest/kiosk.apk \
  --wifi-ssid "ShopWifi" --wifi-password "secret" \
  --mode payments --language hi --shop-name "Sharma Store" --upi-id sharma@okaxis \
  --pin 4821 --policy-url https://example.com/policy.json --out shop-qr.png
```
- With `--wifi-*` the phone joins Wi-Fi by itself. **The Wi-Fi password is readable by anyone who
  scans the QR image**: don't share that QR.
- `--pin` stores only a hash of the PIN in the QR.
- Use the same `kiosk.apk` file that is at the URL, or the checksum won't match.

### Brand notes

**Samsung**: QR provisioning works on One UI (Android 9+) and on Android 7/8 Samsung phones.
You may see Samsung "Knox" or terms screens: accept. Some carrier models hide the 6-tap; then use
Method B.

**Xiaomi / Redmi / POCO (MIUI / HyperOS)**: Global ROMs support QR provisioning on Android 9+.
Chinese ROMs often don't (no 6-tap screen); use Method B or flash a Global ROM. After setup, MIUI
may still restrict background work; the kiosk is the home screen so it stays alive, but in
maintenance also do: Settings → Apps → Kiosk → **Autostart ON**, **Battery saver: No restrictions**,
and lock the app in the recent-apps screen. See RUNBOOK "Payments stop being announced after a while".

**Oppo / Vivo / Realme**: similar to Xiaomi (autostart + battery "allow background activity").

## Method B: adb (when QR doesn't work)

Needs a laptop with Android platform-tools (`adb`) and a USB cable.

1. Factory reset. Go through setup **skipping everything**: no Wi-Fi if possible, **no Google
   account**, no Mi/Samsung account, no fingerprint/PIN.
2. Settings → About phone → tap **Build number** 7 times → Developer options → **USB debugging ON**.
   Xiaomi: also "USB debugging (Security settings)" ON (needs a SIM/Mi account on some models;
   if so, use QR or skip that model).
3. Install and set owner:
   ```bash
   adb install kiosk.apk
   adb shell dpm set-device-owner in.mobos.kiosk/mobos.kiosk.core.AdminReceiver
   ```
   Success prints `Success: Device owner set to package ComponentInfo{in.mobos.kiosk/...}`.
4. Open Kiosk once (it becomes the home screen and turns USB debugging OFF by itself).

Errors:
- `Not allowed to set the device owner because there are already some accounts on the device` →
  Settings → Accounts, remove all, try again (some phones have hidden accounts; reset again and
  skip all account screens).
- `already several users on the device` → remove guest/second users, or reset again.
- `Unknown admin` → wrong component name or the app isn't installed.

## First-time setup (after either method)

1. On the Kiosk screen, **tap the title 7 times** → **create a setup PIN** (write it down!).
2. **Maintenance → Start maintenance (30 min)**. The kiosk unlocks.
3. **Wi-Fi settings** if not connected.
4. **Open Play Store**. Play needs a Google account to download apps. Two options:
   - Recommended: install the UPI business app with the account, then remove the account after
     (Settings → Accounts) before maintenance ends. Payment alerts keep working without an account.
   - Or ask for the business app APK from the provider (not recommended unless official).
5. Open the UPI **business** app (PhonePe Business, Paytm for Business, Google Pay for Business…),
   sign in with the shop's number. **Receive-only** business apps: never install a full banking app.
6. **Notification access settings** → turn ON for **Kiosk**.
   Android 13+: if the switch is greyed out ("restricted setting"), see RUNBOOK.
7. **Text-to-speech settings** → Speech Services by Google → Install voice data → **Hindi**.
8. Back in setup: **Language & voice → 🔊 Test sound**. Set volume.
9. **Payments → Test payment** (marked as test). Then make a real ₹1 payment to the shop.
10. **Mode**: pick the mode. **Shop**: name, UPI ID, offers line.
11. **Maintenance → Lock kiosk now** (or it locks itself when the timer ends).
12. Write the **Device id** (Device section) on a sticker on the back of the phone.

## Taking a phone OUT of kiosk mode

- Setup panel → Danger zone → **Remove Device Owner**. Locks removed; the app becomes normal and
  can be uninstalled. Or:
- Factory reset from **recovery mode** (power + volume up on most phones). Settings-reset is
  blocked by the kiosk on purpose; recovery reset always works. Any accounts (FRP) still apply.
