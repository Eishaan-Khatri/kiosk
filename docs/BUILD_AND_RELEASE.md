# Building and releasing

## The normal way: GitHub Actions (no setup on your PC)

Every push to any branch runs `.github/workflows/build.yml`:

1. **Restore app signing key** from `KEYSTORE_BASE64` (or warn and use a throwaway key).
2. **Test and build**: `./gradlew :logic:test :app:assembleRelease`. If any unit test fails, nothing is published.
3. **Collect APK and make setup QR**: copies the APK to `kiosk.apk`, writes `kiosk.apk.sha256`,
   runs `tools/make_qr.py` → `setup-qr.png` + `provisioning.json`.
4. **Sign update.json** if the `POLICY_PRIVATE_KEY` secret and `keys/policy_public.pem` exist.
5. **Upload artifact** (downloadable from the run page for 90 days, any branch).
6. **Publish to the "latest" release**, only for the `main` branch. Files are replaced each time.

Download links (stable, always the newest main build):
- `https://github.com/Eishaan-Khatri/kiosk/releases/download/latest/kiosk.apk`
- `https://github.com/Eishaan-Khatri/kiosk/releases/download/latest/setup-qr.png`

### Version numbers

`versionCode = GitHub run number + 100`, `versionName = 1.0.<run number>`. Android only installs
an update with a HIGHER versionCode, so builds must come from CI for phones to update. A local
build has versionCode 1 and can never update a CI build (fine for testing on a spare phone).

### Important: the QR is tied to one exact APK

The QR contains the SHA-256 of `kiosk.apk`. After every new release the old QR no longer matches
the new APK at the "latest" URL. Always use the `setup-qr.png` from the same release as the APK.
For a QR that stays valid for months, pin a version: download a specific `kiosk.apk`, upload it
to a fixed URL (e.g. a separate release tag `v1.0.12`), and run `make_qr.py` against that URL.

### Run a build by hand
GitHub → Actions → Build → Run workflow → branch `main`.

### Reading a failed build
Actions → the red run → the red step. Common causes:
- **Test failure**: the log shows which test and expected vs actual. Fix the code or the test.
- **"Keystore was tampered with, or password was incorrect"**: wrong `KEYSTORE_PASSWORD`.
- **"Cannot recover key"**: wrong `KEY_PASSWORD`.
- **"No key with alias"**: `KEY_ALIAS` isn't `kiosk` (or whatever alias you created).
- **Kotlin compile errors**: `e: file:///…/X.kt:12:5 Unresolved reference` gives file and line.

## Building on your Windows laptop (Android Studio)

1. Install Android Studio (it includes Java 17 and the SDK).
2. File → Open → the `kiosk` folder. Let Gradle sync finish (first time downloads ~1 GB).
3. If asked, install "Android SDK Platform 34".
4. Run tests: open the Gradle panel → `kiosk` → `logic` → `verification` → `test`, or in the
   terminal: `.\gradlew :logic:test`
5. Build an APK: `.\gradlew :app:assembleDebug` → `app\build\outputs\apk\debug\app-debug.apk`
6. Install on a phone over USB (developer options + USB debugging on, NOT a provisioned kiosk):
   `adb install -r app\build\outputs\apk\debug\app-debug.apk`

A local debug build is signed with your PC's debug key, so it can't replace a CI-built app on a
phone (uninstall first). Never provision shop phones with a local build.

## Building without the Android SDK (logic only)

The `logic/` module is plain Kotlin. Any machine with Java 17:
```bash
LOGIC_ONLY=1 ./gradlew :logic:test          # PowerShell: $env:LOGIC_ONLY=1; .\gradlew :logic:test
```
Test report: `logic/build/reports/tests/test/index.html`.

## Upgrading tools later

| Thing | Where | Notes |
|-------|-------|-------|
| Gradle | `gradle/wrapper/gradle-wrapper.properties` | Match the AGP compatibility table |
| Android Gradle Plugin | root `build.gradle.kts` (`com.android.tools.build:gradle`) | Upgrade one major version at a time |
| Kotlin | root `build.gradle.kts` (`kotlin-gradle-plugin`) | |
| compileSdk / targetSdk | `app/build.gradle.kts` | Raising targetSdk can change Android behaviour (background limits, permissions). Read Google's "behavior changes" page for that version and test on a real phone. |
| minSdk | `app/build.gradle.kts` + `logic/.../Compat.kt` MIN_SDK | Raising it drops old phones; they keep the last version that supported them. |

Google Play requires recent targetSdk, but this app isn't distributed on Play, so targetSdk can
stay put until you have a reason to move.
