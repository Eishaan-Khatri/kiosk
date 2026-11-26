# Remote management (optional)

The phone works 100% offline. Remote management adds: change settings, switch modes, lock/wipe a
lost phone, push voice packs, and silent app updates, for many phones at once.

**No server is required and the phone never accepts incoming connections.** It only downloads
two small signed files over HTTPS on a timer:

```
                      (your laptop)                         (any HTTPS host)                 (phones)
 policy.json ──sign with policy_private.pem──▶ policy.signed.json ──upload──▶ https://…/policy.json ◀── GET every 60 min
 (CI) kiosk.apk ──sign──────────────────────▶ update.json (release "latest")                         ◀── GET every 60 min
                                                                                 phone checks signature with the PUBLIC key
                                                                                 built into the APK, then applies
```

Why signing? Whoever controls the web address can change the file, but without your private key
they can't make a valid signature, so phones ignore it. The phone stores no secret at all.

## One-time setup

1. `pip install cryptography`
2. In the repo folder: `python tools/policy_tool.py keygen`
3. Commit `keys/policy_public.pem`. **Move `policy_private.pem` out of the repo** and back it up offline.
4. GitHub secret `POLICY_PRIVATE_KEY` = full text of `policy_private.pem` (CI uses it to sign `update.json`).
5. Push. Phones provisioned from this build onwards trust your key.

## Automatic updates

Done by CI on every push to `main`: it publishes `kiosk.apk` and a signed `update.json`:
```json
{"serial": 57, "devices": ["*"], "update": {"versionCode": 157, "url": ".../kiosk.apk", "sha256": "…"}}
```
Phones fetch `https://github.com/Eishaan-Khatri/kiosk/releases/download/latest/update.json`,
and if `versionCode` is newer than theirs, download the APK, check the SHA-256, and install silently
during the night window (02:00–05:00 by default; immediately if the phone is in maintenance).
To pause updates for all phones: don't push to `main` (work on another branch).

## Settings and commands: the policy file

1. Copy `examples/policy.example.json` to e.g. `policy.json`, edit it.
2. Sign: `python tools/policy_tool.py sign policy.json /path/to/policy_private.pem > policy.signed.json`
3. Upload `policy.signed.json` to a public HTTPS URL. Easy options:
   - **GitHub**: a separate public repo/gist, use the "raw" URL. Or a release asset.
   - **Supabase Storage**: public bucket → file URL.
   - Any web host with https.
4. Tell phones the URL: setup panel → Remote management → Set policy URL; or `--policy-url` in
   the setup QR; or (to move phones) the `policyUrl` setting in a policy they already follow.
5. Check: `python tools/policy_tool.py verify policy.signed.json keys/policy_public.pem`

Every new version of the file needs a **higher `serial`** or phones ignore it.

### Top-level fields

| Field | Required | Meaning |
|-------|----------|---------|
| `serial` | yes | Whole number, must increase with every change. Prevents old files being replayed. |
| `devices` | no | `["*"]` = all phones, or a list of device ids (Setup → Device). Empty/missing = all. |
| `expires` | no | `"2027-01-31T00:00:00Z"`: phones ignore the file after this. |
| `settings` | no | Object, see below. Only fields present are changed. |
| `commands` | no | List, see below. |
| `update` | no | `{"versionCode", "url", "sha256"}` same as update.json. |

### `settings` (all optional; leave a field out to keep the phone's value)

| Field | Type | Meaning |
|-------|------|---------|
| `mode` | text | `payments`, `customer_display`, `token` (unknown ids fall back to payments) |
| `language` | text | `hi` or `en` |
| `voicePack` | text | `tts` or the id of an installed voice pack |
| `voicePackUrl` + `voicePackSha256` | text | Download and install a voice pack zip (docs/VOICE.md) |
| `volume` | 0-100 | Media volume |
| `kiosk` | true/false | `false` starts 60 min of maintenance, `true` locks now |
| `smsBackup` | true/false | Bank SMS backup |
| `firewall` | true/false | App firewall |
| `firewallAllow` | list of package names | Extra apps allowed through the firewall |
| `extraPaymentApps` | list of package names | Extra apps whose notifications count as payments |
| `allowWifiChange` | true/false | Unlock Wi-Fi settings |
| `shopName`, `upiId`, `showQr`, `message` | | Shop details, show QR on payments screen, offers/notice banner |
| `tokenCounter` | text | Counter label for token mode |
| `setupPinHash` | text | New setup PIN: output of `policy_tool.py pin 1234` |
| `pollMinutes` | 15-1440 | How often phones check (default 60) |
| `updateWindowStart`, `updateWindowEnd` | 0-1439 | Minutes after midnight for installing updates (and Android OS updates) |
| `heartbeatUrl`, `heartbeatKey` | text | Optional heartbeat (below) |
| `policyUrl` | https URL | Move phones to a new policy address |

### `commands`

```json
"commands": [
  {"id": "2026-11-27-lock-1", "type": "lock", "devices": ["a1b2c3d4e5"]},
  {"id": "2026-11-27-msg-1", "type": "message", "devices": ["*"], "arg": "Diwali offer: 10% off"}
]
```
- `id` must be unique forever; each phone runs a given id once (remembers the last 200).
- `devices` is required (`"*"` allowed except for `wipe`).

| type | arg | Effect |
|------|-----|--------|
| `lock` | | Full-screen "locked by owner" cover; screen locks. Unlock with PIN or `unlock`. |
| `unlock` | | Removes the cover |
| `maintenance` | minutes | Unlocks the kiosk for that long |
| `message` | text | Sets the notice banner ("" clears) |
| `clear_history` | | Deletes payment history |
| `reboot` | | Restarts the phone |
| `wipe` | | **Factory reset.** Must name device ids, never `*`. Irreversible. |
| `remove_owner` | | Gives up Device Owner (phone becomes normal) |

## Optional: Supabase heartbeat dashboard

Lets you see which phones are online, their battery, version and today's totals.
1. Create a free project at supabase.com.
2. SQL editor → paste `backend/supabase/schema.sql` → Run.
3. Project Settings → API: copy the **Project URL** and the **anon public** key.
4. In your policy settings:
   ```json
   "heartbeatUrl": "https://YOURPROJECT.supabase.co/rest/v1/heartbeats",
   "heartbeatKey": "<anon public key>"
   ```
5. Sign, upload, wait for phones to poll. Supabase → Table editor → `devices_latest` shows one row
   per phone (`probably_offline` = no heartbeat for 2 h).

The anon key is public by design; row-level security only lets it insert heartbeat rows. Never put
the **service_role** key in a policy. A proper web dashboard (with login, a button to send commands)
is listed in docs/FUTURE.md; until then, edit policy.json and the table editor are the dashboard.

## Rotating or losing the policy key

- **Rotate**: generate a new pair, put the NEW public key in `keys/policy_public.pem`, and release
  that build while CI still signs with the OLD private key (keep the old secret one more release).
  Once phones have updated, switch the `POLICY_PRIVATE_KEY` secret to the new private key.
- **Lost**: phones can't take policies/updates any more. Re-provision them with a build containing a new key.
- **Leaked**: someone could push settings/updates (the APK still needs YOUR app signing key, so they
  can't install their own app). Rotate immediately as above.
