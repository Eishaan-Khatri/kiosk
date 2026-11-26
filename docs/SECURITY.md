# Security

## What we protect against

| Threat | Protection |
|--------|-----------|
| Someone at the counter uses the phone for other things | Lock task (pinned app), home screen = kiosk, status bar off, no back/recents, setup behind 7 taps + PIN with lockout |
| Installing malware / spy apps | `no_install_apps`, `no_install_unknown_sources`, `no_uninstall_apps`, USB debugging off, no USB file transfer, no SD cards |
| Bypassing the kiosk via safe mode / reset / new user | `no_safe_boot`, `no_factory_reset` (Settings), `no_add_user`, `no_network_reset` |
| Fake "₹500 received" notification from another app | Only whitelisted package names are trusted (Android guarantees the package name of a notification) |
| Fake bank SMS from a phone number | Only TRAI bank headers (AX-HDFCBK…) with a known bank code; numbers rejected |
| Reading OTPs / private messages | Listener ignores all non-UPI apps; SMS log only keeps credit-looking bank SMS, never OTPs; nothing is uploaded |
| The app being abused to act on notifications | Listener is read-only: never dismisses, taps, replies, or opens PendingIntents |
| Network attacks / data leaks | HTTPS only (cleartext disabled), outbound only (no open ports), optional app firewall (only allowlisted apps get internet), no user CA certificates (`no_config_credentials`), no other VPNs |
| Fake remote commands / malicious update | Policies and update manifests must be signed by your private key (ECDSA P-256); serial numbers stop replays; APK SHA-256 checked; Android checks the APK signature matches |
| Stolen phone | Remote `lock` and `wipe`; no secrets stored on the device; payments app account can be signed out from elsewhere |
| Old, unpatched Android (7.x) | Firewall forced on; warnings in setup; Android < 7 refused |
| Unused hardware as spy tools | Camera, mic, Bluetooth, location, SMS, tethering off unless the mode needs them |
| Battery fire | Temperature/health alerts, spoken warning when critical, guidance in RUNBOOK |
| Time tampering (fake payment times) | Automatic time enforced; date/time settings locked (Android 9+) |
| Accounts on the device | `no_modify_accounts` (no Google account needed for alerts); account-based FRP avoided |

## Rules that must never be broken

1. **Never install full banking or wallet apps that can SEND money.** Only receive-only business
   apps (PhonePe Business, Paytm for Business, Google Pay for Business…) or bank SMS. If the phone
   is stolen, nobody can move money out.
2. **No secrets on the phone or in the repo.** The phone has only public keys. The PIN is stored as
   a slow salted hash. Signing keys live in GitHub secrets and offline backups.
3. **Every remote change is signed.** Don't add an unsigned "quick" remote path.
4. **Keep the listener read-only** (`PaymentListenerService`).
5. **Wipe needs explicit device ids.** The parser refuses `wipe` with `"*"`.

## What is NOT protected (be honest with shops)

- **Recovery-mode factory reset** always works (by design, so a phone can always be recovered). A
  thief can reset and reuse the phone; it's an old phone, the data isn't valuable, and the UPI
  account isn't on it in a sendable form.
- **Physical access + time**: anyone who takes the phone apart, or uses manufacturer flashing tools, gets past
  any software lock.
- **Notification spoofing by the UPI app itself / its servers** is outside our control.
- **A shopkeeper who knows the PIN** can do anything in maintenance. Use a different PIN per shop if
  you manage phones for others, and keep your own master PIN via policy.
- **Payment confirmation**: the voice is a convenience, not proof. For disputes the bank statement wins.
  Screenshots of "payment done" by customers are a known scam: the soundbox helps exactly here.
- Device Owner can't stop **OS bugs** on very old Android. Prefer Android 9+ phones for shops.

## Where each control lives in code

| Control | File |
|---------|------|
| Restrictions list and per-mode plan | `logic/.../device/Restrictions.kt` |
| Applying policies | `app/.../core/Hardening.kt` |
| Maintenance timer | `app/.../core/Maintenance.kt` |
| Firewall | `logic/.../device/Firewall.kt`, `app/.../core/FirewallVpnService.kt` |
| Signature + policy rules | `logic/.../policy/Signature.kt`, `Policy.kt` |
| PIN hash + lockout | `logic/.../policy/Pin.kt`, `app/.../ui/PinGate.kt` |
| Notification trust | `logic/.../payments/PaymentParser.kt`, `app/.../payments/PaymentListenerService.kt` |
| SMS trust | `logic/.../payments/SmsParser.kt`, `app/.../payments/SmsReceiver.kt` |
| Old-OS tiers | `logic/.../device/Compat.kt` |
| Updates | `app/.../core/Updater.kt` |

## Privacy

On the phone: payment amounts, times, payer names (180 days), the last 40 payment-app
notifications/bank credit SMS (for parser fixing), an event log. Nothing is sent anywhere unless
you configure a heartbeat, which sends device health and today's count/total, never names or
message text. App data is excluded from Android backups (`allowBackup=false`).

## Reporting a security problem

Open a private GitHub security advisory on the repo (Security → Advisories), not a public issue.
