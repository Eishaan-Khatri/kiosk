# Signing keys

There are TWO different keys. Don't mix them up.

| Key | Used for | Where the secret half lives | If you lose it |
|-----|----------|-----------------------------|----------------|
| **App signing key** (`kiosk-release.jks`) | Signs the APK. Android only installs an update if it's signed with the same key as the installed app. | Your laptop + offline backups + 4 GitHub secrets | Every provisioned phone must be factory reset and set up again |
| **Policy key** (`policy_private.pem`) | Signs remote policy files and `update.json` so phones trust them. Optional. | Your laptop + offline backup + `POLICY_PRIVATE_KEY` GitHub secret | Phones stop accepting policies/updates until re-provisioned |

Never commit either secret half. Never paste passwords into chats, issues or screenshots.

---

## 1. App signing key (required, do it once)

### Windows (PowerShell)

1. Open PowerShell and go to a safe folder:
   ```powershell
   cd $HOME\Documents
   ```
2. Make the key. This uses the Java that comes inside Android Studio, so nothing else to install.
   Choose a strong password when asked (you'll type it twice). The name/organisation questions
   can be anything; answer `yes` at the end.
   ```powershell
   & "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v `
     -keystore kiosk-release.jks -alias kiosk -keyalg RSA -keysize 4096 -validity 10000
   ```
   If that path doesn't exist, find `keytool.exe` with:
   `Get-ChildItem "C:\Program Files" -Recurse -Filter keytool.exe -ErrorAction SilentlyContinue`
3. Turn the file into text for GitHub:
   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\kiosk-release.jks")) | Set-Content ks.txt
   ```

### Mac / Linux

```bash
keytool -genkeypair -v -keystore kiosk-release.jks -alias kiosk -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 kiosk-release.jks > ks.txt      # Mac: base64 -i kiosk-release.jks > ks.txt
```

### Add the four GitHub secrets

GitHub → repo **Eishaan-Khatri/kiosk** → **Settings** → **Secrets and variables** → **Actions** →
**New repository secret**. Add exactly these names:

| Secret name | Value |
|-------------|-------|
| `KEYSTORE_BASE64` | Everything inside `ks.txt` (open in Notepad, Ctrl+A, Ctrl+C) |
| `KEYSTORE_PASSWORD` | The password you chose |
| `KEY_ALIAS` | `kiosk` |
| `KEY_PASSWORD` | The same password (keytool uses the store password for the key unless you set another) |

Then:
- Back up `kiosk-release.jks` in **two** places (pen drive + cloud drive) and write the password on paper.
- Delete `ks.txt`.
- Push any commit (or Actions → Build → Run workflow). In the log of the step
  "Restore app signing key" you should see **"Signing with the release key from repo secrets."**
  If you see the yellow warning about a THROWAWAY key, a secret name is wrong.

### Check which key an APK is signed with

```bash
# needs Android SDK build-tools
apksigner verify --print-certs kiosk.apk
# or with Java only:
keytool -printcert -jarfile kiosk.apk
```
The SHA-256 fingerprint must be the same for every release.

### Phones set up BEFORE the secrets existed

They have the throwaway key. They can't update to a properly signed build. Factory reset them
and scan the new QR (or, if you can still reach the setup panel: Danger zone → Remove Device
Owner, uninstall, then reset and re-provision).

---

## 2. Policy key (optional: enables remote management and self-update)

```bash
pip install cryptography
python tools/policy_tool.py keygen
```
This writes:
- `policy_private.pem` → SECRET. Back it up offline. Never commit (the .gitignore blocks `*private*` in keys/, but this file is written to the repo root: move it out of the repo folder right away).
- `keys/policy_public.pem` → commit and push it. Builds from now on trust it.

Add GitHub secret **`POLICY_PRIVATE_KEY`** = the full text of `policy_private.pem`
(including the `-----BEGIN PRIVATE KEY-----` lines). CI then signs `update.json` for every
release, and phones update themselves at night. Details: [REMOTE_MANAGEMENT.md](REMOTE_MANAGEMENT.md).

Phones only trust the public key that was inside the APK they're running. Phones provisioned
from a build WITHOUT `keys/policy_public.pem` will pick up the key from their first update…
except they can't receive that update, because they don't trust any key yet. So: **add the policy
key before provisioning shop phones**, or re-provision test phones afterwards.
