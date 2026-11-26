#!/usr/bin/env python3
"""Checks a recorded voice-pack folder before you zip it.

  python tools/voicepack_check.py path/to/my-pack

The folder must contain manifest.json, e.g.
  {"id": "papa-hi", "name": "Papa (Hindi)", "language": "hi", "format": "m4a"}
and one audio file per clip: chime.m4a, rupees.m4a, received.m4a, n_0.m4a ... n_99.m4a, ...
Then zip the CONTENTS (not the folder) and publish it with a policy (docs/VOICE.md).
"""
import hashlib
import json
import os
import re
import sys
import zipfile

# Keep in sync with logic/src/main/kotlin/mobos/kiosk/logic/voice/Voice.kt -> IndianNumbers.allClipKeys()
CLIPS = [f"n_{i}" for i in range(100)] + ["hundred", "thousand", "lakh", "crore",
                                          "chime", "rupees", "paise", "received", "and", "token_number", "counter", "test"]


def main(folder):
    m = json.load(open(os.path.join(folder, "manifest.json"), encoding="utf-8"))
    if not re.fullmatch(r"[a-z0-9_-]{1,40}", m.get("id", "")):
        sys.exit("manifest id must be lowercase letters/digits/-/_ (max 40)")
    fmt = m.get("format", "m4a")
    missing = [c for c in CLIPS if not os.path.isfile(os.path.join(folder, f"{c}.{fmt}"))]
    if missing:
        print(f"Missing {len(missing)} clips (announcements needing them will use text-to-speech):")
        print("  " + ", ".join(missing))
    else:
        print("All clips present.")
    out = os.path.abspath(m["id"] + ".zip")
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        for name in sorted(os.listdir(folder)):
            if name == "manifest.json" or name.endswith("." + fmt):
                z.write(os.path.join(folder, name), name)
    sha = hashlib.sha256(open(out, "rb").read()).hexdigest()
    print(f"\nWrote {out}\nvoicePackSha256 = {sha}")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    main(sys.argv[1])
