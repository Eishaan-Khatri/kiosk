# User guide (for you and the shopkeeper)

## Everyday use (shopkeeper)

- Keep the phone **on the charger**, screen facing you (payments) or the customer (customer display).
- When a customer pays, the phone plays a ding and says the amount ("250 रुपये प्राप्त हुए").
- The list shows today's payments: time, who paid, how much. Scroll down for yesterday and earlier days.
- If the screen shows **red text "Notification access is OFF"** or nothing is announced, call the owner.
- If a **🔥 battery banner** appears: move the phone out of the sun / away from heat.
- If it ever freezes: hold the power button → **Restart**.

Token screen: press **Next** to call the next number (it's announced). **Back** fixes a mistake.
**Repeat** says it again.

## The setup panel (owner)

How to open it:
- **Normal install** (not a locked kiosk, e.g. testing on your own phone) and during maintenance:
  tap **⚙ Setup** at the top right. No PIN needed.
- **Locked kiosk phone**: tap the title at the top **7 times quickly**, enter the PIN.
- There is **no default PIN**. The first time it asks you to create one.
- The very first launch opens setup automatically with a **Getting started** card: language, mode,
  notification access, keep-running (autostart/battery), test sound, Finish. "Show the Getting
  started steps again" is in the Maintenance section.
- Tapping the red "Notification access is OFF" line opens Android's notification access screen
  (on a locked kiosk it opens setup instead).

**Switching modes:** setup → **Mode** → tap payments / customer display / token. The main screen
changes straight away.

| Section | What's there |
|---------|--------------|
| Device | Owner yes/no, **device id** (needed for remote commands), app & Android version, old-Android warnings, device name |
| Mode | Pick payments / customer display / token |
| Language & voice | Hindi / English, recorded voice packs, **Test sound**, volume |
| Payments | Notification access status + button, **Bank SMS backup**, **Test payment**, UPI apps found |
| Shop | Shop name, **UPI ID**, show QR on payments screen (off by default), offer/notice line |
| Token screen | Reset to 0, counter name |
| Maintenance | **Unlock for 30 min** to use Settings, Wi-Fi, Play Store, UPI apps; Lock now |
| Security | App firewall, let shop change Wi-Fi, change PIN, list of everything enforced |
| Remote management | Policy URL, last check result, **Check now**, Run watchdog now |
| Event log | What the app did (first place to look when something's wrong) |
| Notifications / SMS seen | Raw payment alerts (✔ announced / ✘ not) for fixing the parser |
| Danger zone | Clear history, **Remove Device Owner** |

Where to find the UPI ID: it's printed under the shop's QR sticker (like `sharma@okaxis` or
`9876543210@ybl`), or in the UPI business app under profile/QR. Today you type it; scanning the
sticker with the camera is planned (FUTURE.md).

## Things to tell a shop when installing

1. This phone only announces payments; it can't send money and has no banking app.
2. Keep it charging, keep the volume up, don't put it in the sun.
3. The voice is a helper; for disputes check the bank/UPI app statement.
4. Don't try to reset it; call us.
