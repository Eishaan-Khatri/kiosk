# Glossary

| Word | Meaning |
|------|---------|
| **Device Owner** | Android's highest management role for an app, normally used by companies for work phones. Can lock the phone to one app, block settings, install silently. Can only be set on a freshly reset phone. |
| **Provisioning** | Setting up a reset phone with a Device Owner (by QR or adb). |
| **Lock task / kiosk / pinning** | Android mode where only allowlisted apps can be on screen; home/recents/status bar disabled. |
| **Maintenance** | Our temporary unlocked state (default 30 min) for setup work. |
| **User restriction** | A Device Owner switch like `no_install_apps` that blocks a feature for everyone on the phone. |
| **Notification listener / notification access** | Permission that lets an app read notifications. How we see UPI "received" alerts. |
| **UPI business app** | PhonePe Business, Paytm for Business, Google Pay for Business… receive-only apps for merchants. |
| **UTR / UPI ref** | 12-digit reference number of a UPI transaction; used to drop duplicate announcements. |
| **TRAI header** | Registered SMS sender name like `AX-HDFCBK` (operator prefix + sender id). Banks use these; phone numbers can't. |
| **TTS** | Text-to-speech (the phone's built-in voice). |
| **Voice pack** | Zip of recorded audio clips that replaces TTS (regional/own voice). |
| **Policy** | Signed JSON file with settings/commands for phones. |
| **Serial** | Increasing number in a policy; stops old files being replayed. |
| **ECDSA P-256** | The signature algorithm used for policies (public key on phones, private key with you). |
| **APK signing key / keystore** | The `.jks` file that signs the app. Must never change. |
| **versionCode** | Integer version Android compares for updates (CI run number + 100). |
| **Always-on VPN with lockdown** | VPN that Android keeps running; if it stops, no traffic goes out. Used for our firewall. |
| **FRP (Factory Reset Protection)** | After a reset Android asks for the previous Google/Mi account. Remove accounts before resetting. |
| **Recovery mode** | Pre-boot menu (Power + Volume Up) with "wipe data"; always works, even on a kiosk. |
| **Watchdog** | Our 15-minute background job that re-checks everything. |
| **Heartbeat** | Optional "I'm alive" report to a dashboard. |
| **Play Protect** | Google's app scanner; may block sideloaded apps asking for notification/SMS access. |
| **OEM battery killer** | Phone-maker battery savers (MIUI etc.) that kill background apps. |
