# keys/

Only PUBLIC keys live here. Never put a private key, keystore (.jks) or password in this folder
or anywhere in the repo (.gitignore blocks the usual file names, but check before committing).

| File | What it is | Who has the private half |
|------|-----------|--------------------------|
| `policy_public.pem` | Checks signed remote policy and update files on the phone. Built into the APK. | `policy_private.pem` on your laptop (offline backup) and the `POLICY_PRIVATE_KEY` GitHub secret |

If `policy_public.pem` is missing, the app is built with remote management and self-update OFF.
The phone still works fully offline.

Make the pair with `python tools/policy_tool.py keygen` (see docs/REMOTE_MANAGEMENT.md).

Changing this key later: phones only trust the key they were built with. Ship one update signed
by the OLD key whose APK contains the NEW public key, then switch. Losing the private key means
phones can't receive policies or updates anymore until they are re-provisioned (factory reset + QR).
