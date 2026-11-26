# Kiosk

Turns an old Android phone (Android 7 or newer) into a locked, single-purpose appliance for a
shop: a UPI payment soundbox, a customer display, or a token/queue screen. More modes can be
added later without touching the core.

No root. No custom ROM. The phone is factory reset, you tap the welcome screen 6 times, scan a
QR code, and it sets itself up as a locked kiosk ("Device Owner" mode, the same mechanism
companies use for work phones).

```
            ┌───────────────────────────── the Kiosk app ─────────────────────────────┐
            │  MODES (one runs at a time)                                             │
            │   payments soundbox · customer display · token screen · (your next one) │
            ├─────────────────────────────────────────────────────────────────────────┤
            │  CORE: Device Owner + security · voice · payments · setup panel (PIN)    │
            │        watchdog · remote policy · silent self-update · battery alerts    │
            └─────────────────────────────────────────────────────────────────────────┘
```

## What each mode does

| Mode | Id | What it shows / does |
|------|----|----------------------|
| Payments soundbox | `payments` | Announces every UPI payment from all UPI apps (PhonePe, Paytm, Google Pay, BHIM, bank apps, plus optional bank SMS) in Hindi or English, and shows the history grouped by date: Today / Yesterday / Tue, 24 Nov 2026, each row with time, payer name and amount. |
| Customer display | `customer_display` | Faces the customer: shop name, big UPI QR, an offers line. When a payment arrives: full green "₹250 received ✓ Thank you" screen. |
| Token screen | `token` | Huge "now serving" number with Next / Back / Repeat. Announces "Token number 12, counter 2". |

## Start here

| I want to… | Read |
|------------|------|
| Understand how it all fits together | [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) |
| Set up the signing key (do this first, once) | [docs/SIGNING.md](docs/SIGNING.md) |
| Build the app / understand CI and releases | [docs/BUILD_AND_RELEASE.md](docs/BUILD_AND_RELEASE.md) |
| Turn a phone into a kiosk (QR setup) | [docs/PROVISIONING.md](docs/PROVISIONING.md) |
| Use the setup panel / teach a shopkeeper | [docs/USER_GUIDE.md](docs/USER_GUIDE.md) |
| Test everything before giving it to a shop | [docs/TESTING.md](docs/TESTING.md) |
| Fix something that went wrong | [docs/RUNBOOK.md](docs/RUNBOOK.md) |
| Control phones remotely, push updates | [docs/REMOTE_MANAGEMENT.md](docs/REMOTE_MANAGEMENT.md) |
| Know what's protected and what isn't | [docs/SECURITY.md](docs/SECURITY.md) |
| Read what every file does | [docs/CODE_GUIDE.md](docs/CODE_GUIDE.md) |
| Add a new mode (khata, camera, signage…) | [docs/ADDING_A_MODE.md](docs/ADDING_A_MODE.md) |
| Add a language or a recorded voice | [docs/VOICE.md](docs/VOICE.md) |
| See planned features and how they plug in | [docs/FUTURE.md](docs/FUTURE.md) |
| Look up a word (Device Owner, lock task, …) | [docs/GLOSSARY.md](docs/GLOSSARY.md) |

## Quick start (5 steps)

1. **Signing key**: add the four GitHub secrets ([docs/SIGNING.md](docs/SIGNING.md)). Without them
   every build has a different throwaway key and phones can't update.
2. **Push to `main`** (or run the "Build" workflow by hand). GitHub Actions tests, builds and
   publishes `kiosk.apk` and `setup-qr.png` to the release called **latest**.
3. **Factory reset** the spare phone. On the first welcome screen tap the same spot **6 times**,
   connect Wi-Fi, scan `setup-qr.png`.
4. The phone downloads the app and boots into the kiosk. Tap the title **7 times** → create a PIN
   → **Maintenance** → install and sign in to your UPI business app, turn on notification access.
5. Make a ₹1 payment. You should hear "1 रुपये प्राप्त हुए" and see it in today's list.

## Repository layout

```
app/        Android app (Kotlin, no AndroidX, screens built in code)      -> docs/CODE_GUIDE.md
logic/      Plain Kotlin rules with unit tests (parsers, security plans…)  -> runs without Android SDK
tools/      make_qr.py · policy_tool.py · voicepack_check.py
keys/       PUBLIC key for remote policies (never private keys)
backend/    optional Supabase table for heartbeats
examples/   example remote policy
docs/       everything else
.github/    CI: test, build, sign, QR, release
```

## Hard rules (read before changing anything)

1. **Never change the package id `in.mobos.kiosk`.** Phones set up by QR are bound to it.
2. **Never lose or change the release signing key.** Phones refuse updates signed by another key.
3. **Never put full banking apps on a kiosk phone.** Receive-only business apps or bank SMS only.
4. **Every Device Owner call is wrapped in try/catch.** The app is the home screen; a crash on
   start = a phone stuck in a crash loop. Keep it that way.
5. **The notification listener stays read-only.** It never dismisses, taps or replies.

Commits: author Eishaan Khatri, with any helper (human or AI) as `Co-Authored-By`.
