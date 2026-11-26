# Future features and how they plug in

The core is built so these can be added without rewriting what exists.

## Mode ideas (each = one file + registry line, see ADDING_A_MODE.md)

**Shops**: voice billing/POS ("2 Maggi, 1 doodh" → bill → QR with amount: `UpiQr.build(..., amount)` already supports it) ·
khata/udhaar book with WhatsApp reminders (needs a small backend for WhatsApp API) · stock watcher
camera · counter camera (theft/empty-counter alerts, footfall) · staff attendance by face ·
digital signage / ad screen (revenue share).

**Homes**: elder companion (big call buttons need `companionApps` for the dialer and lifting
`no_outgoing_calls` for that mode; medicine reminders; inactivity alerts) · home/baby/doorbell
camera + intercom · kids' learning tablet (`companionApps` = allowed study apps + time limits) ·
smart-home wall controller · photo frame + family board · alarm / bhajan / Quran / radio player.

**Transport**: auto/taxi fare QR + soundbox + meter (location) · dashcam with SOS · GPS tracker.

**Farms/villages**: field/cattle camera with scare sounds · tank/pump/soil sensor alerts · village notice board.

**Schools/offices/society**: classroom attendance, exam timer · gate visitor log with photo/number
plate · meeting-room screen · temple/donation QR box with announcements.

**Wild**: phone cluster for local AI/home server · offline mesh messaging · air/noise/earthquake
sensors · wildlife camera traps.

Each mode declares its hardware in `ModeSpec`; the security layer automatically keeps everything
else off.

## Planned core features

| Feature | How it plugs in |
|---------|-----------------|
| **Scan the shop's existing UPI QR sticker** to fill the UPI ID | Add a camera scanner screen in Setup → Shop (enable camera only while scanning, e.g. ZXing decode from camera2 frames). Hand the scanned text to `UpiQr.parse()` (already written and tested) and save `info.upiId` (and `info.name` as shop name) to `Prefs`. Nothing else changes. |
| **Record my own voice** | Setup screen that records every clip in `IndianNumbers.allClipKeys()` into a voice pack folder (VOICE.md). Engines already play packs. |
| **More languages** | New `PhraseBook` (VOICE.md). |
| **Web dashboard** | A small web app (e.g. Supabase + a static page) that shows `devices_latest`, edits a policy, signs it on the server with the private key kept in a server secret, and uploads it. Phones need no change: they already read signed policies and send heartbeats. |
| **Bill / amount on customer display** | A billing mode (same phone) or a companion phone posting the bill through the backend; `UpiQr.build` with `amount`. |
| **Payment gateway webhooks** (Razorpay/Cashfree sub-merchant) | A backend receives webhooks and pushes to phones (FCM or polling); add a new `Dedupe.Channel` and send into `PaymentHub.onPayment`. |
| **Companion app** on the owner's main phone that relays its UPI notifications to the kiosk | Same: a backend relay → `PaymentHub.onPayment` with a new channel. |
| **Battery charge limiting** | Not possible without root; use a smart/timer plug, or Samsung "Protect battery". Could add smart-plug control (Wi-Fi plug API) as a mode feature. |
| **Per-shop PINs from the dashboard** | `setupPinHash` in policy already exists. |

## Things deliberately NOT planned

- Holding customer money or acting as a payment aggregator (needs an RBI PA licence).
- Full banking apps on the device (security rule).
- Root or custom ROMs for v1 (the Device Owner route is reversible and works on stock phones).
