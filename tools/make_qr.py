#!/usr/bin/env python3
"""Builds the Device Owner setup QR for a released Kiosk APK.

The QR is what you scan on a factory-reset phone (tap the welcome screen 6 times). It tells
Android: download this APK, check its fingerprint, make it the Device Owner.

Usage:
  python tools/make_qr.py APK DOWNLOAD_URL [options]

Options (all optional; they are baked into the QR and applied on first boot):
  --wifi-ssid NAME --wifi-password PASS   join this Wi-Fi during setup (password ends up INSIDE the QR image)
  --mode payments|customer_display|token
  --language hi|en
  --policy-url https://...                 signed remote policy address
  --shop-name "Sharma Store"  --upi-id sharma@okaxis
  --pin 4821                               pre-set the setup PIN (stored only as a hash)
  --out setup-qr.png

Writes provisioning.json (the QR text, for checking) and the PNG.
Needs: pip install "qrcode[pil]"
"""
import argparse
import base64
import hashlib
import json
import os

import qrcode

PACKAGE = "in.mobos.kiosk"                 # applicationId (never change)
ADMIN = PACKAGE + "/mobos.kiosk.core.AdminReceiver"


def signature_checksum(apk_path: str) -> str:
    """Android accepts either the APK file hash or the signing-certificate hash.
    We use the APK FILE hash (SHA-256, URL-safe base64, no padding): simplest, always correct
    for the exact APK at the URL. Re-make the QR whenever the APK changes."""
    digest = hashlib.sha256(open(apk_path, "rb").read()).digest()
    return base64.urlsafe_b64encode(digest).decode().rstrip("=")


def pin_hash(pin: str) -> str:
    # Same format as logic/.../policy/Pin.kt: pbkdf2:<iter>:<salt b64>:<hash b64>, HMAC-SHA1, 256-bit
    salt = os.urandom(16)
    it = 20000
    h = hashlib.pbkdf2_hmac("sha1", pin.encode(), salt, it, dklen=32)
    return "pbkdf2:%d:%s:%s" % (it, base64.b64encode(salt).decode(), base64.b64encode(h).decode())


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("apk")
    ap.add_argument("url")
    ap.add_argument("--wifi-ssid")
    ap.add_argument("--wifi-password")
    ap.add_argument("--mode")
    ap.add_argument("--language")
    ap.add_argument("--policy-url")
    ap.add_argument("--shop-name")
    ap.add_argument("--upi-id")
    ap.add_argument("--pin")
    ap.add_argument("--device-name")
    ap.add_argument("--out", default="setup-qr.png")
    a = ap.parse_args()

    payload = {
        "android.app.extra.PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME": ADMIN,
        "android.app.extra.PROVISIONING_DEVICE_ADMIN_PACKAGE_DOWNLOAD_LOCATION": a.url,
        "android.app.extra.PROVISIONING_DEVICE_ADMIN_PACKAGE_CHECKSUM": signature_checksum(a.apk),
        # Keep Play Store, Google TTS, Play services: UPI apps and the Hindi voice need them.
        "android.app.extra.PROVISIONING_LEAVE_ALL_SYSTEM_APPS_ENABLED": True,
        "android.app.extra.PROVISIONING_SKIP_ENCRYPTION": True,
        "android.app.extra.PROVISIONING_TIME_ZONE": "Asia/Kolkata",
        "android.app.extra.PROVISIONING_LOCALE": "en_IN",
    }
    if a.wifi_ssid:
        payload["android.app.extra.PROVISIONING_WIFI_SSID"] = a.wifi_ssid
        payload["android.app.extra.PROVISIONING_WIFI_SECURITY_TYPE"] = "WPA" if a.wifi_password else "NONE"
        if a.wifi_password:
            payload["android.app.extra.PROVISIONING_WIFI_PASSWORD"] = a.wifi_password

    extras = {}
    for key, val in (("mode", a.mode), ("language", a.language), ("policy_url", a.policy_url),
                     ("shop_name", a.shop_name), ("upi_id", a.upi_id), ("device_name", a.device_name)):
        if val:
            extras[key] = val
    if a.pin:
        extras["setup_pin_hash"] = pin_hash(a.pin)
    if extras:
        payload["android.app.extra.PROVISIONING_ADMIN_EXTRAS_BUNDLE"] = extras

    text = json.dumps(payload, indent=2)
    open("provisioning.json", "w").write(text)
    qrcode.make(json.dumps(payload), box_size=8, border=4).save(a.out)
    print(text)
    print("\nWrote", a.out)


if __name__ == "__main__":
    main()
