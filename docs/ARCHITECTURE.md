# Architecture

## Big picture

```
┌──────────────────────────────── Android phone (Device Owner = Kiosk app) ───────────────────────────────┐
│                                                                                                          │
│  UPI business app ──notification──▶ PaymentListenerService ─┐                                           │
│  Bank (SIM) ────────────SMS───────▶ SmsReceiver ────────────┼─▶ PaymentHub ─▶ PaymentDb (SQLite)         │
│  Setup "Test payment" ──────────────────────────────────────┘      │   │                                 │
│                                                                     │   └─▶ Voice ─▶ TTS / voice pack     │
│                                                                     ▼                                     │
│  HostActivity (HOME + lock task) ── shows current Mode ── PaymentsMode / CustomerDisplayMode / TokenMode │
│      │ 7 taps + PIN                                                                                       │
│      ▼                                                                                                    │
│  SetupActivity ── changes Prefs ──▶ Hardening.applyAll (restrictions, camera, firewall, home, …)        │
│                                                                                                          │
│  WatchdogJob (every ~15 min, survives reboot)                                                           │
│      ├─ Maintenance.endIfExpired   ├─ Hardening.applyAll   ├─ BatteryMonitor.check                       │
│      ├─ PaymentHub.rebindListener  ├─ RemoteSync (policy.json, update.json) ─▶ Updater (silent install)  │
│      └─ Heartbeat (optional)       └─ trim old data                                                      │
│                                                                                                          │
│  BootReceiver (boot / after update) ─▶ Hardening + Watchdog + open kiosk                                │
│  FirewallVpnService (always-on VPN, drops traffic of non-allowed apps)                                   │
└──────────────────────────────────────────────────────────────────────────────────────────────────────────┘
          outbound HTTPS only ▲ policy.json / update.json / voice pack / heartbeat
```

## Two modules

- **`logic/`**: plain Kotlin. *What* should happen: parse a notification, group history, build the
  sentence to speak, which restrictions a mode gets, is this policy valid, is the battery too hot.
  No Android imports, so it's fast to test on any PC (`LOGIC_ONLY=1 ./gradlew :logic:test`).
- **`app/`**: Android glue. *Doing* it: calling DevicePolicyManager, drawing screens, playing sound,
  downloading files.

Rule: if a piece of code makes a decision, put it in `logic/` with a test. If it touches Android, put
it in `app/` and keep it thin.

## Key design decisions (and why)

| Decision | Why |
|----------|-----|
| Device Owner via QR, no root/ROM | Works on stock phones, reversible, no bootloader unlock, no warranty issues |
| One app, many modes | Shared core (security, updates, voice) is written once; a mode is a single file |
| No AndroidX / no XML layouts | Tiny APK, fewer dependencies to break, every screen readable in one file, works on Android 7 |
| SharedPreferences + SQLite (built-in) | No libraries, survives updates, simple |
| Signed static policy files instead of a server | Nothing to host or pay for, no inbound ports, phones can't be hijacked by whoever controls the URL |
| Watchdog via JobScheduler | Survives reboots and doze; no foreground-service notification needed |
| Everything wrapped in try/catch around DPM | The app is the home screen; any crash could loop forever |
| Voice as tokens | Same sentence can be spoken by TTS or by recorded clips (regional/own voice) |
| History grouped by date, no QR by default | Shop owners asked to see who paid and when, not the QR |

## Data flow for one payment

1. Customer pays the shop's UPI QR (printed sticker).
2. The UPI business app on the kiosk phone posts "₹250 received from Rahul".
3. Android delivers it to `PaymentListenerService` (we have notification access).
4. Package is whitelisted → `PaymentParser.parse` → `Payment(250.0, "PhonePe Business", "Rahul")`.
5. Raw text logged to `seen` table (for parser fixes).
6. `PaymentHub.onPayment` → `Dedupe` (skip if same UTR / app+SMS copy) → insert row → `Voice.say`.
7. `HindiPhrases` builds "250 रुपये प्राप्त हुए" + tokens → TTS (or voice pack) plays chime + sentence.
8. Current mode's `onPayment` redraws (payments list / green "received" screen).

## Security state machine

```
        QR setup                      7 taps + PIN → "Start maintenance"
 (reset) ───────▶  LOCKED (kiosk) ◀──────────────────────────────────────▶ MAINTENANCE (unlocked, timer)
                       ▲   │                        timer ends / "Lock now" / policy kiosk=true
         policy unlock │   │ policy/command lock
                       │   ▼
                    REMOTE-LOCKED (cover screen, PIN or unlock command)

 "Remove Device Owner" (setup or command) ──▶ normal phone, app can be uninstalled
```
