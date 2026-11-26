# Code guide: every file explained

Paths: `L/` = `logic/src/main/kotlin/mobos/kiosk/logic/`, `A/` = `app/src/main/java/mobos/kiosk/`.

## Build files

| File | What it does |
|------|--------------|
| `settings.gradle.kts` | Declares modules `:logic` and `:app`. `LOGIC_ONLY=1` leaves out `:app` (for machines without the Android SDK). |
| `build.gradle.kts` | Puts the Android and Kotlin Gradle plugins on the root classpath (versions live here). |
| `gradle.properties` | JVM memory, no AndroidX. |
| `logic/build.gradle.kts` | Plain Kotlin/JVM 17 module. `org.json` is compile-only (Android provides it). |
| `app/build.gradle.kts` | applicationId `in.mobos.kiosk` (never change), minSdk 24, versionCode from CI run number, release signing from env vars, BuildConfig fields `POLICY_PUBLIC_KEY` (from `keys/policy_public.pem`) and `DEFAULT_UPDATE_URL`. Depends on `:logic` and ZXing core (QR images). |
| `app/src/main/AndroidManifest.xml` | Components and permissions; each one commented. |
| `app/src/main/res/xml/device_admin.xml` | Device admin policies (force-lock, wipe-data). |
| `.github/workflows/build.yml` | CI (docs/BUILD_AND_RELEASE.md). |

## logic/ (pure rules, unit tested)

| File | Contents |
|------|----------|
| `L/payments/Payment.kt` | `Payment` (parsed alert) and `PaymentRecord` (saved row). |
| `L/payments/PaymentParser.kt` | Whitelist `UPI_APPS`; regexes for amount (`₹/Rs/INR`), credit words, NOT-a-credit words (debits, cashback, requests, summaries…), payer name (English "X paid you", "from X", Hindi "X से"); max ₹5,00,000; `extraApps` from policy. |
| `L/payments/SmsParser.kt` | Bank header check (TRAI format + bank code list), credit/channel/negative regexes, UTR (12 digits), payer (incl. Axis `UPI/P2A/<utr>/NAME`), `isLoggable` (never OTPs). |
| `L/payments/Dedupe.kt` | Drops repeats: same UTR; app+SMS copy of one payment within 2 min (each pairs once); same source repost within 15 s. In-memory. |
| `L/payments/History.kt` | Groups records by day (Today/Yesterday/date, Hindi too), totals excluding test rows, `timeLabel` (12-hour), `formatInr` (1,25,000 style). |
| `L/payments/UpiQr.kt` | Builds `upi://pay?pa=…&pn=…&cu=INR`; parses scanned UPI QR text (hook for future QR-sticker scanning); UPI id validation. |
| `L/voice/Voice.kt` | `Announcement` (payment, token, custom, test) → `PhraseBook` (Hindi/English registered in `PhraseBooks`) → `Utterance` (text for TTS + tokens). `IndianNumbers.clipKeys` splits numbers into crore/lakh/thousand/hundred + n_0…n_99 for recorded packs; `allClipKeys` lists every clip a full pack needs. |
| `L/policy/Signature.kt` | `SignatureVerifier`: PEM public key, `SHA256withECDSA` verify. `isUsable` decides if remote mgmt is enabled. |
| `L/policy/Policy.kt` | Policy data classes, `PolicyParser` (envelope → verify → parse; https-only URLs; clamps; drops commands without devices and wipe-all), `PolicyGate` (serial newer, not expired, targeted; pending commands not yet run). |
| `L/policy/Pin.kt` | PBKDF2-SHA1 PIN hash `pbkdf2:iter:salt:hash`, constant-time compare, lockout schedule. |
| `L/device/ModeSpec.kt` | What hardware a mode needs; built-in mode ids. |
| `L/device/Restrictions.kt` | All Android user restrictions we use (with min SDK and reason), and `plan()` = which to turn on/off for (mode, locked/maintenance, SDK, SMS on, Wi-Fi free). |
| `L/device/Firewall.kt` | Allowlist: self, Google push (gms/gsf), TTS, mode companion apps, UPI apps (payment modes), extras, Play Store only in maintenance. |
| `L/device/Compat.kt` | Android version tiers (UNSUPPORTED <7, LEGACY 7.x forces firewall, OLD 8.x, OK 9+), stale security patch warning. |
| `L/device/Battery.kt` | Temperature/health/100%-too-long/low rules → OK/WARN/CRITICAL with human reasons. |
| `L/device/Updates.kt` | Install only newer versionCode, inside the night window (wraps midnight). |

Tests in `logic/src/test/kotlin/mobos/kiosk/logic/`: `PaymentParserTest`, `HistoryTest` (+`UpiQrTest`),
`VoiceTest`, `PolicyTest`, `DeviceTest`, `ToolInteropTest` (Python tool output verifies in Kotlin).

## app/core (Device Owner, background work)

| File | Contents |
|------|----------|
| `A/core/KioskApp.kt` | Application start: event log, crash logger, payment DB, voice, schedule watchdog. Keep tiny. |
| `A/core/Prefs.kt` | Every setting (mode, language, volume, kiosk/maintenance, SMS, firewall, shop, token, PIN hash + lockout, remote mgmt state, battery). Device id generated here. |
| `A/core/EventLog.kt` | Last 300 lines diary in `files/events.log`; shown in setup. |
| `A/core/DeviceOwner.kt` | `isOwner`, admin component, HomeAlias component. |
| `A/core/AdminReceiver.kt` | Device admin receiver. On provisioning complete: read QR extras (policy_url, mode, language, shop, upi, pin hash…), harden, schedule watchdog, open kiosk. |
| `A/core/ProvisioningActivities.kt` | Android 10+ setup questions: "fully managed" and "apply policies now". |
| `A/core/BootReceiver.kt` | On boot / after self-update: harden, watchdog, open kiosk. |
| `A/core/Hardening.kt` | `applyAll`: lock task allowlist/features, home screen, restrictions plan, camera, status bar, keyguard, location, stay-awake, auto-time, OS update window, SMS permission, firewall. Each step isolated + logged. `describe()` for setup panel. |
| `A/core/Maintenance.kt` | Unlock for N minutes; auto-relock; `endIfExpired` called by watchdog and screen. |
| `A/core/WatchdogJob.kt` | JobScheduler job every 15 min (persisted). Runs the checklist in `runOnce`. |
| `A/core/BatteryMonitor.kt` | Reads battery intent, tracks hours at 100%, evaluates, banner + spoken warning (hourly max). |
| `A/core/Net.kt` | HTTPS GET text (size-limited), download with SHA-256, POST JSON. |
| `A/core/RemoteSync.kt` | Fetch + verify policy.json and update.json, gate, apply settings, run commands once, trigger updates. |
| `A/core/Updater.kt` | Download APK, verify hash, lift `no_install_apps`, PackageInstaller session (silent for owner), 6-hour retry gap. |
| `A/core/InstallResultReceiver.kt` | Install result; non-owner phones get the confirm screen; failures re-harden. |
| `A/core/Heartbeat.kt` | Optional JSON POST (Supabase REST compatible). |
| `A/core/FirewallVpnService.kt` | Local VPN: allowed apps excluded, all other traffic swallowed. Rebuilt when allowlist changes. |
| `A/core/OwnerRemoval.kt` | Undo everything and clear Device Owner. |
| `A/core/UiBus.kt` | "Redraw" signal for screens. |

## app/payments

| File | Contents |
|------|----------|
| `A/payments/PaymentListenerService.kt` | NotificationListener. Whitelisted packages only, skips ongoing/summary/foreground notifications, logs to `seen`, sends to PaymentHub. Read-only. |
| `A/payments/SmsReceiver.kt` | SMS_RECEIVED; only if SMS backup on; joins multipart; bank senders only; logs credit-like only. |
| `A/payments/PaymentHub.kt` | Single entry for payments: mode check, dedupe, save, speak, notify screen; today summary; listener rebind; notification-access check. |
| `A/payments/PaymentDb.kt` | SQLite `kiosk.db`: `payments` (180 days) and `seen` (40 rows). Schema changes go in `onUpgrade` (never drop payments). |

## app/voice

| File | Contents |
|------|----------|
| `A/voice/Voice.kt` | Queue (one announcement at a time, 15 s safety timeout), engine choice (voice pack if complete and same language, else TTS), volume. `VoiceEngine` interface. |
| `A/voice/TtsEngine.kt` | Android TextToSpeech wrapper, chime (ToneGenerator), language availability, English fallback if Hindi data missing. |
| `A/voice/VoicePacks.kt` | Recorded packs in `files/voicepacks/<id>/`: manifest, clip lookup, MediaPlayer chain, install from URL/zip (hash check, zip-slip safe). |

## app/modes

| File | Contents |
|------|----------|
| `A/modes/Mode.kt` | The `Mode` interface + how to add one. |
| `A/modes/ModeRegistry.kt` | id → mode factory; unknown ids fall back to payments; `get(id).spec` is cheap. |
| `A/modes/PaymentsMode.kt` | Listening status, today's total/count, optional QR, history by date (time · name/source · amount), 7 days / 200 rows. |
| `A/modes/CustomerDisplayMode.kt` | Shop name + QR + offer; green "received" screen for 15 s. |
| `A/modes/TokenMode.kt` | Big number, Next/Back/Repeat, announces token + counter. |

## app/ui

| File | Contents |
|------|----------|
| `A/ui/HostActivity.kt` | Kiosk/HOME screen: title (7-tap door), banners (maintenance, battery, notice), mode container, remote-lock cover; enters/exits lock task; 3 s refresh. |
| `A/ui/SetupActivity.kt` | Setup panel sections (see USER_GUIDE). External screens only during maintenance. |
| `A/ui/PinGate.kt` | Create/enter PIN dialogs with lockout. |
| `A/ui/Qr.kt` | QR bitmap via ZXing. |
| `A/ui/Ui.kt` | Colours and small view helpers (`label`, `button`, `card`, `row`, `column`, `dp`). |

## tools/

| File | Use |
|------|-----|
| `tools/make_qr.py` | Setup QR (+ optional Wi-Fi, mode, language, shop, UPI id, PIN hash, policy URL). |
| `tools/policy_tool.py` | `keygen`, `sign`, `update`, `verify`, `pin`. |
| `tools/voicepack_check.py` | Check a voice pack folder, zip it, print its SHA-256. |

## Where to change common things

| Change | Where |
|--------|-------|
| New UPI app | `PaymentParser.UPI_APPS` + test (or policy `extraPaymentApps` without a release) |
| New bank code for SMS | `SmsParser.BANK_CODES` + test |
| Spoken sentence | `L/voice/Voice.kt` phrase book + `VoiceTest` |
| New language | docs/VOICE.md |
| New setting | `Prefs.kt` → `SetupActivity.kt` → (remote) `Policy.kt` + `RemoteSync.applySettings` + REMOTE_MANAGEMENT.md |
| New restriction | `Restrictions.kt` + `DeviceTest` |
| How often the watchdog runs | 15 min is Android's minimum for periodic jobs |
| History retention | `PaymentDb.KEEP_DAYS` |
| Night window default | `Prefs.updateWindowStart/End` |
